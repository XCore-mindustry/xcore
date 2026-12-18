"""``/alts``: the accounts linked to a player, from the game servers' shared ledger."""

from __future__ import annotations

import logging
from typing import TYPE_CHECKING

from discord import Interaction
from xcore_protocol.generated.moderation import ModerationAltsResponseV1

from . import alts_view
from .bus.transport import RpcFailed
from .command_helpers import reply_locale
from .i18n import t
from .retry import TRANSIENT_EXCEPTIONS
from .rpc.mindustry_rpc import NoLiveServerError

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)


def failure_text(locale: str | None, error: Exception) -> str:
    if isinstance(error, NoLiveServerError):
        return t(locale, "alts-no-server")
    if isinstance(error, RpcFailed):
        return t(locale, "alts-failed", code=error.error_code)
    return t(locale, "alts-timeout")


async def lookup(
    bot: XCoreDiscordBot,
    *,
    target: str,
    actor_name: str,
    actor_discord_id: str,
    case_number: int | None = None,
    include_weak: bool = False,
) -> ModerationAltsResponseV1:
    return await bot.container.rpc.alts(
        target=target,
        actor_name=actor_name,
        actor_discord_id=actor_discord_id,
        case_number=case_number,
        include_weak=include_weak,
        timeout_ms=bot.settings.rpc_timeout_ms,
    )


async def cmd_alts(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    include_weak: bool = False,
) -> None:
    locale = reply_locale(bot, interaction)
    # The answer names other people's accounts: only the one who asked sees it.
    await interaction.response.defer(ephemeral=True, thinking=True)
    try:
        response = await lookup(
            bot,
            target=f"#{player_id}",
            actor_name=interaction.user.display_name,
            actor_discord_id=str(interaction.user.id),
            include_weak=include_weak,
        )
    except (NoLiveServerError, RpcFailed, *TRANSIENT_EXCEPTIONS) as error:
        logger.warning("Alts lookup of #%s failed: %s", player_id, error)
        await interaction.followup.send(failure_text(locale, error), ephemeral=True)
        return
    await interaction.followup.send(alts_view.render(response, locale), ephemeral=True)
