"""`/online`, the message with the live servers, and who autocomplete suggests."""

from __future__ import annotations

from datetime import timedelta
from types import SimpleNamespace
from typing import Any, cast
from unittest.mock import AsyncMock

import discord
import pytest
from backends import real_bot
from bot_fakes import make_settings
from test_ban_identity import NOW
from test_staff_actions import ACTOR, PLAYER, _action_bot
from ui_fakes import UiInteraction

from xcore_discord_bot.cogs.autocomplete import (
    autocomplete_own_account,
    autocomplete_player_id,
    autocomplete_stats_player,
)
from xcore_discord_bot.cogs.sanction_choices import (
    autocomplete_ban_period,
    autocomplete_banned,
    autocomplete_muted,
    autocomplete_period,
    autocomplete_reason,
)
from xcore_discord_bot.daemons.servers_board_daemon import ServersBoardDaemon
from xcore_discord_bot.dto import PlayerRecord
from xcore_discord_bot.handlers_online import cmd_online, online_embed
from xcore_discord_bot.registry import ServerInfo
from xcore_discord_bot.staff_actions import perform_ban, perform_mute

ONLINE = [
    ("Open", "mini-pvp", "server", "1"),
    ("Somewhere", "mini-pvp", "online", "2"),
    ("Hidden", "mini-pvp", "hidden", "3"),
    ("Hexer", "hexed", "server", "77"),
    # a server that stopped without a goodbye left this one marked online
    ("Ghost", "dead", "server", "5"),
]


async def _playing(**settings: Any):
    bot, db = await real_bot(settings=make_settings(**settings))
    for pid, (name, server, visibility, discord_id) in enumerate(ONLINE, start=1):
        await db["players"].insert_one(
            {
                "_id": pid,
                "pid": pid,
                "uuid": f"u-{pid}",
                "nickname": name,
                "online": True,
                "online_server": server,
                "online_since": pid,
                "friend_visibility": visibility,
                "discord_id": discord_id,
            }
        )
    bot.container.servers.update_server("mini-pvp", 333, 3, 30, "v1")
    bot.container.servers.update_server("hexed", 444, 2, 30, "v1")
    return bot, db


async def test_online_lists_players_as_far_as_they_let_others_see() -> None:
    bot, _ = await _playing()
    # An administrator asks: the reply is public, so it is the same for everyone.
    interaction = UiInteraction(bot)

    await cmd_online(bot, interaction, None)

    fields = {
        field.name: field.value for field in interaction.response.sent[0].embed.fields
    }
    assert fields == {
        "mini-pvp · 3/30": "Open",
        "hexed · 2/30": "Hexer",
        "Online, server not shown": "Somewhere",
    }


async def test_online_of_one_server_does_not_tell_who_hides_the_server() -> None:
    bot, _ = await _playing()
    interaction = UiInteraction(bot)

    await cmd_online(bot, interaction, "mini-pvp")

    shown = str(interaction.response.sent[0].embed.to_dict())
    assert "Open" in shown
    assert "Somewhere" not in shown and "Hidden" not in shown

    unknown = UiInteraction(bot)
    await cmd_online(bot, unknown, "dead")
    assert unknown.response.sent[0].ephemeral is True


@pytest.mark.parametrize("hexed", [0, 1])
async def test_online_does_not_name_whose_server_can_be_told(hexed: int) -> None:
    """With nobody on hexed, or only Hexer who is named, the rest play on mini-pvp."""
    bot, _ = await _playing()
    pvp = ServerInfo("mini-pvp", 333, 3, 30, "v1", None, None, 0.0)
    other = ServerInfo("hexed", 444, hexed, 30, "v1", None, None, 0.0)
    names = ["mini-pvp", "hexed"]

    embed = online_embed([pvp, other], await bot.store.online_players(names), "en")

    assert "Open" in str(embed.to_dict())
    assert "Somewhere" not in str(embed.to_dict())


def test_a_full_house_fits_an_embed() -> None:
    servers = [
        ServerInfo(f"server-{n}", n, 30, 30, "v1", None, None, 0.0) for n in range(30)
    ]
    players = [
        PlayerRecord(
            pid=n * 100 + p,
            nickname="W" * 40,
            online=True,
            online_server=f"server-{n}",
        )
        for n in range(30)
        for p in range(30)
    ]
    embed = online_embed(servers, players, "ru")
    assert len(embed) <= 6000 and len(embed.fields) <= 25
    assert "…и ещё" in (embed.fields[0].value or "")


def _names(choices: list[Any]) -> list[str]:
    return [choice.name for choice in choices]


async def test_an_empty_player_field_suggests_who_plays_now() -> None:
    bot, _ = await _playing()

    staff = await autocomplete_player_id(cast(Any, UiInteraction(bot)), " ")
    # The newest arrival first.
    assert _names(staff) == ["Hexer (#4)", "Hidden (#3)", "Somewhere (#2)", "Open (#1)"]

    guest = await autocomplete_stats_player(cast(Any, UiInteraction(bot, roles=())), "")
    assert "Hidden (#3)" not in _names(guest) and len(guest) == 3


async def test_unlink_suggests_only_the_callers_accounts() -> None:
    bot, _ = await _playing()
    owner = cast(Any, UiInteraction(bot, user_id=77, roles=()))

    assert _names(await autocomplete_own_account(owner, "")) == ["Hexer (#4)"]
    assert await autocomplete_own_account(owner, "open") == []


async def test_lifting_suggests_what_is_in_force() -> None:
    bot, _, _, _ = await _action_bot()
    await perform_ban(
        bot, player=PLAYER, duration=timedelta(days=1), reason="x", actor=ACTOR
    )
    await perform_mute(bot, PLAYER, timedelta(minutes=5), "x", ACTOR)
    staff, guest = UiInteraction(bot), UiInteraction(bot, roles=())

    for suggest in (autocomplete_banned, autocomplete_muted):
        assert _names(await suggest(cast(Any, staff), "")) == ["Target (#42)"]
        # Discord does not check the command's permission for suggestions.
        assert await suggest(cast(Any, guest), "") == []

    bot.store.now_utc = lambda: NOW + timedelta(days=2)
    assert await autocomplete_banned(cast(Any, staff), "") == []
    assert await autocomplete_muted(cast(Any, staff), "") == []


async def test_reasons_and_periods_are_suggested_in_the_moderators_language() -> None:
    bot, _ = await real_bot()
    interaction = cast(Any, UiInteraction(bot, locale="ru"))

    reasons = await autocomplete_reason(interaction, "")
    assert _names(reasons)[:3] == ["Гриферство", "Оскорбления в чате", "Читы"]
    assert [choice.value for choice in reasons] == _names(reasons)
    assert _names(await autocomplete_reason(interaction, "чит")) == ["Читы"]
    assert "1d - 1 день" in _names(await autocomplete_period(interaction, ""))
    assert _names(await autocomplete_ban_period(interaction, "навс")) == [
        "perm - навсегда"
    ]


class _BoardMessage:
    def __init__(self, id: int) -> None:
        self.id = id
        self.embeds: list[Any] = []
        self.deleted = False
        self.gone = False

    async def edit(self, *, embed: Any) -> None:
        if self.gone:
            raise discord.NotFound(
                cast(Any, SimpleNamespace(status=404, reason="Not Found")), "gone"
            )
        self.embeds.append(embed)

    async def delete(self) -> None:
        self.deleted = True


class _BoardChannel:
    def __init__(self) -> None:
        self.messages: dict[int, _BoardMessage] = {}

    async def send(self, *, embed: Any) -> _BoardMessage:
        message = _BoardMessage(100 + len(self.messages))
        message.embeds.append(embed)
        self.messages[message.id] = message
        return message

    async def fetch_message(self, id: int) -> _BoardMessage:
        return self.messages[id]


async def test_the_board_is_one_message_that_survives_restarts() -> None:
    bot, db = await _playing(
        discord_servers_board_channel_id=50, discord_servers_board_locale="ru"
    )
    channel = _BoardChannel()
    cast(Any, bot).resolve_channel = AsyncMock(return_value=channel)

    await ServersBoardDaemon(bot).refresh()
    await ServersBoardDaemon(bot).refresh()  # after a restart

    (message,) = channel.messages.values()
    assert len(message.embeds) == 2
    embed = message.embeds[-1]
    assert embed.title == "Серверы онлайн"
    assert [field.name for field in embed.fields] == ["mini-pvp", "hexed"]
    assert "Обновлено <t:" in embed.description

    # Someone deleted it: the next update posts a new one.
    message.gone = True
    await ServersBoardDaemon(bot).refresh()
    assert len(channel.messages) == 2
    (stored,) = db["discord_servers_board"].docs
    assert stored["message_id"] == "101"


async def test_a_moved_board_removes_the_old_message() -> None:
    bot, _ = await _playing(discord_servers_board_channel_id=50)
    old, new = _BoardChannel(), _BoardChannel()
    channels = {50: old, 60: new}

    async def resolve(channel_id: int, *, context: str) -> _BoardChannel:
        return channels[channel_id]

    cast(Any, bot).resolve_channel = resolve
    await ServersBoardDaemon(bot).refresh()
    cast(Any, bot).settings = bot.settings.model_copy(
        update={"discord_servers_board_channel_id": 60}
    )

    await ServersBoardDaemon(bot).refresh()

    assert old.messages[100].deleted
    assert len(new.messages) == 1


async def test_a_board_moves_from_a_channel_the_bot_lost() -> None:
    bot, _ = await _playing(discord_servers_board_channel_id=50)
    old, new = _BoardChannel(), _BoardChannel()
    cast(Any, bot).resolve_channel = AsyncMock(return_value=old)
    await ServersBoardDaemon(bot).refresh()
    cast(Any, old).fetch_message = AsyncMock(
        side_effect=discord.Forbidden(
            cast(Any, SimpleNamespace(status=403, reason="Forbidden")), "no access"
        )
    )
    cast(Any, bot).resolve_channel = AsyncMock(side_effect=[old, new])
    cast(Any, bot).settings = bot.settings.model_copy(
        update={"discord_servers_board_channel_id": 60}
    )

    await ServersBoardDaemon(bot).refresh()

    assert len(new.messages) == 1


@pytest.mark.parametrize(("channel_id", "runs"), [(0, False), (50, True)])
async def test_the_board_runs_only_with_a_channel(channel_id: int, runs: bool) -> None:
    bot, _ = await _playing(discord_servers_board_channel_id=channel_id)
    cast(Any, bot).wait_until_ready = AsyncMock()
    daemon = ServersBoardDaemon(bot)

    daemon.start()

    assert (daemon._task is not None) is runs
    daemon.stop()
