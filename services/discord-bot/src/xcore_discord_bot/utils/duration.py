from __future__ import annotations

import re
from datetime import timedelta

# The longest ban with a term; anything longer has to be permanent. The game servers and
# AdminTools use the same limit (BanTerm in the plugin).
MAX_BAN_DAYS = 1000
MAX_BAN = timedelta(days=MAX_BAN_DAYS)
PERMANENT = "perm"
_PERMANENT_WORDS = {PERMANENT, "permanent"}


def parse_duration(token: str, default_unit: str = "d") -> timedelta:
    normalized = token.strip().lower()
    if not normalized:
        raise ValueError("Invalid period format. Use 10m, 1h, 1d, 1w, 1y")

    factors = {
        "s": 1,
        "m": 60,
        "h": 3600,
        "d": 86400,
        "w": 604800,
        "y": 31536000,
    }

    if default_unit not in factors:
        raise ValueError("Invalid default unit")

    if normalized.isdigit():
        return timedelta(seconds=int(normalized) * factors[default_unit])

    total_seconds = 0
    consumed = 0
    for match in re.finditer(r"(\d+)([smhdwy])", normalized):
        start, end = match.span()
        if start != consumed:
            raise ValueError("Invalid period format. Use 10m, 1h, 1d, 1w, 1y")
        value = int(match.group(1))
        unit = match.group(2)
        total_seconds += value * factors[unit]
        consumed = end

    if consumed != len(normalized) or total_seconds <= 0:
        raise ValueError("Invalid period format. Use 10m, 1h, 1d, 1w, 1y")

    return timedelta(seconds=total_seconds)


# Long enough for any mute, short enough for its end to be a date.
MAX_MUTE = timedelta(days=36_500)


def parse_mute_duration(token: str) -> timedelta:
    """The length of a mute staff typed; there is no permanent mute."""
    try:
        duration = parse_duration(token)
    except OverflowError:
        duration = timedelta(0)
    if not timedelta(0) < duration <= MAX_MUTE:
        raise ValueError("Invalid period format. Use 10m, 1h, 1d, 1w, 1y")
    return duration


def parse_ban_duration(token: str) -> timedelta | None:
    """The length of a ban staff typed; ``None`` for a permanent one."""
    if token.strip().lower() in _PERMANENT_WORDS:
        return None
    try:
        duration = parse_duration(token)
    except (ValueError, OverflowError):
        duration = timedelta(0)
    if not timedelta(0) < duration <= MAX_BAN:
        raise ValueError(
            f"Invalid ban duration. Use up to {MAX_BAN_DAYS} days, e.g. 1h, 1d, 1w, "
            f"or {PERMANENT} for a permanent ban"
        )
    return duration
