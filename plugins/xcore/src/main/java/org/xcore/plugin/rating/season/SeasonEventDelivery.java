package org.xcore.plugin.rating.season;

import arc.util.Log;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.integration.idempotency.LedgerClaim;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedger;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Delivers transition events through the shared ledger and retries missed announcements. */
final class SeasonEventDelivery {
    private static final String EVENT_OPERATION = "SEASON_EVENT";
    /** How long after a season is over its missed events are still delivered. */
    private static final Duration RECONCILE_WINDOW = Duration.ofDays(7);

    private final SeasonStore store;
    private final SeasonSchedule schedule;
    private final PluginIdempotencyLedger ledger;
    private final List<SeasonEvents> events = new CopyOnWriteArrayList<>();
    /** Events this server knows are delivered, so the reconcile pass does not ask the ledger again. */
    private final Set<String> announced = ConcurrentHashMap.newKeySet();

    SeasonEventDelivery(SeasonStore store, SeasonSchedule schedule, PluginIdempotencyLedger ledger) {
        this.store = store;
        this.schedule = schedule;
        this.ledger = ledger;
    }

    void addEvents(SeasonEvents listener) {
        events.add(Objects.requireNonNull(listener, "listener"));
    }

    void started(@Nullable Season previous, Season season) {
        announce(season, "started", listener -> listener.started(previous, season));
    }

    void ended(Season season) {
        announce(season, "ended", listener -> listener.ended(season));
    }

    /**
     * Delivers a state-changing event at least once. The first server to claim it publishes it
     * and marks it done; if that server dies before then, or a listener could not pass the event
     * on, the claim's lease expires and the {@link #reconcileEvents reconcile pass} on any
     * server publishes it again. Receivers
     * must therefore tolerate a repeat, which the Discord bot does by remembering what it posted.
     */
    private void announce(Season season, String event, Consumer<SeasonEvents> delivery) {
        String operationId = "season:" + season.id() + ":event:" + event;
        if (events.isEmpty() || announced.contains(operationId)) {
            return; // Nobody to tell yet: the reconcile pass tries again once a listener is registered.
        }
        try {
            LedgerClaim claim = ledger.claim(operationId, EVENT_OPERATION, season.id());
            if (!claim.acquired()) {
                if (claim.entry() != null && "COMPLETED".equals(claim.entry().status())) {
                    announced.add(operationId);
                }
                return;
            }
            if (publish(delivery)) {
                ledger.markCompleted(operationId, season.id());
                announced.add(operationId);
            }
        } catch (RuntimeException e) {
            // Left for the next reconcile pass.
            Log.err("Season " + season.id() + " event '" + event + "' could not be announced", e);
        }
    }

    /**
     * Publishes whatever a transition should have announced but did not, such as when the
     * server performing it stopped halfway. Covers seasons that are running or ended recently.
     */
    void reconcileEvents(Set<String> ladderIds, Instant now) {
        if (events.isEmpty()) {
            return;
        }
        for (String ladderId : ladderIds) {
            try {
                List<Season> seasons = store.list(ladderId);
                for (Season season : seasons) {
                    if (now.isAfter(season.endsAt().plus(schedule.settlementGrace()).plus(RECONCILE_WINDOW))) {
                        continue;
                    }
                    Season previous = seasons.stream()
                            .filter(candidate -> candidate.number() == season.number() - 1)
                            .findFirst()
                            .orElse(null);
                    started(previous, season);
                    if (season.status() == SeasonStatus.ARCHIVED) {
                        ended(season);
                    }
                }
            } catch (RuntimeException e) {
                Log.err("Season events of ladder " + ladderId + " could not be reconciled", e);
            }
        }
    }

    /** Whether every listener took the event; one that fails does not stop the others. */
    boolean publish(Consumer<SeasonEvents> delivery) {
        boolean delivered = true;
        for (SeasonEvents listener : events) {
            try {
                delivery.accept(listener);
            } catch (RuntimeException e) {
                delivered = false;
                Log.err("A season event listener failed", e);
            }
        }
        return delivered;
    }
}
