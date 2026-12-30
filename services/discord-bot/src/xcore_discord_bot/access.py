"""Who may do what in the bot, read from the shared ``permissions.toml``.

The game and the bot read one file. A role lists game nodes (``xcore.*``) and bot
permissions (``discord.*``) side by side; a Discord role bound to it in ``discord.bindings``
gives both. The game ignores the ``discord.*`` rules and the bot ignores the game ones, so
neither half can grant the other.

Rules work as in the game: the most specific matching rule wins, and of two equally specific
rules from the roles a member holds, the denial. ``*`` covers the bot permissions too.

Two things differ from the game, because the bot acts from Discord, not on a server:

- the ``server`` of a binding is not looked at: it limits where the role works in the game,
  while its ``discord.*`` rules always work in Discord;
- a member with Discord's Administrator permission, or the guild owner, may do everything:
  they can change the guild's roles and channels anyway, so stopping them here protects
  nothing and only sends them to give themselves a role.
"""

from __future__ import annotations

import re
import tomllib
from collections.abc import Iterable, Mapping
from dataclasses import dataclass
from enum import StrEnum
from pathlib import Path

from .i18n import t


class Permission(StrEnum):
    """Every permission the bot checks. Grant them in ``permissions.toml``."""

    PLAYERS_PRIVATE_INFO = "discord.players.private-info"
    PLAYERS_MERGE = "discord.players.merge"
    MODERATION_AUDIT = "discord.moderation.audit"
    MODERATION_BAN = "discord.moderation.ban"
    MODERATION_UNBAN = "discord.moderation.unban"
    MODERATION_MUTE = "discord.moderation.mute"
    MODERATION_UNMUTE = "discord.moderation.unmute"
    MODERATION_WARN = "discord.moderation.warn"
    MODERATION_UNWARN = "discord.moderation.unwarn"
    MODERATION_ALTS = "discord.moderation.alts"
    CASES_REVIEW = "discord.cases.review"
    CASES_SENIOR = "discord.cases.senior"
    BADGES_MANAGE = "discord.badges.manage"
    MAPS_REVIEW = "discord.maps.review"
    SUBNETS_MANAGE = "discord.subnets.manage"
    SEASONS_MANAGE = "discord.seasons.manage"
    STAFF_MANAGE = "discord.staff.manage"
    STAFF_ACTIVITY = "discord.staff.activity"
    DEBUG = "discord.debug"


DESCRIPTIONS: Mapping[Permission, str] = {
    Permission.PLAYERS_PRIVATE_INFO: "/player, /search, other people's /stats, private profile fields",
    Permission.PLAYERS_MERGE: "/merge_player",
    Permission.MODERATION_AUDIT: "/bans, /audit and the history buttons under profiles and logs",
    Permission.MODERATION_BAN: "/ban, the ban buttons and changing how long a ban lasts",
    Permission.MODERATION_UNBAN: "/unban, /unban-ip, /pardon and the lift button of bans",
    Permission.MODERATION_MUTE: "/mute and changing how long a mute lasts",
    Permission.MODERATION_UNMUTE: "/unmute and the lift button of mutes",
    Permission.MODERATION_WARN: "/warn and /warns",
    Permission.MODERATION_UNWARN: "/unwarn",
    Permission.MODERATION_ALTS: "/alts and the linked accounts buttons",
    Permission.CASES_REVIEW: "take reports and appeals",
    Permission.CASES_SENIOR: "complaints, reopening cases, changing the subject, the cases panel",
    Permission.BADGES_MANAGE: "/badge and badge requests",
    Permission.MAPS_REVIEW: "/maps changes, map reviews, renders without the wait",
    Permission.SUBNETS_MANAGE: "/subnet",
    Permission.SEASONS_MANAGE: "/season extend, end-at, end-now and prize",
    Permission.STAFF_MANAGE: "/admin add|remove|sync, /reset-password, /staff access for others",
    Permission.STAFF_ACTIVITY: "/staff activity",
    Permission.DEBUG: "/test-error",
}

PREFIX = "discord."
ANY = "*"
_ROLE_NAME = re.compile(r"[a-z0-9][a-z0-9-]*")
_DISCORD_ID = re.compile(r"[0-9]{1,25}")
_ROOT_KEYS = {"schemaVersion", "roles", "discord"}
_ROLE_KEYS = {"weight", "parents", "permissions"}
_DISCORD_KEYS = {"guildId", "bindings"}
_BINDING_KEYS = {"roleId", "role", "server"}


class AccessConfigError(ValueError):
    """``permissions.toml`` cannot be used; the message says why."""


@dataclass(frozen=True)
class Rule:
    """``discord.moderation.ban``, ``discord.moderation.*``, ``*``, or one of them after ``-``."""

    pattern: str
    allow: bool

    @classmethod
    def parse(cls, text: str) -> Rule:
        normalized = text.strip().lower()
        allow = not normalized.startswith("-")
        rule = cls(normalized if allow else normalized[1:], allow)
        if not rule.is_wildcard:
            if rule.pattern not in Permission._value2member_map_:
                raise AccessConfigError(f"'{text}' is not a bot permission")
        elif rule.pattern != ANY and not any(rule.matches(p) for p in Permission):
            raise AccessConfigError(f"'{text}' matches no bot permission")
        return rule

    @property
    def is_wildcard(self) -> bool:
        return self.pattern == ANY or self.pattern.endswith(".*")

    def matches(self, permission: str) -> bool:
        if self.pattern == ANY:
            return True
        if self.pattern.endswith(".*"):
            return permission.startswith(self.pattern[:-1])
        return self.pattern == permission

    @property
    def specificity(self) -> int:
        """An exact permission beats every wildcard, a longer wildcard a shorter one."""
        if not self.is_wildcard:
            return 1_000
        return 0 if self.pattern == ANY else self.pattern.count(".")

    def __str__(self) -> str:
        return self.pattern if self.allow else f"-{self.pattern}"


@dataclass(frozen=True)
class Role:
    """A role of the file with its parents' rules folded in; only the rules the bot reads."""

    name: str
    weight: int
    rules: tuple[Rule, ...]


@dataclass(frozen=True)
class Decision:
    granted: bool
    # The rule that decided it and the bound role it came through; None when no role has
    # a rule for the permission or the member is a Discord Administrator.
    rule: Rule | None = None
    role: str = ""
    role_id: int = 0
    administrator: bool = False

    def reason(self, name_limit: int | None = None) -> str:
        """Why, for the person who asks: "role admin via <@&20>: discord.*".

        ``name_limit`` shortens a long role name; the Discord role and the rule stay whole.
        """
        if self.administrator:
            return "Discord Administrator"
        if self.rule is None:
            return "no role gives it"
        name = self.role
        if name_limit is not None and len(name) > name_limit:
            name = name[: name_limit - 1] + "…"
        return f"role {name} via <@&{self.role_id}>: {self.rule}"


@dataclass(frozen=True)
class AccessModel:
    guild_id: int
    roles: Mapping[str, Role]
    # Discord role id -> the name of the role it gives.
    bindings: Mapping[int, str]

    @property
    def bound_role_ids(self) -> frozenset[str]:
        """The Discord roles the game cares about, as the staff sync sends them."""
        return frozenset(str(role_id) for role_id in self.bindings)

    def decide(self, member: object, permission: Permission) -> Decision:
        if is_discord_administrator(member):
            return Decision(True, administrator=True)
        best: tuple[Rule, str, int] | None = None
        for role_id in member_role_ids(member):
            name = self.bindings.get(role_id)
            if name is None:
                continue
            for rule in self.roles[name].rules:
                if rule.matches(permission) and (best is None or _beats(rule, best[0])):
                    best = (rule, name, role_id)
        if best is None:
            return Decision(False)
        rule, name, role_id = best
        return Decision(rule.allow, rule, name, role_id)

    def allows(self, member: object, *permissions: Permission) -> bool:
        """Whether the member holds at least one of ``permissions``."""
        return any(self.decide(member, p).granted for p in permissions)

    def granting_role_ids(self, permission: Permission) -> tuple[int, ...]:
        """The Discord roles that give ``permission`` on their own, for denials and checks."""
        return tuple(
            role_id
            for role_id, name in self.bindings.items()
            if self.decide(_Holder((role_id,)), permission).granted
        )

    def weight(self, member: object) -> int:
        """The highest weight among the member's bound roles; 0 without any."""
        return max(
            (
                self.roles[self.bindings[role_id]].weight
                for role_id in member_role_ids(member)
                if role_id in self.bindings
            ),
            default=0,
        )

    def role_weight(self, role_id: int) -> int | None:
        """The weight of the role a Discord role gives; None for a role with no binding."""
        name = self.bindings.get(role_id)
        return None if name is None else self.roles[name].weight


def _beats(rule: Rule, best: Rule) -> bool:
    if rule.specificity != best.specificity:
        return rule.specificity > best.specificity
    return best.allow and not rule.allow


@dataclass(frozen=True)
class _Holder:
    """A member who holds only the given roles."""

    role_ids: tuple[int, ...]

    @property
    def roles(self) -> list[object]:
        return [_RoleRef(role_id) for role_id in self.role_ids]


@dataclass(frozen=True)
class _RoleRef:
    id: int


def member_role_ids(member: object) -> set[int]:
    return {
        role.id
        for role in getattr(member, "roles", None) or ()
        if isinstance(getattr(role, "id", None), int)
    }


def refusal(
    access: AccessModel,
    locale: str,
    *permissions: Permission,
    role_ids: Iterable[int] = (),
) -> str:
    """The reply to someone who holds none of ``permissions``: what is missing and which
    roles have it, so they know whom to ask. ``role_ids`` are roles that pass without a
    permission, such as an application position's own."""
    holders = dict.fromkeys(
        [r for p in permissions for r in access.granting_role_ids(p)] + list(role_ids)
    )
    key = (
        "command-missing-permission"
        if len(permissions) == 1
        else "command-missing-any-permission"
    )
    return t(
        locale,
        key if holders else key + "-nobody",
        permission=", ".join(p.value for p in permissions),
        roles=", ".join(f"<@&{role_id}>" for role_id in holders),
    )


def is_discord_administrator(member: object) -> bool:
    """A guild member with the Administrator permission, or the guild's owner."""
    permissions = getattr(member, "guild_permissions", None)
    if getattr(permissions, "administrator", False) is True:
        return True
    owner_id = getattr(getattr(member, "guild", None), "owner_id", None)
    return owner_id is not None and owner_id == getattr(member, "id", None)


def load(path: str, guild_id: int) -> AccessModel:
    if not path:
        raise AccessConfigError("PERMISSIONS_CONFIG_PATH is required")
    try:
        with Path(path).open("rb") as file:
            config = tomllib.load(file)
    except OSError as error:
        raise AccessConfigError(f"{path}: {error.strerror or error}") from None
    except tomllib.TOMLDecodeError as error:
        raise AccessConfigError(f"{path} is not valid TOML: {error}") from None
    return parse(config, guild_id)


def parse(config: Mapping[str, object], guild_id: int) -> AccessModel:
    """Checks the file as strictly as the game does: a half-read role would quietly give or
    take rights, so the bot does not start on anything unexpected."""
    _known_keys(config, _ROOT_KEYS, "permissions.toml")
    if config.get("schemaVersion") != 1:
        raise AccessConfigError("permissions.toml: schemaVersion must be 1")
    roles = _read_roles(_table(config.get("roles", {}), "roles"))

    discord = _table(config.get("discord", {}), "discord")
    _known_keys(discord, _DISCORD_KEYS, "discord")
    if guild_id <= 0 or str(discord.get("guildId", "")) != str(guild_id):
        raise AccessConfigError(
            "permissions.toml discord.guildId differs from DISCORD_GUILD_ID"
        )
    bindings: dict[int, str] = {}
    raw_bindings = discord.get("bindings", [])
    if not isinstance(raw_bindings, list):
        raise AccessConfigError("discord.bindings must be an array of tables")
    for item in raw_bindings:
        binding = _table(item, "discord binding")
        _known_keys(binding, _BINDING_KEYS, "discord binding")
        role_id = binding.get("roleId")
        if (
            not isinstance(role_id, str)
            or not _DISCORD_ID.fullmatch(role_id)
            or int(role_id) <= 0
        ):
            raise AccessConfigError(
                "discord.bindings roleId must be a positive snowflake string"
            )
        role = binding.get("role")
        if not isinstance(role, str) or role.strip() not in roles:
            raise AccessConfigError(f"discord binding {role_id}: unknown role '{role}'")
        if int(role_id) in bindings:
            raise AccessConfigError(f"discord binding {role_id} is listed twice")
        bindings[int(role_id)] = role.strip()
    return AccessModel(guild_id=guild_id, roles=roles, bindings=bindings)


def _read_roles(table: Mapping[str, object]) -> dict[str, Role]:
    raw: dict[str, tuple[int, list[str], list[Rule]]] = {}
    for name, value in table.items():
        where = f"role '{name}'"
        if not _ROLE_NAME.fullmatch(name):
            raise AccessConfigError(
                f"{where}: a role name is lowercase letters, digits and '-'"
            )
        body = _table(value, where)
        _known_keys(body, _ROLE_KEYS, where)
        weight = body.get("weight")
        if not isinstance(weight, int) or isinstance(weight, bool) or weight < 0:
            raise AccessConfigError(
                f"{where}: weight must be a whole number, 0 or more"
            )
        rules = [
            Rule.parse(text)
            for text in _strings(body.get("permissions"), f"{where}: permissions")
            if _for_bot(text)
        ]
        raw[name] = (weight, _strings(body.get("parents"), f"{where}: parents"), rules)
    for name, (_, parents, _) in raw.items():
        for parent in parents:
            if parent not in raw:
                raise AccessConfigError(f"role '{name}': unknown parent '{parent}'")
    return {
        name: Role(
            name, weight, tuple(dict.fromkeys(_expand(name, raw, (name,), set())))
        )
        for name, (weight, _, _) in raw.items()
    }


def _for_bot(text: str) -> bool:
    pattern = text.strip().lower().removeprefix("-")
    return pattern == ANY or pattern.startswith(PREFIX)


def _expand(
    name: str,
    raw: Mapping[str, tuple[int, list[str], list[Rule]]],
    path: tuple[str, ...],
    done: set[str],
) -> list[Rule]:
    """The role's own rules, then those of its ancestors, each ancestor once: a role
    reached twice, through a diamond or a repeated parent, is not walked again."""
    _, parents, rules = raw[name]
    result = list(rules)
    for parent in parents:
        if parent in path:
            cycle = " -> ".join((*path, parent))
            raise AccessConfigError(
                f"roles inherit from each other in a cycle: {cycle}"
            )
        if parent in done:
            continue
        done.add(parent)
        result += _expand(parent, raw, (*path, parent), done)
    return result


def _table(value: object, where: str) -> Mapping[str, object]:
    if not isinstance(value, dict):
        raise AccessConfigError(f"permissions.toml: {where} must be a table")
    return value


def _strings(value: object, where: str) -> list[str]:
    if value is None:
        return []
    if not isinstance(value, list) or not all(
        isinstance(item, str) and item.strip() for item in value
    ):
        raise AccessConfigError(f"{where} must be an array of strings")
    return [item.strip() for item in value]


def _known_keys(table: Mapping[str, object], known: Iterable[str], where: str) -> None:
    for key in table:
        if key not in known:
            raise AccessConfigError(f"{where}: unknown key '{key}'")
