from __future__ import annotations

from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .access import is_discord_administrator
from .bus.transport import RpcFailed
from .command_helpers import (
    claim_mutation,
    get_player_or_reply,
    require_player_uuid,
)
from .retry import TRANSIENT_EXCEPTIONS
from .utils.game_text import code as code_span

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot
    from .daemons.staff_sync_daemon import StaffSyncResult


def _staff_error_message(error: Exception) -> str:
    if isinstance(error, RpcFailed):
        if error.error_code == "NOT_FOUND":
            return "The game account was not found or is no longer linked (NOT_FOUND)."
        if error.error_code == "UNAVAILABLE":
            return "The game server is unavailable or has roles switched off (UNAVAILABLE). Try again later."
        return f"The game server rejected the request ({error.error_code})."
    if isinstance(error, TimeoutError):
        return "The game server timed out. The outcome is unknown; try again later."
    if isinstance(error, discord.HTTPException):
        return "Discord could not update or fetch the member's roles. Try again later."
    return "Could not connect to the game server. Try again later."


def _staff_sync_message(result: StaffSyncResult) -> str:
    text = (
        f"Game role sync: {result.synced} synced, {result.skipped} skipped or failed."
    )
    if result.reason:
        text += f" {result.reason}"
    for code in result.errors:
        if code == "NOT_FOUND":
            text += " Some game accounts were not found or are no longer linked (NOT_FOUND)."
        elif code == "UNAVAILABLE":
            text += " The game server is unavailable or has roles switched off (UNAVAILABLE)."
        elif code == "TIMEOUT_OR_CONNECTION":
            text += " A game request timed out or could not connect; its outcome may be unknown."
        else:
            text += f" Game server error: {code}."
    if result.skipped and not result.errors and not result.reason:
        text += (
            " A complete Discord snapshot or a valid linked account was unavailable."
        )
    return text


async def _set_role_and_sync(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    discord_id: str,
    *,
    role: discord.Role,
    should_have_role: bool,
) -> None:
    await interaction.response.defer(thinking=True)
    try:
        await bot.set_staff_role(
            discord_id=discord_id,
            role_id=role.id,
            should_have_role=should_have_role,
            reason=(
                f"/admin {'add' if should_have_role else 'remove'}"
                f" by {interaction.user.display_name}"
            ),
        )
        result = await bot.container.staff_sync_daemon.sync_member(discord_id)
    except (RpcFailed, discord.HTTPException, *TRANSIENT_EXCEPTIONS) as error:
        await interaction.followup.send(
            "Game role sync failed: " + _staff_error_message(error)
        )
        return
    await interaction.followup.send(_staff_sync_message(result))


def _role_refusal(
    bot: XCoreDiscordBot, actor: object, role: discord.Role
) -> str | None:
    """Staff hand out only the roles of ``permissions.toml`` that rank below their own, as
    in the game, so nobody can give a role that outranks them."""
    access = bot.settings.access
    weight = access.role_weight(role.id)
    if weight is None:
        return f"{role.mention} is not a staff role: no binding in permissions.toml gives it."
    if not is_discord_administrator(actor) and access.weight(actor) <= weight:
        return (
            f"{role.mention} has weight {weight}, and your highest staff role has "
            f"{access.weight(actor)}. You can only give and take roles below your own."
        )
    return None


async def _change_admin_role(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    role: discord.Role,
    *,
    operation: str,
    should_have_role: bool,
) -> None:
    refusal = _role_refusal(bot, interaction.user, role)
    if refusal is not None:
        await interaction.response.send_message(
            refusal, ephemeral=True, allowed_mentions=discord.AllowedMentions.none()
        )
        return
    player = await get_player_or_reply(bot, interaction, player_id)
    if player is None:
        return

    if not await claim_mutation(
        bot,
        interaction,
        operation=operation,
        scope=f"{player_id}:{role.id}",
    ):
        return

    if not player.discord_id:
        await interaction.response.send_message(
            "Discord account is not linked.", ephemeral=True
        )
        return
    linked_players = await bot.store.find_players_by_discord_id(player.discord_id)
    # Granting needs a game account to sync to; taking the role away never waits for one.
    if should_have_role and not any(
        str(linked.uuid or "").strip() for linked in linked_players
    ):
        await interaction.response.send_message(
            "No linked Mindustry account has a UUID.", ephemeral=True
        )
        return
    await _set_role_and_sync(
        bot,
        interaction,
        player.discord_id,
        role=role,
        should_have_role=should_have_role,
    )


async def cmd_remove_admin(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    role: discord.Role,
) -> None:
    await _change_admin_role(
        bot,
        interaction,
        player_id,
        role,
        operation="remove-admin",
        should_have_role=False,
    )


async def cmd_add_admin(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    role: discord.Role,
) -> None:
    await _change_admin_role(
        bot,
        interaction,
        player_id,
        role,
        operation="add-admin",
        should_have_role=True,
    )


async def cmd_sync_admins(bot: XCoreDiscordBot, interaction: Interaction) -> None:
    await interaction.response.defer(thinking=True)
    try:
        result = await bot.container.staff_sync_daemon.reconcile()
    except (RpcFailed, discord.HTTPException, *TRANSIENT_EXCEPTIONS) as error:
        await interaction.followup.send(
            "Game role sync failed: " + _staff_error_message(error)
        )
        return
    await interaction.followup.send(_staff_sync_message(result))


async def cmd_reset_password(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
) -> None:
    player = await get_player_or_reply(bot, interaction, player_id)
    if player is None:
        return

    if not await claim_mutation(
        bot,
        interaction,
        operation="reset-password",
        scope=str(player_id),
    ):
        return

    uuid_value = await require_player_uuid(
        interaction,
        player,
        action="reset password",
    )
    if uuid_value is None:
        return

    await interaction.response.defer(thinking=True)
    try:
        changed = await bot.container.players.reset_password(uuid=uuid_value)
    except (RpcFailed, *TRANSIENT_EXCEPTIONS) as error:
        await interaction.followup.send(
            "Password reset failed: " + _staff_error_message(error)
        )
        return
    await interaction.followup.send(
        f"Password reset for `{code_span(player.nickname, 'Unknown')}`. "
        f"To set a new one they need a setup code: run `perm user #{player.pid} enroll` "
        "in the console of the server they are online on."
        if changed
        else "Password reset did not update any row"
    )
