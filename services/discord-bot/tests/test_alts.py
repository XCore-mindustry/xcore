"""``/alts``: the RPC, the shared text and the "Linked accounts" button of reports."""

from __future__ import annotations

from unittest.mock import AsyncMock

import pytest
from bot_fakes import make_rpc
from cases_reports_fakes import TARGET_UUID, act, open_report, reports_core
from xcore_protocol.generated.moderation import (
    ModerationAltsRequestV1,
    ModerationAltsResponseV1,
    ModerationAltsResponseV1Status,
)
from xcore_protocol.generated.shared import (
    ActorRefV1ActorType,
    AltsAccountV1,
    AltsLinkV1,
    AltsLinkV1Strength,
)

from xcore_discord_bot import alts_view
from xcore_discord_bot.bus.transport import RpcFailed
from xcore_discord_bot.handlers_alts import failure_text
from xcore_discord_bot.i18n import t
from xcore_discord_bot.registry import LiveServerRegistry
from xcore_discord_bot.rpc.mindustry_rpc import NoLiveServerError

SEEN = 1_790_000_000_000


def account(name="Target", pid=-5):
    return AltsAccountV1(
        playerName=name,
        servers=("mini-pvp",),
        firstSeenAt=SEEN,
        lastSeenAt=SEEN,
        playerPid=pid,
    )


def found(*links, request_id="r1", server="mini-pvp", **extra):
    return ModerationAltsResponseV1(
        server=server,
        requestId=request_id,
        status=ModerationAltsResponseV1Status.FOUND,
        links=links,
        subject=account(),
        **extra,
    )


def banned_alt():
    return AltsLinkV1(
        account=account("Evader", 77),
        strength=AltsLinkV1Strength.DEFINITIVE,
        kinds=("device", "ip"),
        deviceServers=("mini-pvp",),
        sharedIps=2,
        banId=12,
        flagged=True,
    )


def test_render_lists_links_strongest_first_with_bans_and_flags():
    text = alts_view.render(
        found(banned_alt(), sharedIpsSkipped=1, truncated=True), "en"
    )
    lines = text.splitlines()
    assert lines[0] == t("en", "alts-title", player="`#-5` Target", count=1)
    assert "`#77` Evader" in lines[1] and "B-12" in lines[1]
    assert t("en", "alts-strength-definitive") in lines[1]
    assert t("en", "alts-flagged") in lines[1]
    assert t("en", "alts-shared-skipped", count=1) in text
    assert t("en", "alts-truncated") in text
    assert lines[-1] == t("en", "alts-logged")


def test_render_hides_secrets_and_explains_empty_answers():
    secret = "private-uuid"
    response = found(
        AltsLinkV1(
            account=account(f"x {secret}", 3),
            strength=AltsLinkV1Strength.WEAK,
            kinds=("net",),
        )
    )
    assert secret not in alts_view.render(response, "en", secrets=(secret,))
    assert t("en", "alts-none") in alts_view.render(found(), "en")
    disabled = ModerationAltsResponseV1(
        server="s",
        requestId="r",
        status=ModerationAltsResponseV1Status.DISABLED,
        links=(),
    )
    assert alts_view.render(disabled, "ru") == t("ru", "alts-disabled")
    missing = ModerationAltsResponseV1(
        server="s",
        requestId="r",
        status=ModerationAltsResponseV1Status.NOT_FOUND,
        links=(),
    )
    assert alts_view.render(missing, "uk") == t("uk", "alts-not-found")


def test_render_fits_one_message():
    links = [banned_alt() for _ in range(200)]
    text = alts_view.render(found(*links), "en")
    assert len(text) <= alts_view.LIMIT
    assert t("en", "alts-logged") in text


async def test_rpc_asks_a_live_server_with_one_request_id_and_the_discord_actor():
    servers = LiveServerRegistry()
    servers.update_server("mini-pvp", 1, 1, 30, "160", None, None)
    bus = AsyncMock()
    seen: list[ModerationAltsRequestV1] = []

    async def answer(request, *, timeout_ms):
        seen.append(request)
        return found(request_id=request.requestId, server=request.server)

    bus.rpc_alts.side_effect = answer
    rpc = make_rpc(AsyncMock(), servers=servers, alts=bus)

    response = await rpc.alts(
        target="#-5",
        actor_name="Mod",
        actor_discord_id="42",
        case_number=9,
        timeout_ms=100,
    )

    assert response.status == ModerationAltsResponseV1Status.FOUND
    (request,) = seen
    assert request.server == "mini-pvp" and request.target == "#-5"
    assert request.caseNumber == 9 and request.includeWeak is None
    assert request.actor.actorDiscordId == "42"
    assert request.actor.actorType == ActorRefV1ActorType.DISCORD


def disabled_on(server, request_id="r1"):
    return ModerationAltsResponseV1(
        server=server,
        requestId=request_id,
        status=ModerationAltsResponseV1Status.DISABLED,
        links=(),
    )


def two_servers():
    servers = LiveServerRegistry()
    servers.update_server("alpha", 1, 1, 30, "160", None, None)
    servers.update_server("beta", 1, 1, 30, "160", None, None)
    return servers


async def test_rpc_passes_over_a_server_with_the_ledger_off():
    bus = AsyncMock()

    async def answer(request, *, timeout_ms):
        if request.server == "alpha":
            return disabled_on("alpha", request.requestId)
        return found(request_id=request.requestId, server=request.server)

    bus.rpc_alts.side_effect = answer
    rpc = make_rpc(AsyncMock(), servers=two_servers(), alts=bus)

    response = await rpc.alts(
        target="#-5", actor_name="Mod", actor_discord_id="42", timeout_ms=100
    )

    assert response.status == ModerationAltsResponseV1Status.FOUND
    assert response.server == "beta"


async def test_rpc_says_disabled_only_when_every_server_has_it_off():
    bus = AsyncMock()

    async def answer(request, *, timeout_ms):
        return disabled_on(request.server, request.requestId)

    bus.rpc_alts.side_effect = answer
    rpc = make_rpc(AsyncMock(), servers=two_servers(), alts=bus)

    response = await rpc.alts(
        target="#-5", actor_name="Mod", actor_discord_id="42", timeout_ms=100
    )

    assert response.status == ModerationAltsResponseV1Status.DISABLED
    assert bus.rpc_alts.await_count == 2


def many_servers(count):
    servers = LiveServerRegistry()
    for index in range(count):
        servers.update_server(f"s{index}", 1, 1, 30, "160", None, None)
    return servers


async def test_rpc_reaches_past_three_servers_with_the_ledger_off():
    bus = AsyncMock()

    async def answer(request, *, timeout_ms):
        if request.server != "s4":
            return disabled_on(request.server, request.requestId)
        return found(request_id=request.requestId, server=request.server)

    bus.rpc_alts.side_effect = answer
    rpc = make_rpc(AsyncMock(), servers=many_servers(5), alts=bus)

    response = await rpc.alts(
        target="#-5", actor_name="Mod", actor_discord_id="42", timeout_ms=100
    )

    assert response.status == ModerationAltsResponseV1Status.FOUND
    assert response.server == "s4"


async def test_rpc_stops_after_three_silent_servers():
    bus = AsyncMock()
    bus.rpc_alts.side_effect = TimeoutError
    rpc = make_rpc(AsyncMock(), servers=many_servers(5), alts=bus)

    with pytest.raises(TimeoutError):
        await rpc.alts(
            target="#-5", actor_name="Mod", actor_discord_id="42", timeout_ms=100
        )
    assert bus.rpc_alts.await_count == 3


async def test_rpc_prefers_a_silent_server_error_to_disabled():
    bus = AsyncMock()

    async def answer(request, *, timeout_ms):
        if request.server == "alpha":
            return disabled_on("alpha", request.requestId)
        raise TimeoutError

    bus.rpc_alts.side_effect = answer
    rpc = make_rpc(AsyncMock(), servers=two_servers(), alts=bus)

    with pytest.raises(TimeoutError):
        await rpc.alts(
            target="#-5", actor_name="Mod", actor_discord_id="42", timeout_ms=100
        )


def test_render_shows_a_ban_without_a_number():
    link = AltsLinkV1(
        account=account("Old", 8),
        strength=AltsLinkV1Strength.STRONG,
        kinds=("device",),
        banned=True,
    )
    assert t("en", "alts-banned-plain") in alts_view.link_line(link, "en")


def test_render_keeps_every_notice_when_links_are_cut():
    links = [banned_alt() for _ in range(200)]
    text = alts_view.render(found(*links, sharedIpsSkipped=3, truncated=True), "en")
    assert len(text) <= alts_view.LIMIT
    assert t("en", "alts-shared-skipped", count=3) in text
    assert t("en", "alts-truncated") in text
    assert text.endswith(t("en", "alts-logged"))


def test_failures_are_explained():
    assert failure_text("en", NoLiveServerError("x")) == t("en", "alts-no-server")
    assert failure_text("en", TimeoutError()) == t("en", "alts-timeout")
    error = RpcFailed("moderation.alts.request", "UNAVAILABLE", "down")
    assert failure_text("en", error) == t("en", "alts-failed", code="UNAVAILABLE")


async def test_case_button_looks_the_subject_up_with_the_case_number():
    service, _, _ = await reports_core()
    service.transport.rpc_alts = AsyncMock(
        return_value=found(banned_alt()).to_payload()
    )
    case = await open_report(service)

    text, _ = await act(service, case, "alts")

    call = service.transport.rpc_alts.await_args.kwargs
    assert call["target"] == TARGET_UUID and call["case_number"] == case.number
    assert "`#77` Evader" in text and TARGET_UUID not in text


async def test_case_button_without_a_transport_says_the_ledger_is_off():
    service, _, _ = await reports_core()
    service.transport.rpc_alts = AsyncMock(return_value=None)
    case = await open_report(service)

    text, _ = await act(service, case, "alts")

    assert text == t("en", "alts-disabled")
