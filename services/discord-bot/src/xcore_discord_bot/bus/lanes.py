"""One lane per game server, for a stream whose entries wait on Discord.

A Discord channel takes only a few messages every few seconds, and ``channel.send`` waits
for its turn. Handled one entry at a time, one busy server holds up every other server.
In lanes each server's entries are still handled in order and one at a time, but next to
the other servers' entries.
"""

from __future__ import annotations

import asyncio
import heapq
import logging
from collections.abc import Awaitable, Callable
from functools import partial
from types import TracebackType
from typing import Any, Self

logger = logging.getLogger(__name__)

# Entries read from Redis and not finished yet, over all lanes. At this many the reader
# stops; the rest waits in the stream.
MAX_HELD = 5_000
RETRY_SEC = 2.0

# (place in the stream, message id, what processes the entry)
_Entry = tuple[tuple[int, int], str, Callable[[], Awaitable[None]]]


class ServerLanes:
    """Holds the entries of one consumer group between its reader and their callback.

    Enter it around the loop that restarts the reader: the lanes outlive a lost Redis
    connection, so a line Discord took just before is acknowledged later, not sent again.
    A held entry stays pending in Redis until ``process`` acknowledges it.
    """

    def __init__(self) -> None:
        self._tasks = asyncio.TaskGroup()
        # A server is in here for as long as its lane's task runs.
        self._lanes: dict[str, list[_Entry]] = {}
        self._held: set[str] = set()
        self._room = asyncio.Semaphore(MAX_HELD)
        # Ids whose callback finished, oldest first: a second copy is only acknowledged.
        self._delivered: dict[str, None] = {}

    async def __aenter__(self) -> Self:
        await self._tasks.__aenter__()
        return self

    async def __aexit__(
        self,
        kind: type[BaseException] | None,
        error: BaseException | None,
        trace: TracebackType | None,
    ) -> None:
        await self._tasks.__aexit__(kind, error, trace)

    async def put(
        self,
        process: Callable[..., Awaitable[None]],
        *,
        message_id: Any,
        fields: dict[str, Any],
        callback: Callable[[Any], Awaitable[None]],
        **options: Any,
    ) -> None:
        """Queue one stream entry for ``process``. Waits while too many are held."""
        key = str(message_id)
        if key in self._held:
            return  # The reclaim came across an entry that still waits here.
        await self._room.acquire()
        self._held.add(key)
        entry: _Entry = (
            _stream_position(key),
            key,
            partial(
                process,
                message_id=message_id,
                fields=fields,
                callback=partial(self._deliver_once, key, callback),
                **options,
            ),
        )
        # An entry without a server shares the lane "", so it is still in order.
        server = str(fields.get("server", ""))
        if server in self._lanes:
            # By place in the stream: a retried entry goes ahead of newer waiting ones.
            heapq.heappush(self._lanes[server], entry)
        else:
            self._lanes[server] = [entry]
            self._tasks.create_task(self._run(server))

    async def _run(self, server: str) -> None:
        lane = self._lanes[server]
        while lane:
            entry = heapq.heappop(lane)
            _, key, process = entry
            try:
                await process()
            except Exception as error:  # noqa: BLE001 -- Redis is away; the entry is kept
                logger.warning("Lane of server %s: %s; retrying %s", server, error, key)
                heapq.heappush(lane, entry)
                await asyncio.sleep(RETRY_SEC)
                continue
            self._held.discard(key)
            self._room.release()
        del self._lanes[server]

    async def _deliver_once(
        self, key: str, callback: Callable[[Any], Awaitable[None]], event: Any
    ) -> None:
        if key in self._delivered:
            return
        await callback(event)
        self._delivered[key] = None
        if len(self._delivered) > MAX_HELD:
            del self._delivered[next(iter(self._delivered))]


def _stream_position(message_id: str) -> tuple[int, int]:
    milliseconds, _, sequence = message_id.partition("-")
    return int(milliseconds), int(sequence)
