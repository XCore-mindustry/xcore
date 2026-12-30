from __future__ import annotations

import asyncio
import logging
import time
from collections.abc import Iterable
from dataclasses import dataclass

from ..rpc.mindustry_rpc import MindustryRpcClient

logger = logging.getLogger(__name__)

# How long a server's map list is reused before it is asked again.
TTL_SECONDS = 60
LIST_TIMEOUT_MS = 3000


@dataclass(frozen=True, slots=True)
class Listing:
    """The maps of several servers; ``silent`` are the servers that gave no list."""

    maps: dict[str, list[dict[str, str]]]
    silent: tuple[str, ...] = ()


class MapCatalog:
    """The maps installed on each server, as last listed; kept for autocomplete and search."""

    def __init__(self, rpc: MindustryRpcClient) -> None:
        self._rpc = rpc
        self._lists: dict[str, tuple[float, list[dict[str, str]]]] = {}
        # A server is asked once at a time, however many keys are typed meanwhile.
        self._asking: dict[str, asyncio.Task[None]] = {}

    async def maps(
        self, server: str, *, patience: float | None = None
    ) -> list[dict[str, str]]:
        """The server's maps, listed again once the last list is a minute old.

        A server that does not answer, or not within ``patience`` seconds, gets its last
        list, or none.
        """
        return (await self.everywhere([server], patience=patience)).maps.get(server, [])

    async def everywhere(
        self, servers: Iterable[str], *, patience: float | None = None
    ) -> Listing:
        """The maps of all ``servers``, asked at the same time; see ``maps``."""
        names = list(servers)
        now = time.monotonic()
        asked = [
            self._ask(server)
            for server in names
            if server not in self._lists or now - self._lists[server][0] >= TTL_SECONDS
        ]
        if asked:
            # Unlike ``gather`` this leaves the questions running when it gives up: their
            # answers serve the next key typed.
            await asyncio.wait(asked, timeout=patience)
        return Listing(
            {name: self._lists[name][1] for name in names if name in self._lists},
            tuple(name for name in names if name not in self._lists),
        )

    def forget(self, server: str) -> None:
        """Drops the server's list, so the next read asks the server again."""
        self._lists.pop(server, None)
        # A list on its way may be from before the change.
        self._asking.pop(server, None)

    def _ask(self, server: str) -> asyncio.Task[None]:
        task = self._asking.get(server)
        if task is None:
            task = asyncio.create_task(self._list(server))
            self._asking[server] = task
        return task

    async def _list(self, server: str) -> None:
        this = asyncio.current_task()
        try:
            maps = await self._rpc.list_maps(server=server, timeout_ms=LIST_TIMEOUT_MS)
            if self._asking.get(server) is this:
                self._lists[server] = (time.monotonic(), maps)
        except TimeoutError:
            logger.info("%s did not list its maps in time", server)
        except Exception:  # one server's trouble must not hide the maps of the others
            logger.warning("Could not list the maps of %s", server, exc_info=True)
        finally:
            if self._asking.get(server) is this:
                del self._asking[server]
