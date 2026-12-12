package org.xcore.plugin.rating.ladder;

import org.xcore.plugin.integration.idempotency.InMemoryIdempotencyLedger;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedger;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedgerFactory;
import org.xcore.plugin.rating.match.InMemoryMatchStore;
import org.xcore.plugin.rating.match.MatchStore;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link LadderService} over in-memory stores with one open-ended season. A test
 * replaces only the fields it cares about.
 */
public final class LadderServiceFixture {
    public LadderStore store = new InMemoryLadderStore();
    public PluginIdempotencyLedger ledger = new InMemoryIdempotencyLedger();
    public LadderSeasons seasons = LadderSeasons.single();
    public MatchStore matches = new InMemoryMatchStore();

    public LadderService build() {
        PluginIdempotencyLedgerFactory ledgers = mock(PluginIdempotencyLedgerFactory.class);
        when(ledgers.create("rating")).thenReturn(ledger);
        return new LadderService(store, ledgers, seasons, matches);
    }
}
