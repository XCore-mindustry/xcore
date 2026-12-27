"""Server chat in Discord: one busy, slow or broken channel does not hold up the others,
and no line is lost, repeated or out of order."""

from __future__ import annotations

import asyncio
from collections.abc import Callable
from types import SimpleNamespace
from typing import Any

import discord
import pytest
from backends import consumed, emit, real_bot, run_until, unplug
from fakeredis.aioredis import FakeRedis
from redis.exceptions import ConnectionError as RedisConnectionError

from xcore_discord_bot import runtime_consumers
from xcore_discord_bot.bot import XCoreDiscordBot
from xcore_discord_bot.bus import lanes as lanes_module
from xcore_discord_bot.bus import transport as transport_module
from xcore_discord_bot.bus.lanes import ServerLanes
from xcore_discord_bot.contracts import (
    ChatGlobalV1,
    ChatMessageV1,
    PlayerJoinLeaveV1,
    ServerActionV1,
)
from xcore_discord_bot.runtime_consumers import (
    consume_game_chat,
    consume_global_chat,
    consume_join_leave,
    consume_server_actions,
)

CHAT = "xcore:evt:chat:message"
DLQ = "xcore:dlq:evt"
GROUP = "xcore:cg:discord-chat"


class _Channel:
    """A Discord channel: it takes messages while ``open``, or fails with ``error``."""

    def __init__(self) -> None:
        self.sent: list[str] = []
        self.nonces: list[str | None] = []
        self.open = asyncio.Event()
        self.open.set()
        self.error: Exception | None = None
        self.on_send: Callable[[], None] = lambda: None
        self.attempts = self.sending = self.most_sending = 0

    async def send(self, content: str, *, nonce: str | None = None) -> None:
        self.attempts += 1
        self.nonces.append(nonce)
        self.sending += 1
        self.most_sending = max(self.most_sending, self.sending)
        try:
            await self.open.wait()
            await asyncio.sleep(0)
            if self.error is not None:
                raise self.error
            self.sent.append(content.strip("`").removeprefix("Player: "))
            self.on_send()
        finally:
            self.sending -= 1


async def _bot(*servers: str) -> tuple[XCoreDiscordBot, dict[str, _Channel]]:
    bot, _ = await real_bot()
    channels = {}
    for channel_id, server in enumerate(servers, start=100):
        bot.container.servers.update_server(server, channel_id, 0, 20, "test")
        channels[server] = _Channel()

    async def resolve(channel_id: int, *, context: str) -> Any:
        return channels[servers[channel_id - 100]]

    bot.resolve_channel = resolve  # type: ignore[method-assign,assignment]
    return bot, channels


async def _say(bot: XCoreDiscordBot, server: str, *lines: str) -> None:
    for line in lines:
        event = ChatMessageV1(authorName="Player", message=line, server=server)
        await emit(bot.bus, CHAT, event, server=server)


async def _pending(bot: XCoreDiscordBot) -> int:
    return (await bot.bus.redis.xpending(CHAT, GROUP))["pending"]


@pytest.fixture
def retry_at_once(monkeypatch: pytest.MonkeyPatch) -> None:
    """Each read first reclaims every pending entry, as if it were long idle."""
    monkeypatch.setattr(transport_module, "RECLAIM_INTERVAL_SEC", 0)
    monkeypatch.setattr(transport_module, "RECLAIM_MIN_IDLE_MS", 0)
    monkeypatch.setattr(lanes_module, "RETRY_SEC", 0.01)


@pytest.mark.parametrize(
    ("consume", "stream", "event"),
    [
        (
            consume_game_chat,
            CHAT,
            lambda server: ChatMessageV1(authorName="a", message="b", server=server),
        ),
        (
            consume_global_chat,
            "xcore:evt:chat:global",
            lambda server: ChatGlobalV1(authorName="a", message="b", server=server),
        ),
        (
            consume_join_leave,
            "xcore:evt:player:joinleave",
            lambda server: PlayerJoinLeaveV1(
                playerName="a", server=server, joined=True
            ),
        ),
        (
            consume_server_actions,
            "xcore:evt:server:action",
            lambda server: ServerActionV1(message="b", server=server),
        ),
    ],
)
async def test_a_channel_that_waits_does_not_hold_up_another_server(
    consume: Any, stream: str, event: Any
) -> None:
    bot, channels = await _bot("busy", "quiet")
    channels["busy"].open.clear()
    for server in ("busy", "busy", "quiet"):
        await emit(bot.bus, stream, event(server), server=server)

    async def quiet_line_is_out() -> bool:
        return len(channels["quiet"].sent) == 1

    await run_until(consume(bot), quiet_line_is_out)

    assert channels["busy"].sent == []


async def test_each_server_keeps_its_order_and_sends_one_line_at_a_time() -> None:
    bot, channels = await _bot("one", "two")
    lines = [str(n) for n in range(120)]
    for line in lines:
        await _say(bot, "one", line)
        await _say(bot, "two", line)

    await consumed(bot.bus, consume_game_chat(bot), CHAT)

    for channel in channels.values():
        assert channel.sent == lines
        assert channel.most_sending == 1


async def test_a_line_that_still_waits_is_not_sent_twice(retry_at_once: None) -> None:
    bot, channels = await _bot("busy", "quiet")
    channels["busy"].open.clear()
    await _say(bot, "busy", "1", "2", "3")
    await _say(bot, "quiet", "first")

    task = asyncio.create_task(consume_game_chat(bot))
    # Several reads and reclaims go by while the busy server's lines wait.
    for n in range(5):
        await _say(bot, "quiet", str(n))
        async with asyncio.timeout(5):
            while str(n) not in channels["quiet"].sent:
                await asyncio.sleep(0.01)
    channels["busy"].open.set()
    await consumed(bot.bus, task, CHAT)

    assert channels["busy"].sent == ["1", "2", "3"]
    assert channels["quiet"].sent == ["first", "0", "1", "2", "3", "4"]


async def test_the_reader_stops_at_the_limit_and_leaves_the_rest_in_the_stream(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    monkeypatch.setattr(lanes_module, "MAX_HELD", 10)
    bot, channels = await _bot("busy")
    channels["busy"].open.clear()
    lines = [str(n) for n in range(200)]
    await _say(bot, "busy", *lines)
    task = asyncio.create_task(consume_game_chat(bot))
    await asyncio.sleep(0.1)

    # One read of 50 is under way; nothing more is taken from the stream.
    assert await _pending(bot) == 50

    channels["busy"].open.set()
    await consumed(bot.bus, task, CHAT)
    assert channels["busy"].sent == lines


async def test_a_broken_channel_goes_to_the_dead_letters_and_the_others_go_on(
    retry_at_once: None,
) -> None:
    bot, channels = await _bot("broken", "fine")
    channels["broken"].error = RuntimeError("503")
    await _say(bot, "broken", "lost")
    await _say(bot, "fine", "1", "2")

    await consumed(bot.bus, consume_game_chat(bot), CHAT)

    assert channels["broken"].attempts == transport_module.MAX_ATTEMPTS_EVT
    assert channels["fine"].sent == ["1", "2"]
    [(_, letter)] = await bot.bus.redis.xrange(DLQ)
    assert letter["attempts"] == str(transport_module.MAX_ATTEMPTS_EVT)
    assert letter["failure_stage"] == "handler"


async def test_during_a_discord_outage_lines_wait_in_order_and_use_up_no_attempt(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    monkeypatch.setattr(runtime_consumers, "DISCORD_RETRY_SEC", 0.01)
    bot, channels = await _bot("mini-pvp")
    channel = channels["mini-pvp"]
    outage = SimpleNamespace(status=503, reason="Service Unavailable")
    channel.error = discord.DiscordServerError(outage, "")  # type: ignore[arg-type]
    await _say(bot, "mini-pvp", "1", "2")

    async def many_tries() -> bool:
        if channel.attempts > 2 * transport_module.MAX_ATTEMPTS_EVT:
            channel.error = None
        return channel.sent == ["1", "2"]

    await run_until(consume_game_chat(bot), many_tries)
    assert await bot.bus.redis.xlen(DLQ) == 0
    assert len(set(channel.nonces)) == 2


async def test_a_long_discord_outage_counts_as_a_failed_attempt(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    monkeypatch.setattr(runtime_consumers, "DISCORD_OUTAGE_SEC", 0)
    bot, channels = await _bot("mini-pvp")
    channels["mini-pvp"].error = ConnectionResetError()
    await _say(bot, "mini-pvp", "1")

    async def counted() -> bool:
        return bool(await bot.bus.redis.keys("xcore:retries:*"))

    await run_until(consume_game_chat(bot), counted)
    assert channels["mini-pvp"].attempts == 1


async def test_a_failed_line_is_retried_before_newer_ones(retry_at_once: None) -> None:
    bot, channels = await _bot("mini-pvp")
    channel = channels["mini-pvp"]
    channel.error = RuntimeError("503")

    def recover() -> None:
        channel.error = None

    await _say(bot, "mini-pvp", "1")

    async def failed_once() -> bool:
        return channel.attempts >= 1

    await run_until(consume_game_chat(bot), failed_once)
    recover()
    await _say(bot, "mini-pvp", "2", "3")
    await consumed(bot.bus, consume_game_chat(bot), CHAT)

    assert channel.sent == ["1", "2", "3"]


async def test_lines_held_at_a_stop_stay_pending_and_go_out_after_the_restart(
    retry_at_once: None,
) -> None:
    bot, channels = await _bot("busy")
    channels["busy"].open.clear()
    await _say(bot, "busy", "1", "2", "3")

    async def all_read() -> bool:
        return bool(await bot.bus.redis.exists(CHAT)) and await _pending(bot) == 3

    before = asyncio.all_tasks()
    task = asyncio.create_task(consume_game_chat(bot))
    async with asyncio.timeout(5):
        while not channels["busy"].sending or not await all_read():
            await asyncio.sleep(0.01)
    task.cancel()
    with pytest.raises(asyncio.CancelledError):
        await task

    [cut_off] = channels["busy"].nonces
    assert asyncio.all_tasks() == before  # No lane is left behind.
    assert channels["busy"].sending == 0
    assert await _pending(bot) == 3

    channels["busy"].open.set()
    await _say(bot, "busy", "4")
    await consumed(bot.bus, consume_game_chat(bot), CHAT)
    assert channels["busy"].sent == ["1", "2", "3", "4"]
    # Discord may have posted the line that was cut off: the same nonce posts it once.
    nonces = channels["busy"].nonces
    assert cut_off is not None and len(cut_off) <= 25
    assert nonces[1] == cut_off and len(set(nonces)) == 4


async def test_after_a_quick_restart_held_lines_go_out_before_newer_ones() -> None:
    """They have not been idle long enough for the reclaim."""
    bot, channels = await _bot("busy")
    channel = channels["busy"]
    channel.open.clear()
    # More than one read of 50.
    lines = [str(n) for n in range(130)]
    await _say(bot, "busy", *lines)

    async def all_held() -> bool:
        return bool(channel.sending) and await _pending(bot) == len(lines)

    await run_until(consume_game_chat(bot), all_held)
    channel.open.set()
    await _say(bot, "busy", "new")
    # One was trimmed from the stream meanwhile, but is still owed.
    redis = bot.bus.redis
    [(trimmed, _)] = await redis.xrange(CHAT, count=1)
    await redis.xdel(CHAT, trimmed)

    async def new_is_out() -> bool:
        return "new" in channel.sent

    await run_until(consume_game_chat(bot), new_is_out)
    assert channel.sent == [*lines[1:], "new"]


async def test_after_a_restart_owed_lines_wait_until_their_server_reports() -> None:
    bot, channels = await _bot("known", "late")
    servers = bot.container.servers
    del servers._servers["late"], servers._channels["late"]
    await _say(bot, "late", "1", "2")
    await _say(bot, "known", "other")

    async def other_is_out() -> bool:
        return channels["known"].sent == ["other"]

    async def late_is_out() -> bool:
        return len(channels["late"].sent) == 2

    await run_until(consume_game_chat(bot), other_is_out)
    assert await _pending(bot) == 2

    servers.update_server("late", 101, 0, 20, "test")
    await run_until(consume_game_chat(bot), late_is_out)
    assert channels["late"].sent == ["1", "2"]


async def test_the_copy_of_a_global_line_does_not_hold_up_its_server() -> None:
    bot, channels = await _bot("mini-pvp")
    copy = ChatMessageV1(authorName="Player", message="all", server="global")
    await emit(bot.bus, CHAT, copy, server="mini-pvp")
    await _say(bot, "mini-pvp", "1")

    async def is_out() -> bool:
        return channels["mini-pvp"].sent == ["1"]

    async with asyncio.timeout(3):
        await run_until(consume_game_chat(bot), is_out)


async def test_a_failed_line_waits_for_its_next_attempt_also_after_a_restart() -> None:
    bot, channels = await _bot("mini-pvp")
    channel = channels["mini-pvp"]
    channel.error = RuntimeError("503")
    await _say(bot, "mini-pvp", "failed")

    async def failed_once() -> bool:
        return channel.attempts == 1

    await run_until(consume_game_chat(bot), failed_once)
    channel.error = None
    for line in ("1", "2"):
        await _say(bot, "mini-pvp", line)

        async def is_out(line: str = line) -> bool:
            return line in channel.sent

        await run_until(consume_game_chat(bot), is_out)
    assert channel.sent == ["1", "2"]
    assert await _pending(bot) == 1


async def test_the_last_lines_of_a_server_that_stopped_still_go_out() -> None:
    bot, channels = await _bot("stopped")
    bot.container.servers._timeout = -1
    assert bot.container.servers.names() == []
    await _say(bot, "stopped", "1")

    async def is_out() -> bool:
        return channels["stopped"].sent == ["1"]

    await run_until(consume_game_chat(bot), is_out)


async def test_a_line_of_a_server_that_never_reports_is_given_up() -> None:
    bot, _ = await _bot()
    bot.container.servers._timeout = 0
    await _say(bot, "unknown", "1")

    async def is_given_up() -> bool:
        info = await bot.bus.redis.xinfo_groups(CHAT)
        return bool(info) and info[0]["entries-read"] == 1 and not await _pending(bot)

    await run_until(consume_game_chat(bot), is_given_up)


async def test_a_line_sent_just_before_redis_is_lost_is_not_sent_again(
    retry_at_once: None,
) -> None:
    bot, channels = await _bot("mini-pvp")
    channel = channels["mini-pvp"]
    redis = bot.bus.redis
    assert isinstance(redis, FakeRedis)

    def lose_redis() -> None:
        if len(channel.sent) == 1:
            unplug(bot.bus)

    channel.on_send = lose_redis
    await _say(bot, "mini-pvp", "1", "2")

    async def dispatch(event: ChatMessageV1) -> None:
        await channel.send(event.message)

    async with ServerLanes() as lanes:
        consume = bot.container.chat_bus.consume_game_chat
        with pytest.raises(RedisConnectionError):
            async with asyncio.timeout(5):
                await consume(dispatch, lanes=lanes)
        redis.server.connected = True  # type: ignore[attr-defined]
        await consumed(bot.bus, consume(dispatch, lanes=lanes), CHAT)

    assert channel.sent == ["1", "2"]


async def test_a_late_second_copy_of_a_finished_line_is_only_acknowledged() -> None:
    """The reclaim may hand over an entry that its lane finished in the meantime."""
    sent, acknowledged = [], []

    async def callback(event: str) -> None:
        sent.append(event)

    async def process(*, message_id: str, callback: Any, **_: Any) -> None:
        await callback("line")
        acknowledged.append(message_id)

    async with ServerLanes() as lanes:
        for _ in range(2):
            await lanes.put(process, message_id="1-0", fields={}, callback=callback)
            await asyncio.sleep(0.01)

    assert sent == ["line"]
    assert acknowledged == ["1-0", "1-0"]
