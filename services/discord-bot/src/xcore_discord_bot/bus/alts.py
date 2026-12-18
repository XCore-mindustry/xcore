"""Linked accounts: the ``moderation.alts`` lookup RPC."""

from __future__ import annotations

import json

from xcore_protocol.generated.moderation import (
    ModerationAltsRequestV1,
    ModerationAltsResponseV1,
)

from .transport import RedisTransport


class AltsBus:
    def __init__(self, transport: RedisTransport) -> None:
        self._transport = transport

    async def rpc_alts(
        self,
        request: ModerationAltsRequestV1,
        *,
        timeout_ms: int,
    ) -> ModerationAltsResponseV1:
        body = await self._transport.rpc_request(
            server=request.server,
            rpc_type=request.MESSAGE_TYPE,
            payload=request.to_payload(),
            timeout_ms=timeout_ms,
        )
        response = ModerationAltsResponseV1.from_payload(
            json.loads(body.get("payload_json", "{}"))
        )
        if response.server != request.server or response.requestId != request.requestId:
            raise ValueError("Alts response does not match request")
        return response
