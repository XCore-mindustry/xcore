from __future__ import annotations

from collections.abc import Iterable
from dataclasses import dataclass

from ..access import (
    AccessModel,
    Permission,
    is_discord_administrator,
    member_role_ids,
    refusal,
)
from ..i18n import t
from ..settings import Settings
from .model import AccessDenied, Case, CaseKind, OpeningBlocked
from .positions import positions

SENIOR_VERBS = frozenset({"reopen", "subject", "publish"})
# Application buttons the position's veto roles (General Admin) may press too.
APPLICATION_SHARED_VERBS = frozenset(
    {"take", "release", "find", "votes", "vote_yes", "vote_no", "vote_abstain"}
)
# Every permission that handles some kind of case: enough to open /cases and find one.
CASE_PERMISSIONS = (
    Permission.CASES_REVIEW,
    Permission.CASES_SENIOR,
    Permission.BADGES_MANAGE,
    Permission.MAPS_REVIEW,
)


@dataclass(frozen=True)
class Gate:
    """Who may do something with a case: a holder of any of ``permissions`` (from
    permissions.toml), or of any of ``role_ids`` (an application position's own roles)."""

    permissions: tuple[Permission, ...] = ()
    role_ids: tuple[int, ...] = ()

    def admits(self, access: AccessModel, member: object) -> bool:
        return (
            is_discord_administrator(member)
            or access.allows(member, *self.permissions)
            or bool(member_role_ids(member) & set(self.role_ids))
        )

    def discord_role_ids(self, access: AccessModel) -> set[int]:
        """The Discord roles that pass, for checking who can see a forum."""
        granted = {r for p in self.permissions for r in access.granting_role_ids(p)}
        return granted | set(self.role_ids)

    def refusal(self, access: AccessModel, locale: str) -> str:
        """What is missing and who has it; a gate of position roles only says no more."""
        if not self.permissions:
            return t(locale, "error-not-allowed")
        return refusal(access, locale, *self.permissions, role_ids=self.role_ids)

    def __or__(self, other: Gate) -> Gate:
        return Gate(
            tuple(dict.fromkeys(self.permissions + other.permissions)),
            tuple(dict.fromkeys(self.role_ids + other.role_ids)),
        )


SENIOR = Gate((Permission.CASES_SENIOR,))
STAFF = Gate(CASE_PERMISSIONS)


def application_gate(settings: Settings, position: str | None, verb: str) -> Gate:
    spec = positions(settings).get(position or "")
    # A position removed from the config stays reviewable by the senior staff.
    if spec is None:
        return SENIOR
    deciders = Gate(role_ids=spec.deciders)
    if verb in APPLICATION_SHARED_VERBS:
        return deciders | Gate(role_ids=spec.veto_roles)
    return deciders


def gate_for(
    settings: Settings, kind: CaseKind, verb: str, position: str | None = None
) -> Gate:
    # Before COMPLAINT and SENIOR_VERBS: every verb on an application, reopen included,
    # belongs to the roles of its position.
    if kind == CaseKind.APPLICATION:
        return application_gate(settings, position, verb)
    if kind == CaseKind.COMPLAINT or verb in SENIOR_VERBS:
        return SENIOR
    if verb == "find":
        return STAFF
    if verb == "release":
        return gate_for(settings, kind, "take") | SENIOR
    if kind == CaseKind.BADGE:
        return Gate((Permission.BADGES_MANAGE,))
    if kind == CaseKind.MAP:
        return Gate((Permission.MAPS_REVIEW,))
    return Gate((Permission.CASES_REVIEW,))


def check_opening(settings: Settings, member: object) -> None:
    if (
        settings.cases_blacklist_role_id
        and settings.cases_blacklist_role_id in member_role_ids(member)
    ):
        raise OpeningBlocked()


def conflicted(
    case: Case,
    discord_id: str,
    linked_uuids: Iterable[str] = (),
) -> bool:
    def matches(party) -> bool:
        return party is not None and party.discord_id == discord_id

    if case.kind == CaseKind.REPORT:
        involved = {
            p.player_uuid for p in (case.opener, case.subject) if p and p.player_uuid
        }
        involved.update(
            p["player_uuid"] for p in case.co_openers if p.get("player_uuid")
        )
        return (
            matches(case.opener)
            or matches(case.subject)
            or any(p.get("discord_id") == discord_id for p in case.co_openers)
            or bool(involved.intersection(linked_uuids))
        )
    if case.kind == CaseKind.COMPLAINT:
        return matches(case.subject)
    if case.kind in {CaseKind.MAP, CaseKind.APPLICATION}:
        return matches(case.opener)
    return False


def check_access(
    settings: Settings,
    member: object,
    case: Case,
    verb: str,
    *,
    linked_uuids: Iterable[str] = (),
) -> None:
    discord_id = str(getattr(member, "id", ""))
    position = case.payload.get("position")
    if not discord_id or not gate_for(settings, case.kind, verb, position).admits(
        settings.access, member
    ):
        raise AccessDenied()
    # There is no senior override for a conflict, including read buttons and commands.
    if conflicted(case, discord_id, linked_uuids):
        raise AccessDenied()
    if (
        verb == "release"
        and case.assignee
        and case.assignee["discord_id"] != discord_id
        and not (
            application_gate(settings, position, "approve")
            if case.kind == CaseKind.APPLICATION
            else SENIOR
        ).admits(settings.access, member)
    ):
        raise AccessDenied()
