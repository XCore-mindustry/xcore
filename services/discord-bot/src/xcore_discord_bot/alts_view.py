"""Linked accounts as staff read them in Discord: one text for ``/alts`` and the case button."""

from __future__ import annotations

from collections.abc import Iterable
from datetime import UTC, datetime

import discord
from xcore_protocol.generated.moderation import (
    ModerationAltsResponseV1,
    ModerationAltsResponseV1Status,
)
from xcore_protocol.generated.shared import AltsAccountV1, AltsLinkV1

from .cases.cards import safe_text
from .i18n import t

LIMIT = 1900


def _when(epoch_ms: int) -> str:
    if epoch_ms <= 0:
        return ""
    return discord.utils.format_dt(datetime.fromtimestamp(epoch_ms / 1000, UTC), "R")


def _account(account: AltsAccountV1, secrets: Iterable[str]) -> str:
    name = safe_text(account.playerName, secrets=secrets, limit=48).replace("`", "")
    return f"`#{account.playerPid}` {name}" if account.playerPid is not None else name


def _kinds(link: AltsLinkV1, locale: str | None) -> str:
    parts = []
    for kind in link.kinds:
        label = t(locale, f"alts-kind-{kind}")
        if kind == "device" and link.deviceServers:
            label += f" ({', '.join(link.deviceServers)})"
        if kind == "ip" and (link.sharedIps or 0) > 1:
            label += f" ×{link.sharedIps}"
        parts.append(label)
    return ", ".join(parts)


def link_line(link: AltsLinkV1, locale: str | None, secrets: Iterable[str] = ()) -> str:
    parts = [
        f"**{t(locale, f'alts-strength-{link.strength.value}')}**",
        _account(link.account, secrets),
        _kinds(link, locale),
    ]
    seen = _when(link.account.lastSeenAt)
    if seen:
        parts.append(t(locale, "alts-last-seen", when=seen))
    if link.banId is not None:
        parts.append(t(locale, "alts-banned", ban=f"B-{link.banId}"))
    elif link.banned:
        parts.append(t(locale, "alts-banned-plain"))
    if link.flagged:
        parts.append(t(locale, "alts-flagged"))
    return " · ".join(filter(None, parts))


def render(
    response: ModerationAltsResponseV1,
    locale: str | None,
    *,
    secrets: Iterable[str] = (),
) -> str:
    """The whole answer, cut to fit one Discord message."""
    secrets = tuple(secrets)
    if response.status == ModerationAltsResponseV1Status.DISABLED:
        return t(locale, "alts-disabled")
    if (
        response.status == ModerationAltsResponseV1Status.NOT_FOUND
        or response.subject is None
    ):
        return t(locale, "alts-not-found")
    subject = response.subject
    lines = [
        t(
            locale,
            "alts-title",
            player=_account(subject, secrets),
            count=len(response.links),
        )
    ]
    if not response.links:
        lines.append(t(locale, "alts-none"))
    notices = []
    if response.sharedIpsSkipped:
        notices.append(
            t(locale, "alts-shared-skipped", count=response.sharedIpsSkipped)
        )
    if response.truncated:
        notices.append(t(locale, "alts-truncated"))
    notices.append(t(locale, "alts-logged"))
    # The notices always fit: the links give way to them, and to the "more" line.
    more = t(locale, "alts-more", count=len(response.links))
    budget = LIMIT - sum(len(x) + 1 for x in notices) - len(more) - 1
    for shown, link in enumerate(response.links):
        line = "• " + link_line(link, locale, secrets)
        if sum(len(x) + 1 for x in lines) + len(line) > budget:
            lines.append(t(locale, "alts-more", count=len(response.links) - shown))
            break
        lines.append(line)
    return "\n".join(lines + notices)[:LIMIT]
