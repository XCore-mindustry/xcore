from __future__ import annotations

from collections.abc import Callable
from typing import TYPE_CHECKING, cast

from discord import Interaction, app_commands

from ..command_helpers import reply_locale
from ..i18n import t
from ..permissions import (
    admin_role_ids,
    general_admin_role_ids,
    has_any_role,
    head_admin_role_ids,
    map_reviewer_role_ids,
    role_mention,
    settings_from_interaction,
)
from ..settings import Settings

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


def _role_check(resolve: Callable[[Settings], tuple[int, ...]]):
    async def predicate(interaction: Interaction) -> bool:
        settings = settings_from_interaction(interaction)
        if settings is None:
            return False
        roles = resolve(settings)
        if has_any_role(interaction.user, roles):
            return True
        locale = reply_locale(cast("XCoreDiscordBot", interaction.client), interaction)
        if len(roles) == 1:
            message = t(locale, "command-missing-role", role=role_mention(roles[0]))
        else:
            admin, general = roles
            message = t(
                locale,
                "command-missing-roles",
                first=role_mention(general),
                second=role_mention(admin),
            )
        raise app_commands.CheckFailure(message)

    return app_commands.check(predicate)


def admin_check():
    return _role_check(admin_role_ids)


def general_admin_check():
    return _role_check(general_admin_role_ids)


def head_admin_check():
    return _role_check(head_admin_role_ids)


def map_reviewer_check():
    return _role_check(map_reviewer_role_ids)
