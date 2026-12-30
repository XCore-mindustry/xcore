"""The buttons under a ban or mute log.

Only their shape: ``sanction_buttons`` answers the presses, also after a restart, and finds
everything it needs in the custom id.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Literal

import discord

from .i18n import t

SANCTION_PATTERN = (
    r"xcore:sanction:(?P<verb>history|lift|term):(?P<kind>ban|mute)"
    r":(?P<pid>-?\d{1,10}|x):(?P<ref>\d{1,16})"
)
Verb = Literal["history", "lift", "term"]
Kind = Literal["ban", "mute"]


@dataclass(frozen=True)
class SanctionRef:
    """The ban or mute a log is about.

    ``ref`` is the ban number, or the second a mute ends: mutes have no number, and the
    expiry tells this mute from a later one of the same player.
    """

    kind: Kind
    pid: int | None
    ref: int

    def custom_id(self, verb: Verb) -> str:
        pid = "x" if self.pid is None else str(self.pid)
        return f"xcore:sanction:{verb}:{self.kind}:{pid}:{self.ref}"


def sanction_view(
    sanction: SanctionRef, locale: str, *, in_force: bool = True
) -> discord.ui.View | None:
    """History, Lift and Change duration; once lifted only the history is left."""
    view = discord.ui.View(timeout=None)
    buttons: list[tuple[Verb, discord.ButtonStyle]] = []
    if sanction.pid is not None:
        buttons.append(("history", discord.ButtonStyle.secondary))
    if in_force:
        buttons.append(("lift", discord.ButtonStyle.success))
        buttons.append(("term", discord.ButtonStyle.secondary))
    for verb, style in buttons:
        key = f"sanction-button-{verb}"
        if verb == "lift":
            key += f"-{sanction.kind}"
        view.add_item(
            discord.ui.Button(
                label=t(locale, key), style=style, custom_id=sanction.custom_id(verb)
            )
        )
    # Not kept in memory: the dynamic item registered at start answers the presses.
    view.stop()
    return view if buttons else None
