"""Giving and taking back a warn: the commands and the report card go through here.

The game servers own warns (``WarnService`` in the plugin): one of them stores the warn, writes the
audit entry, applies the warn ladder and shows it to the player. The bot asks and reports back. The
log in the moderation channel comes from the ``moderation.warn.created`` event, so it is the same for
a warn given in game.
"""

from __future__ import annotations

from datetime import datetime
from typing import TYPE_CHECKING

import discord
from xcore_protocol.generated.moderation import (
    ModerationWarnResponseV1,
    ModerationWarnResponseV1Status,
    ModerationWarnRevokeResponseV1,
    ModerationWarnRevokeResponseV1Status,
)
from xcore_protocol.generated.shared import WarnEscalationV1

from .bus.transport import RpcFailed
from .dto import Actor, PlayerRecord
from .i18n import t
from .retry import TRANSIENT_EXCEPTIONS
from .rpc.mindustry_rpc import NoLiveServerError
from .staff_actions import MissingPlayerIdentifiers, StaffActionError

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

# What asking a game server can end in, apart from an answer; see ``failure_text``.
RPC_FAILURES = (NoLiveServerError, RpcFailed, *TRANSIENT_EXCEPTIONS)
REASON_LIMIT = 200


class PlayerUnknownToServer(StaffActionError):
    pass


async def perform_warn(
    bot: XCoreDiscordBot,
    player: PlayerRecord,
    reason: str,
    actor: Actor,
    *,
    request_id: str,
    case_number: int | None = None,
    case_action_token: str | None = None,
) -> ModerationWarnResponseV1:
    """Warn the player. ``request_id`` names the warn: asking again with it gives no second one."""
    if not player.uuid:
        raise MissingPlayerIdentifiers(
            "Cannot warn player: UUID is missing in player data."
        )
    response = await bot.container.warns_rpc.warn(
        target_uuid=player.uuid,
        actor=actor,
        reason=reason,
        request_id=request_id,
        case_number=case_number,
        case_action_token=case_action_token,
        timeout_ms=bot.settings.rpc_timeout_ms,
    )
    if response.status == ModerationWarnResponseV1Status.NOT_FOUND:
        raise PlayerUnknownToServer("The game servers do not know this player.")
    return response


async def revoke_warn(
    bot: XCoreDiscordBot, warn_id: int, actor: Actor
) -> ModerationWarnRevokeResponseV1 | None:
    """Take back an active warn; None when there is no active warn with this number."""
    response = await bot.container.warns_rpc.revoke(
        warn_id=warn_id, actor=actor, timeout_ms=bot.settings.rpc_timeout_ms
    )
    if response.status == ModerationWarnRevokeResponseV1Status.NOT_FOUND:
        return None
    return response


def failure_text(locale: str | None, error: Exception) -> str:
    """Why one of ``RPC_FAILURES`` happened. After silence the warn may still have been given."""
    if isinstance(error, NoLiveServerError):
        return t(locale, "warns-no-server")
    if isinstance(error, RpcFailed):
        return t(locale, "warns-failed", code=error.error_code)
    return t(locale, "warns-timeout")


def escalation_text(locale: str | None, escalation: WarnEscalationV1) -> str:
    """What the warn ladder did after the warn."""
    until = (
        discord.utils.format_dt(datetime.fromisoformat(escalation.expiresAt), "f")
        if escalation.expiresAt
        else t(locale, "warns-permanent")
    )
    return t(
        locale,
        f"warns-escalation-{escalation.outcome.value}",
        action=escalation.action.value,
        until=until,
    )
