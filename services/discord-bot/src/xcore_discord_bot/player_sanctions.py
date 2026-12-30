"""What a player was punished for, as the ban question and ``/player`` show it."""

from __future__ import annotations

import logging
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from typing import TYPE_CHECKING, Any

import discord

from .cases.flows._history import audit_entry, audit_line, history_rows
from .dto import BanRecord, MuteRecord, PlayerRecord
from .i18n import t
from .player_pids import is_assigned
from .stats_embed import player_name, punishment_text
from .utils.game_text import code

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)
FIELD_LIMIT = 1024


@dataclass(frozen=True, slots=True)
class Sanctions:
    ban: BanRecord | None = None
    mute: MuteRecord | None = None
    active_warns: int = 0
    # How many bans, mutes, kicks and warns there were, and the newest of them.
    counts: dict[str, int] = field(
        default_factory=lambda: {"bans": 0, "mutes": 0, "kicks": 0, "warns": 0}
    )
    last: tuple[dict[str, Any], ...] = ()


async def load_sanctions(
    bot: XCoreDiscordBot, player: PlayerRecord, *, last: int = 3
) -> Sanctions | None:
    """``None`` when they cannot be read: whoever asked still gets the rest."""
    if not player.uuid:
        return Sanctions()
    try:
        counts, rows = await history_rows(bot, {"target.uuid": player.uuid}, last)
        secrets = tuple(filter(None, (player.uuid, player.ip)))
        return Sanctions(
            ban=await bot.container.punishments.find_ban(
                uuid=player.uuid, ip=player.ip
            ),
            mute=await bot.container.punishments.find_mute(uuid=player.uuid),
            active_warns=len(await bot.container.warns.active(player.uuid)),
            counts=counts,
            last=tuple(audit_entry(row, secrets) for row in rows),
        )
    except Exception:  # informs only: the action it sits next to must still work
        logger.exception("Cannot load the sanctions of player #%s", player.pid)
        return None


def in_force_text(sanctions: Sanctions, locale: str) -> str:
    return "\n".join(
        (
            t(locale, "stats-ban", state=punishment_text(sanctions.ban, locale)),
            t(locale, "stats-mute", state=punishment_text(sanctions.mute, locale)),
            t(locale, "stats-warns", count=sanctions.active_warns),
        )
    )


def past_text(sanctions: Sanctions, locale: str) -> str:
    if not any(sanctions.counts.values()):
        return t(locale, "moderation-no-history")
    lines = [t(locale, "cases-sanctions-counts", **sanctions.counts)]
    lines += [audit_line(entry, actor=True) for entry in sanctions.last]
    return "\n".join(lines)


def add_sanction_fields(
    embed: discord.Embed, sanctions: Sanctions | None, locale: str, *, history: bool
) -> None:
    """``history``: whether the reader may see the audit log, as ``/audit`` asks."""
    if sanctions is None:
        embed.add_field(
            name=t(locale, "moderation-in-force"),
            value=t(locale, "stats-unavailable"),
            inline=False,
        )
        return
    fields = [("moderation-in-force", in_force_text(sanctions, locale))]
    if history:
        fields.append(("moderation-history", past_text(sanctions, locale)))
    for key, text in fields:
        embed.add_field(name=t(locale, key), value=text[:FIELD_LIMIT], inline=False)


def ban_card(
    player: PlayerRecord,
    *,
    period: str,
    duration: timedelta | None,
    now: datetime,
    reason: str,
    sanctions: Sanctions | None,
    locale: str,
    history: bool,
) -> discord.Embed:
    """What the moderator is about to do and to whom, before the ban is given."""
    embed = discord.Embed(
        title=t(locale, "moderation-ban-title", player=player_name(player, locale))[
            :256
        ],
        color=discord.Color.red(),
    )
    embed.add_field(
        name=t(locale, "moderation-pid"),
        value=f"`#{player.pid}`"
        if is_assigned(player.pid)
        else t(locale, "stats-no-id"),
    )
    if duration is None:
        length = t(locale, "moderation-permanent")
    else:
        until = discord.utils.format_dt(now + duration, "f")
        length = f"`{code(period)}` → {until}"
    embed.add_field(name=t(locale, "moderation-duration"), value=length)
    embed.add_field(
        name=t(locale, "moderation-reason"),
        value=f"`{code(reason)[: FIELD_LIMIT - 2]}`",
        inline=False,
    )
    add_sanction_fields(embed, sanctions, locale, history=history)
    return embed
