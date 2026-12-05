from __future__ import annotations

from collections.abc import Iterable

from ..permissions import (
    admin_role_ids,
    general_admin_role_ids,
    has_any_role,
    head_admin_role_ids,
    map_reviewer_role_ids,
    member_role_ids,
)
from ..settings import Settings
from .model import AccessDenied, Case, CaseKind, OpeningBlocked
from .positions import all_roles, positions

SENIOR_VERBS = frozenset({"reopen", "subject", "publish"})
# Application buttons the position's veto roles (General Admin) may press too.
APPLICATION_SHARED_VERBS = frozenset(
    {"take", "release", "find", "votes", "vote_yes", "vote_no", "vote_abstain"}
)


def application_roles(
    settings: Settings, position: str | None, verb: str
) -> tuple[int, ...]:
    spec = positions(settings).get(position or "")
    # A position removed from the config stays reviewable by the head admins.
    deciders = spec.deciders if spec else head_admin_role_ids(settings)
    if verb in APPLICATION_SHARED_VERBS:
        return tuple(dict.fromkeys(deciders + (spec.veto_roles if spec else ())))
    return deciders


def roles_for(
    settings: Settings, kind: CaseKind, verb: str, position: str | None = None
) -> tuple[int, ...]:
    # Before COMPLAINT and SENIOR_VERBS: every verb on an application, reopen included,
    # belongs to the roles of its position.
    if kind == CaseKind.APPLICATION:
        return application_roles(settings, position, verb)
    if kind == CaseKind.COMPLAINT or verb in SENIOR_VERBS:
        return head_admin_role_ids(settings)
    if verb == "find":
        return staff_roles(settings)
    if verb == "release":
        return tuple(
            dict.fromkeys(
                roles_for(settings, kind, "take") + head_admin_role_ids(settings)
            )
        )
    if kind == CaseKind.BADGE:
        return general_admin_role_ids(settings)
    if kind == CaseKind.MAP:
        return map_reviewer_role_ids(settings)
    return admin_role_ids(settings)


def staff_roles(settings: Settings) -> tuple[int, ...]:
    return tuple(
        set(
            admin_role_ids(settings)
            + general_admin_role_ids(settings)
            + head_admin_role_ids(settings)
            + map_reviewer_role_ids(settings)
            + all_roles(settings)
        )
    )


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
    if not discord_id or not has_any_role(
        member, roles_for(settings, case.kind, verb, position)
    ):
        raise AccessDenied()
    # There is no senior override for a conflict, including read buttons and commands.
    if conflicted(case, discord_id, linked_uuids):
        raise AccessDenied()
    if (
        verb == "release"
        and case.assignee
        and case.assignee["discord_id"] != discord_id
        and not has_any_role(
            member,
            application_roles(settings, position, "approve")
            if case.kind == CaseKind.APPLICATION
            else head_admin_role_ids(settings),
        )
    ):
        raise AccessDenied()
