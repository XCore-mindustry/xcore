"""A Discord message as the game's chat shows it."""

from __future__ import annotations

import re
from datetime import UTC, datetime

import discord

_CUSTOM_EMOJI = re.compile(r"<a?:(\w+):\d+>")
_TIMESTAMP = re.compile(r"<t:(-?\d{1,13})(?::[tTdDfFR])?>")


def _moment(match: re.Match[str]) -> str:
    try:
        moment = datetime.fromtimestamp(int(match[1]), UTC)
    except (ValueError, OverflowError, OSError):
        return match[0]
    return moment.strftime("%Y-%m-%d %H:%M UTC")


def game_text(message: discord.Message) -> str:
    """Names instead of the ids Discord writes, and a word for each file and sticker.

    Empty only when there is nothing the game could show.
    """
    text = _CUSTOM_EMOJI.sub(r":\1:", message.clean_content)
    parts = [_TIMESTAMP.sub(_moment, text).strip()]
    parts += [_file_tag(file) for file in message.attachments]
    parts += [f"[sticker: {sticker.name}]" for sticker in message.stickers]
    return " ".join(part for part in parts if part)


def _file_tag(file: discord.Attachment) -> str:
    kind = (file.content_type or "").partition("/")[0]
    return f"[{kind}]" if kind in {"image", "video", "audio"} else f"[{file.filename}]"
