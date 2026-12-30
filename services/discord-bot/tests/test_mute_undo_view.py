from __future__ import annotations

from dataclasses import dataclass, field
from datetime import UTC, datetime
from typing import Any
from unittest.mock import AsyncMock

import pytest
from backends import real_bot

from xcore_discord_bot.handlers_moderation import cmd_mute
from xcore_discord_bot.moderation_views import MuteUndoView


@dataclass
class _User:
    id: int
    display_name: str


@dataclass
class _Message:
    edits: list[dict[str, Any]] = field(default_factory=list)

    async def edit(self, *, content: str | None = None, view: Any = None) -> None:
        self.edits.append({"content": content, "view": view})


@dataclass
class _Response:
    sent: list[tuple[str, bool]] = field(default_factory=list)
    edited: list[dict[str, Any]] = field(default_factory=list)
    command_messages: list[dict[str, Any]] = field(default_factory=list)

    async def send_message(
        self,
        content: str,
        *,
        ephemeral: bool = False,
        view: Any = None,
    ) -> None:
        if view is None:
            self.sent.append((content, ephemeral))
            return
        self.command_messages.append(
            {"content": content, "ephemeral": ephemeral, "view": view}
        )

    async def edit_message(
        self, *, content: str | None = None, view: Any = None
    ) -> None:
        self.edited.append({"content": content, "view": view})


@dataclass
class _Interaction:
    id: int
    user: _User
    response: _Response = field(default_factory=_Response)
    _original_message: _Message = field(default_factory=_Message)

    async def original_response(self) -> _Message:
        return self._original_message


def _view(undone: bool = True) -> MuteUndoView:
    return MuteUndoView(
        requester_id=10, player_name="Vortex", undo=AsyncMock(return_value=undone)
    )


@pytest.mark.asyncio
async def test_mute_undo_view_blocks_other_users() -> None:
    interaction = _Interaction(id=1, user=_User(id=11, display_name="other"))

    assert await _view().interaction_check(interaction) is False

    assert interaction.response.sent == [
        ("Only the moderator who started this action can use these buttons.", True)
    ]


@pytest.mark.asyncio
async def test_mute_undo_view_timeout_hides_button() -> None:
    view = _view()
    message = _Message()
    view.message = message

    await view.on_timeout()

    assert message.edits == [{"content": None, "view": None}]


async def _muted():
    """A bot after ``/mute``, and the Undo view under the reply."""
    bot, db = await real_bot()
    await db["players"].insert_one(
        {"pid": 123, "uuid": "uuid-123", "nickname": "Vortex"}
    )
    interaction = _Interaction(id=99, user=_User(id=10, display_name="moderator"))
    await cmd_mute(bot, interaction, 123, "10m", "spam")
    (sent,) = interaction.response.command_messages
    assert sent["content"].startswith("Muted `Vortex` until")
    assert isinstance(sent["view"], MuteUndoView)
    assert sent["view"].message is interaction._original_message
    return bot, db, sent["view"]


async def _press_undo(view: MuteUndoView) -> str | None:
    interaction = _Interaction(id=97, user=_User(id=10, display_name="moderator"))
    await view.children[0].callback(interaction)
    (edit,) = interaction.response.edited
    assert edit["view"] is None
    return edit["content"]


@pytest.mark.asyncio
async def test_undo_lifts_the_mute_and_leaves_an_audit_record() -> None:
    _, db, view = await _muted()

    assert await _press_undo(view) == "Mute undone for Vortex."

    assert await db["mutes"].count_documents({}) == 0
    audit = await db["moderation_audit"].find({}).to_list()
    assert [row["action"] for row in audit] == ["MUTE", "UNMUTE"]
    assert audit[1]["actor"]["discord_id"] == "10"


@pytest.mark.asyncio
async def test_undo_leaves_a_mute_someone_gave_since() -> None:
    _, db, view = await _muted()
    newer = datetime(2030, 1, 1, tzinfo=UTC)
    await db["mutes"].update_one({}, {"$set": {"expire_date": newer}})

    text = await _press_undo(view)

    assert text is not None and "no longer in force" in text
    (mute,) = db["mutes"].docs
    assert mute["expire_date"] == newer
    assert await db["moderation_audit"].count_documents({"action": "UNMUTE"}) == 0
