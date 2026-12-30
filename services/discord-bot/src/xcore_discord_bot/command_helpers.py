"""Replies shared by the slash-command handlers."""

from __future__ import annotations

from collections.abc import Awaitable, Callable
from datetime import timedelta
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .dto import PlayerRecord, record_identifiers
from .i18n import DEFAULT, pick_interaction_locale, t
from .server_views import PaginatorView
from .utils.duration import parse_mute_duration

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


def reply_locale(bot: XCoreDiscordBot, interaction: Interaction) -> str:
    """The language to answer a command in: the user's /language choice, then Discord's.

    The case store keeps the choices and loads them at start-up while cases are enabled;
    without them the reply follows Discord's locale.
    """
    pref = bot.container.cases.store.cached_locale_pref(int(interaction.user.id))
    return pick_interaction_locale(pref, getattr(interaction, "locale", None))


async def claim_mutation(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    *,
    operation: str,
    scope: str,
    locale: str = DEFAULT,
) -> bool:
    claim_key = f"cmd:{operation}:{interaction.id}:{scope}"
    if await bot.bus.claim_idempotency(claim_key, ttl_seconds=600):
        return True
    await interaction.response.send_message(
        t(locale, "command-duplicate"), ephemeral=True
    )
    return False


async def get_player_or_reply(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    *,
    locale: str = DEFAULT,
) -> PlayerRecord | None:
    player = await bot.store.find_player_by_pid(player_id)
    if player is None:
        await interaction.response.send_message(
            t(locale, "command-player-not-found"), ephemeral=True
        )
    return player


async def require_player_uuid(
    interaction: Interaction, player: PlayerRecord, *, locale: str = DEFAULT
) -> str | None:
    uuid_value, _ip_value = record_identifiers(player)
    if uuid_value is None:
        await interaction.response.send_message(
            t(locale, "moderation-no-uuid"), ephemeral=True
        )
    return uuid_value


async def require_player_uuid_or_ip(
    interaction: Interaction, player: PlayerRecord, *, locale: str = DEFAULT
) -> tuple[str | None, str | None] | None:
    uuid_value, ip_value = record_identifiers(player)
    if uuid_value is None and ip_value is None:
        await interaction.response.send_message(
            t(locale, "moderation-no-identifiers"), ephemeral=True
        )
        return None
    return uuid_value, ip_value


async def parse_duration_or_reply(
    interaction: Interaction, period: str, *, locale: str = DEFAULT
) -> timedelta | None:
    try:
        return parse_mute_duration(period)
    except ValueError:
        await interaction.response.send_message(
            t(locale, "moderation-bad-duration"), ephemeral=True
        )
        return None


async def send_paginated(
    interaction: Interaction,
    fetch_page: Callable[[int], Awaitable[tuple[discord.Embed, bool]]],
    *,
    ephemeral: bool = False,
    allowed_mentions: discord.AllowedMentions | None = None,
    deferred: bool = False,
    menu: discord.ui.Select | None = None,
    locale: str = DEFAULT,
) -> None:
    """Send an embed with Prev/Next pagination buttons via an Interaction.

    ``menu`` goes under the buttons; ``fetch_page`` fills it for the page it returns.

    ``deferred``: the caller already deferred the response, so this sends a followup.
    """
    embed, has_next = await fetch_page(0)
    view = PaginatorView(
        page=0,
        has_prev=False,
        has_next=has_next,
        fetch_page=fetch_page,
        menu=menu,
        locale=locale,
    )
    extra = {} if allowed_mentions is None else {"allowed_mentions": allowed_mentions}
    if deferred:
        view.bot_message = await interaction.followup.send(
            embed=embed,
            view=view,
            ephemeral=ephemeral,
            wait=True,
            allowed_mentions=allowed_mentions or discord.utils.MISSING,
        )
        return
    await interaction.response.send_message(
        embed=embed, view=view, ephemeral=ephemeral, **extra
    )
    view.bot_message = await interaction.original_response()
