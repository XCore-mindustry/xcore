from __future__ import annotations

from collections.abc import Iterable
from datetime import UTC, datetime
from typing import TYPE_CHECKING

import discord
from discord import Interaction, app_commands
from discord.ext import commands

from .. import staff_activity
from ..access import DESCRIPTIONS, Permission
from ..command_helpers import send_paginated
from .checks import denial, require

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot


class StaffCog(commands.Cog):
    staff_group = app_commands.Group(name="staff", description="Staff tools")

    def __init__(self, bot: XCoreDiscordBot) -> None:
        self.bot = bot

    def _roster(self) -> frozenset[str]:
        """Discord ids holding any role the game servers bind to a staff role."""
        settings = self.bot.settings
        role_ids = settings.access.bound_role_ids
        guild = self.bot.get_guild(settings.discord_guild_id)
        if guild is None:
            return frozenset()
        return frozenset(
            str(member.id)
            for role_id in role_ids
            if (role := guild.get_role(int(role_id))) is not None
            for member in role.members
            if not member.bot
        )

    def _names(self, ids: Iterable[str]) -> dict[str, str]:
        """Display names of the ids still in the guild, with markdown escaped."""
        guild = self.bot.get_guild(self.bot.settings.discord_guild_id)
        if guild is None:
            return {}
        return {
            i: discord.utils.escape_markdown(m.display_name)
            for i in ids
            if (m := guild.get_member(int(i))) is not None
        }

    @staff_group.command(
        name="access",
        description="What a member may do in the bot, and which role gives it",
    )
    @app_commands.describe(member="Someone else (needs discord.staff.manage)")
    async def cmd_access(
        self, interaction: Interaction, member: discord.Member | None = None
    ) -> None:
        access = self.bot.settings.access
        subject = member or interaction.user
        if subject.id != interaction.user.id and not access.allows(
            interaction.user, Permission.STAFF_MANAGE
        ):
            await interaction.response.send_message(
                denial(self.bot, interaction, Permission.STAFF_MANAGE), ephemeral=True
            )
            return
        await interaction.response.send_message(
            embed=access_embed(access, subject),
            ephemeral=True,
            allowed_mentions=discord.AllowedMentions.none(),
        )

    @staff_group.command(
        name="activity", description="What each staff member did in the last days"
    )
    @app_commands.describe(
        days="Days to look back, today included (1-90)",
        member="Show one staff member day by day",
    )
    @require(Permission.STAFF_ACTIVITY)
    async def cmd_activity(
        self,
        interaction: Interaction,
        days: app_commands.Range[int, 1, 90] = 14,
        member: discord.User | None = None,
    ) -> None:
        # Several aggregations over all-time audit and cases can pass Discord's 3 s limit.
        await interaction.response.defer(ephemeral=True, thinking=True)
        now = datetime.now(UTC)
        report = await staff_activity.load(
            self.bot.store.database, self._roster(), days, now
        )
        today = now.date()
        names = self._names(report.people)
        if member is None:
            title = f"Staff activity, last {days} days"
            lines = staff_activity.summary_lines(report, today, names)
        else:
            title = f"{member.display_name}, last {days} days"
            lines = staff_activity.member_lines(report, str(member.id), today, names)
        pages = staff_activity.pages(lines)

        async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
            embed = discord.Embed(
                title=title, description=pages[page], color=discord.Color.blurple()
            )
            embed.set_footer(
                text=f"{staff_activity.LEGEND} Page {page + 1}/{len(pages)}"
            )
            return embed, page + 1 < len(pages)

        await send_paginated(
            interaction,
            fetch_page,
            ephemeral=True,
            allowed_mentions=discord.AllowedMentions.none(),
            deferred=True,
        )


def access_embed(access, member: discord.abc.User) -> discord.Embed:
    """One line per bot permission: granted or not, and the rule that decided it."""
    staff_roles = [
        f"<@&{role_id}> → {_cut(access.bindings[role_id], 40)}"
        f" (weight {access.role_weight(role_id)})"
        for role in getattr(member, "roles", ())
        if (role_id := role.id) in access.bindings
    ]
    # Within Discord's limits (4096 for the text, 1024 a field) however long the role
    # names in permissions.toml are, and however many roles the member holds.
    lines = [
        f"{'✅' if (d := access.decide(member, p)).granted else '❌'} `{p.value}`"
        f" — {DESCRIPTIONS[p]}\n-# {_cut(d.reason, 100)}"
        for p in Permission
    ]
    embed = discord.Embed(
        title=f"{member.display_name}: access in the bot",
        description="\n".join(lines),
        color=discord.Color.blurple(),
    )
    embed.add_field(
        name="Staff roles",
        value=_first_lines(staff_roles, 1024)
        or "None of the roles bound in permissions.toml",
        inline=False,
    )
    embed.set_footer(text="Roles and rules come from permissions.toml.")
    return embed


def _cut(text: str, limit: int) -> str:
    return text if len(text) <= limit else text[: limit - 1] + "…"


def _first_lines(lines: list[str], limit: int) -> str:
    """As many lines as fit in ``limit``, and how many were left out."""
    for shown in range(len(lines), 0, -1):
        rest = len(lines) - shown
        text = "\n".join(lines[:shown]) + (f"\n… and {rest} more" if rest else "")
        if len(text) <= limit:
            return text
    return f"{len(lines)} roles" if lines else ""
