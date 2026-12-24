"""A game server that answers the warn RPCs, for tests of the commands and the report card."""

from __future__ import annotations

from datetime import timedelta

from bot_fakes import make_rpc
from cases_fakes import NOW
from xcore_protocol.generated.moderation import (
    ModerationWarnCreatedV1,
    ModerationWarnRequestV1,
    ModerationWarnResponseV1,
    ModerationWarnResponseV1Status,
    ModerationWarnRevokeRequestV1,
    ModerationWarnRevokeResponseV1,
    ModerationWarnRevokeResponseV1Status,
)
from xcore_protocol.generated.shared import (
    ActorRefV1,
    ExpirationInfoV1,
    PlayerRefV1,
    WarnEscalationV1,
    WarnEscalationV1Action,
    WarnEscalationV1Outcome,
)

from xcore_discord_bot.bus.warns import WarnsBus
from xcore_discord_bot.registry import LiveServerRegistry
from xcore_discord_bot.rpc.warns_rpc import WarnsRpc

AUTO_MUTE = WarnEscalationV1(
    action=WarnEscalationV1Action.MUTE,
    outcome=WarnEscalationV1Outcome.APPLIED,
    expiresAt=(NOW + timedelta(days=1)).isoformat(),
)


class WarnServer(WarnsBus):
    """Gives one warn per request id, as ``WarnService`` does in the plugin.

    ``error`` is raised by the next request, before or, with ``answers_late``, after the warn is
    stored: a server that did the work but whose answer never came.
    """

    def __init__(self, db=None) -> None:
        self.db = db
        self.requests: list[
            ModerationWarnRequestV1 | ModerationWarnRevokeRequestV1
        ] = []
        self.given: dict[str, int] = {}
        self.known = True
        self.active: dict[int, PlayerRefV1] = {}
        self.escalation: WarnEscalationV1 | None = None
        self.error: Exception | None = None
        self.answers_late = False

    def _fail(self) -> None:
        error, self.error = self.error, None
        if error is not None:
            raise error

    async def rpc_warn(self, request, *, timeout_ms):
        self.requests.append(request)
        if not self.answers_late:
            self._fail()
        if not self.known:
            return self._answer(request, ModerationWarnResponseV1Status.NOT_FOUND)
        repeated = request.requestId in self.given
        warn_id = self.given.setdefault(request.requestId, len(self.given) + 1)
        audit_id = None if repeated else await self._audit(request, warn_id)
        self._fail()
        return self._answer(
            request,
            ModerationWarnResponseV1Status.WARNED,
            warnId=warn_id,
            activeWarns=len(self.given),
            expiresAt=(NOW + timedelta(days=30)).isoformat(),
            auditId=audit_id,
            escalation=None if repeated else self.escalation,
        )

    async def rpc_revoke(self, request, *, timeout_ms):
        self.requests.append(request)
        self._fail()
        target = self.active.pop(request.warnId, None)
        status = ModerationWarnRevokeResponseV1Status
        return ModerationWarnRevokeResponseV1(
            server=request.server,
            requestId=request.requestId,
            status=status.REVOKED if target else status.NOT_FOUND,
            target=target,
            activeWarns=len(self.active) if target else None,
        )

    @staticmethod
    def _answer(request, status, **fields):
        return ModerationWarnResponseV1(
            server=request.server, requestId=request.requestId, status=status, **fields
        )

    async def _audit(self, request, warn_id) -> str:
        audit_id = f"audit-warn-{warn_id}"
        if self.db is not None:
            extra = {"warn_id": str(warn_id)}
            if request.caseNumber is not None:
                extra |= {
                    "case": str(request.caseNumber),
                    "case_action_token": request.caseActionToken,
                }
            await self.db["moderation_audit"].insert_one(
                {
                    "_id": audit_id,
                    "audit_id": audit_id,
                    "action": "WARN",
                    "target": {"uuid": request.targetUuid},
                    "actor": {
                        "name_snapshot": request.actor.actorName,
                        "discord_id": request.actor.actorDiscordId,
                    },
                    "reason": request.reason,
                    "occurred_at": NOW,
                    "created_at_epoch_ms": int(NOW.timestamp() * 1000),
                    "details": {"extra": extra},
                }
            )
        return audit_id


def attach(bot, warns: WarnServer, *servers: str) -> WarnServer:
    """Has ``bot`` ask ``warns``, through the servers named (one by default)."""
    registry = LiveServerRegistry()
    for name in servers or ("mini-pvp",):
        registry.update_server(name, 1, 1, 30, "160", None, None)
    bot.container.warns_rpc = WarnsRpc(make_rpc(None, servers=registry), warns)
    return warns


def warn_event(**changes) -> ModerationWarnCreatedV1:
    values = {
        "warnId": 12,
        "target": PlayerRefV1("target-uuid-secret=", "Target", -5),
        "actor": ActorRefV1(actorName="Ingame Admin"),
        "reason": "spam",
        "expiration": ExpirationInfoV1(
            expiresAt=(NOW + timedelta(days=30)).isoformat()
        ),
        "activeWarns": 2,
        "occurredAt": (NOW + timedelta(minutes=1)).isoformat(),
    }
    return ModerationWarnCreatedV1(**{**values, **changes})
