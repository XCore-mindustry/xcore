"""Generated canonical identity protocol models."""

from __future__ import annotations

import re
from collections.abc import Mapping
from dataclasses import dataclass
from enum import StrEnum
from typing import Any, ClassVar

def _expect_mapping(value: Any, field_name: str) -> Mapping[str, Any]:
    if not isinstance(value, Mapping):
        raise TypeError(f"{field_name} must be an object")
    invalid_keys = [key for key in value.keys() if not isinstance(key, str)]
    if invalid_keys:
        raise TypeError(f"{field_name} keys must be strings")
    return value


def _expect_list(value: Any, field_name: str) -> list[Any]:
    if not isinstance(value, list):
        raise TypeError(f"{field_name} must be a list")
    return value


def _expect_json_object(
    value: Any,
    field_name: str,
    *,
    allowed_types: tuple[str, ...],
    allow_null: bool,
) -> dict[str, Any]:
    mapping = _expect_mapping(value, field_name)
    for key, item in mapping.items():
        if item is None:
            if allow_null:
                continue
            raise TypeError(f"{field_name}.{key} must not be null")
        if isinstance(item, bool):
            allowed = "boolean" in allowed_types
        elif isinstance(item, str):
            allowed = "string" in allowed_types
        elif isinstance(item, int):
            allowed = "integer" in allowed_types or "number" in allowed_types
        elif isinstance(item, float):
            allowed = "number" in allowed_types
        else:
            raise TypeError(f"{field_name}.{key} has unsupported value type")
        if not allowed:
            raise TypeError(
                f"{field_name}.{key} must be one of: {', '.join(allowed_types)}"
            )
    return dict(mapping)


def _expect_exact_keys(
    payload: Mapping[str, Any],
    *,
    required: frozenset[str],
    allowed: frozenset[str],
    model_name: str,
) -> None:
    actual = frozenset(payload.keys())
    missing = sorted(required - actual)
    unexpected = sorted(actual - allowed)
    if missing:
        raise ValueError(f"{model_name} is missing required fields: {', '.join(missing)}")
    if unexpected:
        raise ValueError(f"{model_name} has unexpected fields: {', '.join(unexpected)}")


def _expect_str(value: Any, field_name: str) -> str:
    if not isinstance(value, str):
        raise TypeError(f"{field_name} must be a string")
    return value


def _expect_int(value: Any, field_name: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int):
        raise TypeError(f"{field_name} must be an integer")
    return value


def _expect_number(value: Any, field_name: str) -> float:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise TypeError(f"{field_name} must be a number")
    return float(value)


def _expect_bool(value: Any, field_name: str) -> bool:
    if not isinstance(value, bool):
        raise TypeError(f"{field_name} must be a boolean")
    return value


def _expect_enum(value: Any, field_name: str, enum_type: type[StrEnum]) -> StrEnum:
    if not isinstance(value, str):
        raise TypeError(f"{field_name} must be a string")
    try:
        return enum_type(value)
    except ValueError as error:
        allowed = ", ".join(member.value for member in enum_type)
        raise ValueError(f"{field_name} must be one of: {allowed}") from error


def _expect_instance(value: Any, field_name: str, expected_type: type[Any]) -> None:
    if not isinstance(value, expected_type):
        raise TypeError(f"{field_name} must be a {expected_type.__name__}")

@dataclass(frozen=True, slots=True)
class PlayerActiveBadgeChangedCommandV1:
    playerUuid: str
    activeBadge: str
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.active-badge.changed.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerUuid, 'playerUuid')
        if len(self.playerUuid) < 1:
            raise ValueError("playerUuid is too short")
        _expect_str(self.activeBadge, 'activeBadge')
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerActiveBadgeChangedCommandV1":
        mapping = _expect_mapping(payload, "PlayerActiveBadgeChangedCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerUuid', 'activeBadge', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerUuid', 'activeBadge', 'server')),
            model_name="PlayerActiveBadgeChangedCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerUuid=_expect_str(mapping['playerUuid'], 'playerUuid'),
            activeBadge=_expect_str(mapping['activeBadge'], 'activeBadge'),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerUuid'] = self.playerUuid
        payload['activeBadge'] = self.activeBadge
        payload['server'] = self.server
        return payload

@dataclass(frozen=True, slots=True)
class PlayerBadgeInventoryChangedCommandV1:
    playerUuid: str
    activeBadge: str
    unlockedBadges: tuple[str, ...]
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.badge-inventory.changed.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerUuid, 'playerUuid')
        if len(self.playerUuid) < 1:
            raise ValueError("playerUuid is too short")
        _expect_str(self.activeBadge, 'activeBadge')
        if not isinstance(self.unlockedBadges, tuple):
            raise TypeError("unlockedBadges must be a tuple")
        for item in self.unlockedBadges:
            _expect_str(item, 'unlockedBadges[]')
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerBadgeInventoryChangedCommandV1":
        mapping = _expect_mapping(payload, "PlayerBadgeInventoryChangedCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerUuid', 'activeBadge', 'unlockedBadges', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerUuid', 'activeBadge', 'unlockedBadges', 'server')),
            model_name="PlayerBadgeInventoryChangedCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerUuid=_expect_str(mapping['playerUuid'], 'playerUuid'),
            activeBadge=_expect_str(mapping['activeBadge'], 'activeBadge'),
            unlockedBadges=tuple(_expect_str(item, 'unlockedBadges[]') for item in _expect_list(mapping['unlockedBadges'], 'unlockedBadges')),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerUuid'] = self.playerUuid
        payload['activeBadge'] = self.activeBadge
        payload['unlockedBadges'] = [item for item in self.unlockedBadges]
        payload['server'] = self.server
        return payload

@dataclass(frozen=True, slots=True)
class PlayerBadgeSymbolColorModeChangedCommandV1:
    playerUuid: str
    badgeSymbolColorMode: str
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.badge-symbol-color-mode.changed.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerUuid, 'playerUuid')
        if len(self.playerUuid) < 1:
            raise ValueError("playerUuid is too short")
        _expect_str(self.badgeSymbolColorMode, 'badgeSymbolColorMode')
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerBadgeSymbolColorModeChangedCommandV1":
        mapping = _expect_mapping(payload, "PlayerBadgeSymbolColorModeChangedCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerUuid', 'badgeSymbolColorMode', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerUuid', 'badgeSymbolColorMode', 'server')),
            model_name="PlayerBadgeSymbolColorModeChangedCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerUuid=_expect_str(mapping['playerUuid'], 'playerUuid'),
            badgeSymbolColorMode=_expect_str(mapping['badgeSymbolColorMode'], 'badgeSymbolColorMode'),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerUuid'] = self.playerUuid
        payload['badgeSymbolColorMode'] = self.badgeSymbolColorMode
        payload['server'] = self.server
        return payload

@dataclass(frozen=True, slots=True)
class PlayerCustomNicknameChangedCommandV1:
    playerUuid: str
    customNickname: str
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.custom-nickname.changed.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerUuid, 'playerUuid')
        if len(self.playerUuid) < 1:
            raise ValueError("playerUuid is too short")
        _expect_str(self.customNickname, 'customNickname')
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerCustomNicknameChangedCommandV1":
        mapping = _expect_mapping(payload, "PlayerCustomNicknameChangedCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerUuid', 'customNickname', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerUuid', 'customNickname', 'server')),
            model_name="PlayerCustomNicknameChangedCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerUuid=_expect_str(mapping['playerUuid'], 'playerUuid'),
            customNickname=_expect_str(mapping['customNickname'], 'customNickname'),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerUuid'] = self.playerUuid
        payload['customNickname'] = self.customNickname
        payload['server'] = self.server
        return payload

@dataclass(frozen=True, slots=True)
class PlayerFriendInviteV1:
    fromUuid: str
    fromPid: int
    fromName: str
    toUuid: str
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.friend-invite'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.fromUuid, 'fromUuid')
        if len(self.fromUuid) < 1:
            raise ValueError("fromUuid is too short")
        _expect_int(self.fromPid, 'fromPid')
        if self.fromPid < 1:
            raise ValueError("fromPid must be >= 1")
        _expect_str(self.fromName, 'fromName')
        if len(self.fromName) < 1:
            raise ValueError("fromName is too short")
        _expect_str(self.toUuid, 'toUuid')
        if len(self.toUuid) < 1:
            raise ValueError("toUuid is too short")
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerFriendInviteV1":
        mapping = _expect_mapping(payload, "PlayerFriendInviteV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'fromUuid', 'fromPid', 'fromName', 'toUuid', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'fromUuid', 'fromPid', 'fromName', 'toUuid', 'server')),
            model_name="PlayerFriendInviteV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            fromUuid=_expect_str(mapping['fromUuid'], 'fromUuid'),
            fromPid=_expect_int(mapping['fromPid'], 'fromPid'),
            fromName=_expect_str(mapping['fromName'], 'fromName'),
            toUuid=_expect_str(mapping['toUuid'], 'toUuid'),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['fromUuid'] = self.fromUuid
        payload['fromPid'] = self.fromPid
        payload['fromName'] = self.fromName
        payload['toUuid'] = self.toUuid
        payload['server'] = self.server
        return payload

class PlayerFriendshipChangedV1Change(StrEnum):
    REQUESTED = 'requested'
    ACCEPTED = 'accepted'
    REMOVED = 'removed'

@dataclass(frozen=True, slots=True)
class PlayerFriendshipChangedV1:
    actorUuid: str
    actorPid: int
    actorName: str
    targetUuid: str
    change: PlayerFriendshipChangedV1Change
    server: str

    MESSAGE_TYPE: ClassVar[str] = 'player.friendship.changed'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.actorUuid, 'actorUuid')
        if len(self.actorUuid) < 1:
            raise ValueError("actorUuid is too short")
        _expect_int(self.actorPid, 'actorPid')
        if self.actorPid < 1:
            raise ValueError("actorPid must be >= 1")
        _expect_str(self.actorName, 'actorName')
        if len(self.actorName) < 1:
            raise ValueError("actorName is too short")
        _expect_str(self.targetUuid, 'targetUuid')
        if len(self.targetUuid) < 1:
            raise ValueError("targetUuid is too short")
        _expect_instance(self.change, 'change', PlayerFriendshipChangedV1Change)
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerFriendshipChangedV1":
        mapping = _expect_mapping(payload, "PlayerFriendshipChangedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'actorUuid', 'actorPid', 'actorName', 'targetUuid', 'change', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'actorUuid', 'actorPid', 'actorName', 'targetUuid', 'change', 'server')),
            model_name="PlayerFriendshipChangedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            actorUuid=_expect_str(mapping['actorUuid'], 'actorUuid'),
            actorPid=_expect_int(mapping['actorPid'], 'actorPid'),
            actorName=_expect_str(mapping['actorName'], 'actorName'),
            targetUuid=_expect_str(mapping['targetUuid'], 'targetUuid'),
            change=_expect_enum(mapping['change'], 'change', PlayerFriendshipChangedV1Change),
            server=_expect_str(mapping['server'], 'server'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['actorUuid'] = self.actorUuid
        payload['actorPid'] = self.actorPid
        payload['actorName'] = self.actorName
        payload['targetUuid'] = self.targetUuid
        payload['change'] = str(self.change)
        payload['server'] = self.server
        return payload

@dataclass(frozen=True, slots=True)
class PlayerJoinLeaveV1:
    playerName: str
    server: str
    joined: bool

    MESSAGE_TYPE: ClassVar[str] = 'player.join-leave'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerName, 'playerName')
        if len(self.playerName) < 1:
            raise ValueError("playerName is too short")
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_bool(self.joined, 'joined')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerJoinLeaveV1":
        mapping = _expect_mapping(payload, "PlayerJoinLeaveV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerName', 'server', 'joined')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerName', 'server', 'joined')),
            model_name="PlayerJoinLeaveV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerName=_expect_str(mapping['playerName'], 'playerName'),
            server=_expect_str(mapping['server'], 'server'),
            joined=_expect_bool(mapping['joined'], 'joined'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerName'] = self.playerName
        payload['server'] = self.server
        payload['joined'] = self.joined
        return payload

class PlayerPresenceChangedV1State(StrEnum):
    ONLINE = 'online'
    MOVED = 'moved'

@dataclass(frozen=True, slots=True)
class PlayerPresenceChangedV1:
    playerUuid: str
    playerPid: int
    playerName: str
    server: str
    state: PlayerPresenceChangedV1State
    showServer: bool
    previousServer: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'player.presence.changed'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.playerUuid, 'playerUuid')
        if len(self.playerUuid) < 1:
            raise ValueError("playerUuid is too short")
        _expect_int(self.playerPid, 'playerPid')
        if self.playerPid < 1:
            raise ValueError("playerPid must be >= 1")
        _expect_str(self.playerName, 'playerName')
        if len(self.playerName) < 1:
            raise ValueError("playerName is too short")
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_instance(self.state, 'state', PlayerPresenceChangedV1State)
        if self.previousServer is not None:
            _expect_str(self.previousServer, 'previousServer')
            if len(self.previousServer) < 1:
                raise ValueError("previousServer is too short")
        _expect_bool(self.showServer, 'showServer')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "PlayerPresenceChangedV1":
        mapping = _expect_mapping(payload, "PlayerPresenceChangedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'playerUuid', 'playerPid', 'playerName', 'server', 'state', 'showServer')),
            allowed=frozenset(('messageType', 'messageVersion', 'playerUuid', 'playerPid', 'playerName', 'server', 'state', 'previousServer', 'showServer')),
            model_name="PlayerPresenceChangedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            playerUuid=_expect_str(mapping['playerUuid'], 'playerUuid'),
            playerPid=_expect_int(mapping['playerPid'], 'playerPid'),
            playerName=_expect_str(mapping['playerName'], 'playerName'),
            server=_expect_str(mapping['server'], 'server'),
            state=_expect_enum(mapping['state'], 'state', PlayerPresenceChangedV1State),
            previousServer=(_expect_str(mapping['previousServer'], 'previousServer') if 'previousServer' in mapping else None),
            showServer=_expect_bool(mapping['showServer'], 'showServer'),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['playerUuid'] = self.playerUuid
        payload['playerPid'] = self.playerPid
        payload['playerName'] = self.playerName
        payload['server'] = self.server
        payload['state'] = str(self.state)
        if self.previousServer is not None:
            payload['previousServer'] = self.previousServer
        payload['showServer'] = self.showServer
        return payload

__all__ = [
    "PlayerActiveBadgeChangedCommandV1",
    "PlayerBadgeInventoryChangedCommandV1",
    "PlayerBadgeSymbolColorModeChangedCommandV1",
    "PlayerCustomNicknameChangedCommandV1",
    "PlayerFriendInviteV1",
    "PlayerFriendshipChangedV1",
    "PlayerJoinLeaveV1",
    "PlayerPresenceChangedV1",
    "PlayerFriendshipChangedV1Change",
    "PlayerPresenceChangedV1State",
]
