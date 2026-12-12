package org.xcore.plugin.rating.view;

import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.rating.prize.InMemoryPrizeGrantRepository;
import org.xcore.plugin.rating.prize.PrizeGrantRepository;
import org.xcore.plugin.rating.season.InMemorySeasonStore;
import org.xcore.plugin.rating.season.SeasonResolver;
import org.xcore.plugin.rating.season.SeasonSchedule;
import org.xcore.plugin.rating.season.SeasonStore;

import java.time.Clock;

import static org.mockito.Mockito.mock;

/** Builds {@link LadderViews} over in-memory stores. A test replaces only the fields it cares about. */
public final class LadderViewsFixture {
    public SeasonStore seasons = new InMemorySeasonStore();
    public SeasonResolver resolver = new SeasonResolver();
    public SeasonSchedule schedule = SeasonSchedule.from(new TomlSecretsConfig().rating.seasons);
    public PlayerDataRepository players = mock(PlayerDataRepository.class);
    public PrizeGrantRepository grants = new InMemoryPrizeGrantRepository();
    public Clock clock = Clock.systemUTC();

    public LadderViews build() {
        return new LadderViews(seasons, resolver, schedule, players, grants, clock);
    }
}
