"""Collect, inspect and preview submissions, including replacement files."""

from __future__ import annotations

import asyncio
import io
import json
import logging
from uuid import uuid4

import discord
from xcore_protocol.generated.maps import MapsInspectResponseV1

from ...bus.transport import RpcError
from ...i18n import resolve_dm_locale, t
from ...map_list import map_text
from ...retry import TRANSIENT_EXCEPTIONS
from ...rpc.mindustry_rpc import NoLiveServerError
from ...services.map_images import (
    MapImageKind,
    MapRef,
    RendererBusy,
    RendererUnavailable,
    RenderStyle,
)
from ..model import (
    ActionFailed,
    Case,
    CaseKind,
    CaseRace,
    Origin,
    Party,
    event,
    utc,
)
from ..msav import InvalidMsav, data_patches, map_file_name, validate_msav
from ..views import ActionContext

logger = logging.getLogger(__name__)

# A busy renderer is asked again a few times; reviewers can always open the file in game.
# The same default render /map shows, so an accepted map's render is already cached.
REVIEW_STYLE = RenderStyle()
PREVIEW_ATTEMPTS = 3
PREVIEW_RETRY_SECONDS = 20.0
# Renders on their way into a thread, by (thread, file hash): kept so the task is not
# collected and so a recheck while one runs does not start a second.
_previews: dict[tuple[int, str], asyncio.Task[None]] = {}


def _belongs(service, thread) -> bool:
    return (
        service.registry.enabled(CaseKind.MAP)
        and getattr(thread, "parent_id", None) == service.settings.discord_maps_forum_id
        and getattr(getattr(thread, "guild", None), "id", None)
        == service.settings.discord_guild_id
    )


def _ignored(service, thread) -> bool:
    ignored = {v.strip() for v in service.settings.maps_ignored_tags.split(",")}
    return any(tag.name in ignored for tag in thread.applied_tags)


def _profile(service, thread) -> str | None:
    profiles = {}
    for pair in service.settings.maps_tag_profiles.split(","):
        name, sep, profile = pair.partition("=")
        if sep and name.strip() and profile.strip():
            profiles[name.strip()] = profile.strip()
    return next(
        (profiles[tag.name] for tag in thread.applied_tags if tag.name in profiles),
        None,
    )


def _file(message):
    return next(
        (a for a in reversed(message.attachments) if map_file_name(a.filename)),
        None,
    )


def _identity(message, attachment) -> dict:
    return {
        "message_id": str(message.id),
        "attachment_id": str(attachment.id),
        "file_name": map_file_name(attachment.filename),
        "size": attachment.size,
    }


def _matches_file(case: Case, message, attachment) -> bool:
    return all(
        case.payload[key] == value
        for key, value in _identity(message, attachment).items()
    )


def _unknown(case: Case) -> bool:
    return case.payload.get("upload_attempt", {}).get("state") == "unknown"


async def _starter(thread):
    for attempt in range(3):
        try:
            return await thread.fetch_message(thread.id)
        except discord.NotFound:
            if attempt == 2:
                raise
            await asyncio.sleep(0.25)


async def _latest(thread):
    # A long discussion must not make a newer author file disappear from selection.
    async for message in thread.history(limit=None):
        if (
            str(message.author.id) == str(thread.owner_id)
            and not message.author.bot
            and _file(message)
        ):
            return message
    message = await _starter(thread)
    return (
        message
        if str(message.author.id) == str(thread.owner_id) and _file(message)
        else None
    )


async def _request_file(service, thread, locale):
    # Before a case exists there is no projection to own this prompt. Adopt a sent prompt
    # after a crash, just as the core adopts a review card by its footer.
    content = t(locale, "maps-file-needed")
    if not await service.threads._has_content(thread, content):
        await thread.send(content, allowed_mentions=discord.AllowedMentions.none())


def _order(case: Case) -> tuple[int, int]:
    return int(case.payload["message_id"]), int(case.payload["attachment_id"])


def _revision(case: Case) -> int:
    return int(case.payload.get("revision") or 1)


def _installed_after(case: Case) -> dict | None:
    """Where this post's map is installed once ``case`` is closed: the server and file of
    its accepted upload, else what it was before."""
    if (
        case.resolution
        and case.resolution.code == "accepted"
        and case.resolution.server
    ):
        return {
            "server": case.resolution.server,
            "file_name": case.resolution.file_name,
            "case": case.number,
            "revision": _revision(case),
            "sha256": case.payload.get("sha256"),
        }
    return case.payload.get("installed")


def _summary(case: Case) -> dict:
    """What the next revision's card compares itself with."""
    info = case.payload.get("info", {})
    patches = next(
        (
            f.get("count") or 1
            for f in case.payload.get("findings", [])
            if f.get("code") == "data-patches"
        ),
        0,
    )
    return {
        "case": case.number,
        "revision": _revision(case),
        "status": case.status.value,
        "sha256": case.payload.get("sha256"),
        "size": case.payload.get("size"),
        "width": info.get("width"),
        "height": info.get("height"),
        "cores": info.get("coresByTeam"),
        "patches": patches,
    }


async def _open_review(
    service, thread, message, attachment, author, *, previous, installed
):
    """Open the review of one file: the post's first, or a later revision of it."""
    locale = await resolve_dm_locale(thread.owner_id, service.store)
    payload = {
        **_identity(message, attachment),
        "profile": _profile(service, thread),
        "creator_handle": getattr(author, "name", None),
        "review_stamp": uuid4().hex,
    }
    submission = f"map:{thread.id}"
    if previous is not None:
        payload.update(
            revision=_revision(previous) + 1,
            previous=_summary(previous),
        )
        submission += f":{attachment.id}"
    if installed:
        payload["installed"] = installed
    return await service.open(
        kind=CaseKind.MAP,
        origin=Origin("forum", submission, locale),
        opener=Party(discord_id=str(thread.owner_id), discord_name=author.display_name),
        payload=payload,
        dedup_key=f"map:{thread.id}",
        flags=("deep_checks_pending",),
        discord={"forum_id": str(thread.parent_id), "thread_id": str(thread.id)},
        member=author if isinstance(author, discord.Member) else None,
    )


async def _author(service, thread, message):
    if message is not None:
        return message.author
    return service.bot.get_user(thread.owner_id) or await service.bot.fetch_user(
        thread.owner_id
    )


async def intake(
    service, thread, *, manual: bool = False, message=None, installed=None
) -> Case | None:
    """Start the review of the author's file in this post.

    The first file starts the post's first review. While a review is open, newer files
    replace its file (``on_message``). Once it is closed, a newer file opens the next
    revision: a review of its own, which knows where the earlier version is installed.
    ``installed`` (``/maps review``) says which installed map this post updates, for maps
    that were put on a server before their post was reviewed.
    """
    if not _belongs(service, thread) or _ignored(service, thread):
        return None
    async with service._lock(f"map-intake:{thread.id}"):
        cases = await service.store.map_cases(thread.id)
        latest = cases[-1] if cases else None
        if latest is not None and latest.active:
            if installed and latest.payload.get("installed") != installed:
                await service.checkpoint(
                    latest.number, set_fields={"payload.installed": installed}
                )
            return await service.resume_creation(latest.number)
        markers = service.store.database["case_map_intake"]
        marker = await markers.find_one({"_id": str(thread.id)})
        # Gateway events also announce old posts when the bot gains access to them. A new
        # file from the author is not such an announcement: it is how a map is updated.
        if (
            latest is None
            and not manual
            and message is None
            and marker is None
            and (
                thread.created_at is None
                or utc(thread.created_at)
                < utc(getattr(service, "maps_enabled_at", service.started_at))
            )
        ):
            return None
        if marker is None:
            await markers.update_one(
                {"_id": str(thread.id)},
                {
                    "$setOnInsert": {
                        "author_id": str(thread.owner_id),
                        "at": service.now(),
                    }
                },
                upsert=True,
            )
        if message is None:
            message = (
                await _latest(thread)
                if manual or latest is not None
                else await _starter(thread)
            )
        attachment = (
            _file(message)
            if message and str(message.author.id) == str(thread.owner_id)
            else None
        )
        if attachment is None:
            if latest is None:
                locale = await resolve_dm_locale(thread.owner_id, service.store)
                await _request_file(service, thread, locale)
            return None
        if latest is not None and (message.id, attachment.id) <= _order(latest):
            return None  # this file was reviewed already
        author = await _author(service, thread, message)
        return await _open_review(
            service,
            thread,
            message,
            attachment,
            author,
            previous=latest,
            installed=installed
            or (_installed_after(latest) if latest is not None else None),
        )


async def on_thread_create(service, thread):
    await intake(service, thread)


async def _say(thread, content) -> None:
    try:
        await thread.send(content, allowed_mentions=discord.AllowedMentions.none())
    except discord.HTTPException:
        logger.warning("Could not post to map post %s", thread.id)


async def on_message(service, message):
    thread = message.channel
    if (
        not _belongs(service, thread)
        or message.author.bot
        or str(message.author.id) != str(thread.owner_id)
        or _ignored(service, thread)
    ):
        return
    # A map renamed on the way (x.msav (1), x.msav.txt) must not vanish without a word,
    # even beside a file the bot does take.
    misnamed = next(
        (
            a.filename
            for a in message.attachments
            if "msav" in a.filename.lower() and not map_file_name(a.filename)
        ),
        None,
    )
    if misnamed:
        locale = await resolve_dm_locale(thread.owner_id, service.store)
        file = "`" + map_text(misnamed, 100, inline_code=True) + "`"
        await _say(thread, t(locale, "maps-file-misnamed", file=file))
    if not _file(message):
        return
    case = await service.store.by_thread(thread.id)
    if case is None or case.kind != CaseKind.MAP or not case.active:
        # No review yet, or the last one is closed: this file starts the next one. A review
        # that another event was opening meanwhile takes the file below instead.
        await intake(service, thread, message=message)
        case = await service.store.by_thread(thread.id)
        if case is None or case.kind != CaseKind.MAP or not case.active:
            return
    async with service._lock(f"map-file:{case.number}"):
        case = await service.get(case.number)
        if not case.actionable or case.pending_action or _unknown(case):
            return
        attachment = _file(message)
        if (message.id, attachment.id) <= _order(case):
            return
        await _refresh(service, case, message=message)
    await service.project(case.number)
    # A newer file may have refreshed the card meanwhile; its own notice speaks for it.
    if (await service.get(case.number)).payload["attachment_id"] != str(attachment.id):
        return
    # The card is edited far up the post; say here that it now checks this file.
    card = case.discord.get("card_message_id")
    file = (
        "`" + map_text(map_file_name(attachment.filename), 100, inline_code=True) + "`"
    )
    await _say(
        thread,
        t(
            case.origin.locale,
            "maps-file-updated",
            number=case.number,
            file=file,
            card=f"https://discord.com/channels/{thread.guild.id}/{thread.id}/{card}"
            if card
            else "",
        ),
    )


async def _attachment(service, case, *, locale=None):
    thread = await service.threads.channel(case.discord["thread_id"])
    message = await thread.fetch_message(int(case.payload["message_id"]))
    attachment = next(
        (a for a in message.attachments if str(a.id) == case.payload["attachment_id"]),
        None,
    )
    if (
        str(message.author.id) != case.opener.discord_id
        or str(thread.owner_id) != case.opener.discord_id
        or attachment is None
        or not _matches_file(case, message, attachment)
    ):
        raise ActionFailed(t(locale or case.origin.locale, "maps-file-changed"))
    return attachment


async def _refresh(service, case, *, message=None):  # noqa: C901
    # All writes use the revision actually inspected. A concurrent Accept or replacement
    # wins rather than receiving stale results from a slow inspection.
    payload = dict(case.payload)
    thread = await service.threads.channel(case.discord["thread_id"])
    if message is not None:
        identity = _identity(message, _file(message))
        if any(payload.get(key) != value for key, value in identity.items()):
            for key in (
                "server",
                "target_file",
                "changes_requested",
                "upload_attempt",
                "last_upload",
                "badge_state",
                "pending_badge",
            ):
                payload.pop(key, None)
        payload.update(identity)
    payload.update(
        profile=_profile(service, thread),
        findings=[],
        info={},
        validation_error=None,
        inspection_mismatch=False,
        checked_at=service.now(),
        review_stamp=uuid4().hex,
    )
    payload.pop("sha256", None)
    selected = Case.from_doc({**case.to_doc(), "payload": payload})
    pending = False
    try:
        attachment = await _attachment(service, selected)
        if attachment.size > service.settings.maps_max_file_bytes:
            raise InvalidMsav("size")
        data = await attachment.read()
        if len(data) != attachment.size:
            raise InvalidMsav("size")
        local = await asyncio.to_thread(
            validate_msav,
            data,
            payload["file_name"],
            max_file_bytes=service.settings.maps_max_file_bytes,
        )
        await _post_patches(service, thread, case, data, local, payload["file_name"])
        _schedule_preview(service, thread, case, data, local, payload["file_name"])
        payload.update(
            sha256=local.sha256,
            info={
                "name": local.meta.get("name")
                or local.meta.get("mapname")
                or payload["file_name"],
                "saveVersion": local.version,
            },
        )
        try:
            raw = await service.transport.rpc_inspect_map(
                url=attachment.url,
                file_name=payload["file_name"],
                profile=payload["profile"],
            )
            response = (
                MapsInspectResponseV1.from_payload(raw) if raw is not None else None
            )
        except (
            NoLiveServerError,
            RpcError,
            TimeoutError,
            *TRANSIENT_EXCEPTIONS,
            ValueError,
            TypeError,
        ):
            response = None
        if response is None or response.status.value == "download_failed":
            pending = True
        elif response.status.value == "invalid_map" and response.info is None:
            # A final answer: it carries no info, so the profile check below would retry forever.
            payload["findings"] = [
                {
                    "code": "invalid-map",
                    "severity": "error",
                    "detail": response.detail,
                }
            ]
        elif payload["profile"] is not None and (
            response.info is None or response.info.profile != payload["profile"]
        ):
            pending = True
        else:
            info = response.info
            if info is not None and (
                info.sha256.lower() != local.sha256 or info.sizeBytes != local.size
            ):
                pending = True
                payload["inspection_mismatch"] = True
                payload["findings"] = [
                    {"code": "inspection-mismatch", "severity": "error"}
                ]
            elif response.status.value == "invalid_map":
                payload["findings"] = [{"code": "invalid-map", "severity": "error"}]
            elif info is None:
                pending = True
            else:
                payload["info"] = info.to_payload()
                payload["findings"] = [f.to_payload() for f in response.findings]
    except InvalidMsav as error:
        payload["validation_error"] = error.code
    except (discord.HTTPException, ActionFailed):
        # CDN/message problems remain retryable; no old hash/findings survive.
        pending = True
        payload["validation_error"] = "unavailable"
    flags = [f for f in case.flags if f != "deep_checks_pending"]
    if pending:
        flags.append("deep_checks_pending")
    return await service.store.cas(
        case,
        set_fields={"payload": payload, "flags": flags},
        event=event("evidence_refreshed", None, service.now()),
    )


async def _post_patches(service, thread, case, data, local, filename) -> None:
    """Attach the map's data patches as JSON once per file, so reviewers can read them."""
    try:
        patches = await asyncio.to_thread(data_patches, data)
    except InvalidMsav:
        return
    if not patches:
        return
    document = {}
    for path, text in patches.items():
        try:
            document[path] = json.loads(text) if text is not None else None
        except ValueError:
            document[path] = text  # hjson and the like stay as text
    raw = json.dumps(document, ensure_ascii=False, indent=2).encode()
    content = t(
        case.origin.locale,
        "maps-patches-attached",
        count=len(patches),
        sha=local.sha256[:12],
    )
    try:
        # shortcut: files over 8 MB are not attached; split them if maps ever carry that much.
        if len(raw) > 8_000_000 or await service.threads._has_content(thread, content):
            return
        await thread.send(
            content,
            file=discord.File(
                io.BytesIO(raw), filename=filename.rsplit(".", 1)[0] + "-patches.json"
            ),
            allowed_mentions=discord.AllowedMentions.none(),
        )
    except discord.HTTPException:
        logger.warning("Could not attach data patches to case %s", case.number)


def _schedule_preview(service, thread, case, data, local, filename) -> None:
    """Posts the render of the file under the card, once per file, without holding up checks."""
    key = (thread.id, local.sha256)
    if key in _previews:
        return
    task = asyncio.create_task(
        _post_preview(service, thread, case, data, local, filename),
        name=f"map-preview-{case.number}",
    )
    _previews[key] = task
    task.add_done_callback(lambda _: _previews.pop(key, None))


async def _render_patiently(images, ref, data):
    """The render, asking a busy renderer again; ``None`` when it stays busy."""
    for attempt in range(PREVIEW_ATTEMPTS):
        try:
            return await images.render_file(ref, data, REVIEW_STYLE)
        except RendererBusy:
            if attempt + 1 < PREVIEW_ATTEMPTS:
                await asyncio.sleep(PREVIEW_RETRY_SECONDS)
    return None


async def _post_preview(service, thread, case, data, local, filename) -> None:
    images = service.bot.container.map_images
    content = t(case.origin.locale, "maps-preview-attached", sha=local.sha256[:12])
    ref = MapRef("review", filename)
    try:
        if getattr(thread, "archived", False) or not await images.available(
            MapImageKind.DETAILED
        ):
            return
        if await service.threads._has_content(thread, content):
            return
        image = await _render_patiently(images, ref, data)
        if image is None:
            return
        # A review closed meanwhile keeps its thread as it was left.
        current = await service.get(case.number)
        if current is None or not current.actionable:
            return
        if image.render_ms is not None:
            took = t(
                case.origin.locale, "maps-render-time", seconds=image.render_ms / 1000
            )
            content += f"\n-# {took}"
        await thread.send(
            content,
            file=discord.File(
                io.BytesIO(image.png),
                filename=image.attachment_name(
                    ref, MapImageKind.DETAILED, REVIEW_STYLE
                ),
            ),
            allowed_mentions=discord.AllowedMentions.none(),
        )
    except (TimeoutError, RendererUnavailable) as error:
        logger.info("No render for map case %s: %r", case.number, error)
    except discord.HTTPException:
        logger.warning("Could not attach the render to map case %s", case.number)
    except Exception:
        logger.exception("Render for map case %s failed", case.number)


async def on_created(service, case):
    async with service._lock(f"map-file:{case.number}"):
        await _refresh(service, await service.get(case.number))


async def recheck(context: ActionContext):
    async with context.service._lock(f"map-file:{context.case.number}"):
        case = await context.service.get(context.case.number)
        await context.service.authorize(case, context.member, "recheck")
        if not case.actionable or case.pending_action:
            raise CaseRace()
        if _unknown(case):
            raise ActionFailed(t(context.locale, "maps-upload-unknown"))
        thread = await context.service.threads.channel(case.discord["thread_id"])
        message = await _latest(thread)
        await _refresh(context.service, case, message=message)
    await context.service.project(case.number)
    return t(context.locale, "maps-rechecked")
