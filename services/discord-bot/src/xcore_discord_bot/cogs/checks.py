from __future__ import annotations

from typing import TYPE_CHECKING, cast

from discord import Interaction, app_commands

from ..access import Permission
from ..command_helpers import reply_locale
from ..i18n import t

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


def denial(
    bot: XCoreDiscordBot, interaction: Interaction, permission: Permission
) -> str:
    """Names the permission and the roles that give it, so the person knows whom to ask."""
    locale = reply_locale(bot, interaction)
    role_ids = bot.settings.access.granting_role_ids(permission)
    if not role_ids:
        return t(
            locale, "command-missing-permission-nobody", permission=permission.value
        )
    return t(
        locale,
        "command-missing-permission",
        permission=permission.value,
        roles=", ".join(f"<@&{role_id}>" for role_id in role_ids),
    )


def require(permission: Permission):
    """The command needs ``permission``; see ``access`` for where it comes from."""

    async def predicate(interaction: Interaction) -> bool:
        bot = cast("XCoreDiscordBot", interaction.client)
        if bot.settings.access.allows(interaction.user, permission):
            return True
        raise app_commands.CheckFailure(denial(bot, interaction, permission))

    return app_commands.check(predicate)
