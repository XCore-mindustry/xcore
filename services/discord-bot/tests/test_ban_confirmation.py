"""`/ban` asks first: who, for how long, why and what came before."""

from __future__ import annotations

from datetime import UTC, datetime, timedelta
from unittest.mock import AsyncMock

import pytest
from test_staff_actions import ACTOR, PLAYER, _action_bot
from ui_fakes import UiInteraction, button

from xcore_discord_bot.handlers_moderation import cmd_ban
from xcore_discord_bot.staff_actions import perform_mute

# The card tells what is in force by the real clock.
MODERATOR = 10  # tests/permissions.toml: no discord.* permission
NOW = datetime.now(UTC).replace(microsecond=0)


async def _asked(period: str = "1d"):
    bot, db, game, channel = await _action_bot()
    bot.store.now_utc = lambda: NOW
    await perform_mute(bot, PLAYER, timedelta(hours=1), "flood", ACTOR)
    interaction = UiInteraction(bot)
    await cmd_ban(bot, interaction, PLAYER.pid, period, "griefing")
    (sent,) = interaction.response.sent
    return bot, db, game, channel, sent


async def test_the_card_shows_the_player_the_term_the_reason_and_the_history() -> None:
    _, db, _, _, sent = await _asked()

    # The history is staff information, so the question is private.
    assert sent.ephemeral is True
    assert sent.embed.title == "Ban Target"
    fields = {field.name: field.value for field in sent.embed.fields}
    assert fields["PID"] == "`#42`"
    until = int((NOW + timedelta(days=1)).timestamp())
    assert fields["Duration"] == f"`1d` → <t:{until}:f>"
    assert fields["Reason"] == "`griefing`"
    assert "🔨 Ban: none" in fields["In force now"]
    assert "`flood`" in fields["In force now"]
    assert "mutes: 1" in fields["Before"]
    assert "MUTE · flood · Moderator" in fields["Before"]
    assert db["bans"].docs == []
    # The dangerous button is the one that bans.
    assert [(item.label, item.style.name) for item in sent.view.children] == [
        ("Ban", "danger"),
        ("Cancel", "secondary"),
    ]


async def test_confirming_bans_and_announces_it() -> None:
    bot, db, game, channel, sent = await _asked()
    press = UiInteraction(bot)

    await button(sent.view, "Ban").callback(press)

    (row,) = db["bans"].docs
    assert (row["pid"], row["admin_name"], row["reason"]) == (
        42,
        "Moderator",
        "griefing",
    )
    assert await game.kicks() == [("uuid-42", "1.2.3.4")]
    assert channel.embeds[-1].title == "Ban Issued"
    # The private question is closed; the channel reads the result.
    assert press.original.edits[0]["view"] is None
    (announced,) = press.followups
    assert announced.content.startswith("Banned `Target` until")
    assert announced.ephemeral is False


async def test_the_same_ban_twice_is_reported_and_not_repeated() -> None:
    bot, db, game, _, first = await _asked("perm")
    second = UiInteraction(bot)
    await cmd_ban(bot, second, PLAYER.pid, "perm", "griefing")

    await button(first.view, "Ban").callback(UiInteraction(bot))
    press = UiInteraction(bot)
    await button(second.response.sent[0].view, "Ban").callback(press)

    assert press.original.edits[0]["content"] == "This was already done a moment ago."
    assert press.followups == []
    assert len(db["bans"].docs) == len(await game.kicks()) == 1


async def test_cancel_bans_nobody_and_strangers_cannot_press() -> None:
    bot, db, _, _, sent = await _asked()
    stranger = UiInteraction(bot, user_id=77)
    assert await sent.view.interaction_check(stranger) is False
    assert "Only the moderator who started" in stranger.response.sent[0].content

    press = UiInteraction(bot)
    await button(sent.view, "Cancel").callback(press)

    (edit,) = press.response.edits
    assert (edit.content, edit.embed, edit.view) == ("Cancelled.", None, None)
    assert db["bans"].docs == []


@pytest.mark.parametrize("period", ["1001d", "soon"])
async def test_a_bad_duration_is_refused_in_the_moderators_language(period) -> None:
    bot, _, _, _ = await _action_bot()
    interaction = UiInteraction(bot, locale="ru")

    await cmd_ban(bot, interaction, PLAYER.pid, period, "griefing")

    (sent,) = interaction.response.sent
    assert sent.ephemeral is True
    assert "1000" in sent.content and "бан" in sent.content.lower()


async def test_a_ban_is_announced_even_when_its_log_cannot_be_posted(caplog) -> None:
    bot, db, game, channel, sent = await _asked()
    channel.send = AsyncMock(side_effect=RuntimeError("no access"))
    press = UiInteraction(bot)

    await button(sent.view, "Ban").callback(press)

    assert len(db["bans"].docs) == len(await game.kicks()) == 1
    assert press.original.edits[0]["content"].startswith("Banned `Target` until")
    assert "A moderation log was not sent" in caplog.text


async def test_a_ban_that_broke_halfway_is_not_called_failed() -> None:
    bot, db, _, _, sent = await _asked()
    bot.container.moderation_bus.publish_kick_banned = AsyncMock(
        side_effect=ConnectionError
    )
    press = UiInteraction(bot)

    await button(sent.view, "Ban").callback(press)

    assert len(db["bans"].docs) == 1
    (edit,) = press.original.edits
    assert "may have been done already" in edit["content"] and edit["view"] is None
    assert press.followups == []


async def test_the_history_in_the_question_needs_the_right_to_read_it() -> None:
    bot, _, _, _ = await _action_bot()
    interaction = UiInteraction(bot, roles=(MODERATOR,))

    await cmd_ban(bot, interaction, PLAYER.pid, "1d", "griefing")

    names = [field.name for field in interaction.response.sent[0].embed.fields]
    assert "In force now" in names and "Before" not in names
