"""``/player``: everything staff ask about one player, with the actions under it."""

from __future__ import annotations

import logging
from datetime import datetime
from typing import TYPE_CHECKING

import discord
from discord import Interaction

from .access import Permission
from .cases.ids import format_case_number
from .cases.model import CaseError, CaseKind
from .command_helpers import get_player_or_reply, reply_locale
from .dto import PlayerRecord
from .handlers_alts import cmd_alts
from .handlers_stats import cmd_stats, linked_accounts
from .handlers_warns import cmd_warn, cmd_warns
from .i18n import t
from .moderation_modals import SanctionModal
from .player_actions import PlayerActionsView
from .player_sanctions import (
    FIELD_LIMIT,
    Sanctions,
    add_sanction_fields,
    load_sanctions,
)
from .sanction_buttons import ask_lift
from .sanction_log_view import SanctionRef
from .stats_embed import discord_account, player_name, profile_text, profile_title
from .utils.time import utc
from .warns import REASON_LIMIT

if TYPE_CHECKING:
    from .bot import XCoreDiscordBot

logger = logging.getLogger(__name__)
CASES_SHOWN = 5
CASES_READ = 15


async def cmd_player(
    bot: XCoreDiscordBot, interaction: Interaction, player_id: int
) -> None:
    locale = reply_locale(bot, interaction)
    player = await get_player_or_reply(bot, interaction, player_id, locale=locale)
    if player is not None:
        await _send_card(bot, interaction, player, [], locale)


async def cmd_member_player(
    bot: XCoreDiscordBot, interaction: Interaction, member: discord.abc.User
) -> None:
    """The same card for the game account of a Discord user, the most played one first."""
    locale = reply_locale(bot, interaction)
    accounts = await linked_accounts(bot, interaction, member, locale)
    if accounts is not None:
        await _send_card(bot, interaction, accounts[0], accounts[1:], locale)


async def _send_card(
    bot: XCoreDiscordBot,
    interaction: Interaction,
    player: PlayerRecord,
    others: list[PlayerRecord],
    locale: str,
) -> None:
    await interaction.response.defer(ephemeral=True, thinking=True)
    sanctions = await load_sanctions(bot, player, last=5)
    embed = discord.Embed(
        title=profile_title(player, locale),
        description=profile_text(player, locale, private=True),
        color=discord.Color.blurple(),
    )
    embed.add_field(name="🔗 Discord", value=discord_account(player, locale))
    add_sanction_fields(
        embed,
        sanctions,
        locale,
        history=bot.settings.access.allows(
            interaction.user, Permission.MODERATION_AUDIT
        ),
    )
    cases = await _cases_text(bot, interaction, player, locale)
    if cases:
        embed.add_field(
            name=t(locale, "player-cases"), value=cases[:FIELD_LIMIT], inline=False
        )
    if others:
        accounts = ", ".join(
            f"{player_name(other, locale)} `#{other.pid}`" for other in others[:10]
        )
        embed.add_field(
            name=t(locale, "player-other-accounts"),
            value=accounts[:FIELD_LIMIT],
            inline=False,
        )
    view = PlayerView(bot, player, sanctions, locale)
    view.message = await interaction.followup.send(
        embed=embed, view=view, ephemeral=True, wait=True
    )


async def _cases_text(
    bot: XCoreDiscordBot, interaction: Interaction, player: PlayerRecord, locale: str
) -> str:
    """The reports about the player and their appeals, those this member may open."""
    service = bot.container.cases
    if not player.uuid or not bot.settings.cases_enabled:
        return ""
    if not bot.settings.access.allows(interaction.user, Permission.CASES_REVIEW):
        return ""
    try:
        cases = await service.store.cases_about(
            player.uuid,
            [str(CaseKind.REPORT), str(CaseKind.APPEAL)],
            limit=CASES_READ,
        )
        lines = []
        for case in cases:
            try:
                await service.authorize(case, interaction.user, "find")
            except CaseError:
                continue
            line = t(
                locale,
                "player-case",
                case=format_case_number(case.number),
                kind=t(locale, f"cases-kind-{case.kind.value}"),
                status=t(locale, f"cases-status-{case.status.value}"),
            )
            if case.discord.get("thread_id"):
                line += f" · <#{case.discord['thread_id']}>"
            lines.append(line)
    except Exception:  # the rest of the card still opens
        logger.exception("Cannot load the cases about player #%s", player.pid)
        return t(locale, "stats-unavailable")
    return "\n".join(lines[:CASES_SHOWN]) or t(locale, "player-no-cases")


class PlayerView(PlayerActionsView):
    """The buttons of a profile, and warns, linked accounts and lifting what is in force."""

    def __init__(
        self,
        bot: XCoreDiscordBot,
        player: PlayerRecord,
        sanctions: Sanctions | None,
        locale: str,
    ) -> None:
        super().__init__(bot, player, locale)
        secondary = discord.ButtonStyle.secondary
        self.add_action(
            "player-button-warn",
            secondary,
            self._warn,
            Permission.MODERATION_WARN,
            row=1,
        )
        self.add_action(
            "player-button-warns",
            secondary,
            self._warns,
            Permission.MODERATION_WARN,
            row=1,
        )
        self.add_action(
            "player-button-alts",
            secondary,
            self._alts,
            Permission.MODERATION_ALTS,
            row=1,
        )
        self.add_action(
            "player-button-profile",
            secondary,
            self._profile,
            Permission.PLAYERS_PRIVATE_INFO,
            row=1,
        )
        for sanction in _in_force(player, sanctions, utc(bot.store.now_utc())):
            self._add_lift(sanction)

    def _add_lift(self, sanction: SanctionRef) -> None:
        async def lift(interaction: Interaction) -> None:
            await ask_lift(self._bot, interaction, sanction)

        permission = (
            Permission.MODERATION_UNBAN
            if sanction.kind == "ban"
            else Permission.MODERATION_UNMUTE
        )
        self.add_action(
            f"sanction-button-lift-{sanction.kind}",
            discord.ButtonStyle.success,
            lift,
            permission,
            row=2,
        )

    async def _warn(self, interaction: Interaction) -> None:
        async def warn(submitted: Interaction, _period: str, reason: str) -> None:
            await cmd_warn(self._bot, submitted, self._player.pid, reason)

        await interaction.response.send_modal(
            SanctionModal(
                "warn",
                self._player,
                on_sanction=warn,
                locale=self._locale,
                reason_limit=REASON_LIMIT,
            )
        )

    async def _warns(self, interaction: Interaction) -> None:
        await cmd_warns(self._bot, interaction, self._player.pid)

    async def _alts(self, interaction: Interaction) -> None:
        await cmd_alts(self._bot, interaction, self._player.pid)

    async def _profile(self, interaction: Interaction) -> None:
        await cmd_stats(self._bot, interaction, self._player.pid)


def _in_force(
    player: PlayerRecord, sanctions: Sanctions | None, now: datetime
) -> list[SanctionRef]:
    """The ban and mute a button can lift; an old ban without a number has ``/unban``."""
    if sanctions is None:
        return []
    found = []
    ban, mute = sanctions.ban, sanctions.mute
    if ban is not None and ban.ban_id is not None:
        until = ban.expire_date
        if until is None or (isinstance(until, datetime) and utc(until) > now):
            found.append(SanctionRef("ban", player.pid, ban.ban_id))
    if mute is not None and isinstance(mute.expire_date, datetime):
        until = utc(mute.expire_date)
        if until > now:
            found.append(SanctionRef("mute", player.pid, int(until.timestamp())))
    return found
