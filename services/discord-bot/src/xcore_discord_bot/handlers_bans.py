"""The list of bans, and lifting one: ``/bans``, ``/unban``, ``/unban-ip``, ``/pardon``."""

from __future__ import annotations

from dataclasses import replace
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .cases.cards import safe_text
from .command_helpers import (
    claim_mutation,
    get_player_or_reply,
    reply_locale,
    require_player_uuid,
    require_player_uuid_or_ip,
    send_paginated,
)
from .handlers_moderation import actor_of
from .i18n import t
from .moderation_logs import format_admin_value
from .moderation_text import expiry, staff_error_text
from .player_pids import is_assigned, or_none
from .presentation import build_moderation_reversal_embed
from .staff_actions import (
    BanNotFound,
    BanResult,
    StaffActionError,
    ban_list,
    perform_release_ban_ip,
    perform_unban,
)
from .utils.game_text import clean, code
from .utils.sanction_number import parse_sanction_number

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


def parse_ban_id(value: str) -> int | None:
    """``B-123``, ``b123`` or ``123`` to 123; anything else, ``#123`` included, to None."""
    return parse_sanction_number("B", value)


async def cmd_unban(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return

    identifiers = await require_player_uuid_or_ip(interaction, player, locale=locale)
    if identifiers is None:
        return
    uuid_value, ip_value = identifiers

    if not await claim_mutation(
        bot,
        interaction,
        operation="unban",
        scope=str(player_id),
        locale=locale,
    ):
        return

    ban = await bot.container.punishments.find_ban(uuid=uuid_value or "", ip=ip_value)
    try:
        if ban is None:
            raise BanNotFound("No active ban found")
        await perform_unban(
            bot,
            # Keep the command's player snapshot for its audit and reply.
            replace(ban, uuid=uuid_value, ip=ip_value),
            actor_of(interaction),
            player=player,
            request_id=str(interaction.id),
        )
    except BanNotFound as error:
        await interaction.response.send_message(
            staff_error_text(locale, error), ephemeral=True
        )
        return

    await interaction.response.send_message(
        embed=build_moderation_reversal_embed(
            kind="ban",
            subject_name=player.nickname,
            player_id=player_id,
            previous_actor=format_admin_value(
                admin_name=ban.admin_name, admin_discord_id=ban.admin_discord_id
            ),
            reason=clean(ban.reason),
            expires=expiry(locale, ban.expire_date),
            actor_name=interaction.user.display_name,
            locale=locale,
        )
    )


async def cmd_unban_ip(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    ban: str,
) -> None:
    """Lift only the IP of one ban: its UUID stays banned."""
    locale = reply_locale(bot, interaction)
    ban_id = parse_ban_id(ban)
    if ban_id is None:
        await interaction.response.send_message(
            t(locale, "moderation-bad-ban-number"), ephemeral=True
        )
        return
    if not await claim_mutation(
        bot, interaction, operation="unban-ip", scope=str(ban_id), locale=locale
    ):
        return
    try:
        result = await perform_release_ban_ip(
            bot, ban_id, actor_of(interaction), request_id=str(interaction.id)
        )
    except StaffActionError as error:
        await interaction.response.send_message(
            staff_error_text(locale, error), ephemeral=True
        )
        return
    await interaction.response.send_message(
        embed=_released_embed(result, ban_id, interaction.user.display_name, locale)
    )


def _released_embed(
    result: BanResult, ban_id: int, actor_name: str, locale: str
) -> discord.Embed:
    released = result.ban
    # A public reply: the UUID, the released IP and anything address-like stay hidden.
    secrets = (released.uuid or "", result.released_ip or "")

    def shown(value: object) -> str:
        text = safe_text(str(value or "").replace("`", ""), secrets=secrets)
        return text or t(locale, "stats-unknown")

    description = t(locale, "moderation-ip-released", player=shown(released.name))
    if not result.other_ban_ids:
        description += " " + t(locale, "moderation-ip-free")
    embed = discord.Embed(
        title=t(locale, "moderation-ip-released-title", ban=f"B-{ban_id}"),
        description=description,
        color=discord.Color.orange() if result.other_ban_ids else discord.Color.green(),
    )
    pid = or_none(released.pid)
    fields = [
        ("moderation-pid", str(pid) if pid is not None else "-"),
        (
            "moderation-ban-given-by",
            format_admin_value(
                admin_name=shown(released.admin_name),
                admin_discord_id=released.admin_discord_id,
            ),
        ),
        ("moderation-reason", shown(released.reason)),
        ("moderation-expires", expiry(locale, released.expire_date)),
        ("moderation-lifted-by", shown(actor_name)),
    ]
    if result.other_ban_ids:
        others = t(locale, "moderation-ip-held-by", bans=ban_list(result.other_ban_ids))
        fields.append(("moderation-ip-still-banned", others))
    for key, value in fields:
        embed.add_field(name=t(locale, key), value=value, inline=False)
    return embed


async def cmd_pardon(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return

    if not await claim_mutation(
        bot,
        interaction,
        operation="pardon",
        scope=str(player_id),
        locale=locale,
    ):
        return

    uuid_value = await require_player_uuid(interaction, player, locale=locale)
    if uuid_value is None:
        return

    await bot.container.moderation_bus.publish_pardon_player(uuid_value=uuid_value)
    await interaction.response.send_message(
        t(
            locale,
            "moderation-pardoned",
            player=code(player.nickname) or t(locale, "stats-unknown"),
        )
    )


async def cmd_bans(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    name_filter: str | None,
) -> None:
    page_size = 6
    locale = reply_locale(bot, interaction)
    total_bans = await bot.container.punishments.count_bans(name_filter=name_filter)
    total_pages = max(1, (total_bans + page_size - 1) // page_size)

    async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
        bans = await bot.container.punishments.list_bans(
            name_filter=name_filter, limit=page_size, page=page
        )
        embed = discord.Embed(
            title=t(locale, "bans-title"),
            description=None if bans else t(locale, "bans-none"),
            color=discord.Color.green() if bans else discord.Color.red(),
        )
        for ban in bans:
            lines = []
            if is_assigned(ban.pid):
                lines.append(t(locale, "bans-pid", pid=ban.pid or 0))
            admin = format_admin_value(
                admin_name=ban.admin_name, admin_discord_id=ban.admin_discord_id
            )
            lines.append(t(locale, "bans-admin", admin=admin))
            lines.append(t(locale, "bans-reason", reason=clean(ban.reason)))
            lines.append(
                t(locale, "bans-expires", until=expiry(locale, ban.expire_date))
            )
            embed.add_field(
                name=clean(ban.name) or t(locale, "stats-unknown"),
                value="\n".join(lines),
                inline=False,
            )
        footer = t(
            locale,
            "command-page-footer",
            page=page + 1,
            pages=total_pages,
            total=total_bans,
        )
        if name_filter:
            footer += " • " + t(locale, "bans-filter", name=name_filter)
        embed.set_footer(text=footer)
        return embed, len(bans) == page_size

    await send_paginated(interaction, fetch_page, locale=locale)
