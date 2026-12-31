"""What Discord's command menu shows, to whom and in which language."""

from __future__ import annotations

from collections.abc import Iterator

import pytest
from discord import Locale, app_commands
from discord.app_commands import TranslationContextLocation as Where

from xcore_discord_bot import cogs
from xcore_discord_bot.cogs.cases import CasesCog
from xcore_discord_bot.cogs.menus import (
    report_message,
    show_profile,
    show_punishments,
)
from xcore_discord_bot.i18n import XCoreTranslator
from xcore_discord_bot.i18n.loader import lookup

COGS = [getattr(cogs, name) for name in cogs.__all__] + [CasesCog]
TOP_LEVEL = [command for cog in COGS for command in cog.__cog_app_commands__]


def _walk(command) -> Iterator[app_commands.Command | app_commands.Group]:
    yield command
    if isinstance(command, app_commands.Group):
        for child in command.commands:
            yield from _walk(child)


def test_no_command_needs_a_discord_permission_to_be_seen() -> None:
    """Staff get their rights from permissions.toml and may have none in Discord."""
    menus = (show_profile, show_punishments, report_message)
    hidden = [
        command.name
        for command in (*TOP_LEVEL, *menus)
        if command.default_permissions is not None
    ]
    assert hidden == []


@pytest.mark.parametrize("locale", ["ru", "uk"])
def test_every_description_is_translated(locale: str) -> None:
    missing = []
    for command in (found for top in TOP_LEVEL for found in _walk(top)):
        name = command.qualified_name.replace(" ", "-")
        keys = [f"cmd-{name}-description"]
        if isinstance(command, app_commands.Command):
            keys += [
                f"cmd-{name}-param-{param.name}-description"
                for param in command.parameters
            ]
            keys += [
                f"choice-{choice.value}"
                for param in command.parameters
                for choice in param.choices
            ]
        for key in keys:
            text = lookup(locale, key)
            # A longer one is dropped by the translator.
            if text is None or not 1 <= len(text) <= 100:
                missing.append(key)
    assert missing == []


@pytest.mark.parametrize(
    ("menu", "russian", "ukrainian"),
    [
        (show_profile, "Профиль XCore", "Профіль XCore"),
        (show_punishments, "Наказания", "Покарання"),
        (report_message, "Пожаловаться", "Поскаржитися"),
    ],
)
async def test_the_right_click_menu_is_translated(menu, russian, ukrainian) -> None:
    context = app_commands.TranslationContext(Where.command_name, menu)
    translator = XCoreTranslator()

    async def name(locale: Locale) -> str | None:
        return await translator.translate(menu._locale_name, locale, context)

    assert await name(Locale.russian) == russian
    assert await name(Locale.ukrainian) == ukrainian
    assert await name(Locale.german) is None
