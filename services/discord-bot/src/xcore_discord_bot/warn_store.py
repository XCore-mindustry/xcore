"""Active warns, read from the ``warns`` collection. Only the game servers write it."""

from __future__ import annotations

from datetime import UTC, datetime

from pymongo import ASCENDING

from .dto import WarnRecord
from .mongo_store import MongoStore
from .store_mappers import warn_record_from_doc


class WarnStore:
    def __init__(self, store: MongoStore) -> None:
        self._store = store

    async def active(self, uuid: str) -> list[WarnRecord]:
        """The player's warns that still count, oldest first.

        MongoDB deletes a warn only some time after it expires, so the date is compared here.
        """
        cursor = (
            self._store.database["warns"]
            .find({"uuid": uuid, "expire_date": {"$gt": datetime.now(UTC)}})
            .sort("warn_id", ASCENDING)
        )
        return [warn_record_from_doc(row) async for row in cursor]
