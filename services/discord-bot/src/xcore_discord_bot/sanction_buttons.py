"""History, Lift and Change duration under the ban and mute logs."""

from __future__ import annotations

import logging
import re
from datetime import datetime, timedelta
from typing import TYPE_CHECKING, cast

import discord
from discord import Interaction

from .access import Permission, refusal
from .command_helpers import reply_locale
from .dto import Actor, BanRecord, MuteRecord, PlayerRecord
from .handlers_audit import cmd_stats_audit
from .i18n import t
from .moderation_text import (
    action_error_text,
    bad_ban_duration,
    banned_text,
    expiry,
    muted_text,
    staff_error_text,
)
from .moderation_views import ConfirmView
from .sanction_log_view import (
    SANCTION_PATTERN,
    Kind,
    SanctionRef,
    Verb,
    sanction_view,
)
from .sanction_terms import change_ban_term, change_mute_term, is_shorter
from .staff_actions import (
    BanNotFound,
    MuteNotFound,
    StaffActionError,
    perform_unban,
    perform_unmute,
)
from .utils.duration import parse_ban_duration, parse_mute_duration
from .utils.game_text import code
from .utils.time import utc

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)

# Ending a sanction, at once or earlier than set, needs the right to lift it; making it
# longer needs the right to give it.
_LIFT = {
    "ban": Permission.MODERATION_UNBAN,
    "mute": Permission.MODERATION_UNMUTE,
}
_GIVE = {
    "ban": Permission.MODERATION_BAN,
    "mute": Permission.MODERATION_MUTE,
}


async def _allowed(
    bot: XCoreDiscordBot, interaction: Interaction, *permissions: Permission
) -> bool:
    access = bot.settings.access
    if access.allows(interaction.user, *permissions):
        return True
    await _reply(
        interaction,
        refusal(access, reply_locale(bot, interaction), *permissions),
    )
    return False


async def _reply(interaction: Interaction, text: str) -> None:
    if interaction.response.is_done():
        await interaction.followup.send(text, ephemeral=True)
    else:
        await interaction.response.send_message(text, ephemeral=True)


async def find_sanction(
    bot: XCoreDiscordBot, sanction: SanctionRef
) -> BanRecord | MuteRecord:
    """The ban or mute of a log, still in force; raises when it is not."""
    now = utc(bot.store.now_utc())
    if sanction.kind == "ban":
        ban = await bot.container.punishments.find_ban_by_id(sanction.ref)
        if ban is None or (
            isinstance(ban.expire_date, datetime) and utc(ban.expire_date) <= now
        ):
            raise BanNotFound("No active ban found")
        return ban
    player = await _player(bot, sanction)
    mute = (
        await bot.container.punishments.find_mute(uuid=player.uuid)
        if player is not None and player.uuid
        else None
    )
    if (
        mute is None
        or not isinstance(mute.expire_date, datetime)
        or utc(mute.expire_date) <= now
        # Servers and MongoDB round the end differently, by less than a second.
        or abs(utc(mute.expire_date).timestamp() - sanction.ref) >= 2
    ):
        raise MuteNotFound("No active mute found")
    return mute


async def _player(bot: XCoreDiscordBot, sanction: SanctionRef) -> PlayerRecord | None:
    if sanction.pid is None:
        return None
    return await bot.store.find_player_by_pid(sanction.pid)


async def show_history(
    bot: XCoreDiscordBot, interaction: Interaction, sanction: SanctionRef
) -> None:
    if not await _allowed(bot, interaction, Permission.MODERATION_AUDIT):
        return
    player = await _player(bot, sanction)
    if player is None:
        await _reply(
            interaction, t(reply_locale(bot, interaction), "command-player-not-found")
        )
        return
    await cmd_stats_audit(bot, interaction, player.pid, player)


async def ask_lift(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    sanction: SanctionRef,
    *,
    log: discord.Message | None = None,
) -> None:
    """Asks before lifting; ``log`` is the ban or mute log the button is under."""
    if not await _allowed(bot, interaction, _LIFT[sanction.kind]):
        return
    locale = reply_locale(bot, interaction)
    try:
        record = await find_sanction(bot, sanction)
    except StaffActionError as error:
        await _reply(interaction, staff_error_text(locale, error))
        return
    text = t(
        locale,
        f"sanction-confirm-lift-{sanction.kind}",
        player=code(record.name) or t(locale, "stats-unknown"),
        until=expiry(locale, record.expire_date),
        reason=code(record.reason),
    )

    async def lift(pressed: Interaction) -> None:
        # Taken again: the rights and the record may have changed since the question.
        if not await _allowed(bot, pressed, _LIFT[sanction.kind]):
            return
        await pressed.response.defer()
        try:
            await _lift(bot, pressed, sanction)
        except Exception as error:  # noqa: BLE001 -- answered; unexpected ones are logged
            answer = action_error_text(locale, error)
        else:
            answer = t(
                locale,
                f"sanction-lifted-{sanction.kind}",
                player=code(record.name) or t(locale, "stats-unknown"),
            )
            await _mark(bot, log, sanction, "sanction-log-lifted", pressed)
        await pressed.edit_original_response(content=answer, view=None)

    view = ConfirmView(
        interaction.user.id,
        label=t(locale, f"sanction-button-lift-{sanction.kind}"),
        on_confirm=lift,
        locale=locale,
    )
    await interaction.response.send_message(text, view=view, ephemeral=True)
    view.message = await interaction.original_response()


async def _lift(
    bot: XCoreDiscordBot, interaction: Interaction, sanction: SanctionRef
) -> None:
    actor = Actor(str(interaction.user.id), interaction.user.display_name)
    record = await find_sanction(bot, sanction)
    if isinstance(record, BanRecord):
        await perform_unban(bot, record, actor, request_id=str(interaction.id))
    else:
        await perform_unmute(bot, record, actor)


async def _mark(
    bot: XCoreDiscordBot,
    log: discord.Message | None,
    sanction: SanctionRef,
    key: str,
    interaction: Interaction,
) -> None:
    """Writes on the log what became of the sanction and leaves only the history button."""
    if log is None or not log.embeds:
        return
    locale = bot.settings.cases_staff_locale
    embed = log.embeds[0].copy()
    embed.add_field(name=t(locale, key), value=f"<@{interaction.user.id}>")
    try:
        await log.edit(
            embed=embed,
            view=sanction_view(sanction, locale, in_force=False),
            allowed_mentions=discord.AllowedMentions.none(),
        )
    except discord.HTTPException:
        logger.warning("Could not update the log of %s", sanction, exc_info=True)


async def open_term(
    bot: XCoreDiscordBot, interaction: Interaction, sanction: SanctionRef
) -> None:
    if not await _allowed(bot, interaction, _GIVE[sanction.kind], _LIFT[sanction.kind]):
        return
    locale = reply_locale(bot, interaction)
    try:
        await find_sanction(bot, sanction)
    except StaffActionError as error:
        await _reply(interaction, staff_error_text(locale, error))
        return
    await interaction.response.send_modal(TermModal(sanction, locale))


class TermModal(discord.ui.Modal):
    """The new length of a ban or mute, counted from now."""

    def __init__(self, sanction: SanctionRef, locale: str) -> None:
        super().__init__(title=t(locale, "sanction-term-title")[:45])
        self._sanction = sanction
        self._locale = locale
        self.duration: discord.ui.TextInput = discord.ui.TextInput(
            placeholder=t(locale, f"moderation-duration-example-{sanction.kind}"),
            max_length=32,
        )
        self.add_item(
            discord.ui.Label(
                text=t(locale, "sanction-term-label")[:45], component=self.duration
            )
        )

    async def on_submit(self, interaction: Interaction) -> None:
        bot = cast("XCoreDiscordBot", interaction.client)
        locale = self._locale
        try:
            term = _parse_term(self._sanction.kind, str(self.duration.value))
        except ValueError:
            await _reply(
                interaction,
                bad_ban_duration(locale)
                if self._sanction.kind == "ban"
                else t(locale, "moderation-bad-duration"),
            )
            return
        # A log follows, and Discord waits three seconds for an answer.
        await interaction.response.defer(ephemeral=True, thinking=True)
        await _change_term(bot, interaction, self._sanction, term, locale)


def _parse_term(kind: Kind, token: str) -> timedelta | None:
    return parse_ban_duration(token) if kind == "ban" else parse_mute_duration(token)


async def _change_term(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    sanction: SanctionRef,
    term: timedelta | None,
    locale: str,
) -> None:
    until = None if term is None else bot.store.now_utc() + term
    actor = Actor(str(interaction.user.id), interaction.user.display_name)
    request_id = str(interaction.id)
    try:
        record = await find_sanction(bot, sanction)
        needed = _LIFT if is_shorter(record.expire_date, until) else _GIVE
        if not await _allowed(bot, interaction, needed[sanction.kind]):
            return
        if isinstance(record, BanRecord):
            await change_ban_term(bot, record, until, actor, request_id=request_id)
            answer = banned_text(locale, record.name, until)
        elif until is not None:
            await change_mute_term(bot, record, until, actor, request_id=request_id)
            answer = muted_text(locale, record.name, until)
    except Exception as error:  # noqa: BLE001 -- answered; unexpected ones are logged
        answer = action_error_text(locale, error)
    else:
        # The change has a log of its own, with buttons that know the new end.
        await _mark(
            bot, interaction.message, sanction, "sanction-log-changed", interaction
        )
    await interaction.followup.send(answer, ephemeral=True)


class SanctionButton(
    discord.ui.DynamicItem[discord.ui.Button], template=SANCTION_PATTERN
):
    """Any button of ``sanction_view``, found again by its custom id."""

    def __init__(self, sanction: SanctionRef, verb: Verb) -> None:
        super().__init__(discord.ui.Button(custom_id=sanction.custom_id(verb)))
        self.sanction = sanction
        self.verb = verb

    @classmethod
    async def from_custom_id(
        cls, interaction: Interaction, item: discord.ui.Item, match: re.Match[str]
    ) -> SanctionButton:
        pid = None if match["pid"] == "x" else int(match["pid"])
        return cls(
            SanctionRef(cast(Kind, match["kind"]), pid, int(match["ref"])),
            cast(Verb, match["verb"]),
        )

    async def callback(self, interaction: Interaction) -> None:
        bot = cast("XCoreDiscordBot", interaction.client)
        if self.verb == "history":
            await show_history(bot, interaction, self.sanction)
        elif self.verb == "lift":
            await ask_lift(bot, interaction, self.sanction, log=interaction.message)
        else:
            await open_term(bot, interaction, self.sanction)
