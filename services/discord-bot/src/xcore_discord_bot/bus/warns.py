"""Warns: the RPCs that ask a game server to give one or take one back."""

from __future__ import annotations

import json

from xcore_protocol.generated.moderation import (
    ModerationWarnRequestV1,
    ModerationWarnResponseV1,
    ModerationWarnRevokeRequestV1,
    ModerationWarnRevokeResponseV1,
)

from .transport import RedisTransport


class WarnsBus:
    def __init__(self, transport: RedisTransport) -> None:
        self._transport = transport

    async def rpc_warn(
        self, request: ModerationWarnRequestV1, *, timeout_ms: int
    ) -> ModerationWarnResponseV1:
        response = ModerationWarnResponseV1.from_payload(
            await self._call(request, timeout_ms)
        )
        _check_answers(request, response)
        return response

    async def rpc_revoke(
        self, request: ModerationWarnRevokeRequestV1, *, timeout_ms: int
    ) -> ModerationWarnRevokeResponseV1:
        response = ModerationWarnRevokeResponseV1.from_payload(
            await self._call(request, timeout_ms)
        )
        _check_answers(request, response)
        return response

    async def _call(
        self,
        request: ModerationWarnRequestV1 | ModerationWarnRevokeRequestV1,
        timeout_ms: int,
    ) -> dict:
        body = await self._transport.rpc_request(
            server=request.server,
            rpc_type=request.MESSAGE_TYPE,
            payload=request.to_payload(),
            timeout_ms=timeout_ms,
        )
        return json.loads(body.get("payload_json", "{}"))


def _check_answers(
    request: ModerationWarnRequestV1 | ModerationWarnRevokeRequestV1,
    response: ModerationWarnResponseV1 | ModerationWarnRevokeResponseV1,
) -> None:
    if response.server != request.server or response.requestId != request.requestId:
        raise ValueError("Warn response does not match request")
