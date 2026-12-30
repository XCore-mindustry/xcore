"""What staff read after a ban, a mute or their removal, in the language of whoever acted."""

from __future__ import annotations

import logging

from .i18n import t
from .presentation import format_ban_expire_date
from .staff_actions import StaffActionError
from .utils.duration import MAX_BAN_DAYS
from .utils.game_text import code

logger = logging.getLogger(__name__)
_ERROR_KEYS = {
    "MissingPlayerIdentifiers": "moderation-no-identifiers",
    "ActionAlreadyProcessed": "moderation-already-processed",
    "InvalidDuration": "moderation-bad-duration",
    "InvalidBanExpiry": "moderation-bad-duration",
    "BanNotFound": "moderation-no-active-ban",
    "MuteNotFound": "moderation-no-active-mute",
    "BanHasNoIp": "moderation-ban-has-no-ip",
    "BanHasNoUuid": "moderation-ban-has-no-uuid",
}


def staff_error_text(locale: str, error: StaffActionError) -> str:
    key = _ERROR_KEYS.get(type(error).__name__)
    return t(locale, key) if key else str(error)


def action_error_text(locale: str, error: Exception) -> str:
    """What to answer when a ban, a mute or their change raised.

    Anything but a refusal may have come after the action was saved.
    """
    if isinstance(error, StaffActionError):
        return staff_error_text(locale, error)
    logger.error("A moderation action failed", exc_info=error)
    return t(locale, "moderation-maybe-done")


def bad_ban_duration(locale: str) -> str:
    return t(locale, "reports-error-ban-duration", days=str(MAX_BAN_DAYS))


def expiry(locale: str, expire_date: object) -> str:
    """When a ban or mute ends; only a ban can be without a date."""
    if expire_date is None:
        return t(locale, "moderation-permanent")
    return format_ban_expire_date(expire_date)


def banned_text(locale: str, name: str, expire_date: object) -> str:
    player = code(name) or t(locale, "stats-unknown")
    if expire_date is None:
        return t(locale, "moderation-banned-permanently", player=player)
    return t(
        locale,
        "moderation-banned",
        player=player,
        until=format_ban_expire_date(expire_date),
    )


def muted_text(locale: str, name: str, expire_date: object) -> str:
    return t(
        locale,
        "moderation-muted",
        player=code(name) or t(locale, "stats-unknown"),
        until=format_ban_expire_date(expire_date),
    )
