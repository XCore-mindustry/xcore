from __future__ import annotations

import logging
import re
from collections.abc import Awaitable
from typing import TYPE_CHECKING, TypeVar

import discord
from discord import Interaction

from .access import Permission
from .command_helpers import get_player_or_reply, reply_locale
from .dto import PlayerRecord
from .game_stats import GameStats
from .i18n import t
from .player_actions import PlayerActionsView
from .rating_store import Placing
from .stats_embed import StaffNotes, StatsView, build_stats_embed

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


logger = logging.getLogger(__name__)

T = TypeVar("T")


async def _loaded(awaitable: Awaitable[T], what: str, player: PlayerRecord) -> T | None:
    """A section of the stats, or ``None`` when it cannot be read: the rest still opens."""
    try:
        return await awaitable
    except Exception:  # the rest of the stats still opens
        logger.exception("Cannot load %s for player #%s", what, player.pid)
        return None


async def _staff_notes(bot: XCoreDiscordBot, player: PlayerRecord) -> StaffNotes:
    if not player.uuid:
        return StaffNotes()
    try:
        return StaffNotes(
            ban=await bot.container.punishments.find_ban(
                uuid=player.uuid, ip=player.ip
            ),
            mute=await bot.container.punishments.find_mute(uuid=player.uuid),
            active_warns=len(await bot.container.warns.active(player.uuid)),
        )
    except Exception:  # the rest of the stats still opens
        logger.exception("Cannot load punishments for player #%s", player.pid)
        return StaffNotes(loaded=False)


def _avatar_url(
    interaction: Interaction, player: PlayerRecord, member: object | None
) -> str | None:
    """The avatar of the Discord account the player is linked to, when it is at hand."""
    discord_id = str(player.discord_id or "").strip()
    if not discord_id.isdigit():
        return None
    if member is None or getattr(member, "id", None) != int(discord_id):
        guild = getattr(interaction, "guild", None)
        member = guild.get_member(int(discord_id)) if guild is not None else None
    avatar = getattr(member, "display_avatar", None)
    return str(avatar.url) if avatar is not None else None


async def linked_accounts(
    bot: XCoreDiscordBot, interaction: Interaction, member: object, locale: str
) -> list[PlayerRecord] | None:
    """The game accounts of a Discord user, most played first; replies when there are none."""
    players = await bot.store.find_players_by_discord_id(str(getattr(member, "id", "")))
    if players:
        return sorted(players, key=lambda row: row.total_play_time, reverse=True)
    own = getattr(member, "id", None) == interaction.user.id
    await interaction.response.send_message(
        t(locale, "stats-no-linked-account" if own else "stats-user-not-linked"),
        ephemeral=True,
    )
    return None


async def _stats_player(
    bot: XCoreDiscordBot, interaction: Interaction, reference: str | int, locale: str
) -> PlayerRecord | None:
    text = str(reference).strip()
    pid = text.removeprefix("#")
    if re.fullmatch(r"-?\d+", pid):
        return await get_player_or_reply(bot, interaction, int(pid), locale=locale)
    username = text.removeprefix("@").strip()
    if username:
        player = await bot.store.find_player_by_username(username)
        if player is not None:
            return player
    await interaction.response.send_message(
        t(locale, "stats-player-not-found"), ephemeral=True
    )
    return None


async def cmd_stats(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: str | int | None = None,
    user: discord.abc.User | None = None,
) -> None:
    locale = reply_locale(bot, interaction)
    access = bot.settings.access
    is_admin_viewer = access.allows(interaction.user, Permission.PLAYERS_PRIVATE_INFO)
    # The staff buttons each check their own permission; show the row to anyone with one.
    shows_actions = access.allows(
        interaction.user,
        Permission.MODERATION_BAN,
        Permission.MODERATION_MUTE,
        Permission.MODERATION_AUDIT,
    )

    member: discord.abc.User | None = None
    other_accounts: list[PlayerRecord] = []
    if player_id is not None:
        player = await _stats_player(bot, interaction, player_id, locale)
        if player is None:
            return
    else:
        member = user or interaction.user
        if member.id != interaction.user.id and not is_admin_viewer:
            await interaction.response.send_message(
                t(locale, "stats-lookup-by-user-admin-only"), ephemeral=True
            )
            return
        accounts = await linked_accounts(bot, interaction, member, locale)
        if accounts is None:
            return
        player, other_accounts = accounts[0], accounts[1:]

    show_discord = is_admin_viewer or str(player.discord_id or "") == str(
        interaction.user.id
    )
    uuid = player.uuid or ""
    embed = build_stats_embed(
        StatsView(
            player=player,
            placings=(
                await _loaded(_placings(bot, uuid), "season ratings", player)
                if uuid
                else []
            ),
            games=await _loaded(_game_stats(bot, uuid), "game stats", player),
            staff=await _staff_notes(bot, player) if is_admin_viewer else None,
            show_discord=show_discord,
            avatar_url=_avatar_url(interaction, player, member),
            other_accounts=other_accounts,
            locale=locale,
        )
    )

    if not shows_actions:
        await interaction.response.send_message(embed=embed, ephemeral=show_discord)
        return

    view = PlayerActionsView(bot, player, locale)
    await interaction.response.send_message(embed=embed, view=view, ephemeral=True)
    view.message = await interaction.original_response()


# The container is reached inside the coroutine, so a bot without one is a failed load too.
async def _placings(bot: XCoreDiscordBot, uuid: str) -> list[Placing]:
    return await bot.container.ratings.placings(uuid)


async def _game_stats(bot: XCoreDiscordBot, uuid: str) -> GameStats:
    return await bot.container.game_stats.overview(uuid)
