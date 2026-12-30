"""``/ban``, ``/mute`` and ``/unmute``; lifting bans is in ``handlers_bans``."""

from __future__ import annotations

from typing import TYPE_CHECKING

from discord import Interaction

from .access import Permission
from .command_helpers import (
    claim_mutation,
    get_player_or_reply,
    parse_duration_or_reply,
    reply_locale,
    require_player_uuid,
    require_player_uuid_or_ip,
)
from .dto import Actor
from .i18n import t
from .moderation_logs import format_admin_value
from .moderation_text import (
    action_error_text,
    bad_ban_duration,
    banned_text,
    muted_text,
)
from .moderation_views import ConfirmView, MuteUndoView
from .player_sanctions import ban_card, load_sanctions
from .presentation import build_moderation_reversal_embed, format_ban_expire_date
from .staff_actions import (
    MuteNotFound,
    append_audit,
    perform_ban,
    perform_mute,
    perform_unmute,
)
from .utils.duration import parse_ban_duration
from .utils.game_text import clean

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot


def actor_of(interaction: Interaction) -> Actor:
    return Actor(str(interaction.user.id), interaction.user.display_name)


async def cmd_ban(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    period: str,
    reason: str,
) -> None:
    """Shows who is about to be banned, for what and what came before; bans on **Ban**.

    The question carries the player's history, so only the moderator sees it. The ban
    itself is announced in the channel.
    """
    locale = reply_locale(bot, interaction)
    try:
        duration = parse_ban_duration(period)
    except ValueError:
        await interaction.response.send_message(
            bad_ban_duration(locale), ephemeral=True
        )
        return

    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return
    if await require_player_uuid_or_ip(interaction, player, locale=locale) is None:
        return

    async def ban(pressed: Interaction) -> None:
        # The ban writes a log too, and Discord waits three seconds for an answer.
        await pressed.response.defer()
        try:
            result = await perform_ban(
                bot,
                player=player,
                duration=duration,
                period=period,
                reason=reason,
                actor=actor_of(pressed),
            )
        except Exception as error:  # noqa: BLE001 -- answered; unexpected ones are logged
            await pressed.edit_original_response(
                content=action_error_text(locale, error), embed=None, view=None
            )
            return
        text = banned_text(locale, player.nickname, result.ban.expire_date)
        await pressed.edit_original_response(content=text, embed=None, view=None)
        await pressed.followup.send(text)

    view = ConfirmView(
        interaction.user.id,
        label=t(locale, "stats-button-ban"),
        on_confirm=ban,
        locale=locale,
    )
    card = ban_card(
        player,
        period=period,
        duration=duration,
        now=bot.store.now_utc(),
        reason=reason,
        sanctions=await load_sanctions(bot, player),
        locale=locale,
        history=bot.settings.access.allows(
            interaction.user, Permission.MODERATION_AUDIT
        ),
    )
    await interaction.response.send_message(embed=card, view=view, ephemeral=True)
    view.message = await interaction.original_response()


async def cmd_mute(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
    period: str,
    reason: str,
) -> None:
    locale = reply_locale(bot, interaction)
    duration = await parse_duration_or_reply(interaction, period, locale=locale)
    if duration is None:
        return

    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return
    if await require_player_uuid(interaction, player, locale=locale) is None:
        return

    if not await claim_mutation(
        bot,
        interaction,
        operation="mute",
        scope=f"{player_id}:{period}:{reason}",
        locale=locale,
    ):
        return

    actor = actor_of(interaction)
    result = await perform_mute(
        bot, player, duration, reason, actor, request_id=str(interaction.id)
    )

    async def undo() -> bool:
        """Lifts this mute with an audit record; one given since then stays."""
        try:
            await perform_unmute(bot, result.mute, actor)
        except MuteNotFound:
            return False
        return True

    view = MuteUndoView(
        requester_id=interaction.user.id,
        player_name=clean(player.nickname) or t(locale, "stats-unknown"),
        undo=undo,
        locale=locale,
    )
    await interaction.response.send_message(
        muted_text(locale, player.nickname, result.expires_at), view=view
    )
    view.message = await interaction.original_response()


async def cmd_unmute(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player_id: int,
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is None:
        return

    uuid_value = await require_player_uuid(interaction, player, locale=locale)
    if uuid_value is None:
        return

    if not await claim_mutation(
        bot,
        interaction,
        operation="unmute",
        scope=str(player_id),
        locale=locale,
    ):
        return

    mute = await bot.container.punishments.find_mute(uuid=uuid_value)
    if (
        mute is None
        or await bot.container.punishments.delete_mute(uuid=uuid_value) == 0
    ):
        await interaction.response.send_message(
            t(locale, "moderation-no-active-mute"), ephemeral=True
        )
        return
    await append_audit(
        bot,
        action="UNMUTE",
        player=player,
        reason=mute.reason,
        actor=actor_of(interaction),
        request_id=str(interaction.id),
    )

    await interaction.response.send_message(
        embed=build_moderation_reversal_embed(
            kind="mute",
            subject_name=player.nickname,
            player_id=player_id,
            previous_actor=format_admin_value(
                admin_name=mute.admin_name, admin_discord_id=mute.admin_discord_id
            ),
            reason=clean(mute.reason),
            expires=format_ban_expire_date(mute.expire_date),
            actor_name=interaction.user.display_name,
            locale=locale,
        )
    )
