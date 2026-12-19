from __future__ import annotations

import asyncio
import uuid
from collections.abc import Awaitable, Callable, Coroutine
from typing import Any, ParamSpec, TypeVar

from xcore_protocol.generated.maps import (
    MapsFileResponseV1,
    MapsInspectResponseV1,
    MapsPreviewResponseV1,
    MapsRemoveResponseV1,
    MapsTrashListResponseV1,
)
from xcore_protocol.generated.moderation import (
    ModerationAltsRequestV1,
    ModerationAltsResponseV1,
    ModerationAltsResponseV1Status,
)
from xcore_protocol.generated.rating import (
    RatingAccountsMergeResponseV1,
    RatingPrizeGrantUpdateResponseV1,
    RatingSeasonPrizesSetResponseV1,
    RatingSeasonRescheduleRequestV1Operation,
    RatingSeasonRescheduleResponseV1,
)
from xcore_protocol.generated.security import (
    SecurityStaffResetPasswordRequestV1,
    SecurityStaffResetPasswordResponseV1,
    SecurityStaffSyncRequestV1,
    SecurityStaffSyncResponseV1,
)
from xcore_protocol.generated.sentinel import (
    SentinelSubnetRulesCheckResponseV1,
    SentinelSubnetRulesListResponseV1,
)
from xcore_protocol.generated.shared import (
    ActorRefV1,
    ActorRefV1ActorType,
    SeasonPrizeV1,
)

from ..bus.alts import AltsBus
from ..bus.cases import CasesBus
from ..bus.maps import MapsBus
from ..bus.rating import RatingBus
from ..bus.security import SecurityBus
from ..bus.sentinel import SentinelBus
from ..bus.transport import RpcFailed
from ..registry import LiveServerRegistry
from ..retry import TRANSIENT_EXCEPTIONS, retry_read_rpc

T = TypeVar("T")
P = ParamSpec("P")


def _direct(
    method: Callable[[], Callable[P, Awaitable[T]]],
) -> Callable[P, Coroutine[Any, Any, T]]:
    """Look up the current bus method on each call, without retry or failover."""

    async def call(*args: P.args, **kwargs: P.kwargs) -> T:
        return await method()(*args, **kwargs)

    return call


# A dead server stays in the registry until its heartbeat times out; do not wait out
# every one of them before giving up.
MAX_SERVERS_TRIED = 3


class NoLiveServerError(RuntimeError):
    """No Mindustry server is online to carry out a request that any server can answer."""


class MindustryRpcClient:
    """Which server answers, retries and request ids, over the per-family buses."""

    def __init__(
        self,
        *,
        alts: AltsBus,
        cases: CasesBus,
        maps: MapsBus,
        rating: RatingBus,
        security: SecurityBus,
        sentinel: SentinelBus,
        servers: LiveServerRegistry,
    ) -> None:
        # Never retried or sent to another server: a render, restore or upload that timed out
        # may still have been applied, and evidence exists only on the server that saw it.
        self.rpc_case_evidence = _direct(lambda: cases.rpc_case_evidence)
        self.subnet_rules_command = _direct(lambda: sentinel.rpc_subnet_rules_command)
        self.render_map = _direct(lambda: maps.rpc_maps_render)
        self.restore_map = _direct(lambda: maps.rpc_maps_restore)
        self.upload_maps = _direct(lambda: maps.rpc_upload_maps)
        self.read_blob = _direct(lambda: maps.read_blob)
        self.publish_blob = _direct(lambda: maps.write_blob)
        self.renderer_online = _direct(lambda: maps.renderer_online)
        self._alts = alts
        self._maps = maps
        self._rating = rating
        self._security = security
        self._sentinel = sentinel
        self._servers = servers

    async def _retry_staff(self, call: Callable[[], Awaitable[T]]) -> T:
        for attempt in range(2):
            try:
                return await call()
            except RpcFailed as error:
                if error.error_code != "UNAVAILABLE" or attempt == 1:
                    raise
            except TRANSIENT_EXCEPTIONS:
                if attempt == 1:
                    raise
            await asyncio.sleep(0.5)
        raise AssertionError("Staff RPC retry exhausted")

    async def sync_staff(
        self,
        *,
        server: str,
        player_uuid: str,
        discord_id: str,
        role_ids: tuple[str, ...],
        timeout_ms: int,
    ) -> SecurityStaffSyncResponseV1:
        request = SecurityStaffSyncRequestV1(
            server=server,
            operationId=self._request_id(),
            playerUuid=player_uuid,
            discordId=discord_id,
            roleIds=tuple(sorted(set(role_ids))),
            complete=True,
        )
        return await self._retry_staff(
            lambda: self._security.rpc_staff_sync(request, timeout_ms=timeout_ms)
        )

    async def reset_staff_password(
        self,
        *,
        server: str,
        player_uuid: str,
        timeout_ms: int,
    ) -> SecurityStaffResetPasswordResponseV1:
        request = SecurityStaffResetPasswordRequestV1(
            server=server,
            operationId=self._request_id(),
            playerUuid=player_uuid,
        )
        return await self._retry_staff(
            lambda: self._security.rpc_staff_reset_password(
                request, timeout_ms=timeout_ms
            )
        )

    async def on_any_live_server(self, call: Callable[[str], Awaitable[T]]) -> T:
        """Runs ``call`` against a live server, trying the next one when a server stays
        silent or says it could not carry the request out.

        For requests whose answer lives in shared storage and so does not depend on which
        server gives it. A server that answers with a refusal ends the attempt: another
        server would refuse for the same reason.

        A silent server may still apply the request after the next one was asked, so a
        change that must not happen twice has to carry a request id (see ``_request_id``),
        which makes every server but the first refuse it.
        """
        last_error: TimeoutError | RpcFailed | None = None
        for name in self._live_server_names():
            try:
                return await call(name)
            except (TimeoutError, RpcFailed) as error:
                last_error = error
        assert last_error is not None
        raise last_error

    def _live_server_names(self, limit: int | None = MAX_SERVERS_TRIED) -> list[str]:
        """The live servers in name order, at most ``limit`` of them (``None``: all);
        raises when none is up."""
        names = sorted(
            (server.name for server in self._servers.get_all_servers()),
            key=str.lower,
        )[:limit]
        if not names:
            raise NoLiveServerError(
                "No Mindustry server is online to carry out this request."
            )
        return names

    @staticmethod
    def _request_id() -> str:
        """One id per administrator action, repeated on every server that is tried."""
        return str(uuid.uuid4())

    async def reschedule_season(
        self,
        *,
        ladder: str,
        operation: RatingSeasonRescheduleRequestV1Operation,
        discord_id: str,
        actor_name: str,
        timeout_ms: int,
        extend_seconds: int | None = None,
        ends_at: str | None = None,
        reason: str | None = None,
    ) -> RatingSeasonRescheduleResponseV1:
        request_id = self._request_id()
        return await self.on_any_live_server(
            lambda server: self._rating.rpc_season_reschedule(
                server=server,
                ladder=ladder,
                operation=operation,
                discord_id=discord_id,
                actor_name=actor_name,
                timeout_ms=timeout_ms,
                extend_seconds=extend_seconds,
                ends_at=ends_at,
                reason=reason,
                request_id=request_id,
            )
        )

    async def add_season_prize(
        self,
        *,
        ladder: str,
        prize: SeasonPrizeV1,
        discord_id: str,
        actor_name: str,
        timeout_ms: int,
    ) -> RatingSeasonPrizesSetResponseV1:
        request_id = self._request_id()
        return await self.on_any_live_server(
            lambda server: self._rating.rpc_season_prize_add(
                server=server,
                ladder=ladder,
                prize=prize,
                discord_id=discord_id,
                actor_name=actor_name,
                timeout_ms=timeout_ms,
                request_id=request_id,
            )
        )

    async def remove_season_prizes(
        self,
        *,
        ladder: str,
        place_from: int,
        place_to: int,
        discord_id: str,
        actor_name: str,
        timeout_ms: int,
    ) -> RatingSeasonPrizesSetResponseV1:
        request_id = self._request_id()
        return await self.on_any_live_server(
            lambda server: self._rating.rpc_season_prize_remove(
                server=server,
                ladder=ladder,
                place_from=place_from,
                place_to=place_to,
                discord_id=discord_id,
                actor_name=actor_name,
                timeout_ms=timeout_ms,
                request_id=request_id,
            )
        )

    async def mark_prize_delivered(
        self,
        *,
        ladder: str,
        season: int,
        place: int,
        discord_id: str,
        actor_name: str,
        note: str | None,
        timeout_ms: int,
        player_pid: int | None = None,
    ) -> RatingPrizeGrantUpdateResponseV1:
        return await self.on_any_live_server(
            lambda server: self._rating.rpc_prize_delivered(
                server=server,
                ladder=ladder,
                season=season,
                place=place,
                discord_id=discord_id,
                actor_name=actor_name,
                note=note,
                timeout_ms=timeout_ms,
                player_pid=player_pid,
            )
        )

    async def alts(
        self,
        *,
        target: str,
        actor_name: str,
        actor_discord_id: str,
        case_number: int | None = None,
        include_weak: bool = False,
        timeout_ms: int,
    ) -> ModerationAltsResponseV1:
        """The accounts linked to ``target`` (``#PID``, uuid or ``@username``). A bare
        number is tried as a PID first and ``@1234`` forces a username; any other bare
        name is read as a username.

        The ledger is shared, so any live server answers. A read: a silent server is
        retried on the next one, and the plugin logs every lookup that finds an account.
        Whether the ledger is on is decided per server, so a server that has it off passes
        the request on too. A ``disabled`` answer is quick, so it does not count against
        the servers tried: every live server is asked until one has the ledger on, and
        ``disabled`` comes back only when all of them have it off. Only failures are capped.
        """
        request_id = self._request_id()
        actor = ActorRefV1(
            actorName=actor_name,
            actorDiscordId=actor_discord_id,
            actorType=ActorRefV1ActorType.DISCORD,
        )
        disabled: ModerationAltsResponseV1 | None = None
        last_error: TimeoutError | RpcFailed | None = None
        failures = 0
        for server in self._live_server_names(limit=None):
            try:
                response = await self._alts.rpc_alts(
                    ModerationAltsRequestV1(
                        server=server,
                        requestId=request_id,
                        target=target,
                        actor=actor,
                        caseNumber=case_number,
                        includeWeak=include_weak or None,
                    ),
                    timeout_ms=timeout_ms,
                )
            except (TimeoutError, RpcFailed) as error:
                last_error = error
                failures += 1
                if failures >= MAX_SERVERS_TRIED:
                    break
                continue
            if response.status == ModerationAltsResponseV1Status.DISABLED:
                disabled = response
                continue
            return response
        # A server that did not answer may have the ledger on: its error says more.
        if last_error is not None:
            raise last_error
        assert disabled is not None
        return disabled

    async def merge_ratings(
        self,
        *,
        source_uuid: str,
        target_uuid: str,
        timeout_ms: int,
    ) -> RatingAccountsMergeResponseV1:
        return await self.on_any_live_server(
            lambda server: self._rating.rpc_ratings_merge(
                server=server,
                source_uuid=source_uuid,
                target_uuid=target_uuid,
                timeout_ms=timeout_ms,
            )
        )

    async def rpc_inspect_map(
        self,
        *,
        url: str,
        file_name: str,
        profile: str | None = None,
        server: str | None = None,
    ) -> MapsInspectResponseV1:
        async def inspect(name: str) -> MapsInspectResponseV1:
            return await self._maps.rpc_inspect_map(
                server=name, url=url, file_name=file_name, profile=profile
            )

        if server is not None:
            return await inspect(server)
        return await self.on_any_live_server(inspect)

    # Reads are retried on a transient failure; writes are not, since a write that timed
    # out may still have been applied.

    async def list_maps(self, *, server: str, timeout_ms: int) -> list[dict[str, str]]:
        return await retry_read_rpc(
            lambda: self._maps.rpc_maps_list(server=server, timeout_ms=timeout_ms)
        )

    async def preview_map(
        self, *, server: str, file_name: str, max_side: int | None, timeout_ms: int
    ) -> MapsPreviewResponseV1:
        return await retry_read_rpc(
            lambda: self._maps.rpc_maps_preview(
                server=server,
                file_name=file_name,
                max_side=max_side,
                timeout_ms=timeout_ms,
            )
        )

    async def map_file(
        self, *, server: str, file_name: str, timeout_ms: int
    ) -> MapsFileResponseV1:
        return await retry_read_rpc(
            lambda: self._maps.rpc_maps_file(
                server=server, file_name=file_name, timeout_ms=timeout_ms
            )
        )

    async def remove_map(
        self,
        *,
        server: str,
        file_name: str,
        timeout_ms: int,
        expected_content_hash: str | None = None,
    ) -> MapsRemoveResponseV1:
        return await self._maps.rpc_remove_map(
            server=server,
            file_name=file_name,
            timeout_ms=timeout_ms,
            expected_content_hash=expected_content_hash,
        )

    async def trash_list(
        self, *, server: str, timeout_ms: int
    ) -> MapsTrashListResponseV1:
        return await retry_read_rpc(
            lambda: self._maps.rpc_maps_trash_list(server=server, timeout_ms=timeout_ms)
        )

    async def subnet_rules_list(
        self, *, server: str, timeout_ms: int
    ) -> SentinelSubnetRulesListResponseV1:
        return await retry_read_rpc(
            lambda: self._sentinel.rpc_subnet_rules_list(server, timeout_ms)
        )

    async def subnet_rules_check(
        self, *, server: str, ip: str, timeout_ms: int
    ) -> SentinelSubnetRulesCheckResponseV1:
        return await retry_read_rpc(
            lambda: self._sentinel.rpc_subnet_rules_check(server, ip, timeout_ms)
        )
