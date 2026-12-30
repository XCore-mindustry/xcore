"""``/online``: who plays now, as far as the players let others see it."""

from __future__ import annotations

from collections import defaultdict
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import reply_locale
from .current_map import CurrentMapView
from .dto import VISIBLE_HIDDEN, VISIBLE_SERVER, PlayerRecord
from .i18n import t
from .presentation import sort_live_servers
from .registry import ServerInfo
from .stats_embed import player_name
from .utils.game_text import clean

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

# Discord's limits: 1024 characters a field, 6000 and 25 fields an embed.
FIELD_LIMIT = 1024
NAMES_LIMIT = 5000
SERVERS_SHOWN = 24


async def cmd_online(
    bot: XCoreDiscordBot, interaction: Interaction, server: str | None
) -> None:
    """The same for everyone who asks, staff included: the reply is public."""
    locale = reply_locale(bot, interaction)
    live = sort_live_servers(bot.container.servers.get_all_servers(), "players")
    shown = [info for info in live if server is None or info.name == server]
    if server is not None and not shown:
        await interaction.response.send_message(
            t(locale, "online-unknown-server"), ephemeral=True
        )
        return
    players = await bot.store.online_players([info.name for info in shown])
    view = CurrentMapView(bot, shown, locale)
    await interaction.response.send_message(
        embed=online_embed(shown, players, locale, one_server=server is not None),
        view=view,
    )
    view.message = await interaction.original_response()


def online_embed(
    servers: list[ServerInfo],
    players: list[PlayerRecord],
    locale: str,
    *,
    one_server: bool = False,
) -> discord.Embed:
    by_server: dict[str, list[str]] = defaultdict(list)
    elsewhere: list[str] = []
    for player in players:
        if player.friend_visibility == VISIBLE_HIDDEN:
            continue
        name = player_name(player, locale)
        if player.friend_visibility == VISIBLE_SERVER:
            by_server[player.online_server or ""].append(name)
        else:
            elsewhere.append(name)

    busy = [info for info in servers if info.players > 0 or one_server]
    # Where only one server has players without a name, naming them says where they play.
    unnamed = [info for info in busy if info.players > len(by_server[info.name])]
    if len(unnamed) < 2:
        elsewhere = []
    embed = discord.Embed(
        title=t(locale, "online-title"),
        description=None if busy else t(locale, "online-nobody"),
        color=discord.Color.green() if busy else discord.Color.light_grey(),
    )
    limit = min(FIELD_LIMIT, NAMES_LIMIT // max(1, min(len(busy), SERVERS_SHOWN) + 1))
    for info in busy[:SERVERS_SHOWN]:
        names = by_server[info.name]
        embed.add_field(
            name=f"{clean(info.name)} · {info.players}/{info.max_players}"[:256],
            value=_names(names, limit, locale) or t(locale, "online-no-names"),
            inline=False,
        )
    if elsewhere:
        embed.add_field(
            name=t(locale, "online-elsewhere"),
            value=_names(elsewhere, limit, locale),
            inline=False,
        )
    return embed


def _names(names: list[str], limit: int, locale: str) -> str:
    text = ", ".join(names)
    kept = len(names)
    while len(text) > limit and kept:
        kept -= 1
        more = t(locale, "online-more", count=len(names) - kept)
        text = ", ".join([*names[:kept], more])
    return text
