"""Generated canonical moderation protocol models."""

from __future__ import annotations

import re
from collections.abc import Mapping
from dataclasses import dataclass
from enum import StrEnum
from typing import Any, ClassVar

from .shared import (
    ActorRefV1,
    AltsAccountV1,
    AltsLinkV1,
    ExpirationInfoV1,
    ModerationTargetRefV1,
    PlayerCommandTargetV1,
    PlayerRefV1,
    VoteKickParticipantV1,
    WarnEscalationV1,
    ActorRefV1ActorType,
    AltsLinkV1Strength,
    WarnEscalationV1Action,
    WarnEscalationV1Outcome,
)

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
class ModerationAltsRequestV1:
    server: str
    requestId: str
    target: str
    actor: ActorRefV1
    caseNumber: int | None = None
    includeWeak: bool | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.alts.request'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_str(self.target, 'target')
        if len(self.target) < 1:
            raise ValueError("target is too short")
        _expect_instance(self.actor, 'actor', ActorRefV1)
        if self.caseNumber is not None:
            _expect_int(self.caseNumber, 'caseNumber')
            if self.caseNumber < 1:
                raise ValueError("caseNumber must be >= 1")
        if self.includeWeak is not None:
            _expect_bool(self.includeWeak, 'includeWeak')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationAltsRequestV1":
        mapping = _expect_mapping(payload, "ModerationAltsRequestV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'target', 'actor')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'target', 'actor', 'caseNumber', 'includeWeak')),
            model_name="ModerationAltsRequestV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            target=_expect_str(mapping['target'], 'target'),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            caseNumber=(_expect_int(mapping['caseNumber'], 'caseNumber') if 'caseNumber' in mapping else None),
            includeWeak=(_expect_bool(mapping['includeWeak'], 'includeWeak') if 'includeWeak' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['target'] = self.target
        payload['actor'] = self.actor.to_payload()
        if self.caseNumber is not None:
            payload['caseNumber'] = self.caseNumber
        if self.includeWeak is not None:
            payload['includeWeak'] = self.includeWeak
        return payload

class ModerationAltsResponseV1Status(StrEnum):
    FOUND = 'found'
    NOT_FOUND = 'not_found'
    DISABLED = 'disabled'

@dataclass(frozen=True, slots=True)
class ModerationAltsResponseV1:
    server: str
    requestId: str
    status: ModerationAltsResponseV1Status
    links: tuple[AltsLinkV1, ...]
    subject: AltsAccountV1 | None = None
    sharedIpsSkipped: int | None = None
    truncated: bool | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.alts.response'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_instance(self.status, 'status', ModerationAltsResponseV1Status)
        if self.subject is not None:
            _expect_instance(self.subject, 'subject', AltsAccountV1)
        if not isinstance(self.links, tuple):
            raise TypeError("links must be a tuple")
        for item in self.links:
            _expect_instance(item, 'links[]', AltsLinkV1)
        if self.sharedIpsSkipped is not None:
            _expect_int(self.sharedIpsSkipped, 'sharedIpsSkipped')
            if self.sharedIpsSkipped < 0:
                raise ValueError("sharedIpsSkipped must be >= 0")
        if self.truncated is not None:
            _expect_bool(self.truncated, 'truncated')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationAltsResponseV1":
        mapping = _expect_mapping(payload, "ModerationAltsResponseV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status', 'links')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status', 'subject', 'links', 'sharedIpsSkipped', 'truncated')),
            model_name="ModerationAltsResponseV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            status=_expect_enum(mapping['status'], 'status', ModerationAltsResponseV1Status),
            subject=(AltsAccountV1.from_payload(_expect_mapping(mapping['subject'], 'subject')) if 'subject' in mapping else None),
            links=tuple(AltsLinkV1.from_payload(_expect_mapping(item, 'links[]')) for item in _expect_list(mapping['links'], 'links')),
            sharedIpsSkipped=(_expect_int(mapping['sharedIpsSkipped'], 'sharedIpsSkipped') if 'sharedIpsSkipped' in mapping else None),
            truncated=(_expect_bool(mapping['truncated'], 'truncated') if 'truncated' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['status'] = str(self.status)
        if self.subject is not None:
            payload['subject'] = self.subject.to_payload()
        payload['links'] = [item.to_payload() for item in self.links]
        if self.sharedIpsSkipped is not None:
            payload['sharedIpsSkipped'] = self.sharedIpsSkipped
        if self.truncated is not None:
            payload['truncated'] = self.truncated
        return payload

class ModerationAuditAppendedV1EntryType(StrEnum):
    BAN = 'ban'
    MUTE = 'mute'
    KICK = 'kick'
    VOTE_KICK = 'voteKick'
    PARDON = 'pardon'
    OTHER = 'other'

@dataclass(frozen=True, slots=True)
class ModerationAuditAppendedV1:
    entryType: ModerationAuditAppendedV1EntryType
    target: ModerationTargetRefV1
    actor: ActorRefV1
    reason: str
    server: str | None = None
    occurredAt: str | None = None
    details: dict[str, Any] | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.audit.appended'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.entryType, 'entryType', ModerationAuditAppendedV1EntryType)
        _expect_instance(self.target, 'target', ModerationTargetRefV1)
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        if self.server is not None:
            _expect_str(self.server, 'server')
            if len(self.server) < 1:
                raise ValueError("server is too short")
        if self.occurredAt is not None:
            _expect_str(self.occurredAt, 'occurredAt')
        if self.details is not None:
            _expect_json_object(self.details, 'details', allowed_types=('string', 'number', 'boolean'), allow_null=True)

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationAuditAppendedV1":
        mapping = _expect_mapping(payload, "ModerationAuditAppendedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'entryType', 'target', 'actor', 'reason')),
            allowed=frozenset(('messageType', 'messageVersion', 'entryType', 'target', 'actor', 'reason', 'server', 'occurredAt', 'details')),
            model_name="ModerationAuditAppendedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            entryType=_expect_enum(mapping['entryType'], 'entryType', ModerationAuditAppendedV1EntryType),
            target=ModerationTargetRefV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            server=(_expect_str(mapping['server'], 'server') if 'server' in mapping else None),
            occurredAt=(_expect_str(mapping['occurredAt'], 'occurredAt') if 'occurredAt' in mapping else None),
            details=(_expect_json_object(mapping['details'], 'details', allowed_types=('string', 'number', 'boolean'), allow_null=True) if 'details' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['entryType'] = str(self.entryType)
        payload['target'] = self.target.to_payload()
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        if self.server is not None:
            payload['server'] = self.server
        if self.occurredAt is not None:
            payload['occurredAt'] = self.occurredAt
        if self.details is not None:
            payload['details'] = dict(self.details)
        return payload

@dataclass(frozen=True, slots=True)
class ModerationBanCreatedV1:
    target: PlayerRefV1
    actor: ActorRefV1
    reason: str
    expiration: ExpirationInfoV1 | None = None
    server: str | None = None
    occurredAt: str | None = None
    banId: int | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.ban.created'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.target, 'target', PlayerRefV1)
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        if self.expiration is not None:
            _expect_instance(self.expiration, 'expiration', ExpirationInfoV1)
        if self.server is not None:
            _expect_str(self.server, 'server')
            if len(self.server) < 1:
                raise ValueError("server is too short")
        if self.occurredAt is not None:
            _expect_str(self.occurredAt, 'occurredAt')
        if self.banId is not None:
            _expect_int(self.banId, 'banId')
            if self.banId < 1:
                raise ValueError("banId must be >= 1")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationBanCreatedV1":
        mapping = _expect_mapping(payload, "ModerationBanCreatedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason')),
            allowed=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason', 'expiration', 'server', 'occurredAt', 'banId')),
            model_name="ModerationBanCreatedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            target=PlayerRefV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            expiration=(ExpirationInfoV1.from_payload(_expect_mapping(mapping['expiration'], 'expiration')) if 'expiration' in mapping else None),
            server=(_expect_str(mapping['server'], 'server') if 'server' in mapping else None),
            occurredAt=(_expect_str(mapping['occurredAt'], 'occurredAt') if 'occurredAt' in mapping else None),
            banId=(_expect_int(mapping['banId'], 'banId') if 'banId' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['target'] = self.target.to_payload()
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        if self.expiration is not None:
            payload['expiration'] = self.expiration.to_payload()
        if self.server is not None:
            payload['server'] = self.server
        if self.occurredAt is not None:
            payload['occurredAt'] = self.occurredAt
        if self.banId is not None:
            payload['banId'] = self.banId
        return payload

@dataclass(frozen=True, slots=True)
class ModerationKickBannedCommandV1:
    target: PlayerCommandTargetV1
    server: str
    requestedAt: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.kick-banned.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.target, 'target', PlayerCommandTargetV1)
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        if self.requestedAt is not None:
            _expect_str(self.requestedAt, 'requestedAt')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationKickBannedCommandV1":
        mapping = _expect_mapping(payload, "ModerationKickBannedCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'target', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'target', 'server', 'requestedAt')),
            model_name="ModerationKickBannedCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            target=PlayerCommandTargetV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            server=_expect_str(mapping['server'], 'server'),
            requestedAt=(_expect_str(mapping['requestedAt'], 'requestedAt') if 'requestedAt' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['target'] = self.target.to_payload()
        payload['server'] = self.server
        if self.requestedAt is not None:
            payload['requestedAt'] = self.requestedAt
        return payload

@dataclass(frozen=True, slots=True)
class ModerationMuteCreatedV1:
    target: PlayerRefV1
    actor: ActorRefV1
    reason: str
    expiration: ExpirationInfoV1 | None = None
    server: str | None = None
    occurredAt: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.mute.created'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.target, 'target', PlayerRefV1)
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        if self.expiration is not None:
            _expect_instance(self.expiration, 'expiration', ExpirationInfoV1)
        if self.server is not None:
            _expect_str(self.server, 'server')
            if len(self.server) < 1:
                raise ValueError("server is too short")
        if self.occurredAt is not None:
            _expect_str(self.occurredAt, 'occurredAt')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationMuteCreatedV1":
        mapping = _expect_mapping(payload, "ModerationMuteCreatedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason')),
            allowed=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason', 'expiration', 'server', 'occurredAt')),
            model_name="ModerationMuteCreatedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            target=PlayerRefV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            expiration=(ExpirationInfoV1.from_payload(_expect_mapping(mapping['expiration'], 'expiration')) if 'expiration' in mapping else None),
            server=(_expect_str(mapping['server'], 'server') if 'server' in mapping else None),
            occurredAt=(_expect_str(mapping['occurredAt'], 'occurredAt') if 'occurredAt' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['target'] = self.target.to_payload()
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        if self.expiration is not None:
            payload['expiration'] = self.expiration.to_payload()
        if self.server is not None:
            payload['server'] = self.server
        if self.occurredAt is not None:
            payload['occurredAt'] = self.occurredAt
        return payload

@dataclass(frozen=True, slots=True)
class ModerationPardonCommandV1:
    target: PlayerCommandTargetV1
    server: str
    requestedAt: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.pardon.command'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.target, 'target', PlayerCommandTargetV1)
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        if self.requestedAt is not None:
            _expect_str(self.requestedAt, 'requestedAt')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationPardonCommandV1":
        mapping = _expect_mapping(payload, "ModerationPardonCommandV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'target', 'server')),
            allowed=frozenset(('messageType', 'messageVersion', 'target', 'server', 'requestedAt')),
            model_name="ModerationPardonCommandV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            target=PlayerCommandTargetV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            server=_expect_str(mapping['server'], 'server'),
            requestedAt=(_expect_str(mapping['requestedAt'], 'requestedAt') if 'requestedAt' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['target'] = self.target.to_payload()
        payload['server'] = self.server
        if self.requestedAt is not None:
            payload['requestedAt'] = self.requestedAt
        return payload

@dataclass(frozen=True, slots=True)
class ModerationVoteKickCreatedV1:
    target: PlayerRefV1
    actor: ActorRefV1
    reason: str
    votesFor: tuple[VoteKickParticipantV1, ...] | None = None
    votesAgainst: tuple[VoteKickParticipantV1, ...] | None = None
    rolledBack: int | None = None
    server: str | None = None
    occurredAt: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.vote-kick.created'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_instance(self.target, 'target', PlayerRefV1)
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        if self.votesFor is not None:
            if not isinstance(self.votesFor, tuple):
                raise TypeError("votesFor must be a tuple")
            for item in self.votesFor:
                _expect_instance(item, 'votesFor[]', VoteKickParticipantV1)
        if self.votesAgainst is not None:
            if not isinstance(self.votesAgainst, tuple):
                raise TypeError("votesAgainst must be a tuple")
            for item in self.votesAgainst:
                _expect_instance(item, 'votesAgainst[]', VoteKickParticipantV1)
        if self.rolledBack is not None:
            _expect_int(self.rolledBack, 'rolledBack')
            if self.rolledBack < 0:
                raise ValueError("rolledBack must be >= 0")
        if self.server is not None:
            _expect_str(self.server, 'server')
            if len(self.server) < 1:
                raise ValueError("server is too short")
        if self.occurredAt is not None:
            _expect_str(self.occurredAt, 'occurredAt')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationVoteKickCreatedV1":
        mapping = _expect_mapping(payload, "ModerationVoteKickCreatedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason')),
            allowed=frozenset(('messageType', 'messageVersion', 'target', 'actor', 'reason', 'votesFor', 'votesAgainst', 'rolledBack', 'server', 'occurredAt')),
            model_name="ModerationVoteKickCreatedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            target=PlayerRefV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            votesFor=(tuple(VoteKickParticipantV1.from_payload(_expect_mapping(item, 'votesFor[]')) for item in _expect_list(mapping['votesFor'], 'votesFor')) if 'votesFor' in mapping else None),
            votesAgainst=(tuple(VoteKickParticipantV1.from_payload(_expect_mapping(item, 'votesAgainst[]')) for item in _expect_list(mapping['votesAgainst'], 'votesAgainst')) if 'votesAgainst' in mapping else None),
            rolledBack=(_expect_int(mapping['rolledBack'], 'rolledBack') if 'rolledBack' in mapping else None),
            server=(_expect_str(mapping['server'], 'server') if 'server' in mapping else None),
            occurredAt=(_expect_str(mapping['occurredAt'], 'occurredAt') if 'occurredAt' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['target'] = self.target.to_payload()
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        if self.votesFor is not None:
            payload['votesFor'] = [item.to_payload() for item in self.votesFor]
        if self.votesAgainst is not None:
            payload['votesAgainst'] = [item.to_payload() for item in self.votesAgainst]
        if self.rolledBack is not None:
            payload['rolledBack'] = self.rolledBack
        if self.server is not None:
            payload['server'] = self.server
        if self.occurredAt is not None:
            payload['occurredAt'] = self.occurredAt
        return payload

@dataclass(frozen=True, slots=True)
class ModerationWarnCreatedV1:
    warnId: int
    target: PlayerRefV1
    actor: ActorRefV1
    reason: str
    expiration: ExpirationInfoV1
    activeWarns: int
    escalation: WarnEscalationV1 | None = None
    caseNumber: int | None = None
    server: str | None = None
    occurredAt: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.warn.created'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_int(self.warnId, 'warnId')
        if self.warnId < 1:
            raise ValueError("warnId must be >= 1")
        _expect_instance(self.target, 'target', PlayerRefV1)
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        _expect_instance(self.expiration, 'expiration', ExpirationInfoV1)
        _expect_int(self.activeWarns, 'activeWarns')
        if self.activeWarns < 1:
            raise ValueError("activeWarns must be >= 1")
        if self.escalation is not None:
            _expect_instance(self.escalation, 'escalation', WarnEscalationV1)
        if self.caseNumber is not None:
            _expect_int(self.caseNumber, 'caseNumber')
            if self.caseNumber < 1:
                raise ValueError("caseNumber must be >= 1")
        if self.server is not None:
            _expect_str(self.server, 'server')
            if len(self.server) < 1:
                raise ValueError("server is too short")
        if self.occurredAt is not None:
            _expect_str(self.occurredAt, 'occurredAt')

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationWarnCreatedV1":
        mapping = _expect_mapping(payload, "ModerationWarnCreatedV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'warnId', 'target', 'actor', 'reason', 'expiration', 'activeWarns')),
            allowed=frozenset(('messageType', 'messageVersion', 'warnId', 'target', 'actor', 'reason', 'expiration', 'activeWarns', 'escalation', 'caseNumber', 'server', 'occurredAt')),
            model_name="ModerationWarnCreatedV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            warnId=_expect_int(mapping['warnId'], 'warnId'),
            target=PlayerRefV1.from_payload(_expect_mapping(mapping['target'], 'target')),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            expiration=ExpirationInfoV1.from_payload(_expect_mapping(mapping['expiration'], 'expiration')),
            activeWarns=_expect_int(mapping['activeWarns'], 'activeWarns'),
            escalation=(WarnEscalationV1.from_payload(_expect_mapping(mapping['escalation'], 'escalation')) if 'escalation' in mapping else None),
            caseNumber=(_expect_int(mapping['caseNumber'], 'caseNumber') if 'caseNumber' in mapping else None),
            server=(_expect_str(mapping['server'], 'server') if 'server' in mapping else None),
            occurredAt=(_expect_str(mapping['occurredAt'], 'occurredAt') if 'occurredAt' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['warnId'] = self.warnId
        payload['target'] = self.target.to_payload()
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        payload['expiration'] = self.expiration.to_payload()
        payload['activeWarns'] = self.activeWarns
        if self.escalation is not None:
            payload['escalation'] = self.escalation.to_payload()
        if self.caseNumber is not None:
            payload['caseNumber'] = self.caseNumber
        if self.server is not None:
            payload['server'] = self.server
        if self.occurredAt is not None:
            payload['occurredAt'] = self.occurredAt
        return payload

@dataclass(frozen=True, slots=True)
class ModerationWarnRequestV1:
    server: str
    requestId: str
    targetUuid: str
    actor: ActorRefV1
    reason: str
    caseNumber: int | None = None
    caseActionToken: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.warn.request'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_str(self.targetUuid, 'targetUuid')
        if len(self.targetUuid) < 1:
            raise ValueError("targetUuid is too short")
        _expect_instance(self.actor, 'actor', ActorRefV1)
        _expect_str(self.reason, 'reason')
        if len(self.reason) < 1:
            raise ValueError("reason is too short")
        if self.caseNumber is not None:
            _expect_int(self.caseNumber, 'caseNumber')
            if self.caseNumber < 1:
                raise ValueError("caseNumber must be >= 1")
        if self.caseActionToken is not None:
            _expect_str(self.caseActionToken, 'caseActionToken')
            if len(self.caseActionToken) < 1:
                raise ValueError("caseActionToken is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationWarnRequestV1":
        mapping = _expect_mapping(payload, "ModerationWarnRequestV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'targetUuid', 'actor', 'reason')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'targetUuid', 'actor', 'reason', 'caseNumber', 'caseActionToken')),
            model_name="ModerationWarnRequestV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            targetUuid=_expect_str(mapping['targetUuid'], 'targetUuid'),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
            reason=_expect_str(mapping['reason'], 'reason'),
            caseNumber=(_expect_int(mapping['caseNumber'], 'caseNumber') if 'caseNumber' in mapping else None),
            caseActionToken=(_expect_str(mapping['caseActionToken'], 'caseActionToken') if 'caseActionToken' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['targetUuid'] = self.targetUuid
        payload['actor'] = self.actor.to_payload()
        payload['reason'] = self.reason
        if self.caseNumber is not None:
            payload['caseNumber'] = self.caseNumber
        if self.caseActionToken is not None:
            payload['caseActionToken'] = self.caseActionToken
        return payload

class ModerationWarnResponseV1Status(StrEnum):
    WARNED = 'warned'
    NOT_FOUND = 'not_found'

@dataclass(frozen=True, slots=True)
class ModerationWarnResponseV1:
    server: str
    requestId: str
    status: ModerationWarnResponseV1Status
    warnId: int | None = None
    activeWarns: int | None = None
    expiresAt: str | None = None
    escalation: WarnEscalationV1 | None = None
    auditId: str | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.warn.response'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_instance(self.status, 'status', ModerationWarnResponseV1Status)
        if self.warnId is not None:
            _expect_int(self.warnId, 'warnId')
            if self.warnId < 1:
                raise ValueError("warnId must be >= 1")
        if self.activeWarns is not None:
            _expect_int(self.activeWarns, 'activeWarns')
            if self.activeWarns < 0:
                raise ValueError("activeWarns must be >= 0")
        if self.expiresAt is not None:
            _expect_str(self.expiresAt, 'expiresAt')
        if self.escalation is not None:
            _expect_instance(self.escalation, 'escalation', WarnEscalationV1)
        if self.auditId is not None:
            _expect_str(self.auditId, 'auditId')
            if len(self.auditId) < 1:
                raise ValueError("auditId is too short")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationWarnResponseV1":
        mapping = _expect_mapping(payload, "ModerationWarnResponseV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status', 'warnId', 'activeWarns', 'expiresAt', 'escalation', 'auditId')),
            model_name="ModerationWarnResponseV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            status=_expect_enum(mapping['status'], 'status', ModerationWarnResponseV1Status),
            warnId=(_expect_int(mapping['warnId'], 'warnId') if 'warnId' in mapping else None),
            activeWarns=(_expect_int(mapping['activeWarns'], 'activeWarns') if 'activeWarns' in mapping else None),
            expiresAt=(_expect_str(mapping['expiresAt'], 'expiresAt') if 'expiresAt' in mapping else None),
            escalation=(WarnEscalationV1.from_payload(_expect_mapping(mapping['escalation'], 'escalation')) if 'escalation' in mapping else None),
            auditId=(_expect_str(mapping['auditId'], 'auditId') if 'auditId' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['status'] = str(self.status)
        if self.warnId is not None:
            payload['warnId'] = self.warnId
        if self.activeWarns is not None:
            payload['activeWarns'] = self.activeWarns
        if self.expiresAt is not None:
            payload['expiresAt'] = self.expiresAt
        if self.escalation is not None:
            payload['escalation'] = self.escalation.to_payload()
        if self.auditId is not None:
            payload['auditId'] = self.auditId
        return payload

@dataclass(frozen=True, slots=True)
class ModerationWarnRevokeRequestV1:
    server: str
    requestId: str
    warnId: int
    actor: ActorRefV1

    MESSAGE_TYPE: ClassVar[str] = 'moderation.warn.revoke.request'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_int(self.warnId, 'warnId')
        if self.warnId < 1:
            raise ValueError("warnId must be >= 1")
        _expect_instance(self.actor, 'actor', ActorRefV1)

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationWarnRevokeRequestV1":
        mapping = _expect_mapping(payload, "ModerationWarnRevokeRequestV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'warnId', 'actor')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'warnId', 'actor')),
            model_name="ModerationWarnRevokeRequestV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            warnId=_expect_int(mapping['warnId'], 'warnId'),
            actor=ActorRefV1.from_payload(_expect_mapping(mapping['actor'], 'actor')),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['warnId'] = self.warnId
        payload['actor'] = self.actor.to_payload()
        return payload

class ModerationWarnRevokeResponseV1Status(StrEnum):
    REVOKED = 'revoked'
    NOT_FOUND = 'not_found'

@dataclass(frozen=True, slots=True)
class ModerationWarnRevokeResponseV1:
    server: str
    requestId: str
    status: ModerationWarnRevokeResponseV1Status
    target: PlayerRefV1 | None = None
    activeWarns: int | None = None

    MESSAGE_TYPE: ClassVar[str] = 'moderation.warn.revoke.response'
    MESSAGE_VERSION: ClassVar[int] = 1
    def __post_init__(self) -> None:
        _expect_str(self.server, 'server')
        if len(self.server) < 1:
            raise ValueError("server is too short")
        _expect_str(self.requestId, 'requestId')
        if len(self.requestId) < 1:
            raise ValueError("requestId is too short")
        _expect_instance(self.status, 'status', ModerationWarnRevokeResponseV1Status)
        if self.target is not None:
            _expect_instance(self.target, 'target', PlayerRefV1)
        if self.activeWarns is not None:
            _expect_int(self.activeWarns, 'activeWarns')
            if self.activeWarns < 0:
                raise ValueError("activeWarns must be >= 0")

    @classmethod
    def from_payload(cls, payload: Mapping[str, Any]) -> "ModerationWarnRevokeResponseV1":
        mapping = _expect_mapping(payload, "ModerationWarnRevokeResponseV1")
        _expect_exact_keys(
            mapping,
            required=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status')),
            allowed=frozenset(('messageType', 'messageVersion', 'server', 'requestId', 'status', 'target', 'activeWarns')),
            model_name="ModerationWarnRevokeResponseV1",
        )
        if mapping['messageType'] != cls.MESSAGE_TYPE:
            raise ValueError('messageType' + " must equal " + repr(cls.MESSAGE_TYPE))
        if mapping['messageVersion'] != cls.MESSAGE_VERSION:
            raise ValueError('messageVersion' + " must equal " + repr(cls.MESSAGE_VERSION))
        return cls(
            server=_expect_str(mapping['server'], 'server'),
            requestId=_expect_str(mapping['requestId'], 'requestId'),
            status=_expect_enum(mapping['status'], 'status', ModerationWarnRevokeResponseV1Status),
            target=(PlayerRefV1.from_payload(_expect_mapping(mapping['target'], 'target')) if 'target' in mapping else None),
            activeWarns=(_expect_int(mapping['activeWarns'], 'activeWarns') if 'activeWarns' in mapping else None),
        )

    def to_payload(self) -> dict[str, Any]:
        payload: dict[str, Any] = {
            'messageType': self.MESSAGE_TYPE,
            'messageVersion': self.MESSAGE_VERSION,
        }
        payload['server'] = self.server
        payload['requestId'] = self.requestId
        payload['status'] = str(self.status)
        if self.target is not None:
            payload['target'] = self.target.to_payload()
        if self.activeWarns is not None:
            payload['activeWarns'] = self.activeWarns
        return payload

__all__ = [
    "ModerationAltsRequestV1",
    "ModerationAltsResponseV1",
    "ModerationAuditAppendedV1",
    "ModerationBanCreatedV1",
    "ModerationKickBannedCommandV1",
    "ModerationMuteCreatedV1",
    "ModerationPardonCommandV1",
    "ModerationVoteKickCreatedV1",
    "ModerationWarnCreatedV1",
    "ModerationWarnRequestV1",
    "ModerationWarnResponseV1",
    "ModerationWarnRevokeRequestV1",
    "ModerationWarnRevokeResponseV1",
    "ModerationAltsResponseV1Status",
    "ModerationAuditAppendedV1EntryType",
    "ModerationWarnResponseV1Status",
    "ModerationWarnRevokeResponseV1Status",
]
