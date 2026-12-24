"""B5: the ban, mute and warn streams reach the report flow (9.1 step 12)."""

from __future__ import annotations

import logging
from unittest.mock import AsyncMock

import pytest
from cases_reports_fakes import moderation, open_report, reports_core
from test_cases_transport_runtime import bot_for, once, service
from warn_fakes import warn_event

from xcore_discord_bot import runtime_consumers
from xcore_discord_bot.cases.flows import reports
from xcore_discord_bot.cases.model import CaseKind, CaseStatus

HOOKS = {
    "mute": runtime_consumers.CASE_MUTE_EVENT,
    "warn": runtime_consumers.CASE_WARN_EVENT,
}


def sanction_event(verb):
    return warn_event() if verb == "warn" else moderation(verb)


async def stream_bot(cases, verb, event, *, mutes_channel_id=0):
    async def consume(callback):
        await callback(event)

    bot = await bot_for(cases, discord_mutes_channel_id=mutes_channel_id)
    setattr(bot.container.moderation_bus, f"consume_{verb}s", consume)
    return bot


@pytest.mark.parametrize("verb", ["ban", "mute", "warn"])
async def test_a_sanction_from_the_stream_closes_the_open_report(verb, monkeypatch):
    cases, _, _ = await reports_core()
    case = await open_report(cases)
    monkeypatch.setattr(runtime_consumers, "run_consumer_forever", once)
    bot = await stream_bot(cases, verb, sanction_event(verb))
    await getattr(runtime_consumers, f"consume_{verb}s")(bot)
    closed = await cases.get(case.number)
    assert closed.status == CaseStatus.RESOLVED
    assert closed.resolution.code == reports.EXTERNAL_RESOLUTIONS[verb.upper()]


@pytest.mark.parametrize("verb", list(HOOKS))
async def test_a_failing_hook_is_logged_and_the_log_is_not_posted_twice(
    verb, monkeypatch, caplog
):
    cases = service()
    hook = AsyncMock(side_effect=RuntimeError("case store unavailable"))
    cases.registry.require(CaseKind.REPORT).event_hooks[HOOKS[verb]] = hook
    monkeypatch.setattr(runtime_consumers, "run_consumer_forever", once)
    log = AsyncMock()
    monkeypatch.setattr(runtime_consumers, f"post_{verb}_log", log)
    event = sanction_event(verb)
    bot = await stream_bot(
        cases,
        verb,
        event,
        mutes_channel_id=20,
    )
    monkeypatch.setattr(
        runtime_consumers, "_player_pid_for_uuid", AsyncMock(return_value=-5)
    )
    with caplog.at_level(logging.ERROR):
        await getattr(runtime_consumers, f"consume_{verb}s")(bot)
    hook.assert_awaited_once_with(cases, event)
    log.assert_awaited_once()
    assert f"Case hooks failed for a {verb} event" in caplog.text


@pytest.mark.parametrize("verb", list(HOOKS))
async def test_with_cases_off_a_sanction_reaches_no_hook(verb, monkeypatch):
    cases = service(flag=False)
    hook = AsyncMock()
    cases.registry.require(CaseKind.REPORT).event_hooks[HOOKS[verb]] = hook
    monkeypatch.setattr(runtime_consumers, "run_consumer_forever", once)
    await getattr(runtime_consumers, f"consume_{verb}s")(
        await stream_bot(cases, verb, sanction_event(verb))
    )
    hook.assert_not_awaited()


@pytest.mark.parametrize("verb", list(HOOKS))
async def test_without_storage_a_sanction_reaches_no_hook(verb, monkeypatch):
    cases = service(storage=False)
    hook = AsyncMock()
    cases.registry.require(CaseKind.REPORT).event_hooks[HOOKS[verb]] = hook
    monkeypatch.setattr(runtime_consumers, "run_consumer_forever", once)
    bot = await stream_bot(cases, verb, sanction_event(verb))
    await getattr(runtime_consumers, f"consume_{verb}s")(bot)
    hook.assert_not_awaited()
