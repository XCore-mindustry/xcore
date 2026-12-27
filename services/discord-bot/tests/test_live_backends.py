"""Migration checks against explicitly supplied, disposable test backends."""

from __future__ import annotations

import asyncio
import os
from pathlib import Path
from urllib.parse import urlsplit
from uuid import uuid4

import pytest
from bot_fakes import make_settings
from bson import json_util
from pymongo import AsyncMongoClient
from redis.asyncio import Redis

from xcore_discord_bot.bus.transport import RedisTransport
from xcore_discord_bot.mongo_store import MongoStore
from xcore_discord_bot.runtime_consumers import run_consumer_forever
from xcore_discord_bot.store_mappers import player_record_from_doc


@pytest.mark.skipif(not os.getenv("XCORE_TEST_MONGO_URL"), reason="No test MongoDB")
async def test_player_contract_roundtrips_through_mongo() -> None:
    uri = os.environ["XCORE_TEST_MONGO_URL"]
    database = f"xcore_migration_test_{uuid4().hex}"
    document = json_util.loads(
        (
            Path(__file__).resolve().parents[3]
            / "protocol/storage/fixtures/players/valid/plugin-written.json"
        ).read_text()
    )
    client = AsyncMongoClient(uri, serverSelectionTimeoutMS=5000)
    store = MongoStore(make_settings(mongo_uri=uri, mongo_db_name=database))
    try:
        await client[database]["players"].insert_one(dict(document))
        await store.connect()
        assert await store.find_player_by_pid(
            document["pid"]
        ) == player_record_from_doc(document)
    finally:
        await store.close()
        await client.drop_database(database)
        await client.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_REDIS_URL"), reason="No test Redis")
async def test_idempotency_survives_a_real_redis_reconnection() -> None:
    key = f"migration-test:{uuid4().hex}"
    transport = RedisTransport(
        make_settings(redis_url=os.environ["XCORE_TEST_REDIS_URL"])
    )
    await transport.connect()
    try:
        assert await transport.claim_idempotency(key)
        await transport.reconnect()
        assert not await transport.claim_idempotency(key)
    finally:
        await transport.redis.delete(f"xcore:idmp:{key}")
        await transport.close()


async def _shared_bus(name: str) -> tuple[RedisTransport, Redis]:
    """A bus whose connections carry ``name``, and a client of its own to kill them with."""
    url = os.environ["XCORE_TEST_REDIS_URL"]
    named = f"{url}{'&' if '?' in url else '?'}client_name={name}"
    transport = RedisTransport(make_settings(redis_url=named, redis_group_prefix=name))
    await transport.connect()
    return transport, Redis.from_url(url, decode_responses=True)


@pytest.mark.skipif(not os.getenv("XCORE_TEST_REDIS_URL"), reason="No test Redis")
async def test_a_dropped_connection_stops_one_consumer_and_no_rpc(
    monkeypatch: pytest.MonkeyPatch, caplog: pytest.LogCaptureFixture
) -> None:
    name = f"reconnect-test-{uuid4().hex}"
    transport, admin = await _shared_bus(name)
    streams = [f"{name}:{number}" for number in range(4)]
    received: asyncio.Queue[str] = asyncio.Queue()
    real_sleep = asyncio.sleep
    monkeypatch.setattr(asyncio, "sleep", lambda delay: real_sleep(min(delay, 0.05)))

    async def consume(stream: str) -> None:
        await run_consumer_forever(
            transport,
            stream,
            lambda callback: transport.consume(
                stream=stream,
                group_suffix="test",
                callback=callback,
                parse_fields=lambda _fields: stream,
            ),
            received.put,
        )

    async def every_consumer_answers() -> None:
        for stream in streams:
            await admin.xadd(stream, {"event_id": uuid4().hex})
        async with asyncio.timeout(10):
            assert {await received.get() for _ in streams} == set(streams)

    consumers = [asyncio.create_task(consume(stream)) for stream in streams]
    try:
        await every_consumer_answers()
        # A game server that never answers: the RPC waits for its whole timeout.
        rpc = asyncio.create_task(transport.rpc_request(name, "test", {}, 1500))
        waiting: list[str] = []
        rpc_waits = False
        while len(waiting) < len(streams) or not rpc_waits:
            await real_sleep(0.01)
            assert not rpc.done()
            clients = [c for c in await admin.client_list() if c["name"] == name]
            waiting = [c["addr"] for c in clients if c["cmd"].startswith("xreadgroup")]
            rpc_waits = any(c["cmd"].split("|")[0] == "xread" for c in clients)
        await admin.client_kill(waiting[0])
        assert not rpc.done()

        with pytest.raises(TimeoutError, match="RPC timeout"):
            await rpc
        await every_consumer_answers()
        crashed = [r for r in caplog.records if "consumer crashed" in r.getMessage()]
        assert len(crashed) == 1

        # A Redis that restarts without its data has lost the consumer groups too.
        await admin.delete(*streams)
        await every_consumer_answers()
    finally:
        for task in consumers:
            task.cancel()
        await asyncio.gather(*consumers, return_exceptions=True)
        await admin.delete(*streams, f"xcore:rpc:req:{name}")
        await admin.aclose()
        await transport.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_REDIS_URL"), reason="No test Redis")
async def test_connections_closed_while_idle_fail_no_command() -> None:
    name = f"reconnect-test-{uuid4().hex}"
    transport, admin = await _shared_bus(name)
    try:
        await asyncio.gather(*(transport.redis.ping() for _ in range(5)))
        idle = [c["addr"] for c in await admin.client_list() if c["name"] == name]
        assert len(idle) > 1
        for address in idle:
            await admin.client_kill(address)
        await asyncio.sleep(0.05)

        await asyncio.gather(*(transport.redis.ping() for _ in range(5)))
    finally:
        await admin.aclose()
        await transport.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_REDIS_URL"), reason="No test Redis")
async def test_after_a_silent_loss_a_reconnect_leaves_no_dead_connection() -> None:
    """A firewall that forgets connections closes none of them: they only stop answering."""
    url = urlsplit(os.environ["XCORE_TEST_REDIS_URL"])
    dead: set[asyncio.StreamWriter] = set()
    links: set[asyncio.StreamWriter] = set()

    async def pump(reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        while data := await reader.read(65536):
            if writer not in dead:
                writer.write(data)
        writer.close()

    async def link(reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        far_reader, far_writer = await asyncio.open_connection(
            url.hostname, url.port or 6379
        )
        links.update((writer, far_writer))
        await asyncio.gather(pump(reader, far_writer), pump(far_reader, writer))

    proxy = await asyncio.start_server(link, "127.0.0.1", 0)
    port = proxy.sockets[0].getsockname()[1]
    login = "".join(url.netloc.rpartition("@")[:2])
    through_proxy = url._replace(netloc=f"{login}127.0.0.1:{port}")
    transport = RedisTransport(make_settings(redis_url=through_proxy.geturl()))
    try:
        await transport.connect()
        await asyncio.gather(*(transport.redis.ping() for _ in range(5)))
        assert len(links) == 10
        dead |= links

        async with asyncio.timeout(2):
            await transport.reconnect()
            await asyncio.gather(*(transport.redis.ping() for _ in range(5)))
    finally:
        await transport.close()
        proxy.close()
        for writer in links:
            writer.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_REDIS_URL"), reason="No test Redis")
async def test_a_reconnect_fails_no_command_of_the_others() -> None:
    transport = RedisTransport(
        make_settings(redis_url=os.environ["XCORE_TEST_REDIS_URL"])
    )
    try:
        await transport.connect()
        for _ in range(50):
            await asyncio.gather(*(transport.redis.ping() for _ in range(5)))
            await asyncio.gather(
                transport.reconnect(),
                *(transport.redis.ping() for _ in range(5)),
                transport.reconnect(),
            )
    finally:
        await transport.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_MONGO_URL"), reason="No test MongoDB")
async def test_case_thread_index_moves_to_one_open_case_per_thread() -> None:
    """A map post holds one case per revision; the old index allowed one case at all."""
    from pymongo.errors import DuplicateKeyError

    from xcore_discord_bot.cases.store import THREAD_INDEX, CaseStore

    uri = os.environ["XCORE_TEST_MONGO_URL"]
    database = f"xcore_migration_test_{uuid4().hex}"
    client = AsyncMongoClient(uri, serverSelectionTimeoutMS=5000)
    store = MongoStore(make_settings(mongo_uri=uri, mongo_db_name=database))
    try:
        cases = client[database]["cases"]
        await cases.create_index("discord.thread_id", unique=True, sparse=True)
        await store.connect()
        await CaseStore(store).ensure_indexes()
        await CaseStore(store).ensure_indexes()  # a second start changes nothing
        info = await cases.index_information()
        assert "discord.thread_id_1" not in info and THREAD_INDEX in info
        post = {"thread_id": "1"}
        for case_id, active in ((1, False), (2, True)):
            await cases.insert_one(
                {
                    "_id": case_id,
                    "active": active,
                    "discord": post,
                    "origin": {"submission_id": str(case_id)},
                }
            )
        with pytest.raises(DuplicateKeyError, match=THREAD_INDEX):
            await cases.insert_one(
                {
                    "_id": 3,
                    "active": True,
                    "discord": post,
                    "origin": {"submission_id": "3"},
                }
            )
    finally:
        await store.close()
        await client.drop_database(database)
        await client.close()


@pytest.mark.skipif(not os.getenv("XCORE_TEST_MONGO_URL"), reason="No test MongoDB")
async def test_the_check_of_finished_cases_gets_every_field_it_decides_on() -> None:
    from cases_dummy_flow import DUMMY_FLOW
    from cases_fakes import core, member
    from cases_fakes import settings as case_settings

    from xcore_discord_bot.cases.closed import cases_to_repair
    from xcore_discord_bot.cases.model import Origin, Party

    uri = os.environ["XCORE_TEST_MONGO_URL"]
    database = f"xcore_migration_test_{uuid4().hex}"
    client = AsyncMongoClient(uri, serverSelectionTimeoutMS=5000)
    store = MongoStore(case_settings(mongo_uri=uri, mongo_db_name=database))
    try:
        await store.connect()
        service, _, _ = await core(flow=DUMMY_FLOW, players=store)
        first = await service.open(
            kind=DUMMY_FLOW.kind,
            origin=Origin("discord", "first"),
            opener=Party(discord_id="42"),
            member=member(42, ()),
        )
        await service.merge(
            first.number, opener=Party(discord_id="43"), origin=Origin("discord", "two")
        )
        await service.resume_creation(first.number)
        await service.reject(first.number, member(), reason_code="no_evidence")
        kinds = [DUMMY_FLOW.kind.value]
        assert [case async for case in cases_to_repair(service, kinds)] == []
        # The merged reporter's thread was never finished: only ``co_openers`` says so.
        await client[database]["cases"].update_one(
            {"_id": first.number}, {"$set": {"discord.reporter_threads.0.done": False}}
        )
        assert [case.number async for case in cases_to_repair(service, kinds)] == [
            first.number
        ]
    finally:
        await store.close()
        await client.drop_database(database)
        await client.close()
