from __future__ import annotations

import asyncio
import logging
from typing import TYPE_CHECKING

import discord

from ..i18n import t
from ..presentation import build_servers_embed, sort_live_servers

if TYPE_CHECKING:
    from ..bot import XCoreDiscordBot

logger = logging.getLogger(__name__)

BOARD_UPDATE_INTERVAL_SECONDS = 60
BOARD_COLLECTION = "discord_servers_board"
BOARD_ID = "servers"
# Discord's limit of fields in an embed.
SERVERS_SHOWN = 25


class ServersBoardDaemon:
    """Keeps one message in ``DISCORD_SERVERS_BOARD_CHANNEL_ID`` showing the live servers."""

    def __init__(
        self, bot: XCoreDiscordBot, interval: float = BOARD_UPDATE_INTERVAL_SECONDS
    ) -> None:
        self._bot = bot
        self._interval = interval
        self._message: discord.Message | None = None
        self._task: asyncio.Task[None] | None = None

    def start(self) -> None:
        if not self._bot.settings.discord_servers_board_channel_id:
            return
        if self._task is None or self._task.done():
            self._task = asyncio.create_task(self._run_loop(), name="servers_board")

    def stop(self) -> None:
        if self._task and not self._task.done():
            self._task.cancel()

    def _embed(self) -> discord.Embed:
        locale = self._bot.settings.discord_servers_board_locale
        servers = sort_live_servers(
            self._bot.container.servers.get_all_servers(), "players"
        )
        embed = build_servers_embed(
            servers[:SERVERS_SHOWN], sort_mode="players", locale=locale
        )
        # The time shows that a board nobody updates any more is old.
        now = discord.utils.format_dt(discord.utils.utcnow(), "R")
        updated = t(locale, "servers-board-updated", when=now)
        embed.description = "\n".join(filter(None, (embed.description, updated)))
        return embed

    async def refresh(self) -> None:
        """Edits the board, or posts it when there is none in the channel."""
        embed = self._embed()
        if self._message is None:
            self._message = await self._stored_message()
        if self._message is not None:
            try:
                await self._message.edit(embed=embed)
                return
            except discord.NotFound:
                self._message = None
        channel_id = self._bot.settings.discord_servers_board_channel_id
        channel = await self._bot.resolve_channel(channel_id, context="servers board")
        if channel is None:
            return
        self._message = await channel.send(embed=embed)
        await self._bot.store.database[BOARD_COLLECTION].update_one(
            {"_id": BOARD_ID},
            {
                "$set": {
                    "channel_id": str(channel_id),
                    "message_id": str(self._message.id),
                }
            },
            upsert=True,
        )

    async def _stored_message(self) -> discord.Message | None:
        stored = await self._bot.store.database[BOARD_COLLECTION].find_one(
            {"_id": BOARD_ID}
        )
        if stored is None:
            return None
        channel = await self._bot.resolve_channel(
            int(stored["channel_id"]), context="servers board"
        )
        if channel is None:
            return None
        message_id = int(stored["message_id"])
        if stored["channel_id"] == str(
            self._bot.settings.discord_servers_board_channel_id
        ):
            try:
                return await channel.fetch_message(message_id)
            except discord.NotFound:
                return None
        # The board moved: the old one would stay on its last state for good. The bot may
        # have lost the old channel, and that must not keep the new one empty.
        try:
            await (await channel.fetch_message(message_id)).delete()
        except discord.HTTPException as error:
            logger.warning("The old servers board was not removed: %s", error)
        return None

    async def _run_loop(self) -> None:
        await self._bot.wait_until_ready()
        while not self._bot.is_closed():
            # Waits first: a bot that has just started knows no server yet.
            await asyncio.sleep(self._interval)
            try:
                await self.refresh()
            except asyncio.CancelledError:
                raise
            except Exception:  # a failed update must not stop the loop
                logger.exception("Failed to update the servers board")
