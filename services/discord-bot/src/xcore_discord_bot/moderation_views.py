from __future__ import annotations

from collections.abc import Awaitable, Callable

import discord
from discord import Interaction

from .access import Permission, refusal
from .dto import (
    MERGE_KEEP_PID_SOURCE,
    MERGE_KEEP_PID_TARGET,
    AccountMergeResult,
    PlayerRecord,
)
from .i18n import DEFAULT, t
from .presentation import build_merge_preview_embed, build_merge_result_embed
from .settings import Settings
from .ui_helpers import (
    disable_view_buttons,
    ensure_requester_action_allowed,
    safe_edit_view_message,
)

PerformMergeFn = Callable[..., Awaitable[AccountMergeResult]]
UndoMuteFn = Callable[[], Awaitable[bool]]
ButtonAction = Callable[[Interaction], Awaitable[None]]


class TimedView(discord.ui.View):
    message: discord.Message | None = None

    async def on_timeout(self) -> None:
        disable_view_buttons(self)
        await safe_edit_view_message(self.message, view=self)


class _Confirmation(TimedView):
    def __init__(self, requester_id: int) -> None:
        super().__init__(timeout=120)
        self._requester_id = requester_id

    async def _allowed(self, interaction: Interaction, message: str) -> bool:
        return await ensure_requester_action_allowed(
            interaction, requester_id=self._requester_id, denied_message=message
        )


class AccountMergeConfirmView(_Confirmation):
    def __init__(
        self,
        *,
        requester_id: int,
        source_pid: int,
        target_pid: int,
        source_player: PlayerRecord,
        target_player: PlayerRecord,
        reason: str,
        perform_merge: PerformMergeFn,
        keep_pid: str = MERGE_KEEP_PID_TARGET,
    ) -> None:
        super().__init__(requester_id)
        self._source_pid = source_pid
        self._target_pid = target_pid
        self._source_player = source_player
        self._target_player = target_player
        self._reason = reason
        self._perform_merge = perform_merge
        self._keep_pid = (
            MERGE_KEEP_PID_SOURCE
            if keep_pid == MERGE_KEEP_PID_SOURCE
            else MERGE_KEEP_PID_TARGET
        )

    def _build_preview_embed(self) -> discord.Embed:
        return build_merge_preview_embed(
            source=self._source_player,
            target=self._target_player,
            keep_pid=self._keep_pid,
            reason=self._reason,
        )

    @discord.ui.button(label="Confirm merge", style=discord.ButtonStyle.danger)
    async def _confirm(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        if not await self._allowed(
            interaction,
            ("Only the admin who ran the command can confirm this merge."),
        ):
            return

        result = await self._perform_merge(
            source_pid=self._source_pid,
            target_pid=self._target_pid,
            actor_name=interaction.user.display_name,
            actor_discord_id=str(interaction.user.id),
            reason=self._reason,
            keep_pid=self._keep_pid,
        )
        disable_view_buttons(self)
        if not result.success:
            embed = discord.Embed(
                title="❌ Account merge failed",
                description=result.error or "Unknown error",
                color=discord.Color.red(),
            )
            await interaction.response.edit_message(embed=embed, view=self)
            return

        await interaction.response.edit_message(
            embed=build_merge_result_embed(result), view=self
        )

    @discord.ui.button(label="Swap PID", style=discord.ButtonStyle.secondary)
    async def _swap_pid(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        if not await self._allowed(
            interaction,
            "Only the admin who ran the command can change the merge.",
        ):
            return

        self._keep_pid = (
            MERGE_KEEP_PID_TARGET
            if self._keep_pid == MERGE_KEEP_PID_SOURCE
            else MERGE_KEEP_PID_SOURCE
        )
        await interaction.response.edit_message(
            embed=self._build_preview_embed(), view=self
        )

    @discord.ui.button(label="Cancel", style=discord.ButtonStyle.secondary)
    async def _cancel(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        if not await self._allowed(
            interaction,
            "Only the admin who ran the command can cancel this merge.",
        ):
            return

        disable_view_buttons(self)
        embed = discord.Embed(
            title="Merge cancelled",
            description="The account merge was cancelled. No data was changed.",
            color=discord.Color.light_grey(),
        )
        await interaction.response.edit_message(embed=embed, view=self)


class ConfirmView(_Confirmation):
    """One action and Cancel, for whoever was asked; ``on_confirm`` answers the press."""

    def __init__(
        self,
        requester_id: int,
        *,
        label: str,
        on_confirm: ButtonAction,
        locale: str = DEFAULT,
    ) -> None:
        super().__init__(requester_id)
        self._on_confirm = on_confirm
        self._locale = locale
        self._confirm.label = label
        self._cancel.label = t(locale, "button-cancel")

    async def interaction_check(self, interaction: Interaction) -> bool:
        return await self._allowed(
            interaction, t(self._locale, "moderation-not-your-action")
        )

    @discord.ui.button(style=discord.ButtonStyle.danger)
    async def _confirm(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        # Stopped first: a second press while this one works must not act twice.
        self.stop()
        await self._on_confirm(interaction)

    @discord.ui.button(style=discord.ButtonStyle.secondary)
    async def _cancel(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        self.stop()
        await interaction.response.edit_message(
            content=t(self._locale, "cases-cancelled"), embed=None, view=None
        )


class MuteUndoView(discord.ui.View):
    """Undo under ``/mute``: takes back that mute, and no other."""

    def __init__(
        self,
        *,
        requester_id: int,
        player_name: str,
        undo: UndoMuteFn,
        locale: str = DEFAULT,
    ) -> None:
        super().__init__(timeout=30)
        self._requester_id = requester_id
        self._player_name = player_name
        self._undo_mute = undo
        self._locale = locale
        self._undo.label = t(locale, "moderation-undo")
        self.message: discord.Message | None = None

    async def interaction_check(self, interaction: Interaction) -> bool:
        return await ensure_requester_action_allowed(
            interaction,
            requester_id=self._requester_id,
            denied_message=t(self._locale, "moderation-not-your-action"),
        )

    @discord.ui.button(style=discord.ButtonStyle.secondary)
    async def _undo(
        self,
        interaction: Interaction,
        button: discord.ui.Button,
    ) -> None:
        undone = await self._undo_mute()
        await interaction.response.edit_message(
            content=t(
                self._locale,
                "moderation-mute-undone" if undone else "moderation-mute-not-undone",
                player=self._player_name,
            ),
            view=None,
        )

    async def on_timeout(self) -> None:
        await safe_edit_view_message(self.message, view=None)


class PermissionButton(discord.ui.Button[discord.ui.View]):
    """A button for staff; pressing it needs ``permission``."""

    def __init__(
        self,
        label: str,
        style: discord.ButtonStyle,
        action: ButtonAction,
        *,
        settings: Settings,
        permission: Permission,
        locale: str,
        row: int | None = None,
    ):
        super().__init__(label=label, style=style, row=row)
        self._action = action
        self._settings = settings
        self._permission = permission
        self._locale = locale

    async def callback(self, interaction: Interaction) -> None:
        access = self._settings.access
        if not access.allows(interaction.user, self._permission):
            await interaction.response.send_message(
                refusal(access, self._locale, self._permission), ephemeral=True
            )
            return
        await self._action(interaction)
