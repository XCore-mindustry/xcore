"""The number of a ban (``B-123``) or a warn (``W-123``) as staff type it."""

from __future__ import annotations

import re

# No "#": in the game's moderation commands "#123" is a player ID.
_NUMBER = re.compile(r"(?:([a-z])-?)?([1-9][0-9]{0,9})", re.IGNORECASE)


def parse_sanction_number(prefix: str, value: str) -> int | None:
    """``B-123``, ``b123`` or ``123`` to 123 for the prefix ``B``; anything else to None."""
    match = _NUMBER.fullmatch(str(value or "").strip())
    if match is None or (match[1] and match[1].upper() != prefix):
        return None
    number = int(match[2])
    return number if number < 2**31 else None
