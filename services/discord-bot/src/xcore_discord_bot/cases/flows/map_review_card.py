"""Render inspection findings and changes since the previous revision."""

from __future__ import annotations

from ...i18n import t
from ..cards import base_card, safe_text, sanitize_card
from ..model import Case
from .map_review import _revision, _unknown

KNOWN_FINDINGS = frozenset(
    (
        "missing-name",
        "missing-author",
        "requires-mods",
        "data-patches",
        "unknown-content",
        "size-out-of-range",
        "no-core",
        "no-spawn",
        "pvp-single-team",
        "attack-no-enemy-core",
        "td-road-floor-mixed",
        "td-road-floor-unexpected",
        "td-road-disconnected",
        "td-spawn-not-at-road-start",
        "td-border-wall-missing",
        "td-drop-zone-radius",
        "td-waves-enabled",
        "invalid-map",
        "inspection-mismatch",
    )
)
# Findings whose server detail only says the same as the translated text, in English.
PLAIN_FINDINGS = frozenset(
    ("missing-name", "missing-author", "data-patches", "no-spawn", "pvp-single-team")
)


def _finding(finding, locale):
    code = finding["code"]
    text = (
        t(locale, "maps-finding-" + code)
        if code in KNOWN_FINDINGS
        else safe_text(code, limit=120)
    )
    if finding.get("x") is not None and finding.get("y") is not None:
        text += f" ({finding['x']}, {finding['y']})"
    if finding.get("count") is not None:
        text += " · " + t(locale, "maps-finding-count", count=finding["count"])
    if finding.get("detail") and code not in PLAIN_FINDINGS:
        text += " — " + safe_text(finding["detail"], limit=180)
    return text[:350]


def _cores(value) -> str:
    if not isinstance(value, dict) or not value:
        return "—"
    return ", ".join(f"{team} {count}" for team, count in sorted(value.items()))


def _changes(case: Case, locale: str) -> list[str]:
    """What differs from the previous revision, in what the checks measure."""
    payload, previous = case.payload, case.payload.get("previous") or {}
    info = payload.get("info", {})
    if previous.get("sha256") and previous["sha256"] == payload.get("sha256"):
        return [
            t(locale, "maps-changes-identical", revision=previous.get("revision", 1))
        ]
    lines = []
    if (
        previous.get("size")
        and payload.get("size")
        and previous["size"] != payload["size"]
    ):
        lines.append(
            t(
                locale,
                "maps-changes-size",
                before=previous["size"],
                after=payload["size"],
            )
        )
    before = (previous.get("width"), previous.get("height"))
    after = (info.get("width"), info.get("height"))
    if None not in before and None not in after and before != after:
        lines.append(
            t(
                locale,
                "maps-changes-dimensions",
                before=f"{before[0]} × {before[1]}",
                after=f"{after[0]} × {after[1]}",
            )
        )
    if (
        isinstance(previous.get("cores"), dict)
        and isinstance(info.get("coresByTeam"), dict)
        and previous["cores"] != info["coresByTeam"]
    ):
        lines.append(
            t(
                locale,
                "maps-changes-cores",
                before=safe_text(_cores(previous["cores"]), limit=150),
                after=safe_text(_cores(info["coresByTeam"]), limit=150),
            )
        )
    patches = next(
        (
            f.get("count") or 1
            for f in payload.get("findings", [])
            if f.get("code") == "data-patches"
        ),
        0,
    )
    if payload.get("info") and patches != (previous.get("patches") or 0):
        lines.append(
            t(
                locale,
                "maps-changes-patches",
                before=previous.get("patches") or 0,
                after=patches,
            )
        )
    return lines or [t(locale, "maps-changes-none")]


def _revision_fields(embed, case: Case, locale: str) -> None:
    payload = case.payload
    previous = payload.get("previous")
    if previous:
        embed.add_field(
            name=t(locale, "maps-revision"),
            value=t(
                locale,
                "maps-revision-info",
                revision=_revision(case),
                case=previous.get("case", "?"),
                status=t(locale, "maps-revision-status-" + str(previous.get("status"))),
            ),
            inline=False,
        )
    installed = payload.get("installed")
    if installed and case.active:
        embed.add_field(
            name=t(locale, "maps-installed-now"),
            value=t(
                locale,
                "maps-installed-info",
                server=safe_text(installed.get("server"), limit=100),
                file=safe_text(installed.get("file_name"), limit=150),
            ),
            inline=False,
        )
    if previous and case.active:
        embed.add_field(
            name=t(locale, "maps-changes"),
            value="\n".join(_changes(case, locale))[:1000],
            inline=False,
        )


def card_builder(case, locale):  # noqa: C901
    embed = base_card(case, locale)
    # Bound the free-text fields before allocating space to grouped findings.
    for index, field in enumerate(embed.fields):
        embed.set_field_at(
            index, name=field.name, value=field.value[:300], inline=field.inline
        )
    payload, info = case.payload, case.payload.get("info", {})
    embed.add_field(
        name=t(locale, "maps-map"),
        value=safe_text(info.get("name") or payload.get("file_name"), limit=200) or "…",
        inline=False,
    )
    embed.add_field(
        name=t(locale, "maps-file"),
        value=t(
            locale,
            "maps-file-info",
            file=safe_text(payload.get("file_name"), limit=150),
            size=payload.get("size", 0),
        ),
        inline=False,
    )
    mode = (
        info.get("profile")
        or payload.get("profile")
        or info.get("gameMode")
        or t(locale, "cases-unknown")
    )
    dimensions = (
        t(locale, "maps-dimensions", width=info["width"], height=info["height"])
        if "width" in info and "height" in info
        else ""
    )
    embed.add_field(
        name=t(locale, "maps-mode"),
        value=safe_text(mode, limit=100) + (" · " + dimensions if dimensions else ""),
        inline=False,
    )
    _revision_fields(embed, case, locale)
    requested = payload.get("changes_requested")
    if requested and case.active:
        embed.add_field(
            name=t(locale, "maps-changes-requested-field"),
            value=safe_text(requested.get("reason"), limit=900) or "…",
            inline=False,
        )
    if payload.get("validation_error"):
        embed.add_field(
            name=t(locale, "maps-validation"),
            value=t(locale, "maps-invalid-" + payload["validation_error"]),
            inline=False,
        )
    if "deep_checks_pending" in case.flags:
        embed.add_field(
            name=t(locale, "maps-checks"),
            value=t(locale, "maps-checks-pending"),
            inline=False,
        )
    if _unknown(case) and case.active:
        embed.add_field(
            name=t(locale, "maps-upload"),
            value=t(locale, "maps-upload-unknown"),
            inline=False,
        )
    elif payload.get("last_upload") and case.active:
        result = payload["last_upload"]
        embed.add_field(
            name=t(locale, "maps-upload"),
            value=t(
                locale,
                "maps-upload-result",
                file=safe_text(result["file_name"], limit=150),
                status=t(locale, "maps-upload-status-" + result["status"]),
                detail=safe_text(result["detail"], limit=200),
            ),
            inline=False,
        )
    if case.resolution and case.resolution.code == "accepted":
        embed.add_field(
            name=t(locale, "maps-installed"),
            value=t(
                locale,
                "maps-installed-info",
                server=safe_text(case.resolution.server, limit=100),
                file=safe_text(case.resolution.file_name, limit=150),
            ),
            inline=False,
        )
        if payload.get("fixer"):
            embed.add_field(
                name=t(locale, "maps-fixed-by"),
                value=f"<@{payload['fixer']['discord_id']}>",
                inline=False,
            )
    for severity in ("error", "warning", "info"):
        findings = [f for f in payload.get("findings", []) if f["severity"] == severity]
        if not findings:
            continue
        lines = []
        for finding in findings:
            line = _finding(finding, locale)
            if sum(len(v) + 1 for v in lines) + len(line) > 850:
                break
            lines.append(line)
        if len(lines) < len(findings):
            lines.append(t(locale, "maps-more", count=len(findings) - len(lines)))
        embed.add_field(
            name=t(locale, "maps-severity-" + severity),
            value="\n".join(lines),
            inline=False,
        )
    return sanitize_card(embed, case)
