from __future__ import annotations

from dataclasses import dataclass, field
from datetime import UTC, datetime
from types import SimpleNamespace
from typing import Any

import pytest
from backends import real_bot

from xcore_discord_bot.handlers_bans import cmd_bans


@dataclass
class _Response:
    sent: list[dict[str, Any]] = field(default_factory=list)

    async def send_message(
        self,
        content: str | None = None,
        *,
        embed: Any = None,
        view: Any = None,
        ephemeral: bool = False,
    ) -> None:
        self.sent.append(
            {
                "content": content,
                "embed": embed,
                "view": view,
                "ephemeral": ephemeral,
            }
        )


@dataclass
class _Interaction:
    user: Any = field(
        default_factory=lambda: SimpleNamespace(id=1, display_name="Admin")
    )
    response: _Response = field(default_factory=_Response)

    async def original_response(self):
        return None


@pytest.mark.asyncio
async def test_cmd_bans_renders_ban_record_rows() -> None:
    bot, db = await real_bot()
    for index, name in enumerate(("Target", "Someone")):
        await db["bans"].insert_one(
            {
                "_id": index,
                "ban_id": index + 1,
                "uuid": f"uuid-{index}",
                "pid": 42 + index,
                "name": name,
                "admin_name": "Admin",
                "admin_discord_id": "123456",
                "reason": "griefing",
                "expire_date": datetime(2026, 1, 2, tzinfo=UTC),
            }
        )
    interaction = _Interaction()

    await cmd_bans(bot, interaction, "tar")

    assert len(interaction.response.sent) == 1
    embed = interaction.response.sent[0]["embed"]
    assert embed is not None
    assert embed.title == "Bans"
    assert len(embed.fields) == 1
    assert embed.fields[0].name == "Target"
    assert "PID: `42`" in embed.fields[0].value
    assert "Admin: Admin (<@123456>)" in embed.fields[0].value
    assert "Reason: griefing" in embed.fields[0].value


@pytest.mark.asyncio
async def test_cmd_bans_calls_only_a_ban_without_an_expiry_permanent() -> None:
    bot, db = await real_bot()
    expiry = datetime(2026, 1, 2, tzinfo=UTC)
    rows = {
        "Forever": {"uuid": "uuid-1", "expire_date": None},
        "Missing": {"uuid": "uuid-2"},
        # A uuid that is not a string fails validation; the expiry must survive that.
        "Malformed": {"uuid": 3, "expire_date": expiry},
    }
    for index, (name, row) in enumerate(rows.items()):
        await db["bans"].insert_one({"_id": index, "name": name, **row})
    interaction = _Interaction()

    await cmd_bans(bot, interaction, None)

    fields = interaction.response.sent[0]["embed"].fields
    shown = {field.name: field.value.partition("Unban: ")[2] for field in fields}
    assert shown["Forever"] == shown["Missing"] == "Permanent"
    assert shown["Malformed"].startswith(f"<t:{int(expiry.timestamp())}:f>")
