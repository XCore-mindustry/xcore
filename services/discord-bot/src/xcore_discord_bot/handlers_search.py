"""``/search``: players by name, with a menu that opens a profile."""

from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import reply_locale, send_paginated
from .dto import VISIBLE_HIDDEN, PlayerRecord
from .handlers_stats import cmd_stats
from .i18n import t
from .player_pids import is_assigned
from .presentation import format_minutes
from .stats_embed import player_name

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

PAGE_SIZE = 6


class ProfileMenu(discord.ui.Select):
    """Opens the profile of a player of the shown page, for whoever picks it."""

    def __init__(self, bot: XCoreDiscordBot, locale: str) -> None:
        super().__init__(placeholder=t(locale, "search-open"), row=1)
        self._bot = bot
        self._locale = locale

    def show(self, rows: list[PlayerRecord]) -> None:
        # The profile is opened by its number, so a player without one cannot be.
        self.options = [
            discord.SelectOption(
                label=player_name(row, self._locale)[:100],
                value=str(row.pid),
                description=(
                    f"#{row.pid} @{row.username}" if row.username else f"#{row.pid}"
                )[:100],
            )
            for row in rows
            if is_assigned(row.pid)
        ]
        self.disabled = not self.options
        if self.disabled:
            # Discord refuses a menu without options, even a disabled one.
            self.options = [discord.SelectOption(label="-")]

    async def callback(self, interaction: Interaction) -> None:
        await cmd_stats(self._bot, interaction, self.values[0])


async def cmd_search(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    name: str,
) -> None:
    locale = reply_locale(bot, interaction)
    total_matches = await bot.store.count_players_by_name(name)
    total_pages = max(1, (total_matches + PAGE_SIZE - 1) // PAGE_SIZE)
    menu = ProfileMenu(bot, locale)

    async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
        rows = await bot.store.search_players(name, limit=PAGE_SIZE, page=page)
        menu.show(rows)
        embed = discord.Embed(
            title=t(locale, "search-title", name=name)[:256],
            description=None if rows else t(locale, "search-none"),
            color=discord.Color.green() if rows else discord.Color.red(),
        )
        for row in rows:
            facts = [f"`#{row.pid}`"]
            if row.username:
                facts.append(f"`@{row.username}`")
            facts.append(
                t(
                    locale,
                    "search-played",
                    time=format_minutes(row.total_play_time, locale),
                )
            )
            # The reply is public: a player who hides is not given away.
            if row.online and row.friend_visibility != VISIBLE_HIDDEN:
                facts.append(t(locale, "search-online"))
            embed.add_field(
                name=player_name(row, locale), value=" · ".join(facts), inline=False
            )
        embed.set_footer(
            text=t(
                locale,
                "command-page-footer",
                page=page + 1,
                pages=total_pages,
                total=total_matches,
            )
        )
        return embed, len(rows) == PAGE_SIZE

    await send_paginated(interaction, fetch_page, menu=menu, locale=locale)
