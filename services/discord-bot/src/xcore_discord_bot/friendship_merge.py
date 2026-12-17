"""What an account merge does to the friendships collection.

The plugin's ``FriendshipMerge`` makes the same decisions; protocol/storage/merges holds the cases
both must pass. The source's documents all go. Each one that is not with the target moves to the
target, unless the target already has a document with that player: a friendship then wins over a
request, and otherwise the target's own document stays. Lapsed requests do not move.
"""

from __future__ import annotations

from datetime import UTC, datetime
from typing import Any

from pymongo.asynchronous.client_session import AsyncClientSession
from pymongo.asynchronous.database import AsyncDatabase

COLLECTION = "friendships"


def pair_id(one: str, other: str) -> tuple[str, str, str]:
    """The pair's players in order, and its document id."""
    low, high = sorted((one, other))
    return low, high, f"{low}|{high}"


def _other(doc: dict[str, Any], uuid: str) -> str:
    return str(doc["b"] if doc["a"] == uuid else doc["a"])


def _expired(doc: dict[str, Any], now: datetime) -> bool:
    expires = doc.get("expires_at")
    if doc.get("status") != "pending" or not isinstance(expires, datetime):
        return False
    if expires.tzinfo is None:
        expires = expires.replace(tzinfo=UTC)
    return expires <= now


async def merge_friendships(
    db: AsyncDatabase,
    session: AsyncClientSession,
    source_uuid: str,
    target_uuid: str,
) -> int:
    """Moves the source's friendships to the target. Returns how many documents changed."""
    now = datetime.now(UTC)
    collection = db[COLLECTION]

    async def owned_by(uuid: str) -> list[dict[str, Any]]:
        cursor = collection.find({"$or": [{"a": uuid}, {"b": uuid}]}, session=session)
        return [doc async for doc in cursor]

    source_docs = await owned_by(source_uuid)
    target_by_other = {
        _other(doc, target_uuid): doc
        for doc in await owned_by(target_uuid)
        if not _expired(doc, now)
    }

    deletes: list[str] = []
    writes: list[dict[str, Any]] = []
    for doc in source_docs:
        deletes.append(doc["_id"])
        other = _other(doc, source_uuid)
        if other == target_uuid or _expired(doc, now):
            continue
        low, high, new_id = pair_id(target_uuid, other)
        moved = {
            key: value for key, value in doc.items() if key not in ("_id", "a", "b")
        }
        moved.update({"_id": new_id, "a": low, "b": high})
        if moved.get("requested_by") == source_uuid:
            moved["requested_by"] = target_uuid
        existing = target_by_other.get(other)
        if existing is None or (
            existing.get("status") != "accepted" and moved.get("status") == "accepted"
        ):
            writes.append(moved)
            target_by_other[other] = moved

    if deletes:
        await collection.delete_many({"_id": {"$in": deletes}}, session=session)
    for moved in writes:
        await collection.replace_one(
            {"_id": moved["_id"]}, moved, upsert=True, session=session
        )
    return len(deletes) + len(writes)
