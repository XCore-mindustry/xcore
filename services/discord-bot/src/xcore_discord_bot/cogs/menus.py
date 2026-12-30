"""The entries of the menu Discord opens on a right click (Apps)."""

from __future__ import annotations

import re
from typing import TYPE_CHECKING, cast

import discord
from discord import Interaction, app_commands
from discord.ext import commands

from .. import handlers_player, handlers_stats
from ..access import Permission
from ..cases.flows.reports import open_form
from ..cases.model import CaseKind
from ..cases.views import open_panel
from .checks import require, staff_command

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot

# How the bot posts a line of the game's chat: `player: text`, or `[GLOBAL:server] player: text`.
_GAME_CHAT = re.compile(
    r"`(?:\[GLOBAL:[^\]]*\] )?(?P<author>.+?): (?P<text>.*)`", re.DOTALL
)
WHAT_LIMIT = 1000
WHO_LIMIT = 64


def reported(
    message: discord.Message, bot_user: discord.abc.User | None
) -> tuple[str, str, discord.abc.User | None]:
    """Who wrote a message, as the report form asks for them, and what it says.

    Last comes the Discord user who wrote it. A line of the game's chat is posted by the
    bot, so there is none: the name in it is the player's.
    """
    who, text = message.author.display_name, message.content
    author: discord.abc.User | None = message.author
    if message.author == bot_user:
        line = _GAME_CHAT.fullmatch(text)
        if line is not None:
            who, text, author = line["author"], line["text"], None
    link = message.jump_url
    room = WHAT_LIMIT - len(link) - 1
    if len(text) > room:
        text = f"{text[: room - 1]}…"
    return who[:WHO_LIMIT], f"{text}\n{link}" if text else link, author


@app_commands.context_menu(
    name=app_commands.locale_str("XCore profile", key="menu-profile")
)
@staff_command
@require(Permission.PLAYERS_PRIVATE_INFO)
async def show_profile(interaction: Interaction, user: discord.User) -> None:
    bot = cast("XCoreDiscordBot", interaction.client)
    await handlers_stats.cmd_stats(bot, interaction, user=user)


@app_commands.context_menu(
    name=app_commands.locale_str("Punishments", key="menu-punishments")
)
@staff_command
@require(Permission.PLAYERS_PRIVATE_INFO)
async def show_punishments(interaction: Interaction, user: discord.User) -> None:
    bot = cast("XCoreDiscordBot", interaction.client)
    await handlers_player.cmd_member_player(bot, interaction, user)


@app_commands.context_menu(name=app_commands.locale_str("Report", key="menu-report"))
async def report_message(interaction: Interaction, message: discord.Message) -> None:
    bot = cast("XCoreDiscordBot", interaction.client)
    who, what, author = reported(message, bot.user)
    await open_panel(
        interaction,
        CaseKind.REPORT,
        lambda context: open_form(context, who=who, what=what, author=author),
    )


class MenusCog(commands.Cog):
    """Adds the entries; a cog cannot declare them itself."""

    def __init__(self, bot: XCoreDiscordBot) -> None:
        self.bot = bot
        self._menus = [show_profile, show_punishments]
        if bot.settings.cases_reports_enabled:
            self._menus.append(report_message)

    async def cog_load(self) -> None:
        for menu in self._menus:
            self.bot.tree.add_command(menu)

    async def cog_unload(self) -> None:
        for menu in self._menus:
            self.bot.tree.remove_command(menu.name, type=menu.type)
