"""Asking the game servers to give a warn or take one back."""

from __future__ import annotations

import uuid

from xcore_protocol.generated.moderation import (
    ModerationWarnRequestV1,
    ModerationWarnResponseV1,
    ModerationWarnRevokeRequestV1,
    ModerationWarnRevokeResponseV1,
)
from xcore_protocol.generated.shared import ActorRefV1, ActorRefV1ActorType

from ..bus.warns import WarnsBus
from ..dto import Actor
from .mindustry_rpc import MindustryRpcClient


class WarnsRpc:
    """Every server shares the warns, so any live one can answer."""

    def __init__(self, servers: MindustryRpcClient, bus: WarnsBus) -> None:
        self._servers = servers
        self._bus = bus

    async def warn(
        self,
        *,
        target_uuid: str,
        actor: Actor,
        reason: str,
        request_id: str,
        timeout_ms: int,
        case_number: int | None = None,
        case_action_token: str | None = None,
    ) -> ModerationWarnResponseV1:
        """``request_id`` names the warn, so the servers give it once however often it is asked."""
        return await self._servers.on_any_live_server(
            lambda server: self._bus.rpc_warn(
                ModerationWarnRequestV1(
                    server=server,
                    requestId=request_id,
                    targetUuid=target_uuid,
                    actor=_actor_ref(actor),
                    reason=reason,
                    caseNumber=case_number,
                    caseActionToken=case_action_token,
                ),
                timeout_ms=timeout_ms,
            )
        )

    async def revoke(
        self, *, warn_id: int, actor: Actor, timeout_ms: int
    ) -> ModerationWarnRevokeResponseV1:
        """``not_found`` can also mean that a server which stayed silent has just taken it back."""
        request_id = uuid.uuid4().hex
        return await self._servers.on_any_live_server(
            lambda server: self._bus.rpc_revoke(
                ModerationWarnRevokeRequestV1(
                    server=server,
                    requestId=request_id,
                    warnId=warn_id,
                    actor=_actor_ref(actor),
                ),
                timeout_ms=timeout_ms,
            )
        )


def _actor_ref(actor: Actor) -> ActorRefV1:
    return ActorRefV1(
        actorName=actor.name,
        actorDiscordId=actor.discord_id,
        actorType=ActorRefV1ActorType.DISCORD,
    )
