"""``/map`` without a server, ``/maps search|top|random|mine`` and the current map."""

from __future__ import annotations

import asyncio
from types import SimpleNamespace
from typing import Any, cast
from unittest.mock import AsyncMock

import pytest
from backends import GameServer, real_bot
from bot_fakes import make_settings
from ui_fakes import UiInteraction
from xcore_protocol.generated.maps import MapsListRequestV1, MapsListResponseV1

from xcore_discord_bot.cogs.autocomplete import (
    autocomplete_any_map,
    autocomplete_map_file,
)
from xcore_discord_bot.cogs.maps import MODE_CHOICES, ORDER_CHOICES, SIZE_CHOICES
from xcore_discord_bot.current_map import (
    CurrentMapMenu,
    CurrentMapView,
    open_current_map,
)
from xcore_discord_bot.handlers_map_search import (
    MODES,
    FoundMapsMenu,
    cmd_map,
    cmd_map_random,
    cmd_map_search,
    cmd_map_top,
    cmd_my_maps,
)
from xcore_discord_bot.map_search import (
    FoundMap,
    exactly,
    installed,
    made_by,
    matching,
    size_of,
    top,
)
from xcore_discord_bot.server_views import ServersView
from xcore_discord_bot.services import map_catalog
from xcore_discord_bot.services.map_catalog import Listing
from xcore_discord_bot.services.map_images import MapImages


def _item(name: str, author: str = "Alice", **facts: Any) -> dict[str, str]:
    item = {
        "name": name,
        "author": author,
        "file_name": facts.pop("file", f"{name.lower().replace(' ', '-')}.msav"),
        "game_mode": facts.pop("mode", "pvp"),
    }
    return item | {key: str(value) for key, value in facts.items()}


MAPS = {
    "mini-pvp": [
        _item(
            "[accent]Asteroid[] C-843",
            "andrpearl",
            file="asteroid.msav",
            like=12,
            reputation=12,
        ),
        _item("Arena", "Alice", like=3, dislike=1, reputation=2, width=100, height=90),
        _item("Big Arena", "Bob", dislike=4, reputation=-4, width=400, height=20),
    ],
    "hexed": [
        # the same map under another file name, with fewer votes
        _item("asteroid c-843", "Andrpearl", file="rock.msav", like=1, reputation=1),
        _item("Arena", "Carol", file="arena2.msav"),
    ],
    "survival": [_item("Glacier", "Alice", mode="survival", popularity=7.5)],
}


def _names(maps: list[FoundMap]) -> list[str]:
    return [found.item["file_name"] for found in maps]


def test_a_map_on_several_servers_is_found_once() -> None:
    found = installed(MAPS)

    assert len(found) == 5
    (asteroid,) = matching(found, "asteroid")
    assert asteroid.servers == ("hexed", "mini-pvp")
    # The file with the votes speaks for the map.
    assert asteroid.main.server == "mini-pvp"


def test_maps_without_an_author_are_not_taken_for_one_another() -> None:
    maps = {
        "a": [_item("Arena", "Unknown", file="one.msav")],
        "b": [_item("Arena", "", file="two.msav"), _item("Arena", "", file="one.msav")],
    }
    assert sorted(found.servers for found in installed(maps)) == [("a", "b"), ("b",)]


@pytest.mark.parametrize(
    ("query", "expected"),
    [
        # exact name, by rating, before a name that contains it
        ("arena", ["arena.msav", "arena2.msav", "big-arena.msav"]),
        ("ARENA.msav", ["arena.msav", "arena2.msav", "big-arena.msav"]),
        ("rock", ["asteroid.msav"]),
        ("aster 843", ["asteroid.msav"]),
        ("arena bob", ["big-arena.msav"]),
        ("alice", ["arena.msav", "glacier.msav"]),
        # a typo is forgiven only when nothing else fits
        ("glasier", ["glacier.msav"]),
        ("astroid", ["asteroid.msav"]),
        ("zzz", []),
        ("qwertyuiop", []),
        ("!!!", []),
    ],
)
def test_the_best_match_comes_first(query: str, expected: list[str]) -> None:
    assert _names(matching(installed(MAPS), query)) == expected


def test_without_a_query_every_map_is_listed_by_rating() -> None:
    names = _names(matching(installed(MAPS), " "))
    assert len(names) == 5
    assert names[0] == "asteroid.msav" and names[-1] == "big-arena.msav"


def test_exactly_prefers_the_file_name() -> None:
    maps = installed(
        {"a": [_item("Arena", file="x.msav"), _item("Other", file="arena.msav")]}
    )
    assert _names(exactly(maps, "Arena.msav")) == ["arena.msav"]
    assert _names(exactly(maps, "Other")) == ["arena.msav"]
    assert exactly(maps, "aren") == []


TWO_FILES = {
    "a": [
        _item("Arena", "Anna", file="arena-old.msav", like=9),
        _item("Arena", "Anna", file="arena-new.msav", like=1),
    ]
}


def test_the_file_asked_for_is_the_one_shown() -> None:
    (found,) = exactly(installed(TWO_FILES), "Arena-New.msav")
    assert found.main.file_name == "arena-new.msav" and found.likes == 1
    (by_name,) = exactly(installed(TWO_FILES), "arena")
    assert by_name.main.file_name == "arena-old.msav"


def test_filters() -> None:
    assert _names(installed(MAPS, mode="survival")) == ["glacier.msav"]
    assert _names(installed(MAPS, size="large")) == ["big-arena.msav"]
    # A map of unknown size has no size to fit.
    assert _names(installed(MAPS, size="small")) == ["arena.msav"]
    sides = {0: None, 150: "small", 151: "medium", 300: "medium", 301: "large"}
    for side, size in sides.items():
        assert size_of({"width": str(side), "height": "1"} if side else {}) == size


def test_top_orders() -> None:
    maps = installed(MAPS)
    assert _names(top(maps, "best"))[1:] == ["arena.msav"]
    assert _names(top(maps, "worst")) == ["big-arena.msav"]
    assert _names(top(maps, "popular")) == ["glacier.msav"]


def test_a_map_credited_to_someone_else_is_not_mine() -> None:
    maps = installed(
        {
            "a": [
                _item("Mine", "Nobody", creator_discord_id="77"),
                _item("Signed", "[red]Vortex"),
                _item("Theirs", "Vortex", creator_discord_id="5"),
                _item("Anonymous", "Unknown"),
            ]
        }
    )
    mine = made_by(maps, "77", ["Vortex", "", "Unknown"])
    assert _names(mine) == ["mine.msav", "signed.msav"]


def test_every_mode_in_the_menu_has_a_label() -> None:
    assert [choice.value for choice in MODE_CHOICES] == list(MODES)
    assert len(SIZE_CHOICES) == len(ORDER_CHOICES) == 3


# --- The commands --------------------------------------------------------------------


def _entry(name: str, author: str = "Alice", **facts: Any) -> dict[str, Any]:
    file = facts.pop("fileName", f"{name.lower()}.msav")
    return {"name": name, "author": author, "fileName": file, "gameMode": "pvp"} | facts


async def _bot(monkeypatch: pytest.MonkeyPatch, silent: tuple[str, ...] = ()):
    monkeypatch.setattr(map_catalog, "LIST_TIMEOUT_MS", 50)
    bot, db = await real_bot(settings=make_settings(rpc_timeout_ms=50))
    bot.container.map_images = MapImages()
    lists = {
        "mini-pvp": [
            _entry("Asteroid", "Andr", like=12, reputation=12),
            _entry("Arena", like=3, dislike=1, reputation=2),
        ],
        "hexed": [
            _entry("Asteroid", "Andr"),
            _entry("Dud", "Vortex", dislike=3, reputation=-3),
        ],
    }
    for name, maps in lists.items():
        game = GameServer(bot, name)

        def answer(payload: dict[str, Any], name: str = name, maps: Any = maps) -> Any:
            if name in silent:
                return None
            return {
                "messageType": MapsListResponseV1.MESSAGE_TYPE,
                "messageVersion": 1,
                "server": name,
                "maps": maps,
            }

        game.answers[MapsListRequestV1.MESSAGE_TYPE] = answer
    return bot, db


async def test_map_is_found_without_naming_the_server(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    interaction = UiInteraction(bot)

    await cmd_map(bot, interaction, "asteroid")

    (sent,) = interaction.followups
    fields = {field.name: field.value for field in sent.embed.fields}
    assert sent.embed.title == "Asteroid"
    assert sent.embed.footer.text == "Server: mini-pvp"
    assert fields["Also on"] == "hexed"


async def test_map_that_nobody_has(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    interaction = UiInteraction(bot, locale="ru")

    await cmd_map(bot, interaction, "qwertyuiop`@everyone")

    (sent,) = interaction.followups
    assert sent.content.startswith("Ни на одном сервере нет карты `qwertyuiop'")
    assert "искали на: hexed, mini-pvp" in sent.content


async def test_several_fitting_maps_are_offered_in_a_menu(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    interaction = UiInteraction(bot)

    await cmd_map(bot, interaction, "a")

    (sent,) = interaction.followups
    (menu,) = [item for item in sent.view.children if isinstance(item, FoundMapsMenu)]
    assert [option.label for option in menu.options] == ["Asteroid", "Arena"]
    assert menu.options[0].description == "Andr • hexed, mini-pvp"

    cast(Any, menu)._values = [menu.options[1].value]
    pick = UiInteraction(bot)
    await menu.callback(cast(Any, pick))
    assert pick.followups[0].embed.title == "Arena"
    assert pick.followups[0].ephemeral is True

    # The page was turned before the click arrived.
    menu.show(menu._shown[:1])
    late = UiInteraction(bot)
    await menu.callback(cast(Any, late))
    assert late.followups[0].content == "This map is no longer in the list."


async def test_search_tells_where_it_looked_and_who_was_silent(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch, silent=("hexed",))
    interaction = UiInteraction(bot)

    await cmd_map_search(bot, interaction, None, mode="pvp")

    (sent,) = interaction.followups
    assert sent.embed.title == "Maps on all servers · PvP"
    assert "**Asteroid** — by `Andr`\n  PvP · 👍 12 👎 0 · 🖥️ mini-pvp" in (
        sent.embed.description
    )
    assert sent.embed.footer.text == (
        "Page 1/1 • total: 2 • searched on: mini-pvp • no answer from: hexed"
    )


async def test_search_without_any_answer(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch, silent=("hexed", "mini-pvp"))
    interaction = UiInteraction(bot)
    await cmd_map_search(bot, interaction, "x")
    assert interaction.followups[0].content == (
        "No response from target server (timeout)."
    )


async def test_top_and_what_is_said_when_it_is_empty(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    best, worst, none = UiInteraction(bot), UiInteraction(bot), UiInteraction(bot)

    await cmd_map_top(bot, best, "best")
    await cmd_map_top(bot, worst, "worst")
    await cmd_map_top(bot, none, "worst", server="mini-pvp")

    lines = best.followups[0].embed.description.splitlines()
    assert lines[0].startswith("1. **Asteroid**")
    assert lines[2].startswith("2. **Arena**")
    assert "**Dud**" in worst.followups[0].embed.description
    assert none.followups[0].content.startswith("No map has more dislikes than likes.")


async def test_random_leaves_out_what_players_dislike(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    offered: list[list[str]] = []

    def choose(maps: list[FoundMap]) -> FoundMap:
        offered.append(sorted(_names(maps)))
        return maps[0]

    monkeypatch.setattr("random.choice", choose)
    await cmd_map_random(bot, UiInteraction(bot), mode="pvp")
    assert offered == [["arena.msav", "asteroid.msav"]]


async def test_my_maps_are_private_and_count_the_votes(monkeypatch) -> None:
    bot, db = await _bot(monkeypatch)
    await db["players"].insert_one(
        {
            "_id": 1,
            "pid": 1,
            "uuid": "u",
            "nickname": "[sky]Vortex",
            "discord_id": "77",
        }
    )
    author, other = UiInteraction(bot, user_id=77), UiInteraction(bot, user_id=78)

    await cmd_my_maps(bot, author)
    await cmd_my_maps(bot, other)

    (sent,) = author.followups
    assert sent.ephemeral is True
    assert sent.embed.description.startswith("All votes: 👍 0 👎 3\n\n• **Dud**")
    assert other.followups[0].ephemeral is True
    assert other.followups[0].content.startswith("None of your maps")


async def _playing(monkeypatch, map_name: str):
    bot, _ = await _bot(monkeypatch)
    bot.container.servers.update_server(
        "mini-pvp", 1, 0, 10, "v1", map_name=map_name, mode="pvp"
    )
    return bot


@pytest.mark.parametrize(
    ("map_name", "title", "text"),
    [
        ("[red]Arena", "Arena", None),
        ("Frozen Forest", None, "`mini-pvp` plays `Frozen Forest`, but"),
        ("-", None, "This server does not say"),
    ],
)
async def test_the_current_map(monkeypatch, map_name, title, text) -> None:
    bot = await _playing(monkeypatch, map_name)
    interaction = UiInteraction(bot)

    await open_current_map(bot, interaction, "mini-pvp")

    (sent,) = interaction.followups
    assert sent.ephemeral is True
    if title:
        assert sent.embed.title == title
    else:
        assert sent.content.startswith(text)


async def test_servers_offers_the_maps_played_now(monkeypatch) -> None:
    bot = await _playing(monkeypatch, "[red]Arena")
    menu = CurrentMapMenu(bot, "ru")
    view = ServersView(bot.container.servers, menu=menu)
    assert menu.disabled

    view.build_embed()

    # hexed does not say what it plays
    assert [(o.value, o.description) for o in menu.options] == [("mini-pvp", "Arena")]
    assert menu in view.children and not menu.disabled
    await view.on_timeout()
    assert menu.disabled

    idle = [
        info for info in bot.container.servers.get_all_servers() if not info.map_name
    ]
    assert CurrentMapView(bot, idle, "ru").children == []


# --- Autocomplete --------------------------------------------------------------------


def _typing(bot: Any, server: str | None = None) -> Any:
    return SimpleNamespace(client=bot, namespace=SimpleNamespace(server=server))


async def test_autocomplete_offers_each_map_once_across_servers(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)

    choices = await autocomplete_any_map(_typing(bot), "aster")
    assert [(c.name, c.value) for c in choices] == [
        ("Asteroid — Andr • hexed, mini-pvp", "asteroid.msav")
    ]
    here = await autocomplete_any_map(_typing(bot, "hexed"), "")
    assert [choice.value for choice in here] == ["asteroid.msav", "dud.msav"]


async def test_autocomplete_offers_the_file_that_is_typed(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    files = AsyncMock(return_value=Listing(TWO_FILES, ()))
    monkeypatch.setattr(bot.container.map_catalog, "everywhere", files)

    for typed, value in (("arena", "old"), ("arena-new", "new")):
        choices = await autocomplete_any_map(_typing(bot), typed)
        assert [choice.value for choice in choices] == [f"arena-{value}.msav"]


async def test_autocomplete_of_files_ranks_and_forgives(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    typing = _typing(bot, "mini-pvp")
    assert [c.value for c in await autocomplete_map_file(typing, "asteriod")] == [
        "asteroid.msav"
    ]
    assert [c.value for c in await autocomplete_map_file(typing, "arena.msav")] == [
        "arena.msav"
    ]


async def test_a_slow_server_does_not_hold_up_the_suggestions(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    catalog = bot.container.map_catalog
    asked: list[str] = []
    answer = asyncio.Event()

    async def list_maps(*, server: str, timeout_ms: int) -> list[dict[str, str]]:
        asked.append(server)
        if server == "hexed":
            await answer.wait()
        return MAPS[server]

    monkeypatch.setattr(catalog._rpc, "list_maps", list_maps)
    servers = ["hexed", "mini-pvp"]

    first = await catalog.everywhere(servers, patience=0.02)
    again = await catalog.everywhere(servers, patience=0.02)

    assert first.silent == again.silent == ("hexed",)
    # Typing on asks nobody twice, and the late answer is used.
    assert asked == servers
    answer.set()
    assert (await catalog.everywhere(servers)).silent == ()
    assert asked == servers


async def test_a_list_from_before_a_change_is_not_kept(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    catalog = bot.container.map_catalog
    answers = [asyncio.Event(), asyncio.Event()]
    lists = [[_item("Old")], [_item("New")]]
    calls = iter(range(2))

    async def list_maps(*, server: str, timeout_ms: int) -> list[dict[str, str]]:
        call = next(calls)
        await answers[call].wait()
        return lists[call]

    monkeypatch.setattr(catalog._rpc, "list_maps", list_maps)
    assert await catalog.maps("hexed", patience=0.01) == []
    catalog.forget("hexed")  # the map was replaced meanwhile
    answers[0].set()
    assert await catalog.maps("hexed", patience=0.01) == []
    answers[1].set()
    assert await catalog.maps("hexed") == lists[1]


async def test_one_broken_server_does_not_hide_the_others(monkeypatch) -> None:
    bot, _ = await _bot(monkeypatch)
    catalog = bot.container.map_catalog

    async def list_maps(*, server: str, timeout_ms: int) -> list[dict[str, str]]:
        if server == "hexed":
            raise RuntimeError("bad answer")
        return MAPS[server]

    monkeypatch.setattr(catalog._rpc, "list_maps", list_maps)
    listing = await catalog.everywhere(["hexed", "mini-pvp"])
    assert list(listing.maps) == ["mini-pvp"] and listing.silent == ("hexed",)
