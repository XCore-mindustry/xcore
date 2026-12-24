"""The Warn button of a report card, and a warn given while the report is open."""

from __future__ import annotations

from datetime import timedelta

import pytest
from cases_fakes import NOW
from cases_reports_fakes import (
    REPORTER_UUID,
    STAFF,
    TARGET_UUID,
    moderation,
    open_report,
    reports_core,
    sanction,
)
from warn_fakes import WarnServer, attach, warn_event

from xcore_discord_bot.cases.flows import reports
from xcore_discord_bot.cases.model import ActionFailed, CaseStatus
from xcore_discord_bot.cases.reconcile import reconcile_cases
from xcore_discord_bot.i18n import t
from xcore_discord_bot.moderation_logs import post_warn_log


async def warn_core():
    service, db, bot = await reports_core()
    return service, db, bot, attach(bot, WarnServer(db))


async def test_the_form_asks_for_no_duration():
    service, *_ = await warn_core()
    case = await open_report(service)

    fields = service.registry.fields_for(case, "warn", "en")

    assert [f.name for f in fields] == ["pid", "reason"]


async def test_warn_from_the_card_names_the_case_and_closes_it():
    service, db, bot, server = await warn_core()
    case = await open_report(service)

    closed = await sanction(service, case, "warn")

    assert closed.status == CaseStatus.RESOLVED
    assert closed.resolution.code == "warned"
    assert closed.resolution.audit_id == "audit-warn-1"
    assert closed.resolution.by_discord_id == str(STAFF)
    [request] = server.requests
    assert request.targetUuid == TARGET_UUID and request.caseNumber == case.number
    assert request.caseActionToken and request.actor.actorDiscordId == str(STAFF)
    assert [
        row["player_uuid"]
        for row in db["case_notices"].docs
        if row["kind"] == "report_resolved"
    ] == [REPORTER_UUID]
    # The event of this warn posts the log, so the card posts none.
    assert not bot.log.embeds


async def test_pressing_again_after_a_lost_answer_gives_no_second_warn():
    service, _, _, server = await warn_core()
    case = await open_report(service)
    server.error = TimeoutError()
    with pytest.raises(ActionFailed) as failed:
        await sanction(service, case, "warn")
    assert str(failed.value) == t("en", "warns-timeout")

    await sanction(service, await service.get(case.number), "warn")

    assert len({request.requestId for request in server.requests}) == 1


async def test_a_warn_whose_answer_was_lost_closes_the_case_on_the_repair_pass():
    service, _, _, server = await warn_core()
    case = await open_report(service)
    server.error, server.answers_late = TimeoutError(), True
    try:
        await sanction(service, case, "warn")
    except ActionFailed:
        service.now = lambda: NOW + timedelta(minutes=30)
        await reconcile_cases(service)

    closed = await service.get(case.number)
    assert closed.status == CaseStatus.RESOLVED
    assert closed.resolution.code == "warned"
    assert closed.resolution.audit_id == "audit-warn-1"


async def test_a_warn_stored_for_the_first_of_two_lost_presses_closes_the_case():
    service, _, _, server = await warn_core()
    case = await open_report(service)
    for _ in range(2):
        server.error = TimeoutError()
        with pytest.raises(ActionFailed):
            await sanction(service, await service.get(case.number), "warn")
    first, second = server.requests
    assert first.caseActionToken != second.caseActionToken
    # The server was slow, not dead: it carries out the first request now.
    await server.rpc_warn(first, timeout_ms=0)

    service.now = lambda: NOW + timedelta(minutes=30)
    await reconcile_cases(service)

    closed = await service.get(case.number)
    assert closed.status == CaseStatus.RESOLVED
    assert closed.resolution.code == "warned"
    assert closed.resolution.audit_id == "audit-warn-1"


async def test_the_events_of_the_cards_own_warn_are_not_external():
    service, _, _, server = await warn_core()
    case = await open_report(service)
    real = server.rpc_warn

    async def answer_after_the_events(request, *, timeout_ms):
        response = await real(request, timeout_ms=timeout_ms)
        event = warn_event(caseNumber=request.caseNumber)
        await service.registry.dispatch_event(reports.WARN_EVENT, service, event)
        # The mute the warn ladder adds names no case.
        mute = moderation("mute")
        await service.registry.dispatch_event(reports.MUTE_EVENT, service, mute)
        return response

    server.rpc_warn = answer_after_the_events

    closed = await sanction(service, case, "warn")

    assert closed.resolution.code == "warned"
    assert closed.resolution.reason_code != reports.EXTERNAL


async def test_a_warn_given_in_game_closes_the_report_as_handled():
    service, _, bot, _ = await warn_core()
    case = await open_report(service)

    await service.registry.dispatch_event(reports.WARN_EVENT, service, warn_event())

    closed = await service.get(case.number)
    assert closed.status == CaseStatus.RESOLVED
    assert closed.resolution.code == "warned"
    assert closed.resolution.reason_code == reports.EXTERNAL
    thread = bot.channels[int(closed.discord["thread_id"])]
    assert thread.messages[-1].content == t(
        "en", "reports-external-warned", name="Ingame Admin"
    )


async def test_the_repair_pass_finds_a_warn_whose_event_was_missed():
    service, db, _, _ = await warn_core()
    case = await open_report(service)
    at = NOW + timedelta(minutes=2)
    await db["moderation_audit"].insert_one(
        {
            "_id": "warn",
            "audit_id": "audit-w",
            "action": "WARN",
            "target": {"uuid": TARGET_UUID},
            "actor": {"name_snapshot": "Mod", "discord_id": "909"},
            "reason": "spam",
            "occurred_at": at,
            "created_at_epoch_ms": int(at.timestamp() * 1000),
            "details": {"extra": {"warn_id": "5"}},
        }
    )
    service.now = lambda: NOW + timedelta(minutes=10)

    await reconcile_cases(service)

    closed = await service.get(case.number)
    assert closed.resolution.code == "warned" and closed.resolution.ban_id is None


async def test_the_log_of_a_card_warn_names_the_case_and_hides_its_secrets():
    service, _, bot, _ = await warn_core()
    case = await open_report(service)

    await post_warn_log(
        bot, warn_event(caseNumber=case.number, reason=f"spam {TARGET_UUID}")
    )

    [embed] = bot.log.embeds
    fields = {field.name: field.value for field in embed.fields}
    assert fields["Case"] == f"#{case.number}" and fields["Warn"] == "W-12"
    assert TARGET_UUID not in str(fields)
