import asyncio
import time
from dataclasses import dataclass
from threading import Lock


@dataclass(frozen=True, slots=True)
class ServerInfo:
    name: str
    channel_id: int
    players: int
    max_players: int
    version: str
    host: str | None
    port: int | None
    last_seen_ts: float
    description: str | None = None
    map_name: str | None = None
    wave: int | None = None
    mode: str | None = None
    tps: int | None = None


class LiveServerRegistry:
    def __init__(self, timeout_sec: int = 90):
        self._servers: dict[str, ServerInfo] = {}
        # Also of servers that went away: their last lines may still wait to be posted.
        self._channels: dict[str, int] = {}
        self._started = time.monotonic()
        self._lock = Lock()
        self._timeout = timeout_sec

    def update_server(
        self,
        name: str,
        channel_id: int,
        players: int,
        max_players: int,
        version: str,
        host: str | None = None,
        port: int | None = None,
        description: str | None = None,
        map_name: str | None = None,
        wave: int | None = None,
        mode: str | None = None,
        tps: int | None = None,
    ) -> None:
        with self._lock:
            self._channels[name] = channel_id
            self._servers[name] = ServerInfo(
                name=name,
                channel_id=channel_id,
                players=players,
                max_players=max_players,
                version=version,
                host=host,
                port=port,
                last_seen_ts=time.time(),
                description=description,
                map_name=map_name,
                wave=wave,
                mode=mode,
                tps=tps,
            )

    def prune(self) -> None:
        now = time.time()
        with self._lock:
            stale = [
                name
                for name, srv in self._servers.items()
                if now - srv.last_seen_ts > self._timeout
            ]
            for name in stale:
                del self._servers[name]

    async def find_channel(self, name: str) -> int | None:
        """The channel of a server, also of one that stopped. A bot that has just started knows
        no server yet, so until all of them had time to report this waits for the server."""
        while (channel_id := self._channels.get(name)) is None:
            if time.monotonic() - self._started > self._timeout:
                return None
            await asyncio.sleep(0.5)
        return channel_id

    def get_server_for_channel(self, channel_id: int) -> str | None:
        self.prune()
        with self._lock:
            for srv in self._servers.values():
                if srv.channel_id == channel_id:
                    return srv.name
            return None

    def get_all_servers(self) -> list[ServerInfo]:
        self.prune()
        with self._lock:
            return list(self._servers.values())

    def names(self) -> list[str]:
        """The live servers' names, sorted."""
        return sorted(server.name for server in self.get_all_servers())
