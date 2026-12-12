"""Helpers for safe generated identifier naming."""

from __future__ import annotations

import re


_IDENTIFIER_PART_PATTERN = re.compile(r"[A-Za-z0-9]+")


def message_type_constant_name(message_type: str, message_version: int) -> str:
    """Convert a canonical message identifier into a safe constant name."""

    parts = _identifier_parts(message_type)
    normalized = "_".join(part.upper() for part in parts)
    return f"{normalized}_V{message_version}"


def _identifier_parts(identifier: str) -> tuple[str, ...]:
    parts = tuple(_IDENTIFIER_PART_PATTERN.findall(identifier))
    if not parts:
        raise ValueError(f"Identifier must contain at least one alphanumeric part: {identifier!r}")
    return parts


def enum_member_name(value: str) -> str:
    member = re.sub(r"[^A-Za-z0-9]+", "_", value).strip("_")
    member = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", member)
    member = member.upper()
    if not member:
        member = "VALUE"
    if member[0].isdigit():
        member = f"VALUE_{member}"
    return member


def const_field_name(field_name: str) -> str:
    normalized = field_name.replace("-", "_")
    result: list[str] = []
    for index, char in enumerate(normalized):
        if char == "_":
            result.append("_")
            continue
        if char.isupper() and index > 0 and normalized[index - 1] != "_":
            result.append("_")
        result.append(char.upper())
    return "".join(result)
