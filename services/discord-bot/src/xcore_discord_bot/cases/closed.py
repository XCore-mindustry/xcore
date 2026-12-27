"""Which finished cases need the repair task again (design spec 8.8).

A finished case keeps its private threads, and three things can still go wrong with them: a
thread is deleted or reopened, the assignee loses the role that lets them read it, or somebody
adds the subject of a complaint back. The task looks at every finished case on each pass, so
this check asks about many cases at once: one query for the cases, one member lookup for each
assignee and Discord's list of archived threads, 100 to a request. It changes nothing itself.
A case that is not exactly as its close left it goes through ``finish_close``, which reads the
case again under its lock and decides.
"""

from __future__ import annotations

import logging
from collections.abc import AsyncIterator, Awaitable, Callable
from typing import Any

import discord
from aiohttp import ClientError

from .access import check_access
from .model import AccessDenied, Case, CaseKind

logger = logging.getLogger(__name__)
LIST_PAGE = 100
# Discord does not answer. If that is not about one list alone, the check ends.
OUTAGE = (discord.DiscordServerError, ClientError, OSError)


class _Assignees:
    """Whether an assignee may still read a case, with one lookup per person and pass."""

    def __init__(self, service) -> None:
        self._service = service
        self._members: dict[str, Any] = {}
        self._linked: dict[str, Any] = {}

    async def _member(self, discord_id: str) -> Any:
        service = self._service
        guild = service.bot.get_guild(service.settings.discord_guild_id)
        if guild is None:
            raise RuntimeError("Case guild is unavailable for membership authorization")
        try:
            return guild.get_member(int(discord_id)) or await guild.fetch_member(
                int(discord_id)
            )
        except discord.NotFound:
            return None

    async def may_read(self, case: Case, discord_id: str) -> bool:
        member = await _once(
            self._members, discord_id, lambda: self._member(discord_id)
        )
        if member is None:
            return False
        linked: tuple[str, ...] = ()
        if case.kind == CaseKind.REPORT:  # As in CaseService.authorize
            linked = await _once(
                self._linked, discord_id, lambda: self._service.linked_uuids(member)
            )
        try:
            check_access(
                self._service.settings, member, case, "take", linked_uuids=linked
            )
        except AccessDenied:
            return False
        return True


async def _once(
    known: dict[str, Any], key: str, look_up: Callable[[], Awaitable[Any]]
) -> Any:
    """The answer to a lookup made once, or the error it failed with."""
    if key not in known:
        try:
            known[key] = await look_up()
        except Exception as error:  # noqa: BLE001 -- raised below, for each case of this person
            known[key] = error
    if isinstance(known[key], Exception):
        raise known[key]
    return known[key]


async def _invitations_current(case: Case, assignees: _Assignees) -> bool:
    """Whether every thread holds its owner and the current assignee, as
    ``CaseThreads.reconcile_memberships`` would leave it."""
    staff = (case.assignee or {}).get("discord_id")
    if staff and not await assignees.may_read(case, staff):
        staff = None
    rows = {r["thread_id"]: r for r in case.discord.get("managed_memberships", [])}
    return all(
        rows.get(thread_id)
        == {
            "thread_id": thread_id,
            "staff_ids": [staff] if staff and staff != owner else [],
            "done": True,
        }
        for owner, thread_id in case.user_threads.items()
    )


async def _list_archived(parent, wanted: set[int]) -> list[Any]:
    """The archived private threads of a channel that are in ``wanted``."""
    found = []
    seen = 0
    async for thread in parent.archived_threads(private=True, limit=None):
        seen += 1
        if thread.id in wanted:
            found.append(thread)
        left = len(wanted) - len(found)
        # Other archives of the channel must not make this dearer than asking one by one.
        if not left or seen % LIST_PAGE == 0 and seen // LIST_PAGE >= left:
            break
    return found


async def _answers(service, thread_id: int) -> bool:
    """Whether Discord answers a request for one thread, whatever the answer."""
    try:
        await service.bot.fetch_channel(thread_id)
    except OUTAGE:
        return False
    except discord.DiscordException:
        pass
    return True


async def _ask(service, thread_id: int, others: set[int]) -> tuple[bool, Any]:
    """Whether Discord answered for this thread, and the thread, ``None`` if unreadable."""
    try:
        return True, await service.bot.fetch_channel(thread_id)
    except OUTAGE:
        # Nothing is known about this thread: the next pass asks again.
        if others and not await _answers(service, next(iter(others))):
            raise
        return False, None
    except Exception:  # noqa: BLE001 -- deleted or unreadable: finish_close repairs or records it
        return True, None


async def _threads(service, wanted: set[int]) -> AsyncIterator[tuple[int, Any]]:
    """Each wanted thread as Discord has it now; ``None`` for one that cannot be read."""
    missing = set()
    for thread_id in wanted:
        # The gateway keeps the open threads in the cache, so an open one costs nothing.
        thread = service.bot.get_channel(thread_id)
        if thread is None:
            missing.add(thread_id)
        else:
            yield thread_id, thread
    parents = service.threads.user_thread_parents()
    listed: set[int] = set()
    while missing:
        if parents:
            parent_id = parents.pop()
            listed.add(parent_id)
            try:
                parent = await service.threads.channel(parent_id)
                found = await _list_archived(parent, missing)
            except (
                Exception
            ) as error:  # No right to list, not a text channel, no answer
                if isinstance(error, OUTAGE) and not await _answers(
                    service, next(iter(missing))
                ):
                    raise
                logger.warning(
                    "Cannot list the archived threads of channel %s (%s); asking for each",
                    parent_id,
                    type(error).__name__,
                )
                continue
            for thread in found:
                missing.discard(thread.id)
                yield thread.id, thread
            continue
        thread_id = missing.pop()
        answered, thread = await _ask(service, thread_id, missing)
        if not answered:
            continue
        if thread is not None and thread.parent_id not in listed:
            # An earlier panel channel: its other threads are listed too.
            parents.add(thread.parent_id)
        yield thread_id, thread


def _as_closed(service, case: Case, thread) -> bool:
    """Whether a thread is still as the close left it."""
    if thread is None or not thread.archived or not thread.locked:
        return False
    if case.kind != CaseKind.COMPLAINT or not (
        case.subject and case.subject.discord_id
    ):
        return True
    # Nobody can be added to an archived thread, and opening one moves this time.
    excluded_at = service.threads.subject_excluded_at.get(thread.id)
    return excluded_at == thread.archive_timestamp


async def cases_to_repair(service, kinds: list[str]) -> AsyncIterator[Case]:
    """Finished cases that ``finish_close`` has to look at again, with only the fields of
    ``store.FINISHED_FIELDS``."""
    assignees = _Assignees(service)
    stale: list[Case] = []
    owners: dict[int, Case] = {}
    async for case in service.store.finished_with_threads(kinds):
        try:
            current = not service.owes_any_thread(case) and await _invitations_current(
                case, assignees
            )
        except Exception:  # noqa: BLE001 -- finish_close repeats the lookup and records the failure
            current = False
        if current:
            owners.update((int(tid), case) for tid in case.user_threads.values())
        else:
            stale.append(case)
    # Access first: it needs no thread list, so a Discord failure below cannot delay it.
    for case in stale:
        yield case
    repaired: set[int] = set()
    try:
        async for thread_id, thread in _threads(service, set(owners)):
            case = owners[thread_id]
            if case.number not in repaired and not _as_closed(service, case, thread):
                repaired.add(case.number)
                yield case
    except Exception as error:  # noqa: BLE001 -- Discord is unavailable; the next pass asks again
        logger.warning(
            "Cannot check the threads of closed cases: %s", type(error).__name__
        )
