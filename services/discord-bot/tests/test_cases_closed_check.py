"""The repair task's check of finished cases: it asks about many at once and misses nothing.

``every_closed_case`` is the pass this check replaced: ``finish_close`` for every finished case
with a private thread. Each kind of damage is repaired by both and the results are compared.
"""

from __future__ import annotations

import logging
from dataclasses import replace
from datetime import timedelta
from types import SimpleNamespace

import discord
import pytest
from cases_closed_fakes import Requests
from cases_complaints_fakes import act, complaint_core, opened
from cases_dummy_flow import DUMMY_FLOW
from cases_fakes import NOW, core, member
from cases_reports_fakes import STAFF, TARGET_UUID, move, panel, reports_core

from xcore_discord_bot.cases.closed import _Assignees
from xcore_discord_bot.cases.model import CaseKind, CaseStatus, Origin, Party
from xcore_discord_bot.cases.reconcile import reconcile_cases

SENIOR = (20,)
SUBJECT = 99


def http_error(cls, status):
    return cls(SimpleNamespace(status=status, reason="x"), "injected")


async def every_closed_case(service):
    for case in await service.store.list_cases({"progress.closed_done": True}):
        await service.finish_close(case.number)


async def closed_report():
    service, db, bot = await reports_core()
    _, case = await panel(service, bot, {"who": "-5", "what": "grief"})
    await service.take(case.number, member())
    await service.reject(case.number, member(), reason_code="no_evidence")
    return service, db, bot, await service.get(case.number)


async def closed_complaint():
    service, db, bot = await complaint_core()
    case = await opened(service, bot)
    case = await service.set_subject(
        case.number, member(101, SENIOR), Party(discord_id=str(SUBJECT))
    )
    case = await act(service, case, "resolve", values={"note": "Reviewed"})
    return service, db, bot, case


def private(bot, case):
    [thread_id] = case.user_threads.values()
    return bot.channels[int(thread_id)]


def delete(bot, thread):
    bot.channels.pop(thread.id)
    thread.parent.all_threads.remove(thread)


async def lost_role(service, bot, case):
    bot.guild.roles_by_member[STAFF] = ()


async def left_the_guild(service, bot, case):
    del bot.guild.roles_by_member[STAFF]


async def linked_to_the_subject(service, bot, case):
    move(service, TARGET_UUID, discord_id=str(STAFF))


async def role_came_back(service, bot, case):
    bot.guild.roles_by_member[STAFF] = ()
    await service.finish_close(case.number)
    assert STAFF not in private(bot, case).members
    bot.guild.roles_by_member[STAFF] = (10,)


async def deleted_without_an_event(service, bot, case):
    delete(bot, private(bot, case))


async def opened_by_a_moderator(service, bot, case):
    await private(bot, case).edit(archived=False)


async def unlocked_and_archived(service, bot, case):
    thread = private(bot, case)
    await thread.edit(archived=False, locked=False)
    await thread.edit(archived=True)


async def unconfirmed_invitation(service, bot, case):
    [row] = case.discord["managed_memberships"]
    await service.checkpoint(
        case.number,
        set_fields={"discord.managed_memberships": [{**row, "done": False}]},
    )


async def legacy_invitations(service, bot, case):
    private(bot, case).members.add(STAFF)
    await service.checkpoint(
        case.number,
        set_fields={"progress.user_thread_staff": [str(STAFF)]},
        unset_fields=("discord.managed_memberships",),
    )


async def legacy_thread_never_made(service, bot, case):
    delete(bot, private(bot, case))
    await service.checkpoint(
        case.number,
        unset_fields=("discord.user_thread_id", "progress.user_thread_done"),
    )


async def subject_added_and_archived_again(service, bot, case):
    thread = private(bot, case)
    await thread.edit(archived=False, locked=False)
    thread.members.add(SUBJECT)
    await thread.edit(archived=True, locked=True)


async def outcome(service, bot, number):
    """Everything a person or a later pass can see of the case's private thread."""
    case = await service.get(number)
    thread = private(bot, case)
    return {
        "thread": thread.id,
        "members": set(thread.members),
        "state": (thread.archived, thread.locked),
        "messages": [message.content for message in thread.messages],
        "discord": case.discord,
        "progress": case.progress,
        "events": [event["type"] for event in case.events],
    }


@pytest.mark.parametrize(
    ("closed", "damage"),
    [
        (closed_report, lost_role),
        (closed_report, left_the_guild),
        (closed_report, linked_to_the_subject),
        (closed_report, role_came_back),
        (closed_report, deleted_without_an_event),
        (closed_report, opened_by_a_moderator),
        (closed_report, unlocked_and_archived),
        (closed_report, unconfirmed_invitation),
        (closed_report, legacy_invitations),
        (closed_report, legacy_thread_never_made),
        (closed_complaint, subject_added_and_archived_again),
        (closed_complaint, deleted_without_an_event),
        (closed_complaint, opened_by_a_moderator),
    ],
)
async def test_one_pass_repairs_what_checking_every_case_repaired(closed, damage):
    results = []
    for repair in (every_closed_case, reconcile_cases):
        service, _, bot, case = await closed()
        Requests(bot)
        await reconcile_cases(service)
        healthy = await outcome(service, bot, case.number)
        await damage(service, bot, case)
        await repair(service)
        repaired = await outcome(service, bot, case.number)
        assert repaired["state"] == (True, True)
        results.append((healthy, repaired))
    assert results[0] == results[1]


async def test_a_role_lost_or_a_member_gone_ends_access_in_the_next_pass():
    for damage in (lost_role, left_the_guild, linked_to_the_subject):
        service, _, bot, case = await closed_report()
        requests = Requests(bot)
        await reconcile_cases(service)
        assert private(bot, case).members == {301, STAFF}
        await damage(service, bot, case)
        # Not even a Discord failure in the thread check delays it.
        requests.listing_error = http_error(discord.DiscordServerError, 503)
        await reconcile_cases(service)
        assert private(bot, case).members == {301}
        assert private(bot, case).archived


async def many(service, db, template, count):
    """``count`` copies of a finished case, each with its own archived thread."""
    parent = service.bot.channels[100]
    for n in range(count):
        created = await parent.create_thread(name=f"#{5000 + n} copy")
        created.members |= {301, STAFF}
        created.archived = created.locked = True
        created.archive_timestamp = NOW - timedelta(minutes=n)
        [row] = template.discord["managed_memberships"]
        copy = replace(
            template,
            number=5000 + n,
            origin=Origin("discord", f"copy-{n}"),
            discord={
                **template.discord,
                "user_thread_id": str(created.id),
                "managed_memberships": [{**row, "thread_id": str(created.id)}],
            },
        )
        await db["cases"].insert_one(copy.to_doc())


def count_finds(monkeypatch, db):
    """Every read of a case, a player or an audit record."""
    finds = []
    collection = type(db["cases"])
    for name in ("find", "find_one"):
        original = getattr(collection, name)

        def counted(self, *args, _original=original, **kwargs):
            finds.append(args)
            return _original(self, *args, **kwargs)

        monkeypatch.setattr(collection, name, counted)
    return finds


@pytest.mark.parametrize("count", [0, 40, 240])
async def test_a_pass_over_finished_cases_costs_a_page_per_hundred(monkeypatch, count):
    service, db, bot, case = await closed_report()
    await many(service, db, case, count)
    requests = Requests(bot)
    finds = count_finds(monkeypatch, db)
    for _ in range(2):
        requests.clear()
        finds.clear()
        await reconcile_cases(service)
        assert requests.fetched == [] and bot.calls == []
        assert len(requests.pages) == (count + 1 + 99) // 100
        # Active, unfinished, finished, and the one assignee's linked players.
        assert len(finds) == 4
    assert bot.guild.fetched == []


async def test_no_finished_case_asks_discord_nothing():
    service, _, bot = await reports_core()
    requests = Requests(bot)
    await reconcile_cases(service)
    assert requests.pages == requests.fetched == bot.calls == []


async def test_an_assignee_who_left_is_looked_up_once_not_once_per_case():
    service, db, bot, case = await closed_report()
    await many(service, db, case, 50)
    Requests(bot)
    await left_the_guild(service, bot, case)
    await reconcile_cases(service)
    for row in await service.store.list_cases():
        assert private(bot, row).members == {301}
    bot.guild.fetched.clear()
    await reconcile_cases(service)
    assert bot.guild.fetched == [STAFF]


async def test_open_cases_are_repaired_before_any_closed_case():
    service, db, bot, case = await closed_report()
    await many(service, db, case, 5)
    _, newest = await panel(service, bot, {"who": "-5", "what": "again"}, id=900)
    await service.checkpoint(
        case.number, unset_fields=("progress.closed_done", "progress.outcomes_done")
    )
    await lost_role(service, bot, case)
    order = []
    original = service.get

    async def get(number):
        order.append(number)
        return await original(number)

    service.get = get
    await reconcile_cases(service)
    assert newest.number > case.number
    assert order.index(newest.number) < order.index(case.number)
    # Then the unfinished close, then the finished ones.
    assert order.index(case.number) < order.index(5000)


async def test_a_closed_complaint_is_left_alone_until_its_thread_is_opened():
    service, _, bot, case = await closed_complaint()
    requests = Requests(bot)
    thread = private(bot, case)
    await reconcile_cases(service)
    requests.clear()
    await reconcile_cases(service)
    assert bot.calls == [] and requests.fetched == []
    await subject_added_and_archived_again(service, bot, case)
    await reconcile_cases(service)
    assert SUBJECT not in thread.members and thread.archived and thread.locked


async def test_a_failed_subject_removal_is_tried_again():
    service, _, bot, case = await closed_complaint()
    Requests(bot)
    await subject_added_and_archived_again(service, bot, case)
    bot.failures.arm("user_remove")
    await reconcile_cases(service)
    assert SUBJECT in private(bot, case).members
    await reconcile_cases(service)
    assert SUBJECT not in private(bot, case).members


async def test_a_subject_added_back_during_the_close_is_removed_by_the_next_pass(
    monkeypatch,
):
    service, _, bot, case = await closed_complaint()
    Requests(bot)
    thread = private(bot, case)
    edit = thread.edit

    async def added_just_before_the_archiving(**changes):
        if changes.get("archived"):
            thread.members.add(SUBJECT)
        return await edit(**changes)

    await opened_by_a_moderator(service, bot, case)
    monkeypatch.setattr(thread, "edit", added_just_before_the_archiving)
    await reconcile_cases(service)
    assert SUBJECT in thread.members and thread.archived and thread.locked

    monkeypatch.setattr(thread, "edit", edit)
    await reconcile_cases(service)
    assert SUBJECT not in thread.members and thread.archived and thread.locked
    bot.calls.clear()
    await reconcile_cases(service)
    assert bot.calls == []


async def test_a_close_is_finished_when_the_check_for_the_subject_fails(monkeypatch):
    service, _, bot, case = await closed_complaint()
    Requests(bot)
    thread = private(bot, case)
    look = thread.fetch_member

    async def unavailable(id):
        raise http_error(discord.DiscordServerError, 503)

    monkeypatch.setattr(thread, "fetch_member", unavailable)
    await opened_by_a_moderator(service, bot, case)
    events = len((await service.get(case.number)).events)
    await reconcile_cases(service)
    assert thread.archived and thread.locked
    assert len((await service.get(case.number)).events) == events

    # Nobody knows whether the subject is out, so the next pass removes them again.
    monkeypatch.setattr(thread, "fetch_member", look)
    bot.calls.clear()
    await reconcile_cases(service)
    assert bot.calls != []
    bot.calls.clear()
    await reconcile_cases(service)
    assert bot.calls == []


async def test_a_restart_looks_for_the_subject_again():
    service, _, bot, case = await closed_complaint()
    Requests(bot)
    await subject_added_and_archived_again(service, bot, case)
    # A new process remembers nothing of the threads it closed.
    service.threads.subject_excluded_at.clear()
    await reconcile_cases(service)
    assert SUBJECT not in private(bot, case).members


async def test_a_thread_deleted_offline_is_found_among_healthy_ones():
    service, db, bot, case = await closed_report()
    await many(service, db, case, 150)
    requests = Requests(bot)
    victim = await service.get(5120)
    delete(bot, private(bot, victim))
    await reconcile_cases(service)
    repaired = await service.get(5120)
    assert repaired.user_threads != victim.user_threads
    assert private(bot, repaired).archived and 301 in private(bot, repaired).members
    assert repaired.progress["closed_done"]
    requests.clear()
    await reconcile_cases(service)
    assert requests.fetched == [] and len(requests.pages) == 2


async def test_threads_of_an_earlier_panel_channel_are_listed_there():
    service, db, bot, case = await closed_report()
    await many(service, db, case, 120)
    requests = Requests(bot)
    # The operator moves the panel; the old threads stay where they are.
    service.settings = service.threads.settings = service.settings.model_copy(
        update={"cases_panel_channel_id": 500}
    )
    await reconcile_cases(service)
    assert len(requests.fetched) == 1
    assert requests.pages == [500, 100, 100]


async def test_other_archives_of_the_channel_do_not_make_one_case_expensive():
    service, _, bot, case = await closed_report()
    panel_channel = bot.channels[100]
    for n in range(500):
        other = await panel_channel.create_thread(name=f"ticket {n}")
        other.archived = True
        other.archive_timestamp = NOW + timedelta(days=n + 1)
    requests = Requests(bot)
    await reconcile_cases(service)
    # At most one page of each panel channel, never the five of this one.
    assert set(requests.pages) == {100, 500} and len(requests.pages) == 2
    assert requests.fetched == [private(bot, case).id]


@pytest.mark.parametrize(
    "error",
    [
        http_error(discord.Forbidden, 403),
        http_error(discord.HTTPException, 400),
        TypeError("a forum has no private archives"),
        # The list of a huge archive, while the rest of Discord works.
        http_error(discord.DiscordServerError, 504),
    ],
)
async def test_without_a_usable_list_each_thread_is_asked_for(error):
    service, db, bot, case = await closed_report()
    await many(service, db, case, 3)
    requests = Requests(bot)
    requests.listing_error = error
    victim = await service.get(5001)
    delete(bot, private(bot, victim))
    await reconcile_cases(service)
    assert (await service.get(5001)).user_threads != victim.user_threads


@pytest.mark.parametrize(
    "error", [http_error(discord.DiscordServerError, 503), ConnectionResetError()]
)
async def test_a_discord_outage_changes_nothing_and_the_next_pass_repairs(
    caplog, error
):
    service, db, bot, case = await closed_report()
    await many(service, db, case, 3)
    requests = Requests(bot)
    victim = await service.get(5001)
    requests.fetch_errors = dict.fromkeys(bot.channels, error)
    delete(bot, private(bot, victim))
    requests.listing_error = error
    before = [(await service.get(n)).revision for n in (case.number, 5000, 5001)]
    caplog.set_level(logging.WARNING)
    await reconcile_cases(service)
    assert before == [
        (await service.get(n)).revision for n in (case.number, 5000, 5001)
    ]
    assert "Cannot check the threads of closed cases" in caplog.text
    assert len(requests.fetched) == 1  # Is it only the list, or all of Discord?
    requests.listing_error = None
    requests.fetch_errors = {}
    await reconcile_cases(service)
    assert (await service.get(5001)).user_threads != victim.user_threads


@pytest.mark.parametrize("everything", [True, False])
async def test_a_thread_that_cannot_be_asked_for_now_is_not_taken_for_a_deleted_one(
    monkeypatch, everything
):
    """The list has the threads no more, and the request for one thread, or for each, fails."""
    service, db, bot, case = await closed_report()
    await many(service, db, case, 3)
    requests = Requests(bot)
    requests.listing_error = http_error(discord.Forbidden, 403)
    silent, deleted = await service.get(5000), await service.get(5001)
    error = http_error(discord.DiscordServerError, 503)
    requests.fetch_errors = (
        dict.fromkeys(bot.channels, error)
        if everything
        else {private(bot, silent).id: error}
    )
    delete(bot, private(bot, deleted))
    looked_at = []
    finish = service.finish_close

    async def finish_close(number, *args, **kwargs):
        looked_at.append(number)
        return await finish(number, *args, **kwargs)

    monkeypatch.setattr(service, "finish_close", finish_close)
    await reconcile_cases(service)
    assert looked_at == ([] if everything else [5001])
    if everything:
        assert len(requests.fetched) == 2  # One thread, and one more to be sure

    requests.fetch_errors = {}
    looked_at.clear()
    await reconcile_cases(service)
    assert looked_at == [5001]


async def test_linked_accounts_are_looked_up_for_reports_only():
    """A complaint's access does not depend on them, so a failing lookup must not reopen it."""
    service, *_, case = await closed_complaint()
    asked = []

    async def unavailable(member):
        asked.append(member.id)
        raise ConnectionError("MongoDB is away")

    service.linked_uuids = unavailable
    assignees = _Assignees(service)
    staff = case.assignee["discord_id"]
    assert await assignees.may_read(case, staff)
    assert asked == []
    report = replace(case, kind=CaseKind.REPORT)
    for _ in range(2):
        with pytest.raises(ConnectionError):
            await assignees.may_read(report, staff)
    assert asked == [int(staff)]


async def test_one_unreadable_thread_is_recorded_and_hides_no_other():
    service, db, bot, case = await closed_report()
    await many(service, db, case, 2)
    requests = Requests(bot)
    hidden, deleted = await service.get(5000), await service.get(5001)
    requests.fetch_errors[private(bot, hidden).id] = http_error(discord.Forbidden, 403)
    private(bot, hidden).parent.all_threads.remove(private(bot, hidden))
    delete(bot, private(bot, deleted))
    await reconcile_cases(service)
    assert (await service.get(5000)).events[-1]["type"] == "error"
    assert (await service.get(5000)).user_threads == hidden.user_threads
    assert (await service.get(5001)).user_threads != deleted.user_threads


@pytest.mark.parametrize("moment", ["before_repair", "after_check"])
async def test_a_case_reopened_during_the_pass_stays_open(moment):
    service, _, bot, case = await closed_report()
    Requests(bot)
    await lost_role(service, bot, case)
    senior = member(103, SENIOR)

    name = "finish_close" if moment == "after_check" else "linked_uuids"
    original = getattr(service, name)

    async def interrupted(value):
        setattr(service, name, original)
        await service.reopen(case.number, senior)
        return await original(value)

    setattr(service, name, interrupted)
    await reconcile_cases(service)
    current = await service.get(case.number)
    assert current.status == CaseStatus.OPEN
    thread = private(bot, current)
    assert not thread.archived and thread.members == {301}


async def test_a_case_closed_during_the_pass_is_closed_once():
    service, _, bot, _ = await closed_report()
    _, other = await panel(
        service, bot, {"who": "-5", "what": "again"}, user=member(302, ()), id=900
    )
    Requests(bot)
    original = service.store.finished_with_threads

    async def closing(kinds):
        # After the pass went over the open cases and before it reads the finished ones.
        await service.reject(other.number, member(), reason_code="no_evidence")
        async for row in original(kinds):
            yield row

    service.store.finished_with_threads = closing
    await reconcile_cases(service)
    service.store.finished_with_threads = original
    revision = (await service.get(other.number)).revision
    await reconcile_cases(service)
    current = await service.get(other.number)
    assert current.status == CaseStatus.REJECTED and current.progress["closed_done"]
    assert current.revision == revision and len(bot.users[302].messages) == 1
    assert private(bot, current).archived and private(bot, current).locked


async def test_the_check_reads_no_texts_and_caches_no_partial_case():
    service, _, _ = await core(flow=DUMMY_FLOW)
    case = await service.open(
        kind=DUMMY_FLOW.kind,
        origin=Origin("discord", "s"),
        opener=Party(discord_id="42", discord_name="Reporter"),
        payload={"statement": "private words"},
        evidence={"chat": [{"text": "private words"}]},
        member=member(42, ()),
    )
    await service.reject(case.number, member(), reason_code="no_evidence")
    [found] = [
        row
        async for row in service.store.finished_with_threads([CaseKind.REPORT.value])
    ]
    assert found.number == case.number and found.user_threads
    assert not found.payload and not found.evidence and not found.events
    assert service.store.peek(case.number) is None
