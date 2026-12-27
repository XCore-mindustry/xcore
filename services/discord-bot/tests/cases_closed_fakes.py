"""discord.py's thread cache and Discord's thread lists over the case fakes."""

from __future__ import annotations


class Requests:
    """What the case threads cost, with discord.py's cache: it holds open threads only."""

    def __init__(self, bot):
        self.bot = bot
        self.fetched: list[int] = []
        self.pages: list[int] = []
        self.listing_error: Exception | None = None
        self.fetch_errors: dict[int, Exception] = {}
        self._fetch = bot.fetch_channel
        bot.get_channel = self.cached
        bot.fetch_channel = self.fetch
        for channel in list(bot.channels.values()):
            self.watch(channel)

    def watch(self, channel):
        channel.archived_threads = lambda **kwargs: self.archived(channel, **kwargs)

    def cached(self, id):
        channel = self.bot.channels.get(id)
        return None if getattr(channel, "archived", False) else channel

    async def fetch(self, id):
        self.fetched.append(id)
        if id in self.fetch_errors:
            raise self.fetch_errors[id]
        return await self._fetch(id)

    async def archived(self, channel, *, private=False, limit=None):
        threads = [t for t in channel.all_threads if t.archived]
        threads.sort(key=lambda thread: thread.archive_timestamp, reverse=True)
        for start in range(0, max(len(threads), 1), 100):
            self.pages.append(channel.id)
            if self.listing_error:
                raise self.listing_error
            for thread in threads[start : start + 100]:
                yield thread

    def clear(self):
        self.fetched.clear()
        self.pages.clear()
        self.bot.calls.clear()
