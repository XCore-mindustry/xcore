from __future__ import annotations

from collections.abc import Awaitable, Callable
from datetime import timedelta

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

MSG_PLAYER_NOT_FOUND = "Player not found"

PerformBanFn = Callable[..., Awaitable[str]]
PerformMergeFn = Callable[..., Awaitable[AccountMergeResult]]
DeleteMuteFn = Callable[..., Awaitable[int]]
CreateModalFn = Callable[..., discord.ui.Modal]
ButtonAction = Callable[[Interaction], Awaitable[None]]
OpenAuditFn = Callable[[Interaction, int, PlayerRecord], Awaitable[None]]


class _TimedView(discord.ui.View):
    message: discord.Message | None = None

    async def on_timeout(self) -> None:
        disable_view_buttons(self)
        await safe_edit_view_message(self.message, view=self)


class _Confirmation(_TimedView):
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


class BanConfirmView(_Confirmation):
    def __init__(
        self,
        *,
        requester_id: int,
        player_id: int,
        player: PlayerRecord,
        period: str,
        reason: str,
        duration: timedelta | None,
        perform_ban: PerformBanFn,
    ) -> None:
        super().__init__(requester_id)
        self._player_id = player_id
        self._player = player
        self._period = period
        self._reason = reason
        self._duration = duration
        self._perform_ban = perform_ban

    @discord.ui.button(label="Yes", style=discord.ButtonStyle.success)
    async def _confirm(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        if not await self._allowed(
            interaction,
            "Only the moderator who started this action can confirm it.",
        ):
            return

        result = await self._perform_ban(
            actor_name=interaction.user.display_name,
            actor_discord_id=str(interaction.user.id),
            player_id=self._player_id,
            period=self._period,
            reason=self._reason,
            duration=self._duration,
            player=self._player,
        )
        disable_view_buttons(self)
        await interaction.response.edit_message(content=result, view=self)

    @discord.ui.button(label="No", style=discord.ButtonStyle.danger)
    async def _cancel(
        self, interaction: Interaction, button: discord.ui.Button
    ) -> None:
        if not await self._allowed(
            interaction,
            "Only the moderator who started this action can cancel it.",
        ):
            return

        disable_view_buttons(self)
        await interaction.response.edit_message(content="Ban cancelled.", view=self)


class MuteUndoView(discord.ui.View):
    def __init__(
        self,
        *,
        requester_id: int,
        uuid: str,
        player_name: str,
        delete_mute: DeleteMuteFn,
    ) -> None:
        super().__init__(timeout=30)
        self._requester_id = requester_id
        self._uuid = uuid
        self._player_name = player_name
        self._delete_mute = delete_mute
        self.message: discord.Message | None = None

    async def interaction_check(self, interaction: Interaction) -> bool:
        return await ensure_requester_action_allowed(
            interaction,
            requester_id=self._requester_id,
            denied_message="Only the moderator who started this action can undo it.",
        )

    @discord.ui.button(label="Undo", style=discord.ButtonStyle.secondary)
    async def _undo(
        self,
        interaction: Interaction,
        button: discord.ui.Button,
    ) -> None:
        deleted = await self._delete_mute(uuid=self._uuid)
        if deleted > 0:
            content = f"Mute undone for {self._player_name}."
        else:
            content = f"Mute was already inactive for {self._player_name}."
        await interaction.response.edit_message(content=content, view=None)

    async def on_timeout(self) -> None:
        await safe_edit_view_message(self.message, view=None)


class _StatsButton(discord.ui.Button["StatsActionsView"]):
    """A button of the staff row under /stats; pressing it needs ``permission``."""

    def __init__(
        self,
        label: str,
        style: discord.ButtonStyle,
        action: ButtonAction,
        *,
        settings: Settings,
        permission: Permission,
        locale: str,
    ):
        super().__init__(label=label, style=style)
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


class StatsActionsView(_TimedView):
    def __init__(
        self,
        *,
        settings: Settings,
        player_id: int,
        player: PlayerRecord,
        create_ban_modal: CreateModalFn,
        create_mute_modal: CreateModalFn,
        open_target_audit: OpenAuditFn,
        open_actor_audit: OpenAuditFn,
        locale: str = DEFAULT,
    ) -> None:
        super().__init__(timeout=180)

        def modal(create: CreateModalFn) -> ButtonAction:
            async def show(interaction: Interaction) -> None:
                await interaction.response.send_modal(
                    create(player_id=player_id, player=player)
                )

            return show

        def audit(open_audit: OpenAuditFn) -> ButtonAction:
            async def show(interaction: Interaction) -> None:
                await open_audit(interaction, player_id, player)

            return show

        danger, secondary, primary = (
            discord.ButtonStyle.danger,
            discord.ButtonStyle.secondary,
            discord.ButtonStyle.primary,
        )
        for key, style, callback, permission in (
            (
                "stats-button-ban",
                danger,
                modal(create_ban_modal),
                Permission.MODERATION_BAN,
            ),
            (
                "stats-button-mute",
                secondary,
                modal(create_mute_modal),
                Permission.MODERATION_MUTE,
            ),
            (
                "stats-button-history",
                primary,
                audit(open_target_audit),
                Permission.MODERATION_AUDIT,
            ),
            (
                "stats-button-actions",
                primary,
                audit(open_actor_audit),
                Permission.MODERATION_AUDIT,
            ),
        ):
            self.add_item(
                _StatsButton(
                    t(locale, key),
                    style,
                    callback,
                    settings=settings,
                    permission=permission,
                    locale=locale,
                )
            )
