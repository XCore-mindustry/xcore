"""The embeds posted to the ban, mute and kick log channels.

Warns share the mute channel, staff kicks the vote-kick channel.
"""

from __future__ import annotations

import logging
from collections.abc import Awaitable
from datetime import datetime
from typing import TYPE_CHECKING

import discord
from discord.abc import Messageable
from xcore_protocol.generated.moderation import ModerationWarnCreatedV1
from xcore_protocol.generated.shared import (
    VoteKickParticipantV1,
    WarnEscalationV1,
    WarnEscalationV1Outcome,
)

from .cases.cards import case_secrets, safe_text
from .dto import record_identifiers
from .player_pids import is_assigned, or_none
from .presentation import format_ban_expire_date
from .sanction_log_view import SanctionRef, sanction_view
from .utils.game_text import clean
from .utils.mindustry_colors import strip_mindustry_colors
from .utils.time import utc

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)
_EMBED_FIELD_VALUE_LIMIT = 1024


def _split_embed_field_chunks(
    items: list[str], *, limit: int = _EMBED_FIELD_VALUE_LIMIT, separator: str = ", "
) -> list[str]:
    chunks: list[str] = []
    current = ""

    for item in items:
        joiner = separator if current else ""
        candidate = f"{current}{joiner}{item}"
        if len(candidate) <= limit:
            current = candidate
            continue

        if current:
            chunks.append(current)
            current = item
            continue

        chunks.append(item[:limit])

    if current:
        chunks.append(current)

    return chunks


def add_embed_section(
    embed: discord.Embed, *, name: str, items: list[str], separator: str = ", "
) -> None:
    for index, chunk in enumerate(
        _split_embed_field_chunks(items, separator=separator), start=1
    ):
        field_name = name if index == 1 else f"{name} (cont. {index})"
        embed.add_field(name=field_name, value=chunk, inline=False)


def format_vote_kick_party_value(*, name: str, pid: int | None) -> str:
    safe_name = str(name).strip() or "Unknown"
    return f"{safe_name} (pid={pid})" if is_assigned(pid) else safe_name


def _format_vote_kick_participant(item: VoteKickParticipantV1) -> str:
    name = (
        strip_mindustry_colors(str(item.playerName).replace("`", "")).strip()
        or "Unknown"
    )
    segments = [f"`{name}`"]
    if item.playerPid is not None and item.playerPid > 0:
        segments.append(f"pid={item.playerPid}")
    discord_id = str(item.discordId or "").strip()
    if discord_id:
        segments.append(f"<@{discord_id}>")
    return (
        f"{segments[0]} ({', '.join(segments[1:])})"
        if len(segments) > 1
        else segments[0]
    )


async def _case_log_secrets(
    bot, number: int, supplied: tuple[str, ...], actor_id: str | None
) -> tuple[str, ...]:
    service = bot.container.cases
    case = await service.get(number)
    secrets = [*supplied, *case_secrets(case)]
    if service.player_store is not None:
        for uuid in case_secrets(case):
            player = await service.player_store.find_player_by_uuid(uuid)
            if player is not None and player.ip:
                secrets.append(player.ip)
        if actor_id:
            for player in await service.player_store.find_players_by_discord_id(
                actor_id
            ):
                secrets.extend((player.uuid or "", player.ip or ""))
    return tuple(secrets)


async def _log_texts(
    bot: XCoreDiscordBot,
    *,
    name: str,
    admin_name: str,
    admin_discord_id: str | None,
    reason: str,
    case_number: int | None,
    privacy_secrets: tuple[str, ...],
) -> tuple[str, str, str]:
    """The violator, admin and reason of a ban, mute or warn log, with a case's secrets masked."""
    if case_number is None:
        safe_name = (
            strip_mindustry_colors(str(name).replace("`", "")).strip() or "Unknown"
        )
        safe_admin_name = (
            strip_mindustry_colors(str(admin_name).replace("`", "")).strip()
            or "Unknown"
        )
        safe_reason = strip_mindustry_colors(str(reason).replace("`", "")).strip()
    else:
        secrets = await _case_log_secrets(
            bot, case_number, privacy_secrets, admin_discord_id
        )
        safe_name = safe_text(name.replace("`", ""), secrets=secrets) or "Unknown"
        safe_admin_name = (
            safe_text(admin_name.replace("`", ""), secrets=secrets) or "Unknown"
        )
        safe_reason = safe_text(reason.replace("`", ""), secrets=secrets)
    admin_value = format_admin_value(
        admin_name=safe_admin_name, admin_discord_id=admin_discord_id
    )
    return safe_name, admin_value, safe_reason or "No reason provided"


def expiry_text(expire: object) -> str:
    if expire is None:
        return "Permanent"
    return format_ban_expire_date(expire)


async def announce(log: Awaitable[object]) -> None:
    """Posts the log of an action that is saved and audited already: it only informs, so
    its failure may not turn the action into a failed one."""
    try:
        await log
    except Exception:
        logger.exception("A moderation log was not sent")


async def _send_log(
    bot: XCoreDiscordBot,
    channel: Messageable,
    embed: discord.Embed,
    sanction: SanctionRef | None,
) -> None:
    """With the buttons that act on ``sanction``; without a number or a player there is
    nothing they could find."""
    view = (
        sanction_view(sanction, bot.settings.cases_staff_locale)
        if sanction is not None
        else None
    )
    if view is None:
        await channel.send(embed=embed)
    else:
        await channel.send(embed=embed, view=view)


async def post_ban_log(
    bot: XCoreDiscordBot,
    *,
    pid: int | None,
    name: str,
    admin_name: str,
    admin_discord_id: str | None,
    reason: str,
    expire: datetime | None,
    ban_id: int | None = None,
    case_number: int | None = None,
    title: str = "Ban Issued",
    privacy_secrets: tuple[str, ...] = (),
) -> bool:
    """Return whether a log was sent; legacy command callers may ignore the receipt."""
    bans_channel_id = bot.settings.discord_bans_channel_id
    if not bans_channel_id:
        return False

    channel = await bot.resolve_channel(bans_channel_id, context="ban logs")
    if channel is None:
        return False

    # Old protocol events provide only a pid. New consumers can pass ban_id directly.
    if ban_id is None and is_assigned(pid):
        player = await bot.store.find_player_by_pid(pid)
        if player is not None:
            uuid_value, ip_value = record_identifiers(player)
            if uuid_value is not None or ip_value is not None:
                ban = await bot.container.punishments.ensure_ban_id(
                    uuid=uuid_value or "", ip=ip_value
                )
                if ban is not None:
                    ban_id = ban.ban_id
                    if case_number is None:
                        case_number = ban.case_number

    safe_name, admin_value, safe_reason = await _log_texts(
        bot,
        name=name,
        admin_name=admin_name,
        admin_discord_id=admin_discord_id,
        reason=reason,
        case_number=case_number,
        privacy_secrets=privacy_secrets,
    )

    safe_pid = or_none(pid)
    violator_value = (
        f"{safe_name} (pid={safe_pid})" if safe_pid is not None else safe_name
    )
    unban_value = expiry_text(expire)

    embed = discord.Embed(title=title, color=discord.Color.red())
    if ban_id is not None:
        embed.add_field(name="Ban", value=f"B-{ban_id}", inline=False)
    if case_number is not None:
        embed.add_field(name="Case", value=f"#{case_number}", inline=False)
    embed.add_field(name="Violator", value=violator_value, inline=False)
    embed.add_field(name="Admin", value=admin_value, inline=False)
    embed.add_field(name="Reason", value=safe_reason, inline=False)
    embed.add_field(name="Expires", value=unban_value, inline=False)
    sanction = SanctionRef("ban", safe_pid, ban_id) if ban_id is not None else None
    await _send_log(bot, channel, embed, sanction)
    return True


async def post_mute_log(
    bot: XCoreDiscordBot,
    *,
    pid: int | None,
    name: str,
    admin_name: str,
    admin_discord_id: str | None,
    reason: str,
    expire: datetime,
    case_number: int | None = None,
    privacy_secrets: tuple[str, ...] = (),
    title: str = "Mute Issued",
) -> None:
    mutes_channel_id = bot.settings.discord_mutes_channel_id
    if not mutes_channel_id:
        return

    channel = await bot.resolve_channel(mutes_channel_id, context="mute logs")
    if channel is None:
        return

    safe_name, admin_value, safe_reason = await _log_texts(
        bot,
        name=name,
        admin_name=admin_name,
        admin_discord_id=admin_discord_id,
        reason=reason,
        case_number=case_number,
        privacy_secrets=privacy_secrets,
    )

    safe_pid = or_none(pid)
    violator_value = (
        f"{safe_name} (pid={safe_pid})" if safe_pid is not None else safe_name
    )
    unmute_value = expiry_text(expire)

    embed = discord.Embed(title=title, color=discord.Color.orange())
    if case_number is not None:
        embed.add_field(name="Case", value=f"#{case_number}", inline=False)
    embed.add_field(name="Violator", value=violator_value, inline=False)
    embed.add_field(name="Admin", value=admin_value, inline=False)
    embed.add_field(name="Reason", value=safe_reason, inline=False)
    embed.add_field(name="Expires", value=unmute_value, inline=False)
    sanction = (
        SanctionRef("mute", safe_pid, int(utc(expire).timestamp()))
        if safe_pid is not None
        else None
    )
    await _send_log(bot, channel, embed, sanction)


def _escalation_text(escalation: WarnEscalationV1) -> str:
    action = escalation.action.value.capitalize()
    if escalation.outcome == WarnEscalationV1Outcome.FAILED:
        return f"{action} failed: give it by hand"
    until = expiry_text(
        datetime.fromisoformat(escalation.expiresAt) if escalation.expiresAt else None
    )
    if escalation.outcome == WarnEscalationV1Outcome.KEPT:
        return f"{action} not needed: one is in force ({until})"
    return f"{action}: {until}"


async def post_warn_log(bot: XCoreDiscordBot, event: ModerationWarnCreatedV1) -> None:
    """The log of a warn, wherever it was given: every warn arrives as this event."""
    channel_id = bot.settings.discord_mutes_channel_id
    if not channel_id:
        return
    channel = await bot.resolve_channel(channel_id, context="warn logs")
    if channel is None:
        return

    name, admin, reason = await _log_texts(
        bot,
        name=event.target.playerName,
        admin_name=event.actor.actorName,
        admin_discord_id=event.actor.actorDiscordId,
        reason=event.reason,
        case_number=event.caseNumber,
        privacy_secrets=(event.target.playerUuid,),
    )
    pid = or_none(event.target.playerPid)
    expires = event.expiration.expiresAt
    fields = [
        ("Warn", f"W-{event.warnId}"),
        ("Case", f"#{event.caseNumber}" if event.caseNumber is not None else None),
        ("Violator", name if pid is None else f"{name} (pid={pid})"),
        ("Admin", admin),
        ("Reason", reason),
        ("Expires", expiry_text(datetime.fromisoformat(expires) if expires else None)),
        ("Active warns", str(event.activeWarns)),
        ("Automatic", _escalation_text(event.escalation) if event.escalation else None),
    ]
    embed = discord.Embed(title="Warn Issued", color=discord.Color.gold())
    for label, value in fields:
        if value is not None:
            embed.add_field(name=label, value=value, inline=False)
    await channel.send(embed=embed)


async def post_vote_kick_log(
    bot: XCoreDiscordBot,
    *,
    target_name: str,
    target_pid: int | None,
    starter_name: str,
    starter_pid: int | None,
    starter_discord_id: str | None,
    reason: str,
    votes_for: list[VoteKickParticipantV1],
    votes_against: list[VoteKickParticipantV1],
    rolled_back: int | None = None,
) -> None:
    votekicks_channel_id = bot.settings.discord_votekicks_channel_id
    if not votekicks_channel_id:
        return

    channel = await bot.resolve_channel(votekicks_channel_id, context="vote-kick logs")
    if channel is None:
        return

    safe_target_name = (
        strip_mindustry_colors(str(target_name).replace("`", "")).strip() or "Unknown"
    )
    safe_starter_name = (
        strip_mindustry_colors(str(starter_name).replace("`", "")).strip() or "Unknown"
    )
    safe_reason = strip_mindustry_colors(str(reason).replace("`", "")).strip()
    if not safe_reason:
        safe_reason = "No reason provided"

    target_value = format_vote_kick_party_value(
        name=safe_target_name,
        pid=target_pid,
    )
    starter_value = format_vote_kick_party_value(
        name=safe_starter_name,
        pid=starter_pid,
    )
    starter_mention = str(starter_discord_id or "").strip()
    if starter_mention:
        starter_value = f"{starter_value} (<@{starter_mention}>)"

    embed = discord.Embed(title="Vote-kick Passed", color=discord.Color.blurple())
    embed.add_field(name="Target", value=target_value, inline=False)
    embed.add_field(name="Initiator", value=starter_value, inline=False)
    embed.add_field(name="Reason", value=safe_reason, inline=False)
    if rolled_back is not None:
        embed.add_field(name="Rolled back", value=f"{rolled_back} blocks", inline=False)

    yes_items = [_format_vote_kick_participant(item) for item in votes_for]
    no_items = [_format_vote_kick_participant(item) for item in votes_against]

    if yes_items:
        add_embed_section(
            embed,
            name=f"For ({len(yes_items)})",
            items=yes_items,
            separator="\n",
        )
    else:
        embed.add_field(name="For (0)", value="None", inline=False)

    if no_items:
        add_embed_section(
            embed,
            name=f"Against ({len(no_items)})",
            items=no_items,
            separator="\n",
        )
    else:
        embed.add_field(name="Against (0)", value="None", inline=False)

    await channel.send(embed=embed)


async def post_kick_log(
    bot: XCoreDiscordBot,
    *,
    target_name: str,
    target_pid: int | None,
    admin_name: str,
    admin_discord_id: str | None,
    server: str | None,
) -> None:
    """A kick a staff member gave from the game's player list."""
    channel_id = bot.settings.discord_votekicks_channel_id
    if not channel_id:
        return
    channel = await bot.resolve_channel(channel_id, context="kick logs")
    if channel is None:
        return

    safe_target_name = (
        strip_mindustry_colors(str(target_name).replace("`", "")).strip() or "Unknown"
    )
    embed = discord.Embed(title="Player Kicked", color=discord.Color.orange())
    embed.add_field(
        name="Target",
        value=format_vote_kick_party_value(name=safe_target_name, pid=target_pid),
        inline=False,
    )
    embed.add_field(
        name="Admin",
        value=format_admin_value(
            admin_name=admin_name, admin_discord_id=admin_discord_id
        ),
        inline=False,
    )
    if server:
        embed.add_field(name="Server", value=clean(server, "Unknown"), inline=False)
    await channel.send(embed=embed)


def format_admin_value(*, admin_name: str, admin_discord_id: str | None) -> str:
    """An admin as the logs show them; one who acted in game is recorded under a coloured name."""
    discord_id = str(admin_discord_id or "").strip()
    name = clean(admin_name, "Unknown")
    return f"{name} (<@{discord_id}>)" if discord_id else name
