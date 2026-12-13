"""Public map review. Stored attachment identity and review hash bind every Accept."""

from __future__ import annotations

import hashlib
import logging
from dataclasses import asdict, replace
from datetime import timedelta

import discord

from ...i18n import t
from ...map_backups import post_maps_log
from ...map_freezes import frozen
from ...map_installs import WRITTEN, post_installs, update_installs
from ...map_list import map_text
from ...staff_actions import (
    Actor,
    MapReview,
    MapUploadFile,
    MapUploadTimeout,
    perform_map_upload,
    prepare_map_upload,
)
from ..cards import safe_text
from ..model import (
    ActionFailed,
    Case,
    CaseKind,
    CaseRace,
    Resolution,
)
from ..notify import Outcome
from ..registry import Action, Flow, FormField, flow_registry
from ..views import ActionContext
from .badges import grant_map_maker, linked_players
from .map_choices import _expected_file, choose_installation
from .map_review import (
    _attachment,
    _file,
    _latest,
    _matches_file,
    _refresh,
    _revision,
    _unknown,
    intake,
    on_created,
    on_message,
    on_thread_create,
    recheck,
)
from .map_review_card import card_builder

__all__ = [
    "MAP_FLOW",
    "accept",
    "card_builder",
    "intake",
    "on_closed",
    "on_created",
    "on_message",
    "on_thread_create",
    "outcomes",
    "recheck",
    "reconcile",
    "request_changes",
]

logger = logging.getLogger(__name__)

BADGE_WINDOW = timedelta(days=30)


async def request_changes(context: ActionContext):
    """Send the map back to its author with what to fix. The review stays open; the
    author's next file is checked again on its own and clears the request."""
    service = context.service
    async with service._lock(f"map-file:{context.case.number}"):
        case = await service.get(context.case.number)
        await service.authorize(case, context.member, "changes")
        if not case.actionable or case.pending_action:
            raise CaseRace()
        reason = context.values.get("reason_text", "").strip()
        await service.checkpoint(
            case.number,
            set_fields={
                "payload.changes_requested": {
                    "reason": reason,
                    "by_discord_id": str(context.member.id),
                    "by_name": getattr(context.member, "display_name", "") or "",
                    "at": service.now(),
                }
            },
        )
        thread = await service.threads.channel(case.discord["thread_id"])
        author = case.opener.discord_id
        await thread.send(
            t(
                case.origin.locale,
                "maps-changes-requested-note",
                user=f"<@{author}>",
                reason=safe_text(reason, limit=1500),
            ),
            allowed_mentions=discord.AllowedMentions(
                everyone=False,
                roles=False,
                users=[discord.Object(int(author))] if author else False,
            ),
        )
    await service.project(case.number)
    return t(context.locale, "maps-changes-requested")


def _ready(case, locale):
    if _unknown(case):
        raise ActionFailed(t(locale, "maps-upload-unknown"))
    if (
        case.payload.get("validation_error")
        or not case.payload.get("sha256")
        or case.payload.get("inspection_mismatch")
    ):
        raise ActionFailed(t(locale, "maps-not-valid"))


async def accept(context: ActionContext):
    case = context.case
    _ready(case, context.locale)
    stamp = context.values.setdefault("review_stamp", case.payload["review_stamp"])
    if stamp != case.payload["review_stamp"]:
        raise ActionFailed(t(context.locale, "maps-review-changed"))
    selected = await choose_installation(context)
    if selected is None:
        return None
    server, target_name = selected

    try:
        closed = await context.run(
            lambda claimed: _upload(context, claimed, stamp, server, target_name)
        )
    finally:
        current = await context.service.get(case.number)
        if current.actionable and not current.pending_action and not _unknown(current):
            thread = await context.service.threads.channel(current.discord["thread_id"])
            latest = await _latest(thread)
            if latest is not None:
                await on_message(context.service, latest)
        await context.service.project(case.number)
    if context.values.get("others") == "all":
        await _update_others(context, closed, server)
    return closed


async def _upload(
    context: ActionContext, claimed: Case, stamp: str, server: str, target_name: str
) -> Resolution:
    _ready(claimed, context.locale)
    if claimed.payload["review_stamp"] != stamp:
        raise ActionFailed(t(context.locale, "maps-review-changed"))
    thread = await context.service.threads.channel(claimed.discord["thread_id"])
    attachment = await _attachment(context.service, claimed, locale=context.locale)
    if hashlib.sha256(await attachment.read()).hexdigest() != claimed.payload["sha256"]:
        raise ActionFailed(t(context.locale, "maps-file-changed"))
    author = Actor(
        claimed.opener.discord_id,
        claimed.opener.discord_name or "",
        claimed.payload.get("creator_handle"),
    )
    # A fix of someone else's map keeps its creator; the post's author fixed it.
    mode = context.values.get("creator", "author")
    fixer = author if mode in {"original", "unknown"} else None
    creator = (
        Actor(
            context.values["creator_id"],
            context.values.get("creator_name", ""),
            context.values.get("creator_handle") or None,
        )
        if mode == "original"
        else None
        if mode == "unknown"
        else author
    )
    files = [
        MapUploadFile(attachment.url, target_name, **_expected_file(context.values))
    ]
    uploader = Actor(
        str(context.member.id),
        context.member.display_name,
        getattr(context.member, "name", None),
    )
    # Validate the common slash payload before recording an uncertain external action.
    prepare_map_upload(server, files, uploader, creator)
    if claimed.pending_action is None:
        raise CaseRace()
    token = claimed.pending_action["token"]
    await context.service.checkpoint(
        claimed.number,
        action_token=token,
        set_fields={
            "payload.server": server,
            "payload.target_file": target_name,
            "payload.fixer": asdict(fixer) if fixer else None,
            "payload.upload_attempt": {
                "state": "unknown",
                "token": token,
                "server": server,
            },
        },
        unset_fields=("payload.badge_state",),
    )
    latest = await _latest(thread)
    if latest is None or not _matches_file(claimed, latest, _file(latest)):
        # Nothing was sent: release only this pre-dispatch marker so the newer file
        # can be reviewed after the action guard is released.
        await context.service.checkpoint(
            claimed.number,
            action_token=token,
            unset_fields=(
                "payload.upload_attempt",
                "payload.server",
                "payload.target_file",
            ),
        )
        raise ActionFailed(t(context.locale, "maps-review-changed"))
    try:
        result = await perform_map_upload(
            context.service.bot,
            server,
            files,
            uploader,
            creator,
            case_number=claimed.number,
            case_action_token=token,
            request_id=f"map:{claimed.number}:{token}",
            reviewed_sha256=claimed.payload["sha256"],
            review=MapReview(
                claimed.number,
                claimed.discord.get("thread_id"),
                _revision(claimed),
                fixer,
            ),
        )
    except MapUploadTimeout as error:
        raise ActionFailed(t(context.locale, "maps-upload-unknown")) from error
    status = result.results[0]
    if status.status.value != "installed":
        await context.service.checkpoint(
            claimed.number,
            action_token=token,
            set_fields={
                "payload.upload_attempt.state": "result",
                "payload.last_upload": {
                    "server": server,
                    "file_name": status.fileName,
                    "status": status.status.value,
                    "detail": status.detail or "",
                },
            },
        )
        raise ActionFailed(
            t(
                context.locale,
                "maps-upload-result",
                file=safe_text(status.fileName),
                status=t(context.locale, "maps-upload-status-" + status.status.value),
                detail=safe_text(status.detail),
            )
        )
    await context.service.checkpoint(
        claimed.number,
        action_token=token,
        set_fields={
            "payload.upload_attempt.state": "installed",
            "payload.pending_badge": fixer is None and not _is_update(claimed),
        },
        unset_fields=("payload.last_upload",),
    )
    staff = context.service.settings.cases_staff_locale
    await post_maps_log(
        context.service.bot,
        t(
            staff,
            "maps-log-accepted",
            user=f"<@{context.member.id}>",
            number=claimed.number,
            file="`" + map_text(status.fileName, 100, inline_code=True) + "`",
            server=map_text(server, inline_code=True),
        )
        + (
            " · "
            + t(
                staff,
                "maps-upload-note-replaced",
                source="`"
                + map_text(claimed.payload["file_name"], 100, inline_code=True)
                + "`",
            )
            if target_name != claimed.payload["file_name"]
            else ""
        )
        + f" <#{claimed.discord['thread_id']}>",
    )
    return Resolution(
        "accepted",
        audit_id=result.audit_id,
        server=server,
        file_name=status.fileName,
    )


async def _update_others(context: ActionContext, closed: Case, server: str) -> None:
    """After an accepted update: the same revision over the post's file on every other
    server that holds it. Each server answers on its own; a frozen one is left alone, and
    any that was not written is named with ``/maps install`` to retry."""
    if not closed.resolution or closed.resolution.code != "accepted":
        return
    bot = context.service.bot
    staff = context.service.settings.cases_staff_locale
    try:
        thread = await context.service.threads.channel(closed.discord["thread_id"])
        others = [
            s.name for s in bot.container.servers.get_all_servers() if s.name != server
        ]
        installs = await post_installs(bot, thread.id, others)
        held = {i.server for i in installs if await frozen(bot, i.server) is not None}
        results = await update_installs(
            bot,
            case=closed,
            thread=thread,
            installs=[i for i in installs if i.server not in held],
            uploader=Actor(
                str(context.member.id),
                context.member.display_name,
                getattr(context.member, "name", None),
            ),
        )
        lines = [
            t(
                staff,
                "maps-others-note",
                user=f"<@{context.member.id}>",
                number=closed.number,
            )
        ]
        lines += [
            "• "
            + t(
                staff,
                "maps-others-row",
                server=map_text(name, inline_code=True),
                status=t(staff, "maps-upload-label-" + status),
            )
            for name, status in results
        ]
        lines += [
            "• "
            + t(staff, "maps-others-frozen", server=map_text(name, inline_code=True))
            for name in sorted(held)
        ]
        if any(status not in WRITTEN for _, status in results) or held:
            lines.append(t(staff, "maps-others-retry"))
        text = "\n".join(lines)[:2000]
        await thread.send(text, allowed_mentions=discord.AllowedMentions.none())
        await post_maps_log(bot, text + f" <#{thread.id}>")
    except Exception:  # The accepted upload stands; the others can be updated by hand.
        logger.exception(
            "Could not update the other servers of case #%s", closed.number
        )


async def _badge(service, case):
    if (
        not case.resolution
        or case.resolution.code != "accepted"
        or not case.closed_at
        or not timedelta(0) <= service.now() - case.closed_at <= BADGE_WINDOW
    ):
        return
    await service.checkpoint(case.number, set_fields={"payload.pending_badge": True})
    try:
        result = await grant_map_maker(
            service,
            case.opener.discord_id,
            actor=Actor(case.resolution.by_discord_id, case.resolution.by_name or ""),
            request_id=f"map-maker:{case.number}",
        )
    except Exception as error:  # noqa: BLE001 -- recorded; reconcile retries the pending badge
        await service._note_error(case.number, "map_maker", error)
        return
    await service.checkpoint(
        case.number,
        set_fields={
            "payload.badge_state": result,
        },
        unset_fields=("payload.pending_badge",) if result == "complete" else (),
    )
    if result == "link_needed":
        await service.threads.post_note(
            case, t(case.origin.locale, "maps-badge-link-needed")
        )


def _is_update(case: Case) -> bool:
    """A later revision of a map this post already had accepted."""
    return bool((case.payload.get("installed") or {}).get("case"))


def _earns_badge(case: Case) -> bool:
    """Map Maker is for creating a map: an update was earned by the first accepted
    revision, and a fix of someone else's map is not its creation."""
    return not _is_update(case) and not case.payload.get("fixer")


def _outcome_key(case: Case) -> str:
    if case.resolution is None or case.resolution.code != "accepted":
        return "maps-outcome-rejected"
    if case.payload.get("fixer"):
        return "maps-outcome-fixed"
    return "maps-outcome-updated" if _is_update(case) else "maps-outcome-accepted"


def outcomes(case):
    recipient = case.progress.get("map_outcome", {})
    if recipient.get("closed_at") != case.closed_at:
        return ()
    party = replace(case.opener, player_uuid=recipient.get("player_uuid"))
    secrets = (party.player_uuid or "",)
    accepted = case.resolution.code == "accepted"
    params = (
        {
            "file": safe_text(
                case.resolution.file_name or case.payload.get("file_name"),
                secrets=secrets,
            ),
            "server": safe_text(case.resolution.server, secrets=secrets),
        }
        if accepted
        else {
            "reason": safe_text(
                case.resolution.reason_text or case.resolution.reason_code,
                secrets=secrets,
            )
        }
    )
    params["map"] = safe_text(
        case.payload.get("info", {}).get("name") or case.payload.get("file_name"),
        secrets=secrets,
    )
    return (
        Outcome(
            party,
            "map_accepted" if accepted else "map_rejected",
            _outcome_key(case),
            params,
        ),
    )


async def on_closed(service, case):
    if case.progress.get("map_outcome", {}).get("closed_at") != case.closed_at:
        players = await linked_players(service, case.opener.discord_id)
        case = await service.checkpoint(
            case.number,
            set_fields={
                "progress.map_outcome": {
                    "closed_at": case.closed_at,
                    "player_uuid": players[0].uuid if len(players) == 1 else None,
                }
            },
        )
    if case.resolution.code == "accepted" and _unknown(case):
        case = await service.checkpoint(
            case.number, set_fields={"payload.upload_attempt.state": "installed"}
        )
    if (
        case.resolution.code == "accepted"
        and case.payload.get("badge_state") != "complete"
        and _earns_badge(case)
    ):
        await _badge(service, case)
    outcome = outcomes(case)[0]
    await service.threads.post_note(
        case,
        t(
            case.origin.locale,
            outcome.message_key,
            number=case.number,
            **outcome.params,
        ),
    )


async def reconcile(service, case):
    if (
        case.actionable
        and not case.pending_action
        and not _unknown(case)
        and "deep_checks_pending" in case.flags
    ):
        async with service._lock(f"map-file:{case.number}"):
            current = await service.get(case.number)
            if (
                current.actionable
                and not current.pending_action
                and not _unknown(current)
            ):
                await _refresh(service, current)
        await service.project(case.number)
    elif case.payload.get("pending_badge") and _earns_badge(case):
        if (
            case.resolution
            and case.resolution.code == "accepted"
            and case.closed_at
            and service.now() - case.closed_at <= BADGE_WINDOW
            and not case.progress.get("outcomes_done")
        ):
            await service.finish_close(case.number)
            return
        await _badge(service, case)
        await service.project(case.number)


MAP_FLOW = flow_registry.register(
    Flow(
        kind=CaseKind.MAP,
        card_builder=card_builder,
        takeable=False,
        actions=(
            Action(
                "accept",
                "maps-accept",
                accept,
                style=discord.ButtonStyle.success,
                label_for=lambda case: (
                    "maps-update" if case.payload.get("installed") else "maps-accept"
                ),
            ),
            Action(
                "changes",
                "maps-changes-button",
                request_changes,
                fields=(
                    FormField("reason_text", "maps-changes-reason", paragraph=True),
                ),
            ),
            Action("recheck", "maps-recheck", recheck),
        ),
        on_thread_create=on_thread_create,
        on_message=on_message,
        on_created=on_created,
        on_closed=on_closed,
        outcomes=outcomes,
        reconcile=reconcile,
    )
)
