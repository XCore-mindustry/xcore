"""``/warn``, ``/unwarn``, ``/warns``, the RPCs under them and the log of a warn."""

from __future__ import annotations

from datetime import UTC, datetime, timedelta
from typing import Any

import discord
import pytest
from backends import consumed, emit, real_bot
from bot_fakes import make_settings
from cases_fakes import Interaction, member
from warn_fakes import AUTO_MUTE, WarnServer, attach, warn_event
from xcore_protocol.generated.shared import (
    ActorRefV1ActorType,
    PlayerRefV1,
    WarnEscalationV1,
    WarnEscalationV1Action,
    WarnEscalationV1Outcome,
)

from xcore_discord_bot.bus.transport import RpcFailed
from xcore_discord_bot.bus.warns import WarnsBus
from xcore_discord_bot.dto import Actor
from xcore_discord_bot.handlers_warns import cmd_unwarn, cmd_warn, cmd_warns
from xcore_discord_bot.i18n import t
from xcore_discord_bot.rpc.mindustry_rpc import NoLiveServerError
from xcore_discord_bot.runtime_consumers import consume_warns
from xcore_discord_bot.utils.sanction_number import parse_sanction_number

PLAYER = {"_id": 1, "pid": 42, "uuid": "uuid-1", "nickname": "Loud"}
WARNS = "xcore:evt:moderation:warn"


async def warn_bot(*servers: str):
    bot, db = await real_bot(settings=make_settings(discord_mutes_channel_id=20))
    await db["players"].insert_one(dict(PLAYER))
    return bot, db, attach(bot, WarnServer(), *servers)


def replies(interaction: Interaction) -> str:
    return "\n".join(
        event[1] for event in interaction.events if event[0] in ("message", "followup")
    )


def shown(interaction: Interaction) -> discord.Embed:
    """The embed of an answer only the member sees."""
    [(kind, _, options)] = interaction.events
    assert kind == "message" and options["ephemeral"] is True
    return options["embed"]


async def warn(bot, *, reason: str = "spam", id: int = 555) -> str:
    interaction = Interaction(bot, user=member(101), id=id)
    await cmd_warn(bot, interaction, 42, reason)
    return replies(interaction)


async def test_warn_asks_a_game_server_in_the_name_of_the_member():
    bot, _, server = await warn_bot()

    text = await warn(bot, id=900)

    [request] = server.requests
    assert (request.server, request.targetUuid) == ("mini-pvp", "uuid-1")
    assert request.requestId == "900" and request.reason == "spam"
    assert request.actor.actorDiscordId == "101"
    assert request.actor.actorType == ActorRefV1ActorType.DISCORD
    assert request.caseNumber is None and request.caseActionToken is None
    assert text == t("en", "warns-given", warn="W-1", player="Loud", active=1)


async def test_warn_says_what_the_ladder_did():
    bot, _, server = await warn_bot()
    server.escalation = AUTO_MUTE

    assert "Automatic mute until" in await warn(bot)


async def test_a_silent_server_is_not_a_second_warn():
    bot, _, server = await warn_bot("alpha", "beta")
    server.error, server.answers_late = TimeoutError(), True

    text = await warn(bot)

    assert [r.server for r in server.requests] == ["alpha", "beta"]
    assert len({r.requestId for r in server.requests}) == 1
    assert "W-1" in text and len(server.given) == 1


@pytest.mark.parametrize(
    ("error", "text"),
    [
        (TimeoutError(), t("en", "warns-timeout")),
        (
            RpcFailed("moderation.warn.request", "UNAVAILABLE", "x"),
            t("en", "warns-failed", code="UNAVAILABLE"),
        ),
        (NoLiveServerError("none"), t("en", "warns-no-server")),
    ],
)
async def test_a_failed_warn_is_explained(error, text):
    bot, _, server = await warn_bot()
    server.error = error

    assert await warn(bot) == text


async def test_warn_of_a_player_the_servers_do_not_know():
    bot, _, server = await warn_bot()
    server.known = False

    assert "do not know this player" in await warn(bot)


async def test_warn_of_an_unknown_pid_asks_nobody():
    bot, _, server = await warn_bot()
    interaction = Interaction(bot, user=member(101))

    await cmd_warn(bot, interaction, 43, "spam")

    assert not server.requests


async def test_unwarn_takes_an_active_warn_back():
    bot, _, server = await warn_bot()
    server.active = {12: PlayerRefV1("uuid-1", "Loud", 42)}

    first, second = Interaction(bot, user=member(101)), Interaction(bot)
    await cmd_unwarn(bot, first, "w-12")
    await cmd_unwarn(bot, second, "12")

    assert replies(first) == t(
        "en", "warns-revoked", warn="W-12", player="Loud", active=0
    )
    assert replies(second) == t("en", "warns-not-found", warn="W-12")
    assert server.requests[0].actor.actorDiscordId == "101"


async def test_unwarn_refuses_what_is_no_warn_number():
    bot, _, server = await warn_bot()
    interaction = Interaction(bot)

    await cmd_unwarn(bot, interaction, "#12")

    assert replies(interaction) == t("en", "warns-invalid-number")
    assert not server.requests


@pytest.mark.parametrize(
    ("prefix", "value", "number"),
    [
        ("W", "W-12", 12),
        ("W", " w12 ", 12),
        ("W", "12", 12),
        ("B", "B-12", 12),
        ("W", "B-12", None),
        ("B", "W-12", None),
        ("W", "#12", None),
        ("W", "0", None),
        ("W", "4294967296", None),
        ("W", "", None),
    ],
)
def test_sanction_numbers(prefix, value, number):
    assert parse_sanction_number(prefix, value) == number


def stored_warn(warn_id: int, *, days: int = 3, **changes: Any) -> dict[str, Any]:
    return {
        "_id": warn_id,
        "warn_id": warn_id,
        "uuid": "uuid-1",
        "pid": 42,
        "name": "Loud",
        "admin_name": "Mod",
        "reason": f"reason {warn_id}",
        "expire_date": datetime.now(UTC) + timedelta(days=days),
        **changes,
    }


async def test_warns_lists_the_active_ones_newest_first():
    bot, db, _ = await warn_bot()
    for doc in (
        stored_warn(1),
        stored_warn(2, days=-1),
        stored_warn(3),
        stored_warn(4, uuid="uuid-2"),
    ):
        await db["warns"].insert_one(doc)
    interaction = Interaction(bot)

    await cmd_warns(bot, interaction, 42)

    embed = shown(interaction)
    assert embed.title == "Active warns of Loud: 2"
    first, second = embed.description.split("\n")
    assert first.startswith("**W-3** `reason 3` — Mod")
    assert second.startswith("**W-1**")


async def test_warns_of_a_clean_player():
    bot, _, _ = await warn_bot()
    interaction = Interaction(bot)

    await cmd_warns(bot, interaction, 42)

    assert shown(interaction).description == t("en", "warns-list-empty")


async def test_the_bus_refuses_an_answer_to_another_request():
    class Transport:
        async def rpc_request(self, **_):
            return {
                "payload_json": '{"messageType": "moderation.warn.response",'
                ' "messageVersion": 1, "server": "mini-pvp", "requestId": "other",'
                ' "status": "not_found"}'
            }

    bot, _, _ = await warn_bot()
    attach(bot, WarnsBus(Transport()))  # type: ignore[arg-type]

    with pytest.raises(ValueError, match="does not match"):
        await bot.container.warns_rpc.warn(
            target_uuid="u",
            actor=Actor("1", "Mod"),
            reason="spam",
            request_id="mine",
            timeout_ms=100,
        )


class _Channel:
    def __init__(self) -> None:
        self.embeds: list[discord.Embed] = []

    async def send(self, *, embed: discord.Embed, view: Any = None) -> None:
        self.embeds.append(embed)


async def logged(event) -> dict[str, str]:
    bot, _, _ = await warn_bot()
    channel = _Channel()

    async def resolve(channel_id, *, context):
        assert channel_id == 20
        return channel

    bot.resolve_channel = resolve  # type: ignore[method-assign, assignment]
    await emit(bot.bus, WARNS, event)
    await consumed(bot.bus, consume_warns(bot), WARNS)
    [embed] = channel.embeds
    return {str(field.name): str(field.value) for field in embed.fields}


async def test_every_warn_is_logged_from_its_event():
    fields = await logged(warn_event())

    assert list(fields) == [
        "Warn",
        "Violator",
        "Admin",
        "Reason",
        "Expires",
        "Active warns",
    ]
    assert fields["Warn"] == "W-12" and fields["Active warns"] == "2"
    assert "pid=-5" in fields["Violator"] and "secret" not in str(fields)


@pytest.mark.parametrize(
    ("outcome", "text"),
    [
        (WarnEscalationV1Outcome.APPLIED, "Ban: "),
        (WarnEscalationV1Outcome.KEPT, "Ban not needed"),
        (WarnEscalationV1Outcome.FAILED, "Ban failed"),
    ],
)
async def test_the_log_says_what_the_ladder_did(outcome, text):
    escalation = WarnEscalationV1(action=WarnEscalationV1Action.BAN, outcome=outcome)

    fields = await logged(warn_event(escalation=escalation))

    assert fields["Automatic"].startswith(text)
