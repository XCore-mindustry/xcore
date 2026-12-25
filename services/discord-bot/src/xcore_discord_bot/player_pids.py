"""Player PIDs are signed.

Technical admins hand out zero and negative PIDs to special players (for example event
participants), so no ordinary value can mean "no PID". ``NO_PID`` is the one reserved value,
the same one the game servers use (``PlayerPids.NONE`` in XCore-plugin).
"""

from __future__ import annotations

import re
from typing import Any

NO_PID = -(2**31)
# The largest integer MongoDB stores.
MAX_STORED = 2**63 - 1


def is_assigned(pid: int | None) -> bool:
    return pid is not None and pid != NO_PID


def or_none(pid: int | None) -> int | None:
    """The PID, or ``None`` when it is not assigned."""
    return pid if is_assigned(pid) else None


def pid_prefix_filter(typed: str) -> dict[str, Any]:
    """A MongoDB filter for the PIDs that begin with what was typed: digits, maybe after a
    minus sign, or the minus sign alone.

    12 matches 12, 120-129, 1200-1299 and so on. Ranges let the server read the few
    matching entries of the ``pid`` index; comparing the PID as text reads every player.
    """
    # Text sorts apart from numbers in MongoDB, so a PID stored as text needs its own check.
    options: list[dict[str, Any]] = [{"pid": {"$regex": f"^{re.escape(typed)}"}}]
    if typed == "-":
        options.append({"pid": {"$lt": 0}})
    elif typed == "0":
        options.append({"pid": 0})
    # No number begins with "-0" or "01", and Python also takes digits of other scripts.
    elif re.fullmatch(r"-?[1-9][0-9]{0,18}", typed):
        low = abs(int(typed))
        high = low
        while low <= MAX_STORED:
            bounds = (low, min(high, MAX_STORED))
            if typed.startswith("-"):
                bounds = (-bounds[1], -bounds[0])
            options.append({"pid": {"$gte": bounds[0], "$lte": bounds[1]}})
            low, high = low * 10, high * 10 + 9
    return {"$or": options}
