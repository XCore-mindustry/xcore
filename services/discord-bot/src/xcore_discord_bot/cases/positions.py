"""Staff positions people apply for on the website (``APPLICATIONS_CONFIG_PATH``, TOML).

```toml
[positions.game_moderator]
open = true
deciders = [111]          # approve, reject, interview, reopen
veto_roles = [222]        # General Admin: vote, and "against" is a veto
trial_role = 0            # granted on approval when asked; 0 = none
min_age = 14
min_hours = 12            # play time on XCore, all linked profiles
min_days = 7              # since the first profile was created
min_guild_days = 0        # on the Discord server
require_game_account = true
cooldown_days = 30        # after a rejection
scenarios = ["grief", "chat-abuse", "friend"]
```

``/applications open|close`` overrides ``open`` in ``case_settings``. The website reads the
snapshot this module writes there; it has no copy of the file.
"""

from __future__ import annotations

import re
import tomllib
from dataclasses import asdict, dataclass
from functools import cache
from typing import Any

from .model import CaseKind

KEY = re.compile(r"[a-z][a-z0-9_-]{0,31}")
SETTINGS_ID = "applications"
_FIELDS = {
    "open",
    "deciders",
    "veto_roles",
    "trial_role",
    "min_age",
    "min_hours",
    "min_days",
    "min_guild_days",
    "require_game_account",
    "cooldown_days",
    "scenarios",
}

_TYPES: dict[str, type | tuple[type, ...]] = {
    "open": bool,
    "require_game_account": bool,
    "trial_role": int,
    "min_age": int,
    "min_hours": (int, float),
    "min_days": int,
    "min_guild_days": int,
    "cooldown_days": int,
}


@dataclass(frozen=True, slots=True)
class Position:
    key: str
    deciders: tuple[int, ...]
    veto_roles: tuple[int, ...] = ()
    open: bool = False
    trial_role: int = 0
    min_age: int = 14
    min_hours: float = 0
    min_days: int = 0
    min_guild_days: int = 0
    require_game_account: bool = False
    cooldown_days: int = 30
    scenarios: tuple[str, ...] = ()


def _ids(value: Any, name: str) -> tuple[int, ...]:
    if not isinstance(value, list) or not all(
        isinstance(i, int) and not isinstance(i, bool) and i > 0 for i in value
    ):
        raise ValueError(f"{name} must be a list of role IDs")
    return tuple(value)


@cache
def load_positions(path: str) -> dict[str, Position]:  # noqa: C901
    if not path:
        return {}
    with open(path, "rb") as file:
        raw = tomllib.load(file).get("positions", {})
    if not isinstance(raw, dict):
        raise ValueError("positions must be a table of positions")  # noqa: TRY004 -- a config error, as the rest
    positions = {}
    for key, row in raw.items():
        if not KEY.fullmatch(key) or not isinstance(row, dict):
            raise ValueError(f"Invalid position {key!r}")
        if unknown := set(row) - _FIELDS:
            raise ValueError(f"{key}: unknown fields {sorted(unknown)}")
        scenarios = row.get("scenarios", [])
        if not isinstance(scenarios, list) or not all(
            isinstance(s, str) and KEY.fullmatch(s) for s in scenarios
        ):
            raise ValueError(f"{key}: invalid scenarios")
        if len(scenarios) > 8 or len(set(scenarios)) != len(scenarios):
            raise ValueError(f"{key}: at most 8 distinct scenarios")
        for name, kind in _TYPES.items():
            value = row.get(name)
            if value is not None and (
                not isinstance(value, kind)
                or isinstance(value, bool) is not (kind is bool)
            ):
                raise ValueError(f"{key}.{name} has the wrong type")
        position = Position(
            **{
                **row,
                "key": key,
                "deciders": _ids(row.get("deciders"), f"{key}.deciders"),
                "veto_roles": _ids(row.get("veto_roles", []), f"{key}.veto_roles"),
                "scenarios": tuple(scenarios),
            }
        )
        if not position.deciders:
            raise ValueError(f"{key}: deciders must not be empty")
        positions[key] = position
    return positions


def positions(settings) -> dict[str, Position]:
    return load_positions(settings.applications_config_path)


def all_roles(settings) -> tuple[int, ...]:
    return tuple(
        dict.fromkeys(
            role
            for p in positions(settings).values()
            for role in (*p.deciders, *p.veto_roles)
        )
    )


async def overrides(database) -> dict[str, bool]:
    row = await database["case_settings"].find_one({"_id": SETTINGS_ID}) or {}
    return dict(row.get("overrides", {}))


async def is_open(settings, database, key: str) -> bool:
    position = positions(settings).get(key)
    if position is None:
        return False
    return (await overrides(database)).get(key, position.open)


async def publish(service, changes: dict[str, bool] | None = None) -> None:
    """Write the snapshot the website reads, with ``changes`` applied to the overrides.

    ``enabled`` is false while the flow is off, so the website shows applications closed.
    """
    settings, database = service.settings, service.store.database
    collection = database["case_settings"]
    if changes:
        # One field per position: two commands at once cannot undo each other.
        await collection.update_one(
            {"_id": SETTINGS_ID},
            {"$set": {f"overrides.{k}": v for k, v in changes.items()}},
            upsert=True,
        )
    merged = await overrides(database)
    try:
        listed = list(positions(settings).values())
    except (OSError, ValueError):
        listed = (
            None  # the broken file has turned the flow off; keep the last positions
        )
    snapshot = [
        {
            **{
                k: v
                for k, v in asdict(p).items()
                if k not in {"deciders", "veto_roles"}
            },
            "scenarios": list(p.scenarios),
            "open": merged.get(p.key, p.open),
        }
        for p in listed or ()
    ]
    fields = {
        "enabled": service.registry.enabled(CaseKind.APPLICATION),
        "updated_at": service.now(),
    }
    if listed is not None:
        fields["positions"] = snapshot
    await collection.update_one({"_id": SETTINGS_ID}, {"$set": fields}, upsert=True)
