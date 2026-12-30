from __future__ import annotations

from typing import TYPE_CHECKING, cast

import discord
from discord import Interaction, app_commands

from ..access import Permission, refusal
from ..command_helpers import reply_locale

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


def denial(
    bot: XCoreDiscordBot, interaction: Interaction, permission: Permission
) -> str:
    """Names the permission and the roles that give it, so the person knows whom to ask."""
    return refusal(bot.settings.access, reply_locale(bot, interaction), permission)


# Hides a command from members without Discord's Timeout Members permission. Only what the
# menu shows: ``require`` decides who may use it. Discord applies this to whole commands, not
# to subcommands, and Server Settings > Integrations can show one to more roles.
STAFF_PERMISSIONS = discord.Permissions(moderate_members=True)
staff_command = app_commands.default_permissions(STAFF_PERMISSIONS)


def require(permission: Permission):
    """The command needs ``permission``; see ``access`` for where it comes from."""

    async def predicate(interaction: Interaction) -> bool:
        bot = cast("XCoreDiscordBot", interaction.client)
        if bot.settings.access.allows(interaction.user, permission):
            return True
        raise app_commands.CheckFailure(denial(bot, interaction, permission))

    return app_commands.check(predicate)
