"""The rows of the map list, as /maps list shows them."""

from __future__ import annotations

import re
from collections.abc import Callable, Iterable
from typing import TypeVar

import discord

from .i18n import DEFAULT, t
from .presentation import format_size
from .utils.mindustry_colors import strip_mindustry_colors


def _map_rating_part(item: dict[str, str], locale: str) -> str:
    like = str(item.get("like", "")).strip()
    dislike = str(item.get("dislike", "")).strip()
    reputation = str(item.get("reputation", "")).strip()

    parts: list[str] = []
    if like.lstrip("-").isdigit() or dislike.lstrip("-").isdigit():
        like_value = like if like.lstrip("-").isdigit() else "0"
        dislike_value = dislike if dislike.lstrip("-").isdigit() else "0"
        parts.append(f"👍 {like_value}")
        parts.append(f"👎 {dislike_value}")

    if reputation.lstrip("-").isdigit():
        parts.append(t(locale, "maps-list-reputation", reputation=int(reputation)))

    return f" • {' • '.join(parts)}" if parts else ""


_Default = TypeVar("_Default")
_Item = TypeVar("_Item")
_MISSING_SCORE = -(10**9)


def map_int(item: dict[str, str], key: str, default: _Default) -> int | _Default:
    value = str(item.get(key, "")).strip()
    return int(value) if value.lstrip("-").isdigit() else default


def map_float(item: dict[str, str], key: str, default: _Default) -> float | _Default:
    value = str(item.get(key, "")).strip()
    try:
        return float(value)
    except ValueError:
        return default


def _sort_maps(maps: list[dict[str, str]], mode: str) -> list[dict[str, str]]:
    if mode == "name":
        return sorted(maps, key=lambda item: str(item.get("name", "")).lower())
    if mode == "popularity":
        return sorted(
            maps,
            key=lambda item: (
                -map_float(item, "popularity", float("-inf")),
                -map_int(item, "reputation", _MISSING_SCORE),
                str(item.get("name", "")).lower(),
            ),
        )
    return sorted(
        maps,
        key=lambda item: (
            -map_int(item, "reputation", _MISSING_SCORE),
            -map_int(item, "like", _MISSING_SCORE),
            str(item.get("name", "")).lower(),
        ),
    )


def map_text(value: str, limit: int = 80, *, inline_code: bool = False) -> str:
    text = " ".join(str(value).split()).replace("`", "'")[:limit]
    text = discord.utils.escape_mentions(text)
    return text if inline_code else discord.utils.escape_markdown(text)


def map_contributor(item: dict[str, str], prefix: str) -> str:
    discord_id = item.get(f"{prefix}_discord_id", "")
    name = map_text(
        item.get(f"{prefix}_name", "") or item.get(f"{prefix}_handle", "") or discord_id
    )
    name = re.sub(r"([\[\]()])", r"\\\1", name)
    if discord_id.isascii() and discord_id.isdigit():
        return f"[{name}](https://discord.com/users/{discord_id})"
    return name


def map_list_row(item: dict[str, str], locale: str = DEFAULT) -> str:
    unknown = t(locale, "maps-list-unknown")
    name = map_text(strip_mindustry_colors(item.get("name", unknown)))
    file_name = map_text(item.get("file_name", ""), 100, inline_code=True)
    author = map_text(
        strip_mindustry_colors(item.get("author", unknown)), inline_code=True
    )
    width = str(item.get("width", "")).strip()
    height = str(item.get("height", "")).strip()
    file_size = str(item.get("file_size_bytes", "")).strip()
    details = f" • {width}x{height}" if width.isdigit() and height.isdigit() else ""
    if file_size.isdigit():
        details += f" • {format_size(int(file_size))}"
    details += _map_rating_part(item, locale)
    uploaded = bool(item.get("uploaded_by_discord_id"))
    by = t(
        locale,
        "maps-list-file-author" if uploaded else "maps-list-by",
        author=author,
    )
    row = f"• {name} — {by}"
    row += f"\n  `{file_name}`{details}" if file_name else details
    if uploaded:
        credits = []
        if item.get("creator_discord_id"):
            credits.append(f"🎨 {map_contributor(item, 'creator')}")
        if item.get("fixed_by_discord_id"):
            credits.append(f"🔧 {map_contributor(item, 'fixed_by')}")
        credits.append(f"⬆ {map_contributor(item, 'uploaded_by')}")
        revision = str(item.get("revision", ""))
        if revision.isdigit() and int(revision) > 1:
            credits.append(t(locale, "maps-list-revision", revision=int(revision)))
        row += "\n  " + " • ".join(credits)
        uploaded_at = item.get("uploaded_at", "")
        if uploaded_at.isascii() and uploaded_at.isdigit():
            row += f" • <t:{int(uploaded_at) // 1000}:d>"
    return row


def pack_pages(
    items: Iterable[_Item], row: Callable[[_Item], str]
) -> list[list[_Item]]:
    """At most 15 items per page, and only as many as have rows that fit one embed."""
    pages: list[list[_Item]] = [[]]
    length = 0
    for item in items:
        row_length = len(row(item).encode("utf-16-le")) // 2
        if pages[-1] and (len(pages[-1]) >= 15 or length + row_length + 1 > 3800):
            pages.append([])
            length = 0
        pages[-1].append(item)
        length += row_length + 1
    return pages


def map_list_page_items(
    maps: list[dict[str, str]], sort_mode: str, locale: str = DEFAULT
) -> list[list[dict[str, str]]]:
    """The maps on each page, sorted."""
    return pack_pages(
        _sort_maps(maps, sort_mode), lambda item: map_list_row(item, locale)
    )


def map_list_pages(
    maps: list[dict[str, str]], sort_mode: str, locale: str = DEFAULT
) -> list[list[str]]:
    return [
        [map_list_row(item, locale) for item in page]
        for page in map_list_page_items(maps, sort_mode, locale)
    ]
