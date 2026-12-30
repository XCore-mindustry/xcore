"""Moving the end of a ban or mute that is in force, earlier or later."""

from __future__ import annotations

from datetime import datetime
from typing import TYPE_CHECKING

from .dto import Actor, BanRecord, MuteRecord
from .moderation_logs import announce, post_ban_log, post_mute_log
from .staff_actions import (
    BanNotFound,
    MuteNotFound,
    append_audit,
    perform_shorten_ban,
    perform_shorten_mute,
)
from .utils.time import utc

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


def is_shorter(current: object, new_expiry: datetime | None) -> bool:
    """Whether ``new_expiry`` ends a sanction earlier; ``None`` is a permanent one."""
    if new_expiry is None:
        return False
    return not isinstance(current, datetime) or utc(new_expiry) < utc(current)


async def change_ban_term(
    bot: XCoreDiscordBot,
    ban: BanRecord,
    new_expiry: datetime | None,
    actor: Actor,
    *,
    request_id: str | None = None,
) -> None:
    """Move the end of exactly ``ban``; ``BanNotFound`` if it changed since it was read."""
    if ban.ban_id is None:
        raise BanNotFound("No active ban found")

    if new_expiry is not None and is_shorter(ban.expire_date, new_expiry):

        async def unchanged(current: BanRecord) -> None:
            if current.expire_date != ban.expire_date:
                raise BanNotFound("No active ban found")

        await perform_shorten_ban(
            bot, ban.ban_id, new_expiry, actor, request_id=request_id, check=unchanged
        )
        return
    if not await bot.container.punishments.move_ban_expiry(
        ban_id=ban.ban_id, expire_date=ban.expire_date, new_expiry=new_expiry
    ):
        raise BanNotFound("No active ban found")
    await append_audit(
        bot,
        action="NOTE",
        player=ban,
        reason=ban.reason,
        actor=actor,
        duration=None if new_expiry is None else new_expiry - bot.store.now_utc(),
        expires_at=new_expiry,
        request_id=request_id,
        extra={"ban_id": str(ban.ban_id), "kind": "ban_extended"},
    )
    await announce(
        post_ban_log(
            bot,
            pid=ban.pid,
            name=ban.name,
            admin_name=actor.name,
            admin_discord_id=actor.discord_id,
            reason=ban.reason,
            expire=new_expiry,
            ban_id=ban.ban_id,
            title="Ban Extended",
        )
    )


async def change_mute_term(
    bot: XCoreDiscordBot,
    mute: MuteRecord,
    new_expiry: datetime,
    actor: Actor,
    *,
    request_id: str | None = None,
) -> None:
    """Move the end of exactly ``mute``; ``MuteNotFound`` if it changed since it was read."""
    if is_shorter(mute.expire_date, new_expiry):
        await perform_shorten_mute(bot, mute, new_expiry, actor)
        return
    if (
        not mute.uuid
        or not isinstance(mute.expire_date, datetime)
        or not await bot.container.punishments.update_mute_expiry(
            uuid=mute.uuid, expire_date=mute.expire_date, new_expiry=new_expiry
        )
    ):
        raise MuteNotFound("No active mute found")
    await append_audit(
        bot,
        action="NOTE",
        player=mute,
        reason=mute.reason,
        actor=actor,
        duration=new_expiry - bot.store.now_utc(),
        expires_at=new_expiry,
        request_id=request_id,
        extra={"kind": "mute_extended"},
    )
    await announce(
        post_mute_log(
            bot,
            pid=mute.pid,
            name=mute.name,
            admin_name=actor.name,
            admin_discord_id=actor.discord_id,
            reason=mute.reason,
            expire=new_expiry,
            title="Mute Extended",
        )
    )
