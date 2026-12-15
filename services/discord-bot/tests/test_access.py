"""Who may use the bot: the roles of permissions.toml, as the bot reads them."""

from __future__ import annotations

import tomllib
from pathlib import Path
from types import SimpleNamespace
from typing import Any

import discord
import pytest
from bot_fakes import make_settings
from discord import app_commands

from xcore_discord_bot.access import AccessConfigError, Permission, Rule, load, parse
from xcore_discord_bot.cogs.checks import require
from xcore_discord_bot.cogs.staff import access_pages
from xcore_discord_bot.i18n import LocalePref

P = Permission


def model(roles: str, *bindings: tuple[str, ...]):
    text = "schemaVersion = 1\n" + roles + '\n[discord]\nguildId = "123"\n'
    for role_id, role, *server in bindings:
        text += f'[[discord.bindings]]\nroleId = "{role_id}"\nrole = "{role}"\n'
        text += "".join(f'server = "{name}"\n' for name in server)
    return parse(tomllib.loads(text), 123)


def member(*role_ids: int, administrator: bool = False, member_id: int = 1):
    return SimpleNamespace(
        id=member_id,
        display_name="Staff",
        roles=[SimpleNamespace(id=r) for r in role_ids],
        guild_permissions=discord.Permissions(administrator=administrator),
        guild=SimpleNamespace(owner_id=999),
    )


HEXED = """
[roles.moderator]
weight = 10
permissions = ["xcore.moderation.mute", "discord.moderation.mute"]

[roles.hexed-admin]
weight = 40
parents = ["moderator"]
permissions = ["xcore.*", "discord.moderation.*", "-discord.moderation.unban"]

[roles.owner]
weight = 100
permissions = ["*"]
"""


def test_a_role_gives_its_own_and_its_parents_permissions():
    access = model(HEXED, ("10", "moderator"), ("40", "hexed-admin"))
    assert access.allows(member(10), P.MODERATION_MUTE)
    assert not access.allows(member(10), P.MODERATION_BAN)
    assert access.allows(member(40), P.MODERATION_BAN)
    assert access.allows(member(40), P.MODERATION_MUTE)


def test_game_nodes_give_nothing_in_the_bot():
    # xcore.* is the game's; the bot's permissions start with discord.
    access = model(HEXED, ("40", "hexed-admin"))
    assert not access.allows(member(40), P.SEASONS_MANAGE)


def test_the_most_specific_rule_wins_and_a_tie_goes_to_the_denial():
    access = model(HEXED, ("40", "hexed-admin"), ("10", "moderator"))
    decision = access.decide(member(40), P.MODERATION_UNBAN)
    assert not decision.granted
    assert decision.reason() == "role hexed-admin via <@&40>: -discord.moderation.unban"
    tie = model(
        '[roles.a]\nweight = 1\npermissions = ["discord.maps.review"]\n'
        '[roles.b]\nweight = 1\npermissions = ["-discord.maps.review"]\n',
        ("1", "a"),
        ("2", "b"),
    )
    assert not tie.allows(member(1, 2), P.MAPS_REVIEW)


def test_star_covers_the_bot_and_administrators_pass_everything():
    access = model(HEXED, ("100", "owner"))
    assert all(access.allows(member(100), p) for p in Permission)
    assert all(access.allows(member(administrator=True), p) for p in Permission)
    owner = member()
    owner.guild.owner_id = owner.id
    assert access.decide(owner, P.DEBUG).reason() == "Discord Administrator"
    assert not access.allows(member(), P.DEBUG)


def test_the_server_of_a_binding_does_not_limit_the_bot():
    # The server limits where the role works in the game; Discord is no server.
    access = model(HEXED, ("40", "hexed-admin", "hexed"))
    assert access.allows(member(40), P.MODERATION_BAN)


def test_roles_that_grant_and_weights():
    access = model(HEXED, ("10", "moderator"), ("40", "hexed-admin"), ("100", "owner"))
    assert access.granting_role_ids(P.MODERATION_MUTE) == (10, 40, 100)
    assert access.granting_role_ids(P.MODERATION_UNBAN) == (100,)
    assert access.weight(member(10, 40)) == 40
    assert access.weight(member(55)) == 0
    assert access.role_weight(100) == 100
    assert access.role_weight(55) is None
    assert access.bound_role_ids == frozenset({"10", "40", "100"})


@pytest.mark.parametrize(
    ("roles", "error"),
    [
        (
            '[roles.a]\nweight = 1\npermissions = ["discord.moderation.bam"]',
            "not a bot",
        ),
        ('[roles.a]\nweight = 1\npermissions = ["discord.nothing.*"]', "matches no"),
        ("[roles.a]\npermissions = []", "weight"),
        ('[roles.a]\nweight = 1\nparents = ["b"]', "unknown parent"),
        (
            '[roles.a]\nweight = 1\nparents = ["b"]\n[roles.b]\nweight = 1\nparents = ["a"]',
            "cycle",
        ),
        ("[roles.a]\nweight = 1\ncolour = 1", "unknown key"),
        ("[roles.A]\nweight = 1", "lowercase"),
    ],
)
def test_a_broken_role_stops_the_bot(roles, error):
    with pytest.raises(AccessConfigError, match=error):
        model(roles)


def test_a_binding_to_an_unknown_role_stops_the_bot():
    with pytest.raises(AccessConfigError, match="unknown role"):
        model("", ("10", "ghost"))


def test_the_file_must_be_there(tmp_path: Path):
    with pytest.raises(AccessConfigError):
        load(str(tmp_path / "missing.toml"), 123)


def _interaction(roles: list[int], *, locale=None, prefs: dict[int, Any] | None = None):
    store = SimpleNamespace(cached_locale_pref=(prefs or {}).get)
    client = SimpleNamespace(
        settings=make_settings(),
        container=SimpleNamespace(cases=SimpleNamespace(store=store)),
    )
    return SimpleNamespace(
        user=member(*roles, member_id=7), client=client, locale=locale
    )


def _predicate(check: Any):
    return check.__closure__[0].cell_contents


async def test_the_refusal_names_the_permission_and_the_roles_that_have_it():
    # tests/permissions.toml: 5 and 20 are admin, 6 head admin (discord.*).
    with pytest.raises(app_commands.CheckFailure) as error:
        await _predicate(require(P.MODERATION_BAN))(_interaction([10]))
    assert str(error.value) == (
        "Missing permission discord.moderation.ban. "
        "Roles that have it: <@&20>, <@&5>, <@&6>"
    )
    assert await _predicate(require(P.MODERATION_BAN))(_interaction([5])) is True


async def test_a_refusal_follows_the_users_language():
    with pytest.raises(app_commands.CheckFailure) as error:
        await _predicate(require(P.SEASONS_MANAGE))(
            _interaction([5], locale=discord.Locale.russian)
        )
    assert str(error.value) == (
        "Нет права discord.seasons.manage. Оно есть у ролей: <@&6>"
    )
    with pytest.raises(app_commands.CheckFailure) as error:
        await _predicate(require(P.SEASONS_MANAGE))(
            _interaction(
                [5],
                locale=discord.Locale.russian,
                prefs={7: LocalePref("uk", "manual")},
            )
        )
    assert str(error.value).startswith("Немає права discord.seasons.manage.")


def test_access_shows_every_permission_and_why():
    settings = make_settings()
    [embed] = access_pages(settings.access, member(5))
    assert embed.description is not None
    lines = embed.description.splitlines()
    assert len(lines) == 2 * len(Permission)
    assert any(line.startswith("✅ `discord.moderation.ban`") for line in lines)
    assert any(line.startswith("❌ `discord.seasons.manage`") for line in lines)
    assert embed.fields[0].value == "<@&5> → admin (weight 50)"


def test_an_ancestor_reached_twice_is_walked_once():
    # Each role lists its parent twice: walking every path would build 2**30 rules.
    roles = '[roles.r0]\nweight = 0\npermissions = ["discord.debug"]\n'
    for i in range(1, 31):
        roles += f'[roles.r{i}]\nweight = {i}\nparents = ["r{i - 1}", "r{i - 1}"]\n'
    access = model(roles, ("1", "r30"))
    assert access.roles["r30"].rules == (Rule.parse("discord.debug"),)
    assert access.allows(member(1), P.DEBUG)


def test_access_stays_within_discord_limits_and_keeps_every_role():
    name = "a" * 300
    roles = f'[roles.{name}]\nweight = 1\npermissions = ["discord.*"]\n'
    bindings = [(str(10**18 + i), name) for i in range(40)]
    access = model(roles, *bindings)
    pages = access_pages(access, member(*(int(b[0]) for b in bindings)))
    assert len(pages) > 1
    first = pages[0].description
    assert first is not None and len(first) <= 4096
    # The role name is shortened, the Discord role and the rule are not.
    assert f"role {'a' * 39}… via <@&{bindings[0][0]}>: discord.*" in first
    shown = ""
    for page in pages:
        assert len(page) <= 6000
        value = page.fields[0].value
        assert value is not None and len(value) <= 1024
        shown += value + "\n"
    assert all(f"<@&{role_id}>" in shown for role_id, _ in bindings)
