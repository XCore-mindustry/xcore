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
        pages = access_pages(access, subject)
        if len(pages) == 1:
            await interaction.response.send_message(
                embed=pages[0],
                ephemeral=True,
                allowed_mentions=discord.AllowedMentions.none(),
            )
            return

        async def fetch_page(page: int) -> tuple[discord.Embed, bool]:
            return pages[page], page + 1 < len(pages)

        await send_paginated(
            interaction,
            fetch_page,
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


def access_pages(access, member: discord.abc.User) -> list[discord.Embed]:
    """One line per bot permission, granted or not and the rule that decided it, then
    the member's staff roles; more roles than fit in one field go on further pages."""
    # Discord allows 4096 characters of text and 1024 a field. Long role names from
    # permissions.toml are shortened; the Discord role and the rule are always shown.
    lines = [
        f"{'✅' if (d := access.decide(member, p)).granted else '❌'} `{p.value}`"
        f" — {DESCRIPTIONS[p]}\n-# {d.reason(name_limit=40)}"
        for p in Permission
    ]
    staff_roles = [
        f"<@&{role_id}> → {_cut(access.bindings[role_id], 40)}"
        f" (weight {access.role_weight(role_id)})"
        for role in getattr(member, "roles", ())
        if (role_id := role.id) in access.bindings
    ]
    chunks = _chunks(staff_roles, 1024) or [
        "None of the roles bound in permissions.toml"
    ]
    pages = []
    for number, chunk in enumerate(chunks, start=1):
        embed = discord.Embed(
            title=f"{member.display_name}: access in the bot",
            description="\n".join(lines) if number == 1 else None,
            color=discord.Color.blurple(),
        )
        embed.add_field(
            name="Staff roles" if number == 1 else "Staff roles (continued)",
            value=chunk,
            inline=False,
        )
        footer = "Roles and rules come from permissions.toml."
        if len(chunks) > 1:
            footer += f" Page {number}/{len(chunks)}"
        embed.set_footer(text=footer)
        pages.append(embed)
    return pages


def _cut(text: str, limit: int) -> str:
    return text if len(text) <= limit else text[: limit - 1] + "…"


def _chunks(lines: list[str], limit: int) -> list[str]:
    """The lines joined into as few texts of at most ``limit`` characters as they fit."""
    chunks: list[str] = []
    for line in lines:
        if chunks and len(chunks[-1]) + 1 + len(line) <= limit:
            chunks[-1] += "\n" + line
        else:
            chunks.append(line)
    return chunks
