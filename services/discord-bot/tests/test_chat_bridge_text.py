from types import SimpleNamespace
from typing import Any, cast

import pytest

from xcore_discord_bot.chat_bridge import game_text


def _message(clean: str, *, files: tuple = (), stickers: tuple = ()) -> Any:
    return cast(
        Any,
        SimpleNamespace(
            clean_content=clean,
            attachments=[
                SimpleNamespace(content_type=kind, filename=name)
                for kind, name in files
            ],
            stickers=[SimpleNamespace(name=name) for name in stickers],
        ),
    )


@pytest.mark.parametrize(
    ("message", "expected"),
    [
        # discord.py turns the ids of mentions into names in ``clean_content``
        (_message("@Ann hi"), "@Ann hi"),
        (_message("nice <:pog:123> <a:dance:4>"), "nice :pog: :dance:"),
        (_message("at <t:0:R>"), "at 1970-01-01 00:00 UTC"),
        (_message("<t:9999999999999>"), "<t:9999999999999>"),
        (_message("", files=(("image/png", "a.png"),)), "[image]"),
        (
            _message("look", files=(("video/mp4", "a.mp4"), (None, "arena.msav"))),
            "look [video] [arena.msav]",
        ),
        (_message("", stickers=("Wave",)), "[sticker: Wave]"),
        (_message("  "), ""),
    ],
)
def test_the_game_reads_names_not_ids(message: Any, expected: str) -> None:
    assert game_text(message) == expected
