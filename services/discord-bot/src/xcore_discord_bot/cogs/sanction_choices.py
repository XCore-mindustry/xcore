"""What Discord suggests while a ban, a mute or a warn is typed."""

from __future__ import annotations

from collections.abc import Sequence
from typing import TYPE_CHECKING, cast

from discord import Interaction, app_commands

from ..access import Permission
from ..command_helpers import reply_locale
from ..dto import BanRecord, MuteRecord
from ..i18n import t
from ..player_pids import is_assigned
from ..sanction_reasons import PRESETS, reason_label
from ..utils.duration import PERMANENT
from ..utils.game_text import plain
from .autocomplete import autocomplete_player_id

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot

PERIODS = ("10m", "30m", "1h", "6h", "1d", "3d", "1w", "2w", "30d", "90d", "1y")


async def autocomplete_period(
    interaction: Interaction, current: str
) -> list[app_commands.Choice[str]]:
    return _periods(interaction, PERIODS, current)


async def autocomplete_ban_period(
    interaction: Interaction, current: str
) -> list[app_commands.Choice[str]]:
    return _periods(interaction, (*PERIODS, PERMANENT), current)


def _periods(
    interaction: Interaction, periods: Sequence[str], current: str
) -> list[app_commands.Choice[str]]:
    locale = reply_locale(cast("XCoreDiscordBot", interaction.client), interaction)
    typed = current.strip().lower()
    choices = [
        app_commands.Choice(
            name=f"{period} - {t(locale, f'moderation-period-{period}')}", value=period
        )
        for period in periods
    ]
    return [choice for choice in choices if typed in choice.name.lower()]


async def autocomplete_reason(
    interaction: Interaction, current: str
) -> list[app_commands.Choice[str]]:
    """The ready reasons; anything else can still be typed."""
    locale = reply_locale(cast("XCoreDiscordBot", interaction.client), interaction)
    typed = current.strip().lower()
    labels = [reason_label(preset, locale) for preset in PRESETS]
    return [
        app_commands.Choice(name=label, value=label)
        for label in labels
        if typed in label.lower()
    ]


async def autocomplete_banned(
    interaction: Interaction, current: str
) -> list[app_commands.Choice[int]]:
    """The newest bans in force while nothing is typed, then any player."""
    bot = cast("XCoreDiscordBot", interaction.client)
    if current.strip():
        return await autocomplete_player_id(interaction, current)
    # Discord asks for suggestions without checking who may run the command.
    if not bot.settings.access.allows(interaction.user, Permission.MODERATION_UNBAN):
        return []
    return _targets(
        await bot.container.punishments.recent_bans(now=bot.store.now_utc(), limit=25)
    )


async def autocomplete_muted(
    interaction: Interaction, current: str
) -> list[app_commands.Choice[int]]:
    """The mutes in force while nothing is typed, then any player."""
    bot = cast("XCoreDiscordBot", interaction.client)
    if current.strip():
        return await autocomplete_player_id(interaction, current)
    if not bot.settings.access.allows(interaction.user, Permission.MODERATION_UNMUTE):
        return []
    return _targets(
        await bot.container.punishments.recent_mutes(now=bot.store.now_utc(), limit=25)
    )


def _targets(
    records: Sequence[BanRecord | MuteRecord],
) -> list[app_commands.Choice[int]]:
    # Two bans of one player are one suggestion.
    targets = {
        record.pid: plain(record.name, "Unknown")[:60]
        for record in reversed(records)
        if record.pid is not None and is_assigned(record.pid)
    }
    return [
        app_commands.Choice(name=f"{name} (#{pid})", value=pid)
        for pid, name in reversed(targets.items())
    ]
