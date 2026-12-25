"""How the bot reads many players at once: the linked accounts and the PID suggestions."""

from __future__ import annotations

import os
import random
import re
from collections.abc import AsyncIterator
from typing import Any
from uuid import uuid4

import pytest
from backends import connected_store
from bot_fakes import make_settings
from bson import Decimal128, Int64
from pymongo import AsyncMongoClient

from xcore_discord_bot.dto import LinkedPlayer
from xcore_discord_bot.mongo_store import MongoStore
from xcore_discord_bot.player_pids import NO_PID, is_assigned, pid_prefix_filter
from xcore_discord_bot.store_mappers import player_record_from_doc

live = pytest.mark.skipif(
    not os.getenv("XCORE_TEST_MONGO_URL"), reason="No test MongoDB"
)


@pytest.fixture
async def live_store() -> AsyncIterator[MongoStore]:
    uri = os.environ["XCORE_TEST_MONGO_URL"]
    database = f"xcore_player_reads_test_{uuid4().hex}"
    store = MongoStore(make_settings(mongo_uri=uri, mongo_db_name=database))
    client = AsyncMongoClient(uri, serverSelectionTimeoutMS=5000)
    try:
        await store.connect()
        yield store
    finally:
        await store.close()
        await client.drop_database(database)
        await client.close()


async def profiled(store: MongoStore, operation: Any) -> list[dict[str, Any]]:
    """What the server recorded about the reads of ``players`` during ``operation``."""
    await store.database.command("profile", 2)
    await operation
    await store.database.command("profile", 0)
    return await store.database["system.profile"].find({}).to_list()


async def by_text(store: MongoStore, typed: str, limit: int = 25) -> list[Any]:
    """The suggestions as they are defined: every PID is compared as text."""
    cursor = await store.database["players"].aggregate(
        [
            {
                "$match": {
                    "$expr": {
                        "$regexMatch": {
                            "input": {"$toString": {"$ifNull": ["$pid", ""]}},
                            "regex": f"^{re.escape(typed)}",
                        }
                    }
                }
            },
            {"$sort": {"pid": -1}},
            {"$limit": limit},
            {"$project": {"_id": 0, "pid": 1, "nickname": 1, "username": 1}},
        ]
    )
    records = [player_record_from_doc(row) for row in await cursor.to_list()]
    return [record for record in records if is_assigned(record.pid)]


async def test_pid_suggestions_begin_with_the_typed_digits_highest_first() -> None:
    store, db = await connected_store()
    pids = [1, 2, 11, 12, 13, 119, 120, 129, 130, 1200, 1299, 1300, 0, -1, -12, -120]
    for pid in [*pids, -13, NO_PID]:
        await db["players"].insert_one({"pid": pid, "nickname": f"P{pid}"})
    await db["players"].insert_one({"nickname": "12 without a PID"})

    async def pids_for(typed: str) -> list[int]:
        return [player.pid for player in await store.autocomplete_players(typed)]

    assert await pids_for("12") == [1299, 1200, 129, 120, 12]
    assert await pids_for("#129") == [1299, 129]
    assert await pids_for("-1") == [-1, -12, -13, -120]
    assert await pids_for("-") == [-1, -12, -13, -120]
    assert await pids_for("0") == [0]
    assert await pids_for("-2") == []
    for nothing in ("-0", "012", "7", "9" * 19, "9" * 5000, "\u0661\u0662"):
        assert await pids_for(nothing) == [], nothing[:20]


@live
@pytest.mark.parametrize("indexed", [True, False])
async def test_pid_suggestions_match_a_comparison_as_text(
    live_store: MongoStore, indexed: bool
) -> None:
    rng = random.Random(7)
    players = live_store.database["players"]
    pids = set(range(-130, 1400))
    pids |= {rng.randrange(-(10**e), 10**e) for e in range(4, 19) for _ in range(40)}
    pids |= {NO_PID, 2**31 - 1, 2**63 - 1, 1 - 2**63}
    rows: list[dict[str, Any]] = [
        {"pid": Int64(pid) if rng.random() < 0.3 else pid, "nickname": f"P{pid}"}
        for pid in pids
    ]
    # Shapes the plugin never writes. Of these only text can be offered as a PID.
    odd = ["12", "012", "-5", "-05", "12x", "", " 12", None, True, 12.0, 12.5, -0.5]
    rows += [{"pid": pid, "nickname": "Odd"} for pid in [*odd, Decimal128("12")]]
    rows += [{"nickname": "12"}, {"nickname": "No PID", "username": "12"}]
    rng.shuffle(rows)
    await players.insert_many(rows)
    if indexed:
        await players.create_index("pid")

    typed = ["-", "0", "-0", "00", "01", "012", "-05", "7" * 30, "-" + "7" * 30]
    typed += ["\u0661\u0662", str(2**63 - 1), str(2**63), str(1 - 2**63), "1" * 5000]
    for pid in ["1234567890123456789", *rng.sample(sorted(pids), 60)]:
        digits = str(pid)
        typed += [digits[:end] for end in range(1, len(digits) + 1)]
    for text in dict.fromkeys(typed):
        expected = await by_text(live_store, text)
        assert await live_store.autocomplete_players(text) == expected, text[:40]
        assert await live_store.autocomplete_players(f" #{text} ") == expected


@live
async def test_pid_suggestions_read_only_the_offered_players(
    live_store: MongoStore,
) -> None:
    players = live_store.database["players"]
    await players.insert_many([{"pid": n, "nickname": f"P{n}"} for n in range(3000)])
    await players.create_index("pid")

    (read,) = await profiled(live_store, live_store.autocomplete_players("1"))

    assert read["nreturned"] == 25
    assert read["docsExamined"] == 25
    assert read["keysExamined"] < 60


def test_a_long_number_adds_no_range_the_server_cannot_store() -> None:
    assert len(pid_prefix_filter("1")["$or"]) == 20
    assert len(pid_prefix_filter("9" * 19)["$or"]) == 1
    assert len(pid_prefix_filter("9" * 5000)["$or"]) == 1


LINKED: list[dict[str, Any]] = [
    {"uuid": "a", "discord_id": "3"},
    {"uuid": "b", "discord_id": "1"},
    {"uuid": "c", "discord_id": "1"},
    {"uuid": "a-padded ", "discord_id": " 2 "},
    {"discord_id": "4"},
    {"uuid": None, "discord_id": "5"},
    {"uuid": 6, "discord_id": "6"},
    {"uuid": "blank", "discord_id": "  "},
    {"uuid": "many", "discord_id": ["7", "8"]},
]
NOT_LINKED: list[dict[str, Any]] = [
    {"uuid": "d"},
    {"uuid": "e", "discord_id": ""},
    {"uuid": "f", "discord_id": None},
    {"uuid": "g", "discord_id": 9},
]


@live
@pytest.mark.parametrize("indexed", [True, False])
async def test_linked_players_carry_what_the_whole_record_would(
    live_store: MongoStore, indexed: bool
) -> None:
    players = live_store.database["players"]
    await players.insert_many([dict(row) for row in LINKED + NOT_LINKED])
    if indexed:
        await players.create_index("discord_id")
    whole = await players.find(
        {"discord_id": {"$type": "string", "$nin": ["", None]}}
    ).to_list()

    linked = await live_store.find_linked_players()

    records = [player_record_from_doc(row) for row in whole]
    assert linked == [
        LinkedPlayer(uuid=record.uuid, discord_id=record.discord_id)
        for record in records
    ]
    assert len(linked) == len(LINKED)


@live
async def test_linked_players_do_not_load_whole_documents(
    live_store: MongoStore,
) -> None:
    votes = {f"map-{n}": True for n in range(200)}
    await live_store.database["players"].insert_many(
        [{"uuid": f"u{n}", "discord_id": f"{n}", "map_votes": votes} for n in range(50)]
    )

    (read,) = await profiled(live_store, live_store.find_linked_players())

    assert read["nreturned"] == 50
    assert read["responseLength"] < 50 * 100


@live
async def test_linked_players_arrive_in_batches_without_losing_any(
    live_store: MongoStore, monkeypatch: pytest.MonkeyPatch
) -> None:
    monkeypatch.setattr("xcore_discord_bot.mongo_store.LINKED_PLAYERS_BATCH", 20)
    await live_store.database["players"].insert_many(
        [{"uuid": f"u{n}", "discord_id": f"{n}"} for n in range(50)]
    )
    linked: list[LinkedPlayer] = []

    async def read() -> None:
        linked.extend(await live_store.find_linked_players())

    reads = await profiled(live_store, read())

    assert [read["nreturned"] for read in reads] == [20, 20, 10]
    assert [player.uuid for player in linked] == [f"u{n}" for n in range(50)]
