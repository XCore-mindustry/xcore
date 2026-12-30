"""The ready reasons staff pick for a ban, a mute or a warn."""

from __future__ import annotations

from .i18n import t

OTHER = "other"
# The reasons players choose from in a report, in the same words.
PRESETS = ("griefing", "toxicity", "cheating", "nsfw", "evasion")


def reason_label(preset: str, locale: str) -> str:
    return t(locale, f"reports-reason-{preset}")


def reason_text(preset: str, details: str, locale: str, *, limit: int) -> str:
    """The preset, with what the moderator added; only their words for "other"."""
    details = details.strip()
    if preset == OTHER and details:
        return details[:limit]
    label = reason_label(preset, locale)
    return (f"{label}: {details}" if details else label)[:limit]
