"""History, Lift and Change duration under the ban and mute logs."""

from __future__ import annotations

import re
from datetime import datetime, timedelta
from typing import Any, cast
from unittest.mock import AsyncMock

import discord
import pytest
from test_ban_identity import NOW
from test_staff_actions import ACTOR, PLAYER, _action_bot
from ui_fakes import UiInteraction, UiMessage, button

from xcore_discord_bot.sanction_buttons import SanctionButton, TermModal
from xcore_discord_bot.sanction_log_view import (
    SANCTION_PATTERN,
    SanctionRef,
    sanction_view,
)
from xcore_discord_bot.staff_actions import perform_ban, perform_mute
from xcore_discord_bot.utils.time import utc

MODERATOR = 10  # tests/permissions.toml: no discord.* permission


async def _logged(kind: str, term: timedelta | None = timedelta(days=1)):
    """A ban or mute given by the bot, and the view under its log."""
    bot, db, _, channel = await _action_bot()
    views: list[Any] = []

    async def send(*, embed, view=None):
        channel.embeds.append(embed)
        views.append(view)

    channel.send = send
    if kind == "ban":
        await perform_ban(
            bot, player=PLAYER, duration=term, reason="griefing", actor=ACTOR
        )
    else:
        assert term is not None
        await perform_mute(bot, PLAYER, term, "flood", ACTOR)
    return bot, db, channel, views


async def _press(bot, view, label: str, **who: Any) -> UiInteraction:
    """Presses as Discord does after a restart: only the custom id is known."""
    item = button(view, label)
    match = re.fullmatch(SANCTION_PATTERN, item.custom_id)
    assert match is not None
    log = UiMessage(embeds=[discord.Embed(title="Log")])
    interaction = UiInteraction(bot, message=log, **who)
    found = await SanctionButton.from_custom_id(cast(Any, interaction), item, match)
    await found.callback(cast(Any, interaction))
    return interaction


async def _submit(asked: UiInteraction, value: str) -> UiInteraction:
    (modal,) = asked.response.modals
    assert isinstance(modal, TermModal)
    cast(Any, modal).duration = type("Input", (), {"value": value})()
    submitted = UiInteraction(asked.client, message=asked.message)
    await modal.on_submit(cast(Any, submitted))
    return submitted


@pytest.mark.parametrize("kind", ["ban", "mute"])
async def test_a_log_has_the_buttons_and_no_uuid_or_ip(kind: str) -> None:
    _, _, _, (view,) = await _logged(kind)

    assert [item.label for item in view.children] == [
        "History",
        f"Lift {kind}",
        "Change duration",
    ]
    ids = " ".join(item.custom_id for item in view.children)
    assert "uuid-42" not in ids and "1.2.3.4" not in ids


@pytest.mark.parametrize(
    "sanction",
    [
        SanctionRef("ban", -2147483647, 2147483647),
        SanctionRef("ban", None, 1),
        SanctionRef("mute", 42, 253402300799),
    ],
)
def test_the_custom_ids_are_found_again(sanction: SanctionRef) -> None:
    view = sanction_view(sanction, "en")
    assert view is not None
    for item in view.children:
        custom_id = cast(Any, item).custom_id
        assert len(custom_id) <= 100
        assert re.fullmatch(SANCTION_PATTERN, custom_id)
    # Without a player there is no history to open.
    assert len(view.children) == (2 if sanction.pid is None else 3)


@pytest.mark.parametrize("kind", ["ban", "mute"])
async def test_lift_asks_then_lifts_and_marks_the_log(kind: str) -> None:
    bot, db, _, (view,) = await _logged(kind)

    asked = await _press(bot, view, f"Lift {kind}")
    (question,) = asked.response.sent
    assert question.ephemeral is True
    assert "`Target`" in question.content
    assert len(db[f"{kind}s"].docs) == 1

    confirm = UiInteraction(bot)
    await button(question.view, f"Lift {kind}").callback(confirm)

    assert db[f"{kind}s"].docs == []
    assert db["moderation_audit"].docs[-1]["action"] == f"UN{kind.upper()}"
    assert confirm.original.edits[0]["content"] == f"The {kind} of `Target` is lifted."
    (edit,) = asked.message.edits
    assert edit["embed"].fields[-1].name == "Lifted by"
    assert edit["embed"].fields[-1].value == "<@9>"
    assert [item.label for item in edit["view"].children] == ["History"]


async def test_a_button_of_an_older_mute_does_not_lift_the_new_one() -> None:
    bot, db, _, (view,) = await _logged("mute")
    await perform_mute(bot, PLAYER, timedelta(days=3), "again", ACTOR)

    asked = await _press(bot, view, "Lift mute")

    assert asked.response.sent[0].content == "No active mute found"
    assert len(db["mutes"].docs) == 1


async def test_an_ended_ban_cannot_be_lifted_or_changed() -> None:
    bot, _, _, (view,) = await _logged("ban")
    bot.store.now_utc = lambda: NOW + timedelta(days=2)

    for label in ("Lift ban", "Change duration"):
        asked = await _press(bot, view, label)
        assert asked.response.sent[0].content == "No active ban found"


@pytest.mark.parametrize(
    ("label", "permission"),
    [("History", "audit"), ("Lift ban", "unban"), ("Change duration", "ban")],
)
async def test_the_buttons_need_their_permission(label: str, permission: str) -> None:
    bot, db, _, (view,) = await _logged("ban")

    pressed = await _press(bot, view, label, roles=(MODERATOR,))

    (refusal,) = pressed.response.sent
    assert refusal.ephemeral is True
    assert f"discord.moderation.{permission}" in refusal.content
    assert len(db["bans"].docs) == 1


async def test_history_opens_the_audit_of_the_player() -> None:
    bot, _, _, (view,) = await _logged("ban")

    pressed = await _press(bot, view, "History")

    (sent,) = pressed.response.sent
    assert sent.ephemeral is True
    assert sent.embed.title == "History • Target"
    assert "griefing" in sent.embed.fields[0].value


@pytest.mark.parametrize(
    ("kind", "typed", "until", "title", "note"),
    [
        ("ban", "2h", timedelta(hours=2), "Ban Shortened", "ban_shortened"),
        ("ban", "7d", timedelta(days=7), "Ban Extended", "ban_extended"),
        ("ban", "perm", None, "Ban Extended", "ban_extended"),
        ("mute", "2h", timedelta(hours=2), "Mute Shortened", "mute_shortened"),
        ("mute", "7d", timedelta(days=7), "Mute Extended", "mute_extended"),
    ],
)
async def test_change_duration_moves_the_end_both_ways(
    kind: str, typed: str, until: timedelta | None, title: str, note: str
) -> None:
    bot, db, channel, views = await _logged(kind)

    asked = await _press(bot, views[0], "Change duration")
    submitted = await _submit(asked, typed)

    (row,) = db[f"{kind}s"].docs
    end = None if until is None else NOW + until
    stored = row["expire_date"]
    assert (utc(stored) if isinstance(stored, datetime) else stored) == end
    audit = db["moderation_audit"].docs[-1]
    assert (audit["action"], audit["details"]["extra"]["kind"]) == ("NOTE", note)
    assert channel.embeds[-1].title == title
    assert "`Target`" in submitted.followups[0].content
    # The old log keeps its history; the new one has buttons that know the new end.
    assert [item.label for item in asked.message.edits[0]["view"].children] == [
        "History"
    ]
    lifted = await _press(bot, views[-1], f"Lift {kind}")
    assert lifted.response.sent[0].view is not None


@pytest.mark.parametrize(("kind", "typed"), [("ban", "1001d"), ("mute", "perm")])
async def test_a_bad_duration_changes_nothing(kind: str, typed: str) -> None:
    bot, db, _, (view,) = await _logged(kind)
    before = db[f"{kind}s"].docs[0]["expire_date"]

    submitted = await _submit(await _press(bot, view, "Change duration"), typed)

    assert submitted.response.sent[0].ephemeral is True
    assert db[f"{kind}s"].docs[0]["expire_date"] == before


@pytest.mark.parametrize("typed", ["2h", "7d"])
@pytest.mark.parametrize("kind", ["ban", "mute"])
async def test_a_changed_term_is_answered_without_its_log(
    kind: str, typed: str
) -> None:
    bot, db, channel, views = await _logged(kind)
    channel.send = AsyncMock(side_effect=RuntimeError("no access"))

    submitted = await _submit(await _press(bot, views[0], "Change duration"), typed)

    assert "`Target`" in submitted.followups[0].content
    assert db["moderation_audit"].docs[-1]["action"] == "NOTE"


async def test_a_lift_and_a_change_that_break_are_answered() -> None:
    bot, _, _, (view,) = await _logged("ban")
    asked = await _press(bot, view, "Lift ban")
    changing = await _press(bot, view, "Change duration")
    bot.container.punishments.find_ban_by_id = AsyncMock(side_effect=ConnectionError)

    confirm = UiInteraction(bot)
    await button(asked.response.sent[0].view, "Lift ban").callback(confirm)
    submitted = await _submit(changing, "2h")

    assert "may have been done already" in confirm.original.edits[0]["content"]
    assert "may have been done already" in submitted.followups[0].content
    assert asked.message.edits == []
