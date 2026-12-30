"""Finding maps on all servers at once. Nothing here talks to Discord or a server.

Servers share maps, so what is found is grouped: the same map on three servers is one
``FoundMap`` with three places.
"""

from __future__ import annotations

import re
from collections.abc import Callable, Iterable, Mapping
from dataclasses import dataclass
from difflib import SequenceMatcher
from typing import Literal

from .map_list import map_float, map_int
from .map_targets import title_key
from .utils.game_text import plain

Size = Literal["small", "medium", "large"]
Order = Literal["best", "popular", "worst"]

# The longer side of the map, in tiles.
SMALL_SIDE = 150
MEDIUM_SIDE = 300
# How alike a mistyped word has to be, and how long, to be taken for a typo.
TYPO_RATIO = 0.75
TYPO_LENGTH = 4


@dataclass(frozen=True, slots=True)
class Place:
    """A map file on one server."""

    server: str
    item: dict[str, str]

    @property
    def file_name(self) -> str:
        return str(self.item.get("file_name", "")).strip()


@dataclass(frozen=True, slots=True)
class FoundMap:
    """One map and everywhere it is installed, the file with the most votes first."""

    places: tuple[Place, ...]

    @property
    def main(self) -> Place:
        return self.places[0]

    def showing(self, fits: Callable[[str], bool]) -> FoundMap | None:
        """The same map with the file whose name ``fits`` first; ``None`` without one."""
        fitting = [place for place in self.places if fits(place.file_name.casefold())]
        if not fitting:
            return None
        others = [place for place in self.places if place not in fitting]
        return FoundMap((*fitting, *others))

    @property
    def item(self) -> dict[str, str]:
        return self.main.item

    @property
    def servers(self) -> tuple[str, ...]:
        return tuple(sorted({place.server for place in self.places}))

    @property
    def modes(self) -> tuple[str, ...]:
        modes = {mode_of(place.item) for place in self.places}
        return tuple(sorted(mode for mode in modes if mode))

    @property
    def likes(self) -> int:
        return map_int(self.item, "like", 0)

    @property
    def dislikes(self) -> int:
        return map_int(self.item, "dislike", 0)

    @property
    def reputation(self) -> int:
        return map_int(self.item, "reputation", 0)

    @property
    def popularity(self) -> float:
        # Counted per mode, unlike the votes.
        return max(map_float(place.item, "popularity", 0.0) for place in self.places)


def mode_of(item: Mapping[str, str]) -> str:
    return str(item.get("game_mode", "")).strip().lower()


def size_of(item: dict[str, str]) -> Size | None:
    side = max(map_int(item, "width", 0), map_int(item, "height", 0))
    if side <= 0:
        return None
    if side <= SMALL_SIDE:
        return "small"
    return "medium" if side <= MEDIUM_SIDE else "large"


def installed(
    maps: Mapping[str, list[dict[str, str]]],
    *,
    mode: str | None = None,
    size: str | None = None,
) -> list[FoundMap]:
    """The maps of every server that fit the filters, each map once."""
    groups: dict[tuple[str, ...], list[Place]] = {}
    for server, items in maps.items():
        for item in items:
            if (mode and mode_of(item) != mode) or (size and size_of(item) != size):
                continue
            groups.setdefault(_same_map(item), []).append(Place(server, item))
    return [
        FoundMap(tuple(sorted(places, key=_votes, reverse=True)))
        for places in groups.values()
    ]


def _same_map(item: dict[str, str]) -> tuple[str, ...]:
    file_name = str(item.get("file_name", "")).casefold()
    title = title_key(item.get("name"), item.get("author"))
    # "Arena" by nobody is not enough to call two files one map.
    if title is None or not title[1]:
        return (*(title or ()), file_name, "file")
    return title


def _votes(place: Place) -> int:
    return map_int(place.item, "like", 0) + map_int(place.item, "dislike", 0)


def words(text: object) -> str:
    """Text to compare: no colours, case or punctuation between words."""
    return " ".join(re.split(r"[\W_]+", plain(text).casefold())).strip()


def _stem(file_name: str) -> str:
    return words(re.sub(r"\.msav\s*$", "", file_name, flags=re.IGNORECASE))


def rank(item: Mapping[str, str], query: str) -> int | None:
    """How well the map answers ``query`` (from ``_stem``), 0 is best; ``None``: it does not."""
    name = words(item.get("name"))
    file = _stem(str(item.get("file_name", "")))
    author = words(item.get("author"))
    creator = words(f"{item.get('creator_name', '')} {item.get('creator_handle', '')}")
    authors = f" {author} {creator}"
    checks = (
        query in (name, file),
        name.startswith(query) or file.startswith(query),
        f" {query}" in name or f" {query}" in file,
        f" {query}" in authors,
        query in name or query in file,
        query in authors,
        all(word in f"{name} {file}{authors}" for word in query.split()),
    )
    return next((place for place, fits in enumerate(checks) if fits), None)


def _alike(item: Mapping[str, str], query: str) -> float:
    """How alike the query and the map's name or author are, for a mistyped query."""
    name, author = words(item.get("name")), words(item.get("author"))
    best = 0.0
    for candidate in {name, author, *name.split(), *author.split()}:
        matcher = SequenceMatcher(None, query, candidate)
        if matcher.real_quick_ratio() > best and matcher.quick_ratio() > best:
            best = max(best, matcher.ratio())
    return best


def _by_rating(found: FoundMap) -> tuple[int, int, str]:
    return -found.reputation, -found.likes, words(found.item.get("name"))


def matching(maps: Iterable[FoundMap], query: str) -> list[FoundMap]:
    """The maps that answer ``query``, the best match first, equal ones by rating.

    Only when nothing does, the maps whose name or author looks like it mistyped.
    """
    asked = _stem(query)
    maps = sorted(maps, key=_by_rating)
    if not asked:
        # Only signs typed: that is a question no map answers.
        return [] if query.strip() else maps
    ranked = []
    for found in maps:
        ranks = [rank(place.item, asked) for place in found.places]
        fitting = [value for value in ranks if value is not None]
        if fitting:
            ranked.append((min(fitting), found))
    if ranked:
        return [found for _, found in sorted(ranked, key=lambda pair: pair[0])]
    if len(asked) < TYPO_LENGTH:
        return []
    alike = [(_alike(found.item, asked), found) for found in maps]
    alike = [pair for pair in alike if pair[0] >= TYPO_RATIO]
    return [found for _, found in sorted(alike, key=lambda pair: -pair[0])]


def exactly(maps: Iterable[FoundMap], name: str) -> list[FoundMap]:
    """The maps with this file name, else the ones named so."""
    file_name, asked = name.strip().casefold(), _stem(name)
    maps = list(maps)
    # Another file of the same map may have more votes; the card is of the one asked for.
    by_file = [found.showing(lambda file: file == file_name) for found in maps]
    return [found for found in by_file if found is not None] or [
        found for found in maps if asked and rank(found.item, asked) == 0
    ]


def top(maps: Iterable[FoundMap], order: str) -> list[FoundMap]:
    """The maps by rating; ``worst`` keeps only those with more dislikes than likes."""
    if order == "worst":
        return sorted(
            (found for found in maps if found.dislikes > found.likes),
            key=lambda found: (found.reputation, -found.dislikes, _by_rating(found)),
        )
    if order == "popular":
        return sorted(
            (found for found in maps if found.popularity > 0),
            key=lambda found: (-found.popularity, _by_rating(found)),
        )
    return sorted(
        (found for found in maps if found.likes > found.dislikes), key=_by_rating
    )


def made_by(
    maps: Iterable[FoundMap], discord_id: str, nicknames: Iterable[str]
) -> list[FoundMap]:
    """The maps of a Discord user: credited to them, or signed with one of ``nicknames``.

    A map credited to somebody else is not theirs, whatever name is in the file.
    """
    names = {words(name) for name in nicknames} - {"", "unknown"}

    def theirs(place: Place) -> bool:
        creator = place.item.get("creator_discord_id")
        if creator:
            return creator == discord_id
        return words(place.item.get("author")) in names

    return sorted(
        (found for found in maps if any(map(theirs, found.places))), key=_by_rating
    )
