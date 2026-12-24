"""Moving a closed account's warns to the surviving one, inside the merge's transaction."""

from __future__ import annotations

from typing import Any

from pymongo.asynchronous.client_session import AsyncClientSession
from pymongo.asynchronous.database import AsyncDatabase


async def merge_warns(
    db: AsyncDatabase[Any],
    session: AsyncClientSession,
    source_uuid: str,
    target_uuid: str,
    *,
    surviving_pid: int,
    target_name: str,
    target_pid_changes: bool,
) -> int:
    """How many warns moved. All of them do: a player can have many, so none stands in another's
    way. protocol/storage/merges/README.md defines the result."""
    moved = await db["warns"].update_many(
        {"uuid": source_uuid},
        {"$set": {"uuid": target_uuid, "pid": surviving_pid, "name": target_name}},
        session=session,
    )
    if target_pid_changes:
        await db["warns"].update_many(
            {"uuid": target_uuid}, {"$set": {"pid": surviving_pid}}, session=session
        )
    return moved.modified_count
