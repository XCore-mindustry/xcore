"""A Discord interaction that remembers every answer, for commands and buttons."""

from __future__ import annotations

from dataclasses import dataclass, field
from types import SimpleNamespace
from typing import Any

ADMIN_ROLE = 5  # tests/permissions.toml


@dataclass
class Sent:
    """One message or edit: what it says and where."""

    content: str | None = None
    embed: Any = None
    view: Any = None
    ephemeral: bool = False
    allowed_mentions: Any = None


@dataclass
class UiMessage:
    embeds: list[Any] = field(default_factory=list)
    edits: list[dict[str, Any]] = field(default_factory=list)

    async def edit(self, **changes: Any) -> None:
        self.edits.append(changes)


class UiResponse:
    def __init__(self) -> None:
        self.sent: list[Sent] = []
        self.edits: list[Sent] = []
        self.modals: list[Any] = []
        self.deferred = False

    def is_done(self) -> bool:
        return self.deferred or bool(self.sent or self.edits or self.modals)

    def _first(self) -> None:
        assert not self.is_done(), "Discord takes one response to an interaction"

    async def send_message(self, content: str | None = None, **kwargs: Any) -> None:
        self._first()
        self.sent.append(Sent(content, **kwargs))

    async def edit_message(self, **kwargs: Any) -> None:
        self._first()
        self.edits.append(Sent(**kwargs))

    async def send_modal(self, modal: Any) -> None:
        self._first()
        self.modals.append(modal)

    async def defer(self, *, ephemeral: bool = False, thinking: bool = False) -> None:
        self._first()
        self.deferred = True


class UiInteraction:
    """By default an administrator of ``tests/permissions.toml`` presses."""

    _ids = iter(range(10_000, 1_000_000))

    def __init__(
        self,
        bot: Any,
        *,
        user_id: int = 9,
        name: str = "Moderator",
        roles: tuple[int, ...] = (ADMIN_ROLE,),
        locale: str | None = None,
        message: Any = None,
    ) -> None:
        self.id = next(self._ids)
        self.client = bot
        self.user = SimpleNamespace(
            id=user_id,
            display_name=name,
            roles=[SimpleNamespace(id=role) for role in roles],
        )
        self.locale = locale
        self.message = message
        self.guild = None
        self.response = UiResponse()
        self.original = UiMessage()
        self.followups: list[Sent] = []
        self.followup = SimpleNamespace(send=self._follow_up)

    async def _follow_up(
        self, content: str | None = None, *, wait: bool = False, **kwargs: Any
    ) -> UiMessage:
        self.followups.append(Sent(content, **kwargs))
        return self.original

    async def original_response(self) -> UiMessage:
        return self.original

    async def edit_original_response(self, **kwargs: Any) -> UiMessage:
        self.original.edits.append(kwargs)
        return self.original


def button(view: Any, label: str) -> Any:
    (found,) = [item for item in view.children if getattr(item, "label", "") == label]
    return found
