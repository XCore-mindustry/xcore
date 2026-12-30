"""The form behind a Ban, Mute or Warn button on a player's card."""

from __future__ import annotations

from collections.abc import Awaitable, Callable
from typing import Literal

import discord
from discord import Interaction

from .dto import PlayerRecord
from .i18n import DEFAULT, t
from .sanction_reasons import OTHER, PRESETS, reason_label, reason_text
from .utils.game_text import plain

DISCORD_MODAL_TITLE_MAX = 45
REASON_MAX = 400

# ``period`` is empty for a warn, which has no length of its own.
SubmitSanction = Callable[[Interaction, str, str], Awaitable[None]]


class SanctionModal(discord.ui.Modal):
    def __init__(
        self,
        kind: Literal["ban", "mute", "warn"],
        player: PlayerRecord,
        *,
        on_sanction: SubmitSanction,
        locale: str = DEFAULT,
        reason_limit: int = REASON_MAX,
    ) -> None:
        title = t(
            locale,
            f"moderation-{kind}-title",
            player=plain(player.nickname) or t(locale, "stats-unknown"),
        )
        if len(title) > DISCORD_MODAL_TITLE_MAX:
            title = f"{title[: DISCORD_MODAL_TITLE_MAX - 3]}..."
        super().__init__(title=title)
        self._on_sanction = on_sanction
        self._locale = locale
        self._reason_limit = reason_limit
        self.period: discord.ui.TextInput | None = None
        if kind != "warn":
            self.period = discord.ui.TextInput(
                placeholder=t(locale, f"moderation-duration-example-{kind}"),
                max_length=32,
            )
            self._add("moderation-duration", self.period)
        self.reason: discord.ui.Select = discord.ui.Select(
            options=[
                discord.SelectOption(label=reason_label(preset, locale), value=preset)
                for preset in (*PRESETS, OTHER)
            ]
        )
        self._add("moderation-reason", self.reason)
        self.details: discord.ui.TextInput = discord.ui.TextInput(
            style=discord.TextStyle.long, required=False, max_length=reason_limit
        )
        self._add("moderation-reason-details", self.details)

    def _add(self, key: str, item: discord.ui.Item) -> None:
        self.add_item(discord.ui.Label(text=t(self._locale, key)[:45], component=item))

    async def on_submit(self, interaction: Interaction) -> None:
        period = "" if self.period is None else str(self.period.value).strip()
        reason = reason_text(
            self.reason.values[0],
            str(self.details.value or ""),
            self._locale,
            limit=self._reason_limit,
        )
        await self._on_sanction(interaction, period, reason)
