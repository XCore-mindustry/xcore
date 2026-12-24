"""``/warn``, ``/unwarn`` and ``/warns``."""

from __future__ import annotations

import logging
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import get_player_or_reply, reply_locale
from .dto import Actor, WarnRecord
from .i18n import t
from .presentation import format_ban_expire_date
from .staff_actions import StaffActionError
from .utils.game_text import clean, code
from .utils.sanction_number import parse_sanction_number
from .warns import (
    RPC_FAILURES,
    escalation_text,
    failure_text,
    perform_warn,
    revoke_warn,
)

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)
_DESCRIPTION_LIMIT = 4096


async def cmd_warn(
    bot: XCoreDiscordBot, interaction: Interaction, player_id: int, reason: str
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return
    await interaction.response.defer(thinking=True)
    try:
        warn = await perform_warn(
            bot, player, reason, _actor(interaction), request_id=str(interaction.id)
        )
    except StaffActionError as error:
        await interaction.followup.send(str(error))
        return
    except RPC_FAILURES as error:
        logger.warning("Warn of #%s failed: %s", player_id, error)
        await interaction.followup.send(failure_text(locale, error))
        return
    lines = [
        t(
            locale,
            "warns-given",
            warn=f"W-{warn.warnId}",
            player=code(player.nickname, "Unknown"),
            active=warn.activeWarns or 0,
        )
    ]
    if warn.escalation is not None:
        lines.append(escalation_text(locale, warn.escalation))
    await interaction.followup.send("\n".join(lines))


async def cmd_unwarn(bot: XCoreDiscordBot, interaction: Interaction, warn: str) -> None:
    locale = reply_locale(bot, interaction)
    warn_id = parse_sanction_number("W", warn)
    if warn_id is None:
        await interaction.response.send_message(
            t(locale, "warns-invalid-number"), ephemeral=True
        )
        return
    await interaction.response.defer(thinking=True)
    try:
        revoked = await revoke_warn(bot, warn_id, _actor(interaction))
    except RPC_FAILURES as error:
        logger.warning("Taking back warn W-%s failed: %s", warn_id, error)
        await interaction.followup.send(failure_text(locale, error))
        return
    if revoked is None:
        await interaction.followup.send(
            t(locale, "warns-not-found", warn=f"W-{warn_id}")
        )
        return
    await interaction.followup.send(
        t(
            locale,
            "warns-revoked",
            warn=f"W-{warn_id}",
            player=code(revoked.target.playerName if revoked.target else "", "Unknown"),
            active=revoked.activeWarns or 0,
        )
    )


async def cmd_warns(
    bot: XCoreDiscordBot, interaction: Interaction, player_id: int
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return
    warns = await bot.container.warns.active(player.uuid) if player.uuid else []
    embed = discord.Embed(
        title=t(
            locale,
            "warns-list-title",
            player=clean(player.nickname, "Unknown"),
            count=len(warns),
        )[:256],
        description=_listing(warns, locale) or t(locale, "warns-list-empty"),
        color=discord.Color.gold(),
    )
    await interaction.response.send_message(embed=embed, ephemeral=True)


def _listing(warns: list[WarnRecord], locale: str) -> str:
    """The newest warns that fit, newest first."""
    lines: list[str] = []
    length = 0
    for warn in reversed(warns):
        line = t(
            locale,
            "warns-list-line",
            warn=f"W-{warn.warn_id}",
            reason=code(warn.reason),
            admin=clean(warn.admin_name),
            until=format_ban_expire_date(warn.expire_date),
        )
        length += len(line) + 1
        if length > _DESCRIPTION_LIMIT:
            break
        lines.append(line)
    return "\n".join(lines)


def _actor(interaction: Interaction) -> Actor:
    return Actor(str(interaction.user.id), interaction.user.display_name)
