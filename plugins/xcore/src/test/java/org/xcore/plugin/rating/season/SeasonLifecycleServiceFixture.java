package org.xcore.plugin.rating.season;

import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.integration.idempotency.InMemoryIdempotencyLedger;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedger;
import org.xcore.plugin.integration.idempotency.PluginIdempotencyLedgerFactory;
import org.xcore.plugin.service.moderation.AuditService;

import java.time.Clock;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link SeasonLifecycleService} over in-memory stores, with storage work and its
 * game-thread continuation run inline. A test replaces only the fields it cares about.
 */
public final class SeasonLifecycleServiceFixture {
    public SeasonStore seasons = new InMemorySeasonStore();
    public SeasonResolver resolver = new SeasonResolver();
    public TomlSecretsConfig config = new TomlSecretsConfig();
    public SeasonSchedule schedule = SeasonSchedule.from(config.rating.seasons);
    public SeasonFinalizer finalizer = mock(SeasonFinalizer.class);
    public SeasonPrizes prizes = SeasonPrizes.NONE;
    public PluginIdempotencyLedger ledger = new InMemoryIdempotencyLedger();
    public AuditService audit = mock(AuditService.class);
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);
    public Clock clock = Clock.systemUTC();

    public SeasonLifecycleService build() {
        PluginIdempotencyLedgerFactory ledgers = mock(PluginIdempotencyLedgerFactory.class);
        when(ledgers.create("rating")).thenReturn(ledger);
        var progression = new SeasonProgression(seasons, schedule, finalizer, prizes, ledgers);
        return new SeasonLifecycleService(seasons, resolver, schedule, progression, prizes, audit, config,
                async, clock);
    }
}
