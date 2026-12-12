package org.xcore.plugin.rating.season;

import arc.util.Log;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedger;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedgerFactory;
import org.xcore.plugin.model.AuditActor;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Advances persisted seasons through notice, rollover, settlement and archival. */
@Singleton
final class SeasonProgression {
    private static final String LEDGER_ID = "rating";
    private static final String FINALIZE_OPERATION = "SEASON_FINALIZE";

    private final SeasonStore store;
    private final SeasonSchedule schedule;
    private final SeasonFinalizer finalizer;
    private final SeasonPrizes prizes;
    private final PluginIdempotencyLedger ledger;
    private final SeasonEventDelivery events;

    SeasonProgression(SeasonStore store, SeasonSchedule schedule, SeasonFinalizer finalizer,
                      SeasonPrizes prizes, PluginIdempotencyLedgerFactory ledgerFactory) {
        this.store = store;
        this.schedule = schedule;
        this.finalizer = finalizer;
        this.prizes = prizes;
        this.ledger = ledgerFactory.create(LEDGER_ID);
        this.events = new SeasonEventDelivery(store, schedule, ledger);
    }

    void addEvents(SeasonEvents listener) {
        events.addEvents(listener);
    }

    void rescheduled(Season before, Season after, AuditActor actor, @Nullable String reason) {
        events.publish(listener -> listener.rescheduled(before, after, actor, reason));
    }

    void advance(Set<String> ladderIds, Instant now) {
        for (Season season : store.open()) {
            try {
                step(season, now);
            } catch (RuntimeException e) {
                Log.err("Season " + season.id() + " could not be advanced", e);
            }
        }
        events.reconcileEvents(ladderIds, now);
    }

    private void step(Season season, Instant now) {
        switch (season.status()) {
            case ACTIVE -> {
                if (!now.isBefore(season.endsAt())) {
                    close(season, now);
                } else {
                    claimNotices(season, now);
                }
            }
            case CLOSING -> {
                openSuccessor(season, now);
                if (!now.isBefore(season.endsAt().plus(schedule.settlementGrace()))) {
                    archive(season);
                }
            }
            case ARCHIVED -> {
            }
        }
    }

    /** Ends a season whose deadline has passed and starts the next one. */
    void close(Season season, Instant now) {
        store.update(season, season.close()).ifPresent(closed -> {
            PLog.info("Season @ is over; waiting @ for matches still settling", closed.id(),
                    schedule.settlementGrace());
            openSuccessor(closed, now);
        });
    }

    /** Also repairs a close that was interrupted before the next season was stored. */
    private void openSuccessor(Season closed, Instant now) {
        int number = closed.number() + 1;
        if (store.find(closed.ladderId(), number).isPresent()) {
            return;
        }
        Instant startsAt = closed.endsAt();
        Instant endsAt = schedule.endOf(startsAt);
        if (!endsAt.isAfter(now)) {
            // The network was down for longer than a season; do not open one that is already over.
            endsAt = schedule.endOf(now);
        }
        Season opened = Season.opening(closed.ladderId(), number, startsAt, endsAt);
        if (store.create(opened)) {
            PLog.info("Season @ has started and runs until @", opened.id(), endsAt);
            events.started(closed, opened);
        }
    }

    private void claimNotices(Season season, Instant now) {
        Set<String> due = schedule.dueNotices(now, season.endsAt());
        if (season.sentNotices().containsAll(due)) {
            return;
        }
        Set<String> sent = new LinkedHashSet<>(season.sentNotices());
        sent.addAll(due);
        store.update(season, season.withSentNotices(sent)).ifPresent(claimed -> {
            Set<String> fresh = new LinkedHashSet<>(due);
            fresh.removeAll(season.sentNotices());
            mostUrgent(fresh).ifPresent(notice -> events.publish(listener -> listener.noticeDue(claimed, notice)));
        });
    }

    /** When several notices fall due together, only the one closest to the end is worth saying. */
    private Optional<SeasonNotice> mostUrgent(Set<String> keys) {
        return keys.stream()
                .map(schedule::notice)
                .flatMap(Optional::stream)
                .min(Comparator.comparing(SeasonNotice::lead));
    }

    private void archive(Season season) {
        String operationId = "season:" + season.id() + ":finalize";
        if (!ledger.claim(operationId, FINALIZE_OPERATION, season.id()).acquired()) {
            return; // Another server is finalising it, or already has.
        }
        Season finalized = finalizer.archive(season);
        // Before the season is stored as archived, so a crash in between is retried with the grants intact.
        prizes.award(finalized);
        Season archived = store.update(season, finalized)
                // Left claimed on purpose: the lease expires and the finalisation is retried.
                .orElseThrow(() -> new IllegalStateException("Season changed while it was being finalised"));
        ledger.markCompleted(operationId, season.id());
        PLog.info("Season @ archived: @ participants, @ matches, podium of @", archived.id(),
                archived.summary().participants(), archived.summary().matches(), archived.podium().size());
        events.ended(archived);
    }
}
