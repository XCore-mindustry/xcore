"""The staff buttons under a player's profile and card."""

from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .access import Permission
from .dto import PlayerRecord
from .handlers_audit import cmd_stats_audit
from .handlers_moderation import cmd_ban, cmd_mute
from .i18n import t
from .moderation_modals import SanctionModal
from .moderation_views import PermissionButton, TimedView

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot
    from .moderation_views import ButtonAction

_DANGER = discord.ButtonStyle.danger
_SECONDARY = discord.ButtonStyle.secondary
_PRIMARY = discord.ButtonStyle.primary


class PlayerActionsView(TimedView):
    """Ban, Mute, History and Actions; each button checks its own permission."""

    def __init__(self, bot: XCoreDiscordBot, player: PlayerRecord, locale: str) -> None:
        super().__init__(timeout=180)
        self._bot = bot
        self._player = player
        self._locale = locale
        self.add_action(
            "stats-button-ban", _DANGER, self._ban, Permission.MODERATION_BAN
        )
        self.add_action(
            "stats-button-mute", _SECONDARY, self._mute, Permission.MODERATION_MUTE
        )
        self.add_action(
            "stats-button-history", _PRIMARY, self._history, Permission.MODERATION_AUDIT
        )
        self.add_action(
            "stats-button-actions", _PRIMARY, self._actions, Permission.MODERATION_AUDIT
        )

    def add_action(
        self,
        key: str,
        style: discord.ButtonStyle,
        action: ButtonAction,
        permission: Permission,
        *,
        row: int | None = None,
    ) -> None:
        self.add_item(
            PermissionButton(
                t(self._locale, key),
                style,
                action,
                settings=self._bot.settings,
                permission=permission,
                locale=self._locale,
                row=row,
            )
        )

    async def _ban(self, interaction: Interaction) -> None:
        async def ban(submitted: Interaction, period: str, reason: str) -> None:
            await cmd_ban(self._bot, submitted, self._player.pid, period, reason)

        await interaction.response.send_modal(
            SanctionModal("ban", self._player, on_sanction=ban, locale=self._locale)
        )

    async def _mute(self, interaction: Interaction) -> None:
        async def mute(submitted: Interaction, period: str, reason: str) -> None:
            await cmd_mute(self._bot, submitted, self._player.pid, period, reason)

        await interaction.response.send_modal(
            SanctionModal("mute", self._player, on_sanction=mute, locale=self._locale)
        )

    async def _history(self, interaction: Interaction) -> None:
        await cmd_stats_audit(self._bot, interaction, self._player.pid, self._player)

    async def _actions(self, interaction: Interaction) -> None:
        await cmd_stats_audit(
            self._bot, interaction, self._player.pid, self._player, mode="actor"
        )
