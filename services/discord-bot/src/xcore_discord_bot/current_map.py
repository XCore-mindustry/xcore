"""The menu under ``/servers`` and ``/online`` that opens the map a server plays now."""

from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import reply_locale
from .handlers_map_search import send_found, send_results
from .i18n import t
from .map_list import map_text
from .map_search import installed
from .moderation_views import TimedView
from .registry import ServerInfo
from .services.map_catalog import Listing
from .utils.game_text import plain

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


def _playing(info: ServerInfo) -> str:
    """The name of the server's map; empty when it reports none (it sends ``-`` then)."""
    name = plain(info.map_name)
    return "" if name == "-" else name


class CurrentMapMenu(discord.ui.Select):
    def __init__(self, bot: XCoreDiscordBot, locale: str) -> None:
        super().__init__(placeholder=t(locale, "maps-current-open"), row=1)
        self._bot = bot
        self.show([])

    def show(self, servers: list[ServerInfo]) -> None:
        self.options = [
            discord.SelectOption(
                label=info.name[:100], value=info.name[:100], description=name[:100]
            )
            for info in servers
            if (name := _playing(info))
        ][:25]
        self.disabled = not self.options
        if self.disabled:
            # Discord refuses a menu without options, even a disabled one.
            self.options = [discord.SelectOption(label="-")]

    async def callback(self, interaction: Interaction) -> None:
        await open_current_map(self._bot, interaction, self.values[0])


class CurrentMapView(TimedView):
    """The menu alone, for a reply without other buttons."""

    def __init__(
        self, bot: XCoreDiscordBot, servers: list[ServerInfo], locale: str
    ) -> None:
        super().__init__(timeout=180)
        menu = CurrentMapMenu(bot, locale)
        menu.show(servers)
        if not menu.disabled:
            self.add_item(menu)


async def open_current_map(
    bot: XCoreDiscordBot, interaction: Interaction, server: str
) -> None:
    """The card of what the server plays at this moment, for whoever asked."""
    locale = reply_locale(bot, interaction)
    await interaction.response.defer(ephemeral=True, thinking=True)
    live = {info.name: info for info in bot.container.servers.get_all_servers()}
    name = _playing(live[server]) if server in live else ""
    if not name:
        await interaction.followup.send(t(locale, "maps-current-none"), ephemeral=True)
        return
    maps = [
        item
        for item in await bot.container.map_catalog.maps(server)
        if plain(item.get("name")).casefold() == name.casefold()
    ]
    found = installed({server: maps})
    if len(found) == 1:
        await send_found(bot, interaction, found[0], locale, ephemeral=True)
    elif found:
        await send_results(
            bot,
            interaction,
            found,
            Listing({server: maps}),
            locale,
            title=t(locale, "maps-search-title-query", query=map_text(name, 100)),
            ephemeral=True,
        )
    else:
        # The game's own maps are not in the list, and a server may not answer.
        await interaction.followup.send(
            t(
                locale,
                "maps-current-unlisted",
                map=map_text(name, 100, inline_code=True),
                server=map_text(server, inline_code=True),
            ),
            ephemeral=True,
            allowed_mentions=discord.AllowedMentions.none(),
        )
