from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction, app_commands
from discord.ext import commands

from .. import handlers_audit, handlers_online, handlers_stats
from ..access import Permission
from ..command_helpers import get_player_or_reply, reply_locale
from ..current_map import CurrentMapMenu
from ..server_views import ServersView
from .autocomplete import (
    autocomplete_player_id,
    autocomplete_server,
    autocomplete_stats_player,
)
from .checks import STAFF_PERMISSIONS, require

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


class InfoCog(commands.Cog):
    audit_group = app_commands.Group(
        name="audit",
        description="Inspect player audit history",
        default_permissions=STAFF_PERMISSIONS,
    )

    def __init__(self, bot: XCoreDiscordBot) -> None:
        self.bot = bot

    @app_commands.command(
        name="stats",
        description="Show a player's profile: your linked account when nobody is named",
    )
    @app_commands.describe(
        player_id="Player ID, nickname or @username",
        user="A Discord user with a linked game account",
    )
    @app_commands.autocomplete(player_id=autocomplete_stats_player)
    async def cmd_stats(
        self,
        interaction: Interaction,
        player_id: str | None = None,
        user: discord.User | None = None,
    ) -> None:
        await handlers_stats.cmd_stats(self.bot, interaction, player_id, user)

    @app_commands.command(name="servers", description="Show all live Mindustry servers")
    async def cmd_servers(self, interaction: Interaction) -> None:
        view = ServersView(
            self.bot.container.servers,
            sort_mode="players",
            locale=(locale := reply_locale(self.bot, interaction)),
            menu=CurrentMapMenu(self.bot, locale),
        )
        await interaction.response.send_message(embed=view.build_embed(), view=view)
        view.bot_message = await interaction.original_response()

    @app_commands.command(
        name="online", description="Show who plays on the servers now"
    )
    @app_commands.describe(server="Only this server")
    @app_commands.autocomplete(server=autocomplete_server)
    async def cmd_online(
        self, interaction: Interaction, server: str | None = None
    ) -> None:
        await handlers_online.cmd_online(self.bot, interaction, server)

    @audit_group.command(name="target", description="Show audit history for a player")
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.MODERATION_AUDIT)
    async def cmd_audit_target(self, interaction: Interaction, player_id: int) -> None:
        player = await get_player_or_reply(
            self.bot,
            interaction,
            player_id,
            locale=reply_locale(self.bot, interaction),
        )
        if player is None:
            return
        await handlers_audit.cmd_stats_audit(
            self.bot,
            interaction,
            player_id,
            player,
            mode="target",
        )

    @audit_group.command(name="actor", description="Show actions performed by a player")
    @app_commands.describe(player_id="Numeric player ID")
    @app_commands.autocomplete(player_id=autocomplete_player_id)
    @require(Permission.MODERATION_AUDIT)
    async def cmd_audit_actor(self, interaction: Interaction, player_id: int) -> None:
        player = await get_player_or_reply(
            self.bot,
            interaction,
            player_id,
            locale=reply_locale(self.bot, interaction),
        )
        if player is None:
            return
        await handlers_audit.cmd_stats_audit(
            self.bot,
            interaction,
            player_id,
            player,
            mode="actor",
        )
