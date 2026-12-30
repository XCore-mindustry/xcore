"""What was done to a player and what they did as staff: ``/audit`` and its buttons."""

from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .command_helpers import reply_locale, require_player_uuid, send_paginated
from .dto import PlayerRecord
from .i18n import t
from .presentation import format_epoch_millis
from .utils.game_text import clean, code

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

PAGE_SIZE = 6


def _summarize_audit_reason(reason: str | None, locale: str) -> str:
    normalized = code(reason) or t(locale, "moderation-no-reason")
    return normalized if len(normalized) <= 80 else normalized[:77] + "..."


def _format_audit_entry_name(action: str, occurred_at: object, locale: str) -> str:
    when = (
        format_epoch_millis(occurred_at)
        if isinstance(occurred_at, (int, float))
        else str(occurred_at or t(locale, "audit-unknown-time"))
    )
    return f"{action} • {when}"


async def cmd_stats_audit(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    player: PlayerRecord,
    mode: str = "target",
) -> None:
    locale = reply_locale(bot, interaction)
    unknown = t(locale, "stats-unknown")
    nickname = player.nickname or unknown
    if mode == "actor":
        actor_discord_id = str(player.discord_id or "").strip() or None
        actor_id = nickname
        total_entries = await bot.container.audit.count_audit_for_actor(
            actor_id=actor_id,
            actor_discord_id=actor_discord_id,
        )
    else:
        found = await require_player_uuid(interaction, player, locale=locale)
        if found is None:
            return
        uuid_value: str = found
        total_entries = await bot.container.audit.count_audit_for_player(
            uuid=uuid_value
        )
    total_pages = max(1, (total_entries + PAGE_SIZE - 1) // PAGE_SIZE)

    async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
        if mode == "actor":
            rows = await bot.container.audit.list_audit_for_actor(
                actor_id=actor_id,
                actor_discord_id=actor_discord_id,
                limit=PAGE_SIZE,
                page=page,
            )
        else:
            rows = await bot.container.audit.list_audit_for_player(
                uuid=uuid_value, limit=PAGE_SIZE, page=page
            )
        embed = discord.Embed(
            title=t(locale, f"audit-title-{mode}", player=clean(nickname) or unknown),
            description=None if rows else t(locale, f"audit-none-{mode}"),
            color=discord.Color.orange() if rows else discord.Color.red(),
        )
        for row in rows:
            counterpart = code(row.target_name if mode == "actor" else row.actor_name)
            embed.add_field(
                name=_format_audit_entry_name(row.action, row.occurred_at, locale),
                value=t(
                    locale,
                    f"audit-entry-{mode}",
                    name=counterpart or unknown,
                    reason=_summarize_audit_reason(row.reason, locale),
                    id=row.audit_id,
                ),
                inline=False,
            )
        embed.set_footer(
            text=t(
                locale,
                "command-page-footer",
                page=page + 1,
                pages=total_pages,
                total=total_entries,
            )
        )
        return embed, len(rows) == PAGE_SIZE

    await send_paginated(interaction, fetch_page, ephemeral=True, locale=locale)
