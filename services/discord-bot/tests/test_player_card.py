"""`/player`, `/search` and the entries of the right-click menu."""

from __future__ import annotations

from datetime import UTC, datetime, timedelta
from types import SimpleNamespace
from typing import Any, cast

import discord
import pytest
from test_ban_identity import NOW
from test_staff_actions import ACTOR, PLAYER, _action_bot
from ui_fakes import UiInteraction, button

from xcore_discord_bot.cases.model import Case, CaseKind, CaseStatus, Origin, Party
from xcore_discord_bot.cogs.menus import reported
from xcore_discord_bot.handlers_player import cmd_member_player, cmd_player
from xcore_discord_bot.handlers_search import ProfileMenu, cmd_search
from xcore_discord_bot.staff_actions import perform_ban, perform_mute

MODERATOR = 10  # tests/permissions.toml: no discord.* permission


async def test_the_card_gathers_what_staff_ask_about_a_player() -> None:
    bot, _, _, _ = await _action_bot()
    now = datetime.now(UTC)
    bot.store.now_utc = lambda: now
    await perform_ban(bot, player=PLAYER, duration=None, reason="griefing", actor=ACTOR)
    await perform_mute(bot, PLAYER, timedelta(days=1), "flood", ACTOR)
    interaction = UiInteraction(bot)

    await cmd_player(bot, interaction, PLAYER.pid)

    (sent,) = interaction.followups
    assert sent.ephemeral is True
    assert sent.embed.title == "Target"
    fields = {field.name: field.value for field in sent.embed.fields}
    assert "`griefing`" in fields["In force now"]
    assert "`flood`" in fields["In force now"]
    assert "Bans: 1 · mutes: 1" in fields["Before"]
    assert [item.label for item in sent.view.children] == [
        "Ban",
        "Mute",
        "History",
        "Actions",
        "Warn",
        "Warns",
        "Linked accounts",
        "Profile",
        "Lift ban",
        "Lift mute",
    ]
    assert sent.view.message is interaction.original
    # The card is private, but it is still no place for addresses.
    assert "1.2.3.4" not in str(sent.embed.to_dict())


async def test_the_history_on_the_card_needs_the_right_to_read_it() -> None:
    bot, _, _, _ = await _action_bot()
    await perform_ban(bot, player=PLAYER, duration=None, reason="griefing", actor=ACTOR)
    interaction = UiInteraction(bot, roles=(MODERATOR,))

    await cmd_player(bot, interaction, PLAYER.pid)

    fields = {
        field.name: field.value for field in interaction.followups[0].embed.fields
    }
    assert "`griefing`" in fields["In force now"]
    assert "Before" not in fields


async def test_the_card_lifts_the_ban_after_a_question() -> None:
    bot, db, _, _ = await _action_bot()
    await perform_ban(
        bot, player=PLAYER, duration=timedelta(days=1), reason="x", actor=ACTOR
    )
    interaction = UiInteraction(bot)
    await cmd_player(bot, interaction, PLAYER.pid)

    press = UiInteraction(bot)
    await button(interaction.followups[0].view, "Lift ban").callback(press)
    await button(press.response.sent[0].view, "Lift ban").callback(UiInteraction(bot))

    assert db["bans"].docs == []


async def test_what_has_ended_is_not_offered_to_be_lifted() -> None:
    bot, _, _, _ = await _action_bot()
    await perform_mute(bot, PLAYER, timedelta(minutes=1), "flood", ACTOR)
    bot.store.now_utc = lambda: NOW + timedelta(hours=1)
    interaction = UiInteraction(bot)

    await cmd_player(bot, interaction, PLAYER.pid)

    labels = [item.label for item in interaction.followups[0].view.children]
    assert "Lift mute" not in labels


async def test_the_card_lists_the_cases_this_member_may_open() -> None:
    bot, db, _, _ = await _action_bot()
    cast(Any, bot).settings = bot.settings.model_copy(
        update={"cases_reports_enabled": True}
    )
    service = bot.container.cases
    service.registry.require = lambda kind: None

    def case(number: int, kind: CaseKind, opener: Party, subject: Party) -> dict:
        found = Case(
            number,
            kind,
            CaseStatus.OPEN,
            1,
            Origin("game", f"s-{number}"),
            opener,
            subject,
            NOW + timedelta(minutes=number),
            NOW,
        )
        return found.to_doc()

    about = Party(player_uuid=PLAYER.uuid)
    for doc in (
        case(2001, CaseKind.REPORT, Party(player_uuid="u-other"), about),
        case(2002, CaseKind.APPEAL, about, about),
        # opened by the moderator who looks: a conflict of interest
        case(2003, CaseKind.REPORT, Party(discord_id="9"), about),
        # nobody below the seniors may learn of a complaint
        case(2004, CaseKind.COMPLAINT, Party(player_uuid="u-other"), about),
        # a report the player made about someone else
        case(2005, CaseKind.REPORT, about, Party(player_uuid="u-other")),
    ):
        await db["cases"].insert_one(doc)
    interaction = UiInteraction(bot)

    await cmd_player(bot, interaction, PLAYER.pid)

    fields = {
        field.name: field.value for field in interaction.followups[0].embed.fields
    }
    assert fields["Cases"].splitlines() == [
        "#2002 · Appeal · Open",
        "#2001 · Report · Open",
    ]


async def test_the_menu_of_a_member_opens_the_card_of_their_account() -> None:
    bot, db, _, _ = await _action_bot()
    await db["players"].update_one({"pid": 42}, {"$set": {"discord_id": "77"}})
    await db["players"].insert_one(
        {"_id": 2, "pid": 43, "uuid": "u-43", "nickname": "Alt", "discord_id": "77"}
    )
    await db["players"].update_one({"pid": 42}, {"$set": {"total_play_time": 9}})
    interaction = UiInteraction(bot)

    await cmd_member_player(bot, interaction, cast(Any, SimpleNamespace(id=77)))

    embed = interaction.followups[0].embed
    assert embed.title == "Target"
    fields = {field.name: field.value for field in embed.fields}
    assert fields["Other linked accounts"] == "Alt `#43`"

    nobody = UiInteraction(bot)
    await cmd_member_player(bot, nobody, cast(Any, SimpleNamespace(id=78)))
    assert nobody.response.sent[0].ephemeral is True


async def test_search_opens_a_profile_from_the_menu() -> None:
    bot, db, _, _ = await _action_bot()
    await db["players"].insert_one(
        {
            "_id": 2,
            "pid": 43,
            "uuid": "u-43",
            "nickname": "Targe",
            "online": True,
            "friend_visibility": "hidden",
        }
    )
    interaction = UiInteraction(bot)

    await cmd_search(bot, interaction, "targe")

    (sent,) = interaction.response.sent
    (menu,) = [item for item in sent.view.children if isinstance(item, ProfileMenu)]
    assert [option.value for option in menu.options] == ["43", "42"]
    # The list is public: who hides stays hidden.
    assert "online" not in str(sent.embed.to_dict())

    cast(Any, menu)._values = ["42"]
    pick = UiInteraction(bot)
    await menu.callback(cast(Any, pick))
    assert pick.response.sent[0].embed.title == "Target"


async def test_search_without_matches_has_a_menu_nobody_can_use() -> None:
    bot, _, _, _ = await _action_bot()
    interaction = UiInteraction(bot, locale="ru")

    await cmd_search(bot, interaction, "nobody")

    (sent,) = interaction.response.sent
    assert sent.embed.description == "Игроки не найдены."
    (menu,) = [item for item in sent.view.children if isinstance(item, ProfileMenu)]
    assert menu.disabled and len(menu.options) == 1


BOT_USER = SimpleNamespace(id=1, display_name="XCore")
LINK = "https://discord.com/channels/1/2/3"


@pytest.mark.parametrize(
    ("author", "content", "expected"),
    [
        (SimpleNamespace(id=5, display_name="Ann"), "bad", ("Ann", f"bad\n{LINK}")),
        (SimpleNamespace(id=5, display_name="Ann"), "", ("Ann", LINK)),
        # a line of the game's chat names the player
        (BOT_USER, "`Vortex: bad: word`", ("Vortex", f"bad: word\n{LINK}")),
        (BOT_USER, "`[GLOBAL:pvp] Vortex: bad`", ("Vortex", f"bad\n{LINK}")),
        (BOT_USER, "Season started", ("XCore", f"Season started\n{LINK}")),
    ],
)
def test_a_report_starts_with_who_and_what(author, content, expected) -> None:
    message = SimpleNamespace(author=author, content=content, jump_url=LINK)
    who, what, about = reported(cast(discord.Message, message), cast(Any, BOT_USER))
    assert (who, what) == expected
    # A player named in the game's chat is not a Discord user.
    assert about is (None if who == "Vortex" else author)


def test_a_long_message_keeps_its_link_in_the_report() -> None:
    message = SimpleNamespace(
        author=SimpleNamespace(id=5, display_name="A" * 99),
        content="x" * 3000,
        jump_url=LINK,
    )
    who, what, _ = reported(cast(discord.Message, message), cast(Any, BOT_USER))
    assert len(who) == 64 and len(what) == 1000 and what.endswith(LINK)
