"""Staff applications from the website: intake, refusals, votes and the veto, retention."""

from __future__ import annotations

import json
from datetime import timedelta
from pathlib import Path
from types import SimpleNamespace

import discord
import pytest
from cases_fakes import NOW, Forum, Interaction, core, member
from pymongo.errors import OperationFailure
from xcore_protocol.generated.cases import CasesApplicationSubmittedV1

from xcore_discord_bot.bus.cases import parse_application_payload
from xcore_discord_bot.cases.access import gate_for
from xcore_discord_bot.cases.flows.applications import APPLICATION_FLOW, submitted
from xcore_discord_bot.cases.model import (
    AccessDenied,
    ActionFailed,
    CaseKind,
    CaseStatus,
)
from xcore_discord_bot.cases.positions import load_positions, publish
from xcore_discord_bot.cases.reconcile import reconcile_case
from xcore_discord_bot.cases.startup import initialize_flows
from xcore_discord_bot.cases.threads import FORUM_TAGS

FIXTURES = Path(__file__).resolve().parents[3] / "protocol" / "fixtures"
BASE = json.loads(
    (FIXTURES / "valid/cases/cases.application.submitted.v1.json").read_text()
)
APPLICANT = int(BASE["discordId"])
DECIDER, VETO = 40, 20
CONFIG = """
[positions.game_moderator]
open = true
deciders = [40]
veto_roles = [20]
min_hours = 12
min_days = 7
require_game_account = true
scenarios = ["grief", "chat-abuse", "friend"]

[positions.discord_moderator]
open = false
deciders = [40]
veto_roles = [20]
min_guild_days = 30
scenarios = ["discord-spam"]
"""


def application(**changes) -> CasesApplicationSubmittedV1:
    return CasesApplicationSubmittedV1.from_payload({**BASE, **changes})


async def applications_core(tmp_path, *, config=CONFIG, players=None):
    path = tmp_path / "applications.toml"
    path.write_text(config)
    service, db, bot = await core(
        flow=APPLICATION_FLOW,
        cases_applications_enabled=True,
        cases_applications_forum_id=600,
        applications_config_path=str(path),
    )
    guild = bot.channels[100].guild
    bot.channels[600] = Forum(bot, 600, guild)
    bot.channels[600].available_tags = [
        discord.ForumTag(name=n) for n in ("Application", *FORUM_TAGS[4:])
    ]
    applicant = member(APPLICANT, ())
    applicant.joined_at = NOW - timedelta(days=100)
    guild.members[APPLICANT] = applicant
    db["players"].docs = (
        [
            {
                "_id": 1,
                "uuid": "private-1=",
                "pid": 7,
                "nickname": "Hunter",
                "discord_id": BASE["discordId"],
                "total_play_time": 15 * 60,
                "created_at": NOW - timedelta(days=60),
            }
        ]
        if players is None
        else players
    )
    return service, db, bot


def dms(bot):
    user = bot.users.get(APPLICANT)
    return user.messages if user else []


async def opened(service, **changes):
    event = application(**changes)
    await submitted(service, event)
    case = await service.store.by_submission(event.submissionId)
    assert case is not None
    return case


async def act(service, case, verb, user, values=None):
    service.bot.get_guild(123).members[user.id] = user
    return await service.dispatch_action(
        case.number,
        verb,
        user,
        "en",
        values,
        interaction=Interaction(service.bot, user=user),
    )


def veto_holders(bot, *ids):
    holders = [member(i, (VETO,)) for i in ids]
    bot.channels[100].guild.get_role(VETO).members = holders
    return holders


async def test_an_application_opens_a_case_with_its_answers_and_a_receipt(tmp_path):
    service, db, bot = await applications_core(tmp_path)
    case = await opened(service)
    assert case.kind == CaseKind.APPLICATION and case.status == CaseStatus.OPEN
    assert case.origin.source == "web" and case.origin.locale == "ru"
    assert case.dedup_key == f"application:{APPLICANT}"
    assert case.payload["scenarios"]["grief"].startswith("Сначала")
    assert case.evidence["profiles"] == [{"name": "Hunter", "pid": 7, "hours": 15.0}]
    assert all(c["ok"] for c in case.evidence["checks"])
    [post] = bot.channels[600].all_threads
    assert [tag.name for tag in post.applied_tags] == ["Application", "Open"]
    notes = [m.content for m in post.messages[1:]]
    assert any(BASE["motivation"] in n for n in notes)
    assert sum(BASE["scenarios"]["friend"] in n for n in notes) == 1
    card = post.messages[0].embeds[0].to_dict()
    assert "private-1=" not in json.dumps(card)
    # The applicant hears in DM; nothing goes to the game (no player UUID on the case).
    [receipt] = dms(bot)
    assert f"#{case.number}" in receipt
    assert not db["case_notices"].docs
    # Redelivery finds the case and sends nothing again.
    await submitted(service, application())
    assert len(bot.channels[600].all_threads) == 1 and len(dms(bot)) == 1


async def test_failed_requirements_are_refused_at_intake_once(tmp_path):
    service, db, bot = await applications_core(tmp_path, players=[])
    event = application()
    await submitted(service, event)
    assert await service.store.by_submission(event.submissionId) is None
    [row] = db["case_refusals"].docs
    assert row["_id"] == f"refused:{event.submissionId}"
    assert (row["reason"], row["cooldown"], row["dm_done"]) == (
        "requirements",
        False,
        True,
    )
    assert len(dms(bot)) == 1
    await submitted(service, event)
    assert len(dms(bot)) == 1 and not bot.channels[600].all_threads


@pytest.mark.parametrize(
    ("changes", "reason"),
    [
        ({"birthMonth": "2013-12"}, "requirements"),  # 12 at NOW
        ({"position": "discord_moderator"}, "closed"),  # closed in the config
        ({"position": "translator"}, "closed"),  # not in the config
        ({"scenarios": {"grief": "x"}}, "outdated"),
    ],
)
async def test_intake_refusal_reasons(tmp_path, changes, reason):
    service, db, bot = await applications_core(tmp_path)
    await submitted(service, application(**changes))
    assert [row["reason"] for row in db["case_refusals"].docs] == [reason]
    assert not bot.channels[600].all_threads


async def test_blocked_members_and_second_applications_are_refused(tmp_path):
    service, db, bot = await applications_core(tmp_path)
    await opened(service)
    await submitted(
        service, application(submissionId="00000000-0000-4000-8000-000000000001")
    )
    assert db["case_refusals"].docs[-1]["reason"] == "duplicate"
    object.__setattr__(
        service,
        "settings",
        service.settings.model_copy(update={"cases_blacklist_role_id": 30}),
    )
    bot.channels[100].guild.members[APPLICANT].roles.append(SimpleNamespace(id=30))
    await submitted(
        service, application(submissionId="00000000-0000-4000-8000-000000000002")
    )
    assert db["case_refusals"].docs[-1]["reason"] == "blocked"


async def test_open_and_close_override_the_config_and_reach_the_snapshot(tmp_path):
    service, db, _bot = await applications_core(tmp_path)
    await publish(service, {"game_moderator": False})
    [row] = db["case_settings"].docs
    assert row["enabled"] is True
    snapshot = {p["key"]: p for p in row["positions"]}
    assert snapshot["game_moderator"]["open"] is False
    assert "deciders" not in snapshot["game_moderator"]
    await submitted(service, application())
    assert db["case_refusals"].docs[-1]["reason"] == "closed"


async def test_a_veto_blocks_approval_until_more_than_half_are_for(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    first, second, third = veto_holders(bot, 201, 202, 203)
    decider = member(301, (DECIDER,))
    await act(service, case, "vote_no", first)
    await act(service, case, "vote_yes", second)
    with pytest.raises(ActionFailed) as refused:
        await act(service, case, "approve", decider, {"message": ""})
    assert "<@201>" in refused.value.text and "2" in refused.value.text
    await act(service, case, "vote_yes", third)
    await act(service, case, "approve", decider, {"message": "Welcome aboard"})
    case = await service.get(case.number)
    assert case.status == CaseStatus.RESOLVED and case.resolution.code == "accepted"
    assert "Welcome aboard" in dms(bot)[-1]


async def test_a_veto_from_someone_without_the_role_now_does_not_count(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    [former] = veto_holders(bot, 201)
    await act(service, case, "vote_no", former)
    veto_holders(bot)  # the role was taken away
    await act(service, case, "approve", member(301, (DECIDER,)), {"message": ""})
    assert (await service.get(case.number)).status == CaseStatus.RESOLVED


async def test_the_applicant_cannot_act_on_their_own_application(tmp_path):
    service, _db, _bot = await applications_core(tmp_path)
    case = await opened(service)
    with pytest.raises(AccessDenied):
        await act(service, case, "vote_yes", member(APPLICANT, (VETO,)))
    with pytest.raises(AccessDenied):
        await act(service, case, "approve", member(201, (VETO,)), {"message": ""})


async def test_a_rejection_starts_the_pause_before_the_next_application(tmp_path):
    service, db, bot = await applications_core(tmp_path)
    case = await opened(service)
    await act(
        service,
        case,
        "reject",
        member(301, (DECIDER,)),
        {"reason_code": "answers", "reason_text": "Read the rules"},
    )
    assert "Read the rules" in dms(bot)[-1] and "<t:" in dms(bot)[-1]
    await submitted(
        service, application(submissionId="00000000-0000-4000-8000-000000000003")
    )
    row = db["case_refusals"].docs[-1]
    assert row["reason"] == "cooldown" and row["retry_at"] == NOW + timedelta(days=30)


async def test_retention_erases_answers_and_their_messages(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    await act(
        service, case, "reject", member(301, (DECIDER,)), {"reason_code": "other"}
    )
    [post] = bot.channels[600].all_threads
    assert len(post.messages) > 1
    service.now = lambda: NOW + timedelta(days=181)
    await reconcile_case(service, await service.get(case.number), audited=False)
    case = await service.get(case.number)
    assert case.progress["retention_done"]
    assert not {"motivation", "scenarios", "birth_month"} & case.payload.keys()
    assert [m.id for m in post.messages] == [post.id]
    assert case.resolution.reason_code == "other"


def test_application_roles_follow_the_position(tmp_path):
    path = tmp_path / "applications.toml"
    path.write_text(CONFIG)
    from cases_fakes import settings

    cfg = settings(applications_config_path=str(path))
    kind = CaseKind.APPLICATION

    def roles_for(*args):
        return gate_for(cfg, *args).discord_role_ids(cfg.access)

    assert roles_for(kind, "approve", "game_moderator") == {40}
    assert roles_for(kind, "reopen", "game_moderator") == {40}
    assert roles_for(kind, "vote_no", "game_moderator") == {40, 20}
    assert roles_for(kind, "find", "game_moderator") == {40, 20}
    # A position removed from the config stays with the head admins.
    assert roles_for(kind, "approve", "gone") == {20}


async def test_startup_enables_applications_without_a_panel_and_syncs_settings(
    tmp_path,
):
    service, db, bot = await applications_core(tmp_path)
    service.registry.disable(CaseKind.APPLICATION)
    forum = bot.channels[600]
    forum.role_permissions[DECIDER] = discord.Permissions(view_channel=True)
    forum.role_permissions[10] = discord.Permissions(view_channel=True)
    await initialize_flows(service)
    assert service.registry.disabled_reasons[CaseKind.APPLICATION] == (
        "CASES_APPLICATIONS_FORUM_ID is visible to role 10, which does not handle it",
    )
    forum.role_permissions[10] = discord.Permissions.none()
    await initialize_flows(service)
    assert service.registry.enabled(CaseKind.APPLICATION), (
        service.registry.disabled_reasons
    )
    assert db["case_settings"].docs[0]["enabled"] is True


def test_the_parser_applies_every_rule_the_generated_model_skips():
    for path in sorted((FIXTURES / "valid/cases").glob("cases.application.*")):
        parse_application_payload(json.loads(path.read_text()))
    invalid = sorted((FIXTURES / "invalid/cases").glob("cases.application.*"))
    assert len(invalid) >= 28
    for path in invalid:
        with pytest.raises((ValueError, TypeError)):
            parse_application_payload(json.loads(path.read_text()))


def test_application_roles_do_not_widen_find_on_other_kinds(tmp_path):
    from cases_fakes import settings

    path = tmp_path / "applications.toml"
    path.write_text(CONFIG)
    cfg = settings(applications_config_path=str(path))
    assert DECIDER not in gate_for(cfg, CaseKind.REPORT, "find").discord_role_ids(
        cfg.access
    )


@pytest.mark.parametrize(
    "line", ['open = "false"', 'min_hours = "12"', "min_age = true"]
)
def test_a_wrongly_typed_position_setting_is_refused_at_load(tmp_path, line):
    from xcore_discord_bot.cases.positions import load_positions

    path = tmp_path / "applications.toml"
    path.write_text(f"[positions.x]\ndeciders = [1]\n{line}\n")
    with pytest.raises(ValueError, match="wrong type"):
        load_positions(str(path))


async def test_a_recorded_veto_blocks_approval_when_the_role_cannot_be_read(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    [holder] = veto_holders(bot, 201)
    await act(service, case, "vote_no", holder)
    guild = bot.channels[100].guild
    guild.roles = [role for role in guild.roles if role.id != VETO]
    with pytest.raises(ActionFailed):
        await act(service, case, "approve", member(301, (DECIDER,)), {"message": ""})


async def test_the_trial_role_is_given_only_after_the_approval_is_stored(tmp_path):
    config = CONFIG.replace("min_hours = 12", "min_hours = 12\ntrial_role = 30", 1)
    service, _db, bot = await applications_core(tmp_path, config=config)
    case = await opened(service)
    applicant = bot.channels[100].guild.members[APPLICANT]
    granted = []

    async def add_roles(role, reason=None):
        granted.append(role.id)

    applicant.add_roles = add_roles
    decider = member(301, (DECIDER,))
    await act(service, case, "approve", decider, {"message": "", "trial_role": "yes"})
    case = await service.get(case.number)
    assert case.status == CaseStatus.RESOLVED and granted == [30]
    assert case.progress["closed_hook_done"]


async def test_an_unavailable_guild_leaves_the_application_to_the_stream_retry(
    tmp_path,
):
    service, db, bot = await applications_core(tmp_path)
    bot.get_guild = lambda id: None
    with pytest.raises(RuntimeError):
        await submitted(service, application())
    assert not db["case_refusals"].docs and not db["cases"].docs


async def test_a_member_specific_overwrite_keeps_the_forum_off(tmp_path, monkeypatch):
    service, _db, bot = await applications_core(tmp_path)
    forum = bot.channels[600]
    forum.role_permissions[DECIDER] = discord.Permissions(view_channel=True)

    forum.role_permissions[10] = discord.Permissions.none()

    class Reader:  # stands in for a discord.Member target
        id, bot, roles = 777, False, []

    forum.overwrites = {Reader(): discord.PermissionOverwrite(view_channel=True)}
    monkeypatch.setattr(discord, "Member", Reader)
    await initialize_flows(service)
    assert service.registry.disabled_reasons[CaseKind.APPLICATION] == (
        "CASES_APPLICATIONS_FORUM_ID is visible to member 777",
    )


async def test_an_unreachable_post_keeps_the_answers_until_retention_can_delete_them(
    tmp_path,
):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    await act(
        service, case, "reject", member(301, (DECIDER,)), {"reason_code": "other"}
    )
    service.now = lambda: NOW + timedelta(days=181)
    channel = service.threads.channel

    async def forbidden(channel_id):
        raise discord.Forbidden(SimpleNamespace(status=403, reason="Forbidden"), "no")

    service.threads.channel = forbidden
    with pytest.raises(discord.Forbidden):
        await reconcile_case(service, await service.get(case.number), audited=False)
    assert "motivation" in (await service.get(case.number)).payload
    service.threads.channel = channel
    await reconcile_case(service, await service.get(case.number), audited=False)
    [post] = bot.channels[600].all_threads
    assert [m.id for m in post.messages] == [post.id]


async def test_an_answer_sent_but_not_recorded_is_recorded_on_the_retry(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    case = await opened(service)
    [post] = bot.channels[600].all_threads
    # As if the bot stopped between sending the answers and recording their IDs.
    events = [e for e in case.events if e["type"] != "evidence_posted"]
    await service.store.database["cases"].update_one(
        {"_id": case.number}, {"$set": {"events": events}}
    )
    await service.threads.post_evidence(service, await service.get(case.number))
    recorded = {
        int(e["data"]["message_id"])
        for e in (await service.get(case.number)).events
        if e["type"] == "evidence_posted"
    }
    assert recorded == {m.id for m in post.messages[1:]}


async def test_an_uncached_member_overwrite_keeps_the_forum_off(tmp_path):
    service, _db, bot = await applications_core(tmp_path)
    forum = bot.channels[600]
    forum.role_permissions[DECIDER] = discord.Permissions(view_channel=True)
    forum.role_permissions[10] = discord.Permissions.none()
    # What discord.py gives for a member it has not cached.
    uncached = discord.Object(id=778, type=discord.abc.User)
    forum.overwrites = {uncached: discord.PermissionOverwrite(view_channel=True)}
    await initialize_flows(service)
    assert service.registry.disabled_reasons[CaseKind.APPLICATION] == (
        "CASES_APPLICATIONS_FORUM_ID is visible to member 778",
    )


async def test_a_removed_or_broken_config_tells_the_website_applications_are_off(
    tmp_path, monkeypatch
):
    service, db, _bot = await applications_core(tmp_path)
    await publish(service)
    assert db["case_settings"].docs[0]["enabled"] is True
    path = tmp_path / "applications.toml"
    path.write_text("[positions.broken]\nopen = 1\n")
    load_positions.cache_clear()
    await initialize_flows(service)
    [row] = db["case_settings"].docs
    assert row["enabled"] is False
    assert "broken" not in {p["key"] for p in row["positions"]}  # the last good ones
    monkeypatch.setattr(
        service,
        "settings",
        service.settings.model_copy(
            update={"applications_config_path": "", "cases_applications_enabled": False}
        ),
    )
    await initialize_flows(service)
    assert db["case_settings"].docs[0]["enabled"] is False


async def test_positions_that_are_not_a_table_are_a_config_error(tmp_path):
    path = tmp_path / "applications.toml"
    path.write_text("positions = []\n")
    with pytest.raises(ValueError, match="table"):
        load_positions(str(path))


async def test_a_view_the_bot_may_not_change_does_not_stop_the_case_flows(
    tmp_path, caplog
):
    service, db, _bot = await applications_core(tmp_path)

    async def refuse(command):
        raise OperationFailure("not authorized", code=13)

    db.command = refuse
    await service.store.ensure_indexes()
    assert (
        "Website view web_application_cases was not created or updated" in caplog.text
    )
    # Applications alone go off: the website could not show their status.
    await initialize_flows(service)
    assert service.registry.disabled_reasons[CaseKind.APPLICATION] == (
        "a website view could not be created; see the log",
    )
    assert db["case_settings"].docs[0]["enabled"] is False
