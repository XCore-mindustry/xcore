from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction, app_commands
from discord.ext import commands

from .. import (
    handlers_account_merge,
    handlers_admin_access,
    handlers_alts,
    handlers_badges,
    handlers_bans,
    handlers_moderation,
    handlers_player,
    handlers_search,
    handlers_warns,
)
from ..access import Permission
from ..dto import MERGE_KEEP_PID_SOURCE, MERGE_KEEP_PID_TARGET
from ..moderation_modals import REASON_MAX
from ..utils.duration import MAX_BAN_DAYS, PERMANENT
from ..warns import REASON_LIMIT
from .autocomplete import autocomplete_badge_id, autocomplete_player_id
from .checks import STAFF_PERMISSIONS, require, staff_command
from .sanction_choices import (
    autocomplete_ban_period,
    autocomplete_banned,
    autocomplete_muted,
    autocomplete_period,
    autocomplete_reason,
)

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


class AdminCog(commands.Cog):
    admin_group = app_commands.Group(
        name="admin",
        description="Give and take staff roles",
        default_permissions=STAFF_PERMISSIONS,
    )
    badge_group = app_commands.Group(
        name="badge",
        description="Manage player badges",
        default_permissions=STAFF_PERMISSIONS,
    )

    def __init__(self, bot: XCoreDiscordBot) -> None:
        self.bot = bot

    @app_commands.command(name="search", description="Search players by name (staff)")
    @staff_command
    @app_commands.describe(name="Player name to search for")
    @require(Permission.PLAYERS_PRIVATE_INFO)
    async def cmd_search(self, interaction: Interaction, name: str) -> None:
        await handlers_search.cmd_search(self.bot, interaction, name)

    @app_commands.command(
        name="player",
        description="A player's punishments, warns, cases and actions (staff)",
    )
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.PLAYERS_PRIVATE_INFO)
    async def cmd_player(self, interaction: Interaction, player_id: int) -> None:
        await handlers_player.cmd_player(self.bot, interaction, player_id)

    @app_commands.command(
        name="bans", description="List bans, optionally filtered by name (staff)"
    )
    @staff_command
    @app_commands.describe(name="Optional name filter")
    @require(Permission.MODERATION_AUDIT)
    async def cmd_bans(self, interaction: Interaction, name: str | None = None) -> None:
        await handlers_bans.cmd_bans(self.bot, interaction, name)

    @app_commands.command(name="ban", description="Ban a player (staff)")
    @staff_command
    @app_commands.describe(
        player_id="Numeric player ID",
        period=f"Duration up to {MAX_BAN_DAYS} days e.g. 1d, 2w, 1y, or {PERMANENT}",
        reason="Ban reason",
    )
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @app_commands.autocomplete(
        period=autocomplete_ban_period, reason=autocomplete_reason
    )
    @require(Permission.MODERATION_BAN)
    async def cmd_ban(
        self,
        interaction: Interaction,
        player_id: int,
        period: str,
        reason: app_commands.Range[str, 1, REASON_MAX],
    ) -> None:
        await handlers_moderation.cmd_ban(
            self.bot, interaction, player_id, period, reason
        )

    @app_commands.command(name="unban", description="Unban a player (staff)")
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_banned)
    @require(Permission.MODERATION_UNBAN)
    async def cmd_unban(self, interaction: Interaction, player_id: int) -> None:
        await handlers_bans.cmd_unban(self.bot, interaction, player_id)

    @app_commands.command(
        name="unban-ip",
        description="Lift only the IP of a ban, the UUID stays banned (staff)",
    )
    @staff_command
    @app_commands.describe(ban="Ban number, e.g. B-123")
    @require(Permission.MODERATION_UNBAN)
    async def cmd_unban_ip(self, interaction: Interaction, ban: str) -> None:
        await handlers_bans.cmd_unban_ip(self.bot, interaction, ban)

    @app_commands.command(name="pardon", description="Pardon a player (staff)")
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.MODERATION_UNBAN)
    async def cmd_pardon(self, interaction: Interaction, player_id: int) -> None:
        await handlers_bans.cmd_pardon(self.bot, interaction, player_id)

    @app_commands.command(name="mute", description="Mute a player (staff)")
    @staff_command
    @app_commands.describe(
        player_id="Numeric player ID",
        period="Duration e.g. 10m, 1h",
        reason="Mute reason",
    )
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @app_commands.autocomplete(period=autocomplete_period, reason=autocomplete_reason)
    @require(Permission.MODERATION_MUTE)
    async def cmd_mute(
        self,
        interaction: Interaction,
        player_id: int,
        period: str,
        reason: app_commands.Range[str, 1, REASON_MAX],
    ) -> None:
        await handlers_moderation.cmd_mute(
            self.bot, interaction, player_id, period, reason
        )

    @app_commands.command(name="unmute", description="Unmute a player (staff)")
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_muted)
    @require(Permission.MODERATION_UNMUTE)
    async def cmd_unmute(self, interaction: Interaction, player_id: int) -> None:
        await handlers_moderation.cmd_unmute(self.bot, interaction, player_id)

    @app_commands.command(name="warn", description="Warn a player (staff)")
    @staff_command
    @app_commands.describe(player_id="Numeric player ID", reason="Warn reason")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @app_commands.autocomplete(reason=autocomplete_reason)
    @require(Permission.MODERATION_WARN)
    async def cmd_warn(
        self,
        interaction: Interaction,
        player_id: int,
        reason: app_commands.Range[str, 1, REASON_LIMIT],
    ) -> None:
        await handlers_warns.cmd_warn(self.bot, interaction, player_id, reason)

    @app_commands.command(name="unwarn", description="Take back a warn (staff)")
    @staff_command
    @app_commands.describe(warn="Warn number, e.g. W-12")
    @require(Permission.MODERATION_UNWARN)
    async def cmd_unwarn(self, interaction: Interaction, warn: str) -> None:
        await handlers_warns.cmd_unwarn(self.bot, interaction, warn)

    @app_commands.command(
        name="warns", description="A player's active warns; only you see them (staff)"
    )
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.MODERATION_WARN)
    async def cmd_warns(self, interaction: Interaction, player_id: int) -> None:
        await handlers_warns.cmd_warns(self.bot, interaction, player_id)

    @app_commands.command(
        name="alts",
        description="Accounts linked to a player; every lookup is logged (staff)",
    )
    @staff_command
    @app_commands.describe(
        player_id="Numeric player ID",
        include_weak="Also show same-subnet links, which are often strangers",
    )
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.MODERATION_ALTS)
    async def cmd_alts(
        self, interaction: Interaction, player_id: int, include_weak: bool = False
    ) -> None:
        await handlers_alts.cmd_alts(self.bot, interaction, player_id, include_weak)

    @app_commands.command(
        name="merge_player",
        description="Merge a player account into another account (staff)",
    )
    @staff_command
    @app_commands.describe(
        source_pid="Source player ID (account to close and merge FROM)",
        target_pid="Target player ID (account to keep active and merge INTO)",
        keep_pid="Which PID the surviving account keeps (UUID always comes from the target)",
        reason="Reason for account merge",
    )
    @app_commands.autocomplete(source_pid=autocomplete_player_id)
    @app_commands.autocomplete(target_pid=autocomplete_player_id)
    @app_commands.choices(
        keep_pid=[
            app_commands.Choice(
                name="Target PID (default)", value=MERGE_KEEP_PID_TARGET
            ),
            app_commands.Choice(name="Source PID", value=MERGE_KEEP_PID_SOURCE),
        ]
    )
    @require(Permission.PLAYERS_MERGE)
    async def cmd_merge_player(
        self,
        interaction: Interaction,
        source_pid: int,
        target_pid: int,
        keep_pid: str = MERGE_KEEP_PID_TARGET,
        reason: str = "Admin merge",
    ) -> None:
        await handlers_account_merge.cmd_merge_player(
            self.bot,
            interaction,
            source_pid,
            target_pid,
            reason,
            keep_pid,
        )

    @admin_group.command(
        name="add", description="Give a player a staff role (staff.manage)"
    )
    @app_commands.describe(
        player_id="Numeric player ID",
        role="A role bound in permissions.toml, below your own",
    )
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.STAFF_MANAGE)
    async def cmd_admin_add(
        self, interaction: Interaction, player_id: int, role: discord.Role
    ) -> None:
        await handlers_admin_access.cmd_add_admin(
            self.bot, interaction, player_id, role
        )

    @admin_group.command(
        name="remove", description="Take a staff role from a player (staff.manage)"
    )
    @app_commands.describe(
        player_id="Numeric player ID",
        role="A role bound in permissions.toml, below your own",
    )
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.STAFF_MANAGE)
    async def cmd_admin_remove(
        self, interaction: Interaction, player_id: int, role: discord.Role
    ) -> None:
        await handlers_admin_access.cmd_remove_admin(
            self.bot, interaction, player_id, role
        )

    @admin_group.command(
        name="sync",
        description="Send every linked member's staff roles to the game (staff.manage)",
    )
    @require(Permission.STAFF_MANAGE)
    async def cmd_admin_sync(self, interaction: Interaction) -> None:
        await handlers_admin_access.cmd_sync_admins(self.bot, interaction)

    @app_commands.command(
        name="reset-password",
        description="Reset a staff member's game password (staff.manage)",
    )
    @staff_command
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.STAFF_MANAGE)
    async def cmd_reset_password(
        self, interaction: Interaction, player_id: int
    ) -> None:
        await handlers_admin_access.cmd_reset_password(self.bot, interaction, player_id)

    @badge_group.command(
        name="grant",
        description="Grant a badge to a player (badges.manage)",
    )
    @app_commands.describe(player_id="Numeric player ID", badge_id="Badge ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @app_commands.autocomplete(badge_id=autocomplete_badge_id)
    @require(Permission.BADGES_MANAGE)
    async def cmd_badge_grant(
        self,
        interaction: Interaction,
        player_id: int,
        badge_id: str,
    ) -> None:
        await handlers_badges.cmd_badge_grant(
            self.bot,
            interaction,
            player_id,
            badge_id,
        )

    @badge_group.command(
        name="revoke",
        description="Revoke a badge from a player (badges.manage)",
    )
    @app_commands.describe(player_id="Numeric player ID", badge_id="Badge ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @app_commands.autocomplete(badge_id=autocomplete_badge_id)
    @require(Permission.BADGES_MANAGE)
    async def cmd_badge_revoke(
        self,
        interaction: Interaction,
        player_id: int,
        badge_id: str,
    ) -> None:
        await handlers_badges.cmd_badge_revoke(
            self.bot,
            interaction,
            player_id,
            badge_id,
        )

    @app_commands.command(
        name="test-error",
        description="Trigger an internal error for logging test (staff)",
    )
    @staff_command
    @require(Permission.DEBUG)
    async def cmd_test_error(self, interaction: Interaction) -> None:
        raise RuntimeError(
            f"Intentional test error from /test-error by {interaction.user.display_name}"
        )
