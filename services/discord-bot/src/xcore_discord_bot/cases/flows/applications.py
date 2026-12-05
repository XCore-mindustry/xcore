"""Staff applications from the website (``cases.application.submitted``).

The website takes the form; this flow re-checks everything it can before a case is opened,
because it alone opens one and does not trust the numbers the website saw. A failed check is
a refusal at intake: a ``case_refusals`` row (the website shows it) and a DM, no case.

Staff vote on the card. "Against" from a holder of the position's veto role (General Admin)
is a veto: with one, Approve needs "for" from more than half of the current holders. Votes and
the veto count only from people holding the role when Approve is pressed.
"""

from __future__ import annotations

import logging
from datetime import UTC, datetime, timedelta
from typing import Any

import discord
from pymongo.errors import DuplicateKeyError
from xcore_protocol.generated.cases import CasesApplicationSubmittedV1

from ...i18n import resolve_dm_locale, t
from ...permissions import has_any_role, member_role_ids
from ..cards import (
    add_sanctions,
    base_card,
    label,
    safe_text,
)
from ..model import (
    ActionFailed,
    Case,
    CaseKind,
    CaseRace,
    CaseStatus,
    Origin,
    Party,
    Resolution,
    event,
    utc,
)
from ..notify import Outcome
from ..positions import Position, is_open, positions
from ..registry import Action, Choice, Flow, FormField, flow_registry
from ..views import ActionContext
from ._history import audit_entry, history_rows

logger = logging.getLogger(__name__)
APPLICATION_EVENT = "cases.application.submitted"
REFUSALS = "case_refusals"
REFUSAL_TTL = timedelta(days=30)
RECENT_BAN = timedelta(days=30)
HISTORY = timedelta(days=90)
REASON_CODES = ("requirements", "answers", "activity", "closed", "other")
REJECT_REASONS = tuple(
    Choice(code, "applications-reject-" + code) for code in REASON_CODES
)
VOTES = {"vote_yes": "yes", "vote_no": "no", "vote_abstain": "abstain"}
ANSWERS = ("motivation", "experience", "mindustry")
# What retention erases from the case; status, dates and the reason stay.
PRIVATE_FIELDS = (*ANSWERS, "scenarios", "birth_month", "languages_other")


def _refusal_id(submission_id: str) -> str:
    return f"refused:{submission_id}"


def _when(value: object) -> datetime | None:
    if isinstance(value, datetime):
        return utc(value)
    if isinstance(value, int) and not isinstance(value, bool):
        return datetime.fromtimestamp(value / 1000, UTC)
    return None


def _unexpired(expiry: object, now: datetime) -> bool:
    # As the plugin reads it: no date, or not a date, is permanent.
    return not isinstance(expiry, datetime) or utc(expiry) > now


def _since(now: datetime, delta: timedelta) -> dict[str, Any]:
    # An audit row has either field, never both.
    cutoff = now - delta
    return {
        "$or": [
            {"created_at_epoch_ms": {"$gte": int(cutoff.timestamp() * 1000)}},
            {"occurred_at": {"$gte": cutoff}},
        ]
    }


def age_at(birth_month: str, at: datetime) -> int:
    year, month = (int(part) for part in birth_month.split("-"))
    # Only year and month are known: in the birth month the birthday has not come yet.
    return at.year - year - (1 if at.month <= month else 0)


def _check(name: str, ok: bool, hard: bool, **params: Any) -> dict[str, Any]:
    return {"name": name, "ok": ok, "hard": hard, "params": params}


async def _member(service, discord_id: str):
    guild = service.bot.get_guild(service.settings.discord_guild_id)
    if guild is None:
        # Not "not a member": the stream retries instead of refusing on a cold cache.
        raise RuntimeError("Discord guild is unavailable; application remains pending")
    member = guild.get_member(int(discord_id))
    if member is not None:
        return member
    try:
        return await guild.fetch_member(int(discord_id))
    except discord.NotFound:
        return None


async def _requirements(
    service, event: CasesApplicationSubmittedV1, position: Position, member
) -> dict[str, Any]:
    """The checks and the snapshot the card shows. Profiles appear by PID, never by UUID."""
    now = service.now()
    database = service.store.database
    players = [
        p
        for p in await service.player_store.find_players_by_discord_id(event.discordId)
        if p.uuid and not p.uuid.startswith("merged:")
    ]
    uuids = [p.uuid for p in players]
    ips = [p.ip for p in players if p.ip]
    in_force = 0
    recent_bans = 0
    sanctions: dict[str, Any] = {}
    if uuids:
        bans = {
            "$or": [{"uuid": {"$in": uuids}}, *([{"ip": {"$in": ips}}] if ips else [])]
        }
        rows = [row async for row in database["bans"].find(bans)]
        rows += [row async for row in database["mutes"].find({"uuid": {"$in": uuids}})]
        in_force = sum(1 for row in rows if _unexpired(row.get("expire_date"), now))
        recent_bans = await database["moderation_audit"].count_documents(
            {"action": "BAN", "target.uuid": {"$in": uuids}, **_since(now, RECENT_BAN)}
        )
        counts, history = await history_rows(
            service, {"target.uuid": {"$in": uuids}, **_since(now, HISTORY)}, 3
        )
        sanctions = {**counts, "last": [audit_entry(row, uuids) for row in history]}
    minutes = sum(p.total_play_time for p in players)
    first = min((w for p in players if (w := _when(p.created_at))), default=None)
    days = (now - first).days if first else 0
    joined = _when(getattr(member, "joined_at", None))
    guild_days = (now - joined).days if joined else 0
    game = position.require_game_account
    checks = [
        _check(
            "age",
            age_at(event.birthMonth, now) >= position.min_age,
            True,
            need=position.min_age,
        ),
        _check("account", bool(players), game),
        _check(
            "hours",
            minutes >= position.min_hours * 60,
            game,
            hours=round(minutes / 60, 1),
            need=position.min_hours,
        ),
        _check(
            "days", days >= position.min_days, game, days=days, need=position.min_days
        ),
        _check("month", event.playsOverMonth is True, game),
        _check("punishments", in_force == 0, game, count=in_force),
        _check("recent-ban", recent_bans == 0, game, count=recent_bans),
        _check("guild", member is not None, False),
    ]
    retry_at = None
    if position.min_guild_days:
        checks.append(
            _check(
                "guild-days",
                guild_days >= position.min_guild_days,
                True,
                days=guild_days,
                need=position.min_guild_days,
            )
        )
        if joined and guild_days < position.min_guild_days:
            retry_at = joined + timedelta(days=position.min_guild_days)
    return {
        "checks": checks,
        "profiles": [
            {
                "name": safe_text(p.nickname, secrets=uuids, limit=64),
                "pid": p.pid,
                "hours": round(p.total_play_time / 60, 1),
            }
            for p in players
        ],
        "sanctions": sanctions,
        "retry_at": retry_at,
    }


async def _cooldown_until(service, discord_id: str) -> datetime | None:
    rows = (
        service.store.database["cases"]
        .find(
            {
                "kind": CaseKind.APPLICATION.value,
                "opener.discord_id": discord_id,
                "status": CaseStatus.REJECTED.value,
            }
        )
        .sort("closed_at", -1)
        .limit(1)
    )
    async for row in rows:
        closed = _when(row.get("closed_at"))
        days = row.get("payload", {}).get("cooldown_days", 30)
        if closed and closed + timedelta(days=days) > service.now():
            return closed + timedelta(days=days)
    return None


async def _admission(
    service, event: CasesApplicationSubmittedV1, position: Position | None, member
) -> tuple[str | None, dict[str, Any]]:
    """``(refusal reason or None, evidence)``."""
    settings = service.settings
    if position is None or not await is_open(
        settings, service.store.database, event.position
    ):
        return "closed", {}
    if (
        member is not None
        and settings.cases_blacklist_role_id
        and settings.cases_blacklist_role_id in member_role_ids(member)
    ):
        return "blocked", {}
    dedup = f"application:{event.discordId}"
    if await service.store.by_dedup(CaseKind.APPLICATION, dedup) is not None:
        return "duplicate", {}
    if until := await _cooldown_until(service, event.discordId):
        return "cooldown", {"retry_at": until}
    # Questions changed between the form loading and the submission.
    if set(event.scenarios) != set(position.scenarios):
        return "outdated", {}
    evidence = await _requirements(service, event, position, member)
    if any(
        c["hard"] and not c["ok"] and c["name"] != "guild-days"
        for c in evidence["checks"]
    ):
        evidence["retry_at"] = None  # waiting would not be enough
    if any(c["hard"] and not c["ok"] for c in evidence["checks"]):
        return "requirements", evidence
    evidence.pop("retry_at")
    return None, evidence


async def _tell_refused(service, row: dict[str, Any]) -> None:
    """The refusal DM, once. A closed DM is final; anything else is retried by the stream."""
    if row.get("dm_done"):
        return
    discord_id = int(row["discord_id"])
    locale = await resolve_dm_locale(discord_id, service.store, row.get("locale"))
    text = t(locale, "applications-refused", reason=row["reason"])
    if row.get("retry_at"):
        retry = int(utc(row["retry_at"]).timestamp())
        text += "\n" + t(locale, "applications-retry-after", date=f"<t:{retry}:D>")
    bot = service.bot
    try:
        user = bot.get_user(discord_id) or await bot.fetch_user(discord_id)
        await user.send(text, allowed_mentions=discord.AllowedMentions.none())
    except discord.HTTPException as error:
        if error.status not in {403, 404}:
            raise
    await service.store.database[REFUSALS].update_one(
        {"_id": row["_id"]}, {"$set": {"dm_done": True}}
    )


async def _refuse(
    service, event: CasesApplicationSubmittedV1, reason: str, retry_at=None
) -> None:
    now = service.now()
    refusals = service.store.database[REFUSALS]
    row = {
        "_id": _refusal_id(event.submissionId),
        "kind": CaseKind.APPLICATION.value,
        "submission_id": event.submissionId,
        "discord_id": event.discordId,
        "locale": event.locale.value,
        "reason": reason,
        # Intake refusals never start the pause that follows a rejection.
        "cooldown": False,
        "retry_at": retry_at,
        "created_at": now,
        "expires_at": now + REFUSAL_TTL,
    }
    try:
        await refusals.insert_one(row)
    except DuplicateKeyError:
        row = await refusals.find_one({"_id": row["_id"]}) or row
    await _tell_refused(service, row)


async def submitted(service, event: CasesApplicationSubmittedV1) -> None:
    """``cases.application.submitted``. Raising leaves the event to the stream's retry.

    A redelivery finds the case by ``submissionId``, then the refusal, before any check runs.
    """
    service.registry.require(CaseKind.APPLICATION)
    if not service.storage_available:
        raise RuntimeError("Case storage is unavailable; application remains pending")
    existing = await service.store.by_submission(event.submissionId)
    if existing is not None:
        await service.resume_creation(existing.number)
        return
    refused = await service.store.database[REFUSALS].find_one(
        {"_id": _refusal_id(event.submissionId)}
    )
    if refused is not None:
        await _tell_refused(service, refused)
        return
    position = positions(service.settings).get(event.position)
    member = await _member(service, event.discordId)
    reason, evidence = await _admission(service, event, position, member)
    if reason is None and position is not None:
        payload = {
            "position": event.position,
            "birth_month": event.birthMonth,
            "languages": list(event.languages),
            "timezone": event.timezone,
            "hours_per_week": event.hoursPerWeek,
            "motivation": event.motivation,
            "scenarios": dict(event.scenarios),
            "plays_over_month": event.playsOverMonth,
            "cooldown_days": position.cooldown_days,
            # The approve form is built from the case alone.
            "trial_role": bool(position.trial_role),
        }
        for name, value in (
            ("languages_other", event.languagesOther),
            ("experience", event.experience),
            ("mindustry", event.mindustry),
        ):
            if value is not None:
                payload[name] = value
        try:
            # No ``member``: the blocking role is checked above, and a web opener has none.
            await service.open(
                kind=CaseKind.APPLICATION,
                origin=Origin("web", event.submissionId, event.locale.value),
                opener=Party(
                    discord_id=event.discordId,
                    discord_name=safe_text(event.discordName, limit=64),
                ),
                payload=payload,
                evidence=evidence,
                dedup_key=f"application:{event.discordId}",
            )
            return
        except CaseRace:
            # Another active application took the dedup index in between.
            reason = "duplicate"
    await _refuse(service, event, reason or "closed", evidence.get("retry_at"))


# --- the card -----------------------------------------------------------------------------------


def _check_line(locale: str, check: dict[str, Any]) -> str:
    mark = "✅" if check["ok"] else "❌" if check["hard"] else "⚠️"
    return f"{mark} " + t(
        locale, "applications-check-" + check["name"], **check["params"]
    )


def _votes_text(case: Case, locale: str) -> str:
    votes = case.payload.get("votes", [])
    line = t(
        locale,
        "applications-votes-count",
        yes=sum(v["vote"] == "yes" for v in votes),
        no=sum(v["vote"] == "no" for v in votes),
        abstain=sum(v["vote"] == "abstain" for v in votes),
    )
    vetoes = [f"<@{v['discord_id']}>" for v in votes if v.get("veto")]
    if vetoes:
        line += "\n" + t(locale, "applications-veto-by", names=", ".join(vetoes))
    return line


def card(case: Case, locale: str) -> discord.Embed:
    embed = base_card(case, locale, reasons=REJECT_REASONS)
    p = case.payload
    if case.resolution and case.resolution.code == "accepted":
        for index, field in enumerate(embed.fields):
            if field.name == t(locale, "cases-resolution"):
                embed.set_field_at(
                    index,
                    name=field.name,
                    value=t(locale, "applications-resolution-accepted"),
                    inline=False,
                )
            elif field.name == t(locale, "cases-reason"):
                embed.set_field_at(
                    index,
                    name=t(locale, "applications-message"),
                    value=field.value,
                    inline=False,
                )
    embed.add_field(
        name=t(locale, "applications-position"),
        value=label(locale, "applications-position-", p.get("position", "")),
    )
    if p.get("birth_month"):
        embed.add_field(
            name=t(locale, "applications-age"),
            value=str(age_at(p["birth_month"], case.created_at)),
        )
    languages = ", ".join(p.get("languages", []))
    if p.get("languages_other"):
        languages = ", ".join(
            filter(None, (languages, safe_text(p["languages_other"], limit=100)))
        )
    embed.add_field(
        name=t(locale, "applications-languages"), value=languages or "—", inline=False
    )
    embed.add_field(
        name=t(locale, "applications-availability"),
        value=t(
            locale,
            "applications-availability-text",
            timezone=safe_text(p.get("timezone"), limit=64),
            hours=p.get("hours_per_week", 0),
        ),
        inline=False,
    )
    profiles = case.evidence.get("profiles", [])
    embed.add_field(
        name=t(locale, "applications-profiles"),
        value="\n".join(
            t(
                locale,
                "applications-profile",
                name=row["name"],
                pid=row["pid"],
                hours=row["hours"],
            )
            for row in profiles
        )[:1024]
        or t(locale, "applications-no-profiles"),
        inline=False,
    )
    checks = case.evidence.get("checks", [])
    if checks:
        embed.add_field(
            name=t(locale, "applications-checks"),
            value="\n".join(_check_line(locale, c) for c in checks)[:1024],
            inline=False,
        )
    add_sanctions(embed, case, locale)
    embed.add_field(
        name=t(locale, "applications-votes"),
        value=_votes_text(case, locale),
        inline=False,
    )
    if p.get("interview"):
        embed.add_field(
            name=t(locale, "applications-interview"),
            value=f"<@{p['interview']['discord_id']}>",
            inline=False,
        )
    return embed


# --- hooks --------------------------------------------------------------------------------------


async def on_created(service, case: Case) -> None:
    # The answers are evidence (cards.application_answers): a repaired post gets them again.
    await service.notifier.send(
        service,
        case,
        Outcome(case.opener, "application_received", "applications-received"),
    )


def outcomes(case: Case) -> list[Outcome]:
    resolution = case.resolution
    if resolution is None:
        return []
    details = (
        "\n> " + safe_text(resolution.reason_text, limit=1000).replace("\n", "\n> ")
        if resolution.reason_text
        else ""
    )
    if resolution.code == "accepted":
        return [
            Outcome(
                case.opener,
                "application_accepted",
                "applications-outcome-accepted",
                params={"details": details},
            )
        ]
    closed = case.closed_at or case.updated_at
    retry = closed + timedelta(days=case.payload.get("cooldown_days", 30))
    return [
        Outcome(
            case.opener,
            "application_rejected",
            "applications-outcome-rejected",
            params={
                "reason": resolution.reason_code or "other",
                "details": details,
                "date": f"<t:{int(retry.timestamp())}:D>",
            },
        )
    ]


async def purge(service, case: Case) -> None:
    """Retention: answers and the birth month go, and so do their messages in the post.

    ``progress.retention_done`` is set last, after Discord and the card show the purge.
    """
    if case.progress.get("retention_done") or not retention_due(service, case):
        return
    thread_id = case.discord.get("thread_id")
    # Every answer message the evidence step posted, by ID: the text can change with the
    # language or Discord's trimming. Staff discussion stays.
    posted = [
        int(row["data"]["message_id"])
        for row in case.events
        if row.get("type") == "evidence_posted"
        and row.get("data", {}).get("message_id")
    ]
    if thread_id and posted:
        try:
            thread = await service.threads.channel(thread_id)
        except discord.NotFound:
            thread = None  # the post is gone, and its messages with it
        # Anything else (Forbidden, 5xx) raises: nothing is unset, the next pass retries.
        if thread is not None:
            if thread.archived:
                await thread.edit(archived=False)
            for message_id in posted:
                try:
                    message = await thread.fetch_message(message_id)
                    await message.delete()
                except discord.NotFound:
                    continue  # already gone, also when deleted between fetch and delete
    await service.checkpoint(
        case.number,
        unset_fields=tuple(f"payload.{name}" for name in PRIVATE_FIELDS),
        event_type="evidence_cleared",
    )
    # Not ``project``: it swallows a failed render, and the old card still shows the age.
    async with service._lock(f"projection:{case.number}"):
        await service.threads.render(service, await service.get(case.number))
    await service.checkpoint(case.number, set_fields={"progress.retention_done": True})


def retention_due(service, case: Case) -> bool:
    cutoff = service.now() - timedelta(
        days=service.settings.cases_evidence_retention_days
    )
    return bool(
        case.closed_at
        and case.closed_at <= cutoff
        or case.active
        and case.created_at <= cutoff
    )


# --- buttons ------------------------------------------------------------------------------------


def _position(context: ActionContext) -> Position | None:
    return positions(context.service.settings).get(
        context.case.payload.get("position", "")
    )


async def vote(context: ActionContext) -> str:
    choice = VOTES[context.verb]
    position = _position(context)
    row = {
        "discord_id": str(context.member.id),
        "name": safe_text(context.member.display_name, limit=64),
        "vote": choice,
        # Shown on the card; Approve counts the veto again from the roles held then.
        "veto": choice == "no"
        and position is not None
        and has_any_role(context.member, position.veto_roles),
    }
    service = context.service
    for _ in range(5):
        case = await service.get(context.case.number)
        if not case.actionable or case.pending_action:
            raise CaseRace()
        votes = [
            v
            for v in case.payload.get("votes", [])
            if v["discord_id"] != row["discord_id"]
        ]
        try:
            await service.store.cas(
                case,
                set_fields={"payload.votes": [*votes, row]},
                event=event("voted", context.actor, service.now(), vote=choice),
            )
            break
        except CaseRace:
            continue
    else:
        raise CaseRace()
    return t(context.locale, "applications-voted-" + choice)


async def show_votes(context: ActionContext) -> str:
    votes = context.case.payload.get("votes", [])
    if not votes:
        return t(context.locale, "applications-no-votes")
    return "\n".join(
        f"{t(context.locale, 'applications-vote-' + v['vote'])}: <@{v['discord_id']}>"
        + (" (" + t(context.locale, "applications-veto") + ")" if v.get("veto") else "")
        for v in votes
    )[:1900]


async def interview(context: ActionContext) -> str:
    """Tell the applicant who will contact them. The DM is sent once; a press after a failed
    delivery sends only what is missing."""
    service, case = context.service, context.case
    if not case.assignee or not case.assignee.get("discord_id"):
        raise ActionFailed(t(context.locale, "applications-interview-take-first"))
    if not case.payload.get("interview"):
        case = await service.store.cas(
            case,
            set_fields={
                "payload.interview": {
                    "discord_id": case.assignee["discord_id"],
                    "at": service.now(),
                }
            },
            event=event("interview", context.actor, service.now()),
        )
    await service.notifier.send(
        service,
        case,
        Outcome(
            case.opener,
            "application_interview",
            "applications-interview-dm",
            params={"name": f"<@{case.payload['interview']['discord_id']}>"},
        ),
    )
    return t(context.locale, "applications-interview-sent")


def _quorum(context: ActionContext, case: Case, position: Position) -> None:
    """Refuse an approval against a veto unless more than half of the veto role is for it."""
    guild = context.service.bot.get_guild(context.service.settings.discord_guild_id)
    roles = [guild.get_role(r) if guild else None for r in position.veto_roles]
    if guild is None and position.veto_roles:
        roles = [None]
    if None in roles and any(v.get("veto") for v in case.payload.get("votes", [])):
        # A veto is on record and its role cannot be read: never approve past it blind.
        raise ActionFailed(t(context.locale, "applications-veto-unknown"))
    holders: set[int] = set()
    for role in roles:
        holders.update(
            m.id
            for m in getattr(role, "members", ())
            if not m.bot and str(m.id) != case.opener.discord_id
        )
    votes = {int(v["discord_id"]): v["vote"] for v in case.payload.get("votes", [])}
    vetoes = [i for i in holders if votes.get(i) == "no"]
    yes = sum(votes.get(i) == "yes" for i in holders)
    need = len(holders) // 2 + 1
    if vetoes and yes < need:
        raise ActionFailed(
            t(
                context.locale,
                "applications-vetoed",
                names=", ".join(f"<@{i}>" for i in vetoes),
                yes=yes,
                total=len(holders),
                need=need,
            )
        )


def approve_form(case: Case, locale: str) -> tuple[FormField, ...]:
    message = FormField(
        "message",
        "applications-approve-message",
        required=False,
        paragraph=True,
        max_length=1000,
    )
    if not case.payload.get("trial_role"):
        return (message,)
    return (
        message,
        FormField(
            "trial_role",
            "applications-approve-trial",
            choices=(
                Choice("no", "applications-trial-no"),
                Choice("yes", "applications-trial-yes"),
            ),
        ),
    )


async def approve(context: ActionContext) -> Case:
    position = _position(context)

    grant = context.values.get("trial_role") == "yes"

    async def action(case: Case) -> Resolution:
        if position is not None:
            _quorum(context, case, position)
        # Under this press's claim, so a concurrent Approve cannot swap in its own choice.
        # ``on_closed`` gives the role once the approval is stored, and retries a failure.
        await context.service.checkpoint(
            case.number,
            set_fields={"payload.grant_trial": grant},
            action_token=(case.pending_action or {})["token"],
        )
        return Resolution(
            "accepted",
            reason_text=(context.values.get("message") or "").strip() or None,
        )

    return await context.run(action)


async def on_closed(service, case: Case) -> None:
    if not (
        case.resolution
        and case.resolution.code == "accepted"
        and case.payload.get("grant_trial")
    ):
        return
    position = positions(service.settings).get(case.payload.get("position", ""))
    if position is None or not position.trial_role:
        return
    applicant = await _member(service, str(case.opener.discord_id))
    if applicant is None:
        logger.warning("Case #%s: the applicant left; no trial role given", case.number)
        return
    if position.trial_role not in member_role_ids(applicant):
        await applicant.add_roles(
            discord.Object(id=position.trial_role),
            reason=f"Application #{case.number} approved",
        )


def _taken(case: Case) -> bool:
    return case.status == CaseStatus.TAKEN


APPLICATION_FLOW = flow_registry.register(
    Flow(
        kind=CaseKind.APPLICATION,
        card_builder=card,
        actions=(
            Action(
                "vote_yes",
                "applications-button-yes",
                vote,
                style=discord.ButtonStyle.success,
            ),
            Action(
                "vote_no",
                "applications-button-no",
                vote,
                style=discord.ButtonStyle.danger,
            ),
            Action("vote_abstain", "applications-button-abstain", vote),
            Action("votes", "applications-button-votes", show_votes),
            Action(
                "interview", "applications-button-interview", interview, visible=_taken
            ),
            Action(
                "approve",
                "applications-button-approve",
                approve,
                style=discord.ButtonStyle.primary,
                fields=approve_form,
            ),
        ),
        reject_reasons=REJECT_REASONS,
        on_created=on_created,
        on_closed=on_closed,
        outcomes=outcomes,
        reconcile=purge,
        event_hooks={APPLICATION_EVENT: submitted},
    )
)
