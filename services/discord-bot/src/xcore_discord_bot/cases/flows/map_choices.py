"""Resolve installation targets, overwrite conditions and creator credit."""

from __future__ import annotations

import discord

from ...i18n import t
from ...map_backups import RPC_FAILURES
from ...map_card import find_map
from ...map_freezes import frozen, frozen_line
from ...map_installs import post_installs
from ...map_list import map_text
from ...map_targets import (
    Incoming,
    Match,
    expectation,
    find_candidates,
    replacement_targets,
    title_key,
)
from ...map_targets import Outcome as Install
from ...map_targets import outcome as install_outcome
from ..cards import safe_text
from ..model import ActionFailed, Case
from ..views import ActionContext


def _target_name(case, values) -> str:
    """The name the map gets on the server: its own, or the name of the map it replaces."""
    target = values.get("target", "as-is")
    return (
        target.removeprefix("replace:")
        if target.startswith("replace:")
        else case.payload["file_name"]
    )


def _target_option(locale, candidate) -> discord.SelectOption | None:
    value = "replace:" + candidate.file_name
    if len(value) > 100:
        return None
    reasons = ", ".join(
        t(locale, "maps-match-" + match.value)
        for match in (Match.SAME_BYTES, Match.SAME_FILE, Match.SAME_TITLE)
        if match in candidate.reasons
    )
    return discord.SelectOption(
        label=safe_text(
            t(locale, "maps-target-replace", file=candidate.file_name), limit=100
        ),
        value=value,
        description=safe_text(reasons, limit=100) or None,
    )


def _own_installed(case: Case, server: str, maps: list[dict[str, str]]) -> str | None:
    """The installed file that holds this post's earlier version on ``server``, if it is
    still there and still that map: an update replaces it without a question."""
    installed = case.payload.get("installed") or {}
    if installed.get("server") != server or not installed.get("file_name"):
        return None
    item = find_map(maps, installed["file_name"])
    if item is None:
        return None
    info = case.payload.get("info", {})
    same_bytes = (
        bool(installed.get("sha256"))
        and str(item.get("content_hash", "")).lower()
        == str(installed["sha256"]).lower()
    )
    same_map = title_key(info.get("name"), info.get("author")) == title_key(
        item.get("name"), item.get("author")
    )
    # A reviewer who bound the post to a file vouched for it; there is no hash to compare.
    vouched = not installed.get("sha256") and not installed.get("case")
    return item["file_name"] if same_bytes or same_map or vouched else None


async def _expect(context: ActionContext, server: str, target_name: str) -> None:
    """Records what the server must still hold when the upload arrives: the file the
    reviewer saw under that name, or none. A server that changed meanwhile answers
    ``conflict`` instead of overwriting something nobody reviewed."""
    if "expect" in context.values:
        return
    try:
        maps = await context.service.bot.container.rpc.list_maps(
            server=server, timeout_ms=context.service.settings.rpc_timeout_ms
        )
    except RPC_FAILURES:
        maps = None
    expected, absent = expectation(maps, target_name)
    context.values["expect"] = (
        "absent" if absent else f"hash:{expected}" if expected else "none"
    )


def _expected_file(values) -> dict:
    expect = values.get("expect", "none")
    if expect == "absent":
        return {"expect_absent": True}
    if expect.startswith("hash:"):
        return {"expected_hash": expect.removeprefix("hash:")}
    return {}


async def _choose_creator(
    context: ActionContext, case: Case, server: str, target_name: str
) -> bool:
    """Who is recorded as the map's creator; ``True`` when a person was asked.

    A new map, or a new version of this post's own map, is the post author's. A file that
    replaces a map someone else created is a fix: the creator stays, and the post's
    author is recorded as the one who fixed it. A replaced map without a recorded creator
    leaves the choice to the reviewer.
    """
    values = context.values
    if "creator" in values:
        return False
    installed = case.payload.get("installed") or {}
    own = installed.get("case") and installed.get("file_name") == target_name
    if values.get("target", "as-is") == "as-is" or own:
        values["creator"] = "author"
        return False
    try:
        maps = await context.service.bot.container.rpc.list_maps(
            server=server, timeout_ms=context.service.settings.rpc_timeout_ms
        )
    except RPC_FAILURES:
        maps = []
    item = find_map(maps, target_name) or {}
    creator_id = item.get("creator_discord_id")
    if creator_id == case.opener.discord_id:
        values["creator"] = "author"
        return False
    if creator_id:
        values.update(
            creator="original",
            creator_id=creator_id,
            creator_name=item.get("creator_name", ""),
            creator_handle=item.get("creator_handle", ""),
        )
        return False
    file = "`" + map_text(target_name, 100, inline_code=True) + "`"
    await context.choose(
        t(context.locale, "maps-creator-choose", file=file),
        "creator",
        [
            discord.SelectOption(
                label=safe_text(t(context.locale, "maps-creator-author"), limit=100),
                value="author",
            ),
            discord.SelectOption(
                label=safe_text(t(context.locale, "maps-creator-fix"), limit=100),
                value="unknown",
            ),
        ],
    )
    return True


async def _choose_target(context: ActionContext, case: Case, server: str) -> bool:
    """Decides what the map replaces on ``server``; ``True`` when a person was asked.

    A map with nothing like it installed, or that replaces only its own earlier version under
    the same name, needs no question. One that looks like another installed map, or would
    overwrite a different map, waits for the reviewer's choice.
    """
    if "target" in context.values:
        return False
    locale, file_name = context.locale, case.payload["file_name"]
    try:
        maps = await context.service.bot.container.rpc.list_maps(
            server=server, timeout_ms=context.service.settings.rpc_timeout_ms
        )
    except RPC_FAILURES:
        if context.values.get("unlisted") != "yes":
            await context.confirm(
                t(
                    locale,
                    "maps-target-unlisted",
                    server=map_text(server, inline_code=True),
                    file=map_text(file_name, 100, inline_code=True),
                ),
                name="unlisted",
            )
            return True
        context.values["target"] = "as-is"
        return False
    own = _own_installed(case, server, maps)
    if own is not None:
        context.values["target"] = "replace:" + own
        return False
    info = case.payload.get("info", {})
    candidates = find_candidates(
        maps,
        Incoming(
            file_name, case.payload.get("sha256"), info.get("name"), info.get("author")
        ),
    )
    if install_outcome(candidates, file_name) != Install.CONFIRM:
        context.values["target"] = "as-is"
        return False
    by_name = {c.file_name: c for c in candidates}
    options = [
        option
        for name in replacement_targets(candidates, file_name)[:24]
        if (option := _target_option(locale, by_name[name])) is not None
    ]
    overwrites = any(
        c.overwritten_foreign
        for c in candidates
        if c.file_name.casefold() == file_name.casefold()
    )
    options.append(
        discord.SelectOption(
            label=safe_text(
                t(
                    locale,
                    "maps-target-overwrite" if overwrites else "maps-target-new",
                    file=file_name,
                ),
                limit=100,
            ),
            value="as-is",
        )
    )
    lines = [t(locale, "maps-target-choose", server=map_text(server, inline_code=True))]
    for candidate in candidates[:10]:
        item = candidate.item
        lines.append(
            "• "
            + t(
                locale,
                "maps-candidate",
                file="`" + map_text(candidate.file_name, 100, inline_code=True) + "`",
                name=map_text(safe_text(item.get("name"), limit=60) or "?", 60),
                author=map_text(safe_text(item.get("author"), limit=40) or "?", 40),
                reasons=", ".join(
                    t(locale, "maps-match-" + match.value)
                    for match in (Match.SAME_BYTES, Match.SAME_FILE, Match.SAME_TITLE)
                    if match in candidate.reasons
                ),
            )
        )
    await context.choose("\n".join(lines)[:2000], "target", options)
    return True


async def _choose_others(
    context: ActionContext, case: Case, server: str, servers
) -> bool:
    """Whether the other servers that hold this post's map get the new revision too;
    ``True`` when a person was asked. Nothing is asked when no other server has it."""
    if "others" in context.values:
        return False
    thread_id = case.discord.get("thread_id")
    others = [s.name for s in servers if s.name != server]
    installs = (
        await post_installs(context.service.bot, thread_id, others)
        if thread_id and others
        else []
    )
    if not installs:
        context.values["others"] = "only"
        return False
    names = ", ".join(install.server for install in installs)
    locale = context.locale
    await context.choose(
        t(
            locale,
            "maps-others-choose",
            server=map_text(server, inline_code=True),
            servers=map_text(names, 1000, inline_code=True),
        ),
        "others",
        [
            discord.SelectOption(
                label=safe_text(t(locale, "maps-others-all", servers=names), limit=100),
                value="all",
            ),
            discord.SelectOption(
                label=safe_text(
                    t(locale, "maps-others-only", server=server), limit=100
                ),
                value="only",
            ),
        ],
    )
    return True


async def _choose_server(context: ActionContext, case: Case):
    profile = case.payload.get("profile") or case.payload.get("info", {}).get("profile")
    servers = sorted(
        context.service.bot.container.servers.get_all_servers(),
        key=lambda s: (s.mode != profile, s.name),
    )
    if not servers:
        raise ActionFailed(t(context.locale, "maps-no-server"))
    installed = case.payload.get("installed") or {}
    if installed.get("server") in {s.name for s in servers}:
        # An update goes where the earlier version is, unless the reviewer picks another.
        servers.sort(key=lambda s: s.name != installed["server"])
    if "server" not in context.values:
        options = []
        for s in servers[:25]:
            label = s.name
            if s.name == installed.get("server"):
                label = t(
                    context.locale,
                    "maps-server-installed",
                    server=s.name,
                    file=installed.get("file_name") or "",
                )
            options.append(
                discord.SelectOption(label=safe_text(label, limit=100), value=s.name)
            )
        await context.choose(
            t(
                context.locale,
                "maps-select-server-update" if installed else "maps-select-server",
            ),
            "server",
            options,
        )
        return None
    server = context.values["server"]
    if server not in {s.name for s in servers}:
        raise ActionFailed(t(context.locale, "maps-no-server"))
    return server, servers


async def choose_installation(context: ActionContext) -> tuple[str, str] | None:
    """Return the selected server and file once all review prompts have been answered."""
    case = context.case
    selected = await _choose_server(context, case)
    if selected is None:
        return None
    server, servers = selected
    if await _choose_target(context, case, server):
        return None
    target_name = _target_name(case, context.values)
    if (
        not target_name.lower().endswith(".msav")
        or "/" in target_name
        or "\\" in target_name
    ):
        raise ActionFailed(t(context.locale, "maps-review-changed"))
    if await _choose_creator(context, case, server, target_name):
        return None
    await _expect(context, server, target_name)
    if await _choose_others(context, case, server, servers):
        return None
    has_errors = any(f["severity"] == "error" for f in case.payload.get("findings", []))
    freeze = await frozen(context.service.bot, server)
    warnings = [
        t(context.locale, key)
        for key, applies in (
            ("maps-accept-anyway", has_errors),
            ("maps-accept-pending", "deep_checks_pending" in case.flags),
        )
        if applies
    ] + ([frozen_line(context.locale, freeze)] if freeze else [])
    if warnings and context.values.get("accept_anyway") != "yes":
        # One question for everything that is wrong, with what is about to happen.
        plan = t(
            context.locale,
            "maps-accept-plan",
            file="`" + map_text(target_name, 100, inline_code=True) + "`",
            server=map_text(server, inline_code=True),
        )
        await context.confirm("\n".join([*warnings, plan]), name="accept_anyway")
        return None

    return server, target_name
