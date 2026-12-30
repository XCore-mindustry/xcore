"""``/map`` and the ``/maps`` commands that look on every server at once."""

from __future__ import annotations

import random
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import reply_locale, send_paginated
from .handlers_maps import send_map_card
from .i18n import t
from .map_list import map_int, map_text, pack_pages
from .map_search import (
    FoundMap,
    exactly,
    installed,
    made_by,
    matching,
    top,
)
from .services.map_catalog import Listing
from .utils.game_text import plain

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

# The modes a server reports; an unknown one is shown as it is.
MODES = ("pvp", "attack", "survival", "sandbox")


def mode_label(mode: str, locale: str) -> str:
    return t(locale, f"choice-{mode}") if mode in MODES else map_text(mode, 40)


def found_row(found: FoundMap, locale: str, number: int | None = None) -> str:
    item = found.item
    unknown = t(locale, "maps-list-unknown")
    name = map_text(plain(item.get("name"), unknown))
    author = map_text(plain(item.get("author"), unknown), inline_code=True)
    facts = [mode_label(mode, locale) for mode in found.modes]
    width, height = map_int(item, "width", 0), map_int(item, "height", 0)
    if width and height:
        facts.append(f"{width}×{height}")
    if found.likes or found.dislikes:
        facts.append(f"👍 {found.likes} 👎 {found.dislikes}")
    facts.append(f"🖥️ {_names(found.servers)}")
    start = "•" if number is None else f"{number}."
    return (
        f"{start} **{name}** — {t(locale, 'maps-list-by', author=author)}\n"
        f"  {' · '.join(facts)}"
    )


def _names(servers: tuple[str, ...], limit: int = 300) -> str:
    return ", ".join(map_text(name) for name in servers)[:limit]


async def send_found(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    found: FoundMap,
    locale: str,
    *,
    ephemeral: bool = False,
) -> None:
    place = found.main
    await send_map_card(
        bot,
        interaction,
        place.server,
        place.item,
        locale,
        ephemeral=ephemeral,
        also_on=tuple(name for name in found.servers if name != place.server),
    )


class FoundMapsMenu(discord.ui.Select):
    """Opens the card of a map of the shown page, for whoever picks it."""

    def __init__(self, bot: XCoreDiscordBot, locale: str) -> None:
        super().__init__(placeholder=t(locale, "maps-list-open"), row=1)
        self._bot = bot
        self._locale = locale
        self._shown: list[FoundMap] = []

    def show(self, page: list[FoundMap]) -> None:
        self._shown = page
        unknown = t(self._locale, "maps-list-unknown")
        self.options = [
            discord.SelectOption(
                label=plain(found.item.get("name"), unknown)[:100],
                # Another page may be shown by the time a slow click arrives, so the
                # value names the map and not its place on the page.
                value=f"{index}:{found.main.item.get('file_name', '')}"[:100],
                description=(
                    f"{plain(found.item.get('author'), unknown)} • "
                    f"{', '.join(found.servers)}"
                )[:100],
            )
            for index, found in enumerate(page)
        ]

    async def callback(self, interaction: Interaction) -> None:
        picked = next(
            (
                found
                for option, found in zip(self.options, self._shown, strict=True)
                if option.value == self.values[0]
            ),
            None,
        )
        locale = reply_locale(self._bot, interaction)
        await interaction.response.defer(ephemeral=True, thinking=True)
        if picked is None:
            await interaction.followup.send(
                t(locale, "maps-list-open-gone"), ephemeral=True
            )
            return
        await send_found(self._bot, interaction, picked, locale, ephemeral=True)


async def send_results(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    results: list[FoundMap],
    listing: Listing,
    locale: str,
    *,
    title: str,
    intro: str = "",
    numbered: bool = False,
    ephemeral: bool = False,
) -> None:
    """The found maps in pages, with a menu that opens one; ``results`` is not empty."""
    numbers = {id(found): index for index, found in enumerate(results, start=1)}

    def row(found: FoundMap) -> str:
        return found_row(found, locale, numbers[id(found)] if numbered else None)

    pages = pack_pages(results, row)
    menu = FoundMapsMenu(bot, locale)

    async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
        menu.show(pages[page])
        embed = discord.Embed(
            title=title[:256],
            description="\n".join([intro, *map(row, pages[page])]).strip(),
            color=discord.Color.green(),
        )
        footer = t(
            locale,
            "command-page-footer",
            page=page + 1,
            pages=len(pages),
            total=len(results),
        )
        embed.set_footer(text=f"{footer} • {_searched(listing, locale)}"[:2048])
        return embed, page + 1 < len(pages)

    await send_paginated(
        interaction,
        fetch_page,
        ephemeral=ephemeral,
        allowed_mentions=discord.AllowedMentions.none(),
        deferred=True,
        menu=menu,
        locale=locale,
    )


def _searched(listing: Listing, locale: str) -> str:
    """Where was looked: a server that is off, or does not answer, is not searched."""
    text = t(locale, "maps-searched-on", servers=", ".join(listing.maps) or "—")
    if listing.silent:
        text += " • " + t(
            locale, "maps-searched-silent", servers=", ".join(listing.silent)
        )
    return text


async def _listing(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    locale: str,
    server: str | None = None,
    *,
    ephemeral: bool = False,
) -> Listing | None:
    """The maps of ``server`` or of every live one; ``None`` after telling there are none."""
    await interaction.response.defer(ephemeral=ephemeral)
    servers = [server] if server else bot.container.servers.names()
    listing = await bot.container.map_catalog.everywhere(servers)
    if listing.maps:
        return listing
    await interaction.followup.send(
        t(locale, "maps-list-timeout" if servers else "maps-no-server"),
        ephemeral=ephemeral,
    )
    return None


async def _nothing(
    interaction: Interaction,
    listing: Listing,
    locale: str,
    text: str,
    *,
    ephemeral: bool = False,
) -> None:
    # Of one server the text already says enough.
    if len(listing.maps) + len(listing.silent) > 1:
        text += f"\n-# {_searched(listing, locale)}"
    await interaction.followup.send(
        text,
        ephemeral=ephemeral,
        allowed_mentions=discord.AllowedMentions.none(),
    )


async def cmd_map(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    wanted: str,
    server: str | None = None,
) -> None:
    """The card of the map with this file or name; a list when several maps fit."""
    locale = reply_locale(bot, interaction)
    listing = await _listing(bot, interaction, locale, server)
    if listing is None:
        return
    maps = installed(listing.maps)
    results = exactly(maps, wanted) or matching(maps, wanted)
    name = map_text(wanted, 100, inline_code=True)
    if not results:
        text = (
            t(
                locale,
                "maps-card-not-found",
                server=map_text(server, inline_code=True),
                file=name,
            )
            if server
            else t(locale, "maps-card-not-found-anywhere", file=name)
        )
        await _nothing(interaction, listing, locale, text)
    elif len(results) == 1:
        await send_found(bot, interaction, results[0], locale)
    else:
        await send_results(
            bot,
            interaction,
            results,
            listing,
            locale,
            title=t(locale, "maps-search-title-query", query=map_text(wanted, 100)),
        )


async def cmd_map_search(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    query: str | None,
    *,
    mode: str | None = None,
    size: str | None = None,
    server: str | None = None,
) -> None:
    locale = reply_locale(bot, interaction)
    listing = await _listing(bot, interaction, locale, server)
    if listing is None:
        return
    results = matching(installed(listing.maps, mode=mode, size=size), query or "")
    if not results:
        await _nothing(interaction, listing, locale, t(locale, "maps-search-none"))
        return
    title = (
        t(locale, "maps-search-title-query", query=map_text(query, 100))
        if query
        else t(locale, "maps-search-title")
    )
    await send_results(
        bot,
        interaction,
        results,
        listing,
        locale,
        title=_filtered(title, locale, mode, size),
    )


def _filtered(title: str, locale: str, *filters: str | None) -> str:
    return " · ".join(
        [title, *(t(locale, f"choice-{part}") for part in filters if part)]
    )


async def cmd_map_top(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    order: str,
    *,
    mode: str | None = None,
    server: str | None = None,
) -> None:
    locale = reply_locale(bot, interaction)
    listing = await _listing(bot, interaction, locale, server)
    if listing is None:
        return
    results = top(installed(listing.maps, mode=mode), order)
    if not results:
        await _nothing(
            interaction, listing, locale, t(locale, f"maps-top-none-{order}")
        )
        return
    await send_results(
        bot,
        interaction,
        results,
        listing,
        locale,
        title=_filtered(t(locale, f"maps-top-title-{order}"), locale, mode),
        numbered=True,
    )


async def cmd_map_random(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    *,
    mode: str | None = None,
    size: str | None = None,
    server: str | None = None,
) -> None:
    """Any map that the players do not dislike, or any at all when they dislike them all."""
    locale = reply_locale(bot, interaction)
    listing = await _listing(bot, interaction, locale, server)
    if listing is None:
        return
    maps = installed(listing.maps, mode=mode, size=size)
    if not maps:
        await _nothing(interaction, listing, locale, t(locale, "maps-search-none"))
        return
    liked = [found for found in maps if found.dislikes <= found.likes]
    await send_found(bot, interaction, random.choice(liked or maps), locale)


async def cmd_my_maps(bot: XCoreDiscordBot, interaction: Interaction) -> None:
    """The caller's maps on every server with their votes; only they see the reply."""
    locale = reply_locale(bot, interaction)
    listing = await _listing(bot, interaction, locale, ephemeral=True)
    if listing is None:
        return
    discord_id = str(interaction.user.id)
    accounts = await bot.store.find_players_by_discord_id(discord_id)
    results = made_by(
        installed(listing.maps),
        discord_id,
        [
            name
            for row in accounts
            for name in (row.nickname, row.custom_nickname or "")
        ],
    )
    if not results:
        await _nothing(
            interaction, listing, locale, t(locale, "maps-mine-none"), ephemeral=True
        )
        return
    await send_results(
        bot,
        interaction,
        results,
        listing,
        locale,
        title=t(locale, "maps-mine-title"),
        intro=t(
            locale,
            "maps-mine-votes",
            likes=sum(found.likes for found in results),
            dislikes=sum(found.dislikes for found in results),
        )
        + "\n",
        ephemeral=True,
    )
