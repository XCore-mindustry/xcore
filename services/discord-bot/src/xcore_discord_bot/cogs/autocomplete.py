from __future__ import annotations

from typing import TYPE_CHECKING, cast

from discord import Interaction, app_commands

from ..access import Permission
from ..badges import badge_choice_label, grantable_badges
from ..dto import VISIBLE_HIDDEN, PlayerRecord
from ..map_search import FoundMap, Place, installed, matching
from ..player_pids import is_assigned
from ..utils.game_text import plain
from ..utils.mindustry_colors import strip_mindustry_colors

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


# Discord drops suggestions that take three seconds; a server that is slower serves the
# next key typed.
PATIENCE = 2.0


def _player_choice(row: PlayerRecord) -> app_commands.Choice[int]:
    nickname = strip_mindustry_colors(row.nickname).replace("`", "").strip()
    nickname = nickname or "Unknown"
    username = f" @{row.username}" if row.username else ""
    # Discord refuses a choice whose name is longer than 100 characters.
    label = f"{nickname[:60]}{username} (#{row.pid})"
    return app_commands.Choice(name=label[:100], value=row.pid)


async def autocomplete_player_id(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[int]]:
    """Players by name or number; who plays now while nothing is typed."""
    bot = cast("XCoreDiscordBot", interaction.client)
    current_norm = current.strip()
    if current_norm:
        rows = await bot.store.autocomplete_players(current_norm, limit=25)
    else:
        rows = await _online(bot, interaction)
    return [_player_choice(row) for row in rows if is_assigned(row.pid)][:25]


async def _online(bot: XCoreDiscordBot, interaction: Interaction) -> list[PlayerRecord]:
    """Everyone for the staff; the others are not shown the players who hide."""
    players = await bot.store.online_players(bot.container.servers.names())
    if bot.settings.access.allows(interaction.user, Permission.PLAYERS_PRIVATE_INFO):
        return players
    return [row for row in players if row.friend_visibility != VISIBLE_HIDDEN]


async def autocomplete_own_account(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[int]]:
    """The game accounts linked to whoever types."""
    bot = cast("XCoreDiscordBot", interaction.client)
    accounts = await bot.store.find_players_by_discord_id(str(interaction.user.id))
    typed = current.strip().lower()
    choices = [_player_choice(row) for row in accounts if is_assigned(row.pid)]
    return [choice for choice in choices if typed in choice.name.lower()][:25]


async def autocomplete_server(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[str]]:
    bot = cast("XCoreDiscordBot", interaction.client)
    typed = current.strip().lower()
    return [
        app_commands.Choice(name=server, value=server)
        for server in bot.container.servers.names()
        if typed in server.lower()
    ][:25]


async def autocomplete_stats_player(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[str]]:
    """Stats accepts text so Discord can offer names without integer validation."""
    choices = await autocomplete_player_id(interaction, current)
    return [
        app_commands.Choice(name=choice.name, value=str(choice.value))
        for choice in choices
    ]


async def autocomplete_map_file(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[str]]:
    """The files of the chosen server, the best match first."""
    bot = cast("XCoreDiscordBot", interaction.client)
    server = str(getattr(interaction.namespace, "server", "") or "").strip()
    if not server:
        return []
    maps = await bot.container.map_catalog.maps(server, patience=PATIENCE)
    files = [
        FoundMap((Place(server, item),))
        for item in maps
        if str(item.get("file_name", "")).strip()
    ]
    choices = []
    for found in matching(files, current)[:25]:
        file_name = str(found.item["file_name"]).strip()
        name = plain(found.item.get("name"), "Unknown")
        choices.append(
            app_commands.Choice(name=f"{name} ({file_name})"[:100], value=file_name)
        )
    return choices


async def autocomplete_any_map(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[str]]:
    """The maps of the chosen server or, without one, of all; each map once."""
    bot = cast("XCoreDiscordBot", interaction.client)
    server = str(getattr(interaction.namespace, "server", "") or "").strip()
    listing = await bot.container.map_catalog.everywhere(
        [server] if server else bot.container.servers.names(), patience=PATIENCE
    )
    choices = {}
    typed = current.strip().casefold()
    for found in matching(installed(listing.maps), current):
        # Several files may be one map: whoever types a file name gets that file.
        found = found.showing(lambda file: typed in file) or found
        file_name = found.main.file_name
        # Discord refuses a value longer than 100 characters, and the same one twice.
        if not 0 < len(file_name) <= 100 or file_name in choices:
            continue
        name = plain(found.item.get("name"), "Unknown")
        author = plain(found.item.get("author"), "Unknown")
        label = f"{name[:45]} — {author[:25]} • {', '.join(found.servers)}"
        choices[file_name] = app_commands.Choice(name=label[:100], value=file_name)
        if len(choices) >= 25:
            break
    return list(choices.values())


async def autocomplete_badge_id(
    interaction: Interaction,
    current: str,
) -> list[app_commands.Choice[str]]:
    del interaction
    current_norm = current.strip().lower()

    choices: list[app_commands.Choice[str]] = []
    for badge in grantable_badges():
        searchable = f"{badge.id} {badge.label}".lower()
        if current_norm and current_norm not in searchable:
            continue
        choices.append(
            app_commands.Choice(name=badge_choice_label(badge), value=badge.id)
        )
        if len(choices) >= 25:
            break

    return choices
