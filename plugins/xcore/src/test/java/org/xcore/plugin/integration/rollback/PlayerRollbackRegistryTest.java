package org.xcore.plugin.integration.rollback;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlayerRollbackRegistryTest {
    private final PlayerRollbackRegistry registry = new PlayerRollbackRegistry();

    @Test
    void withoutAProviderNothingRunsAndTheLastRegistrationWins() {
        assertThat(registry.available()).isFalse();
        assertThat(registry.rollback(null, "uuid", "name", 1)).isNegative();
        var first = registry.register((admin, uuid, name, pid) -> 1);
        var second = registry.register((admin, uuid, name, pid) -> 2);
        first.close();
        assertThat(registry.rollback(null, "uuid", "name", 1)).isEqualTo(2);
        second.close();
        assertThat(registry.available()).isFalse();
    }

    @Test
    void everyWorldLoadMovesTheWorldUntilShutdown() {
        registry.init();
        long first = registry.world();
        arc.Events.fire(new mindustry.game.EventType.WorldLoadEvent());
        assertThat(registry.world()).isEqualTo(first + 1);
        registry.stop();
        arc.Events.fire(new mindustry.game.EventType.WorldLoadEvent());
        assertThat(registry.world()).isEqualTo(first + 1);
    }

    @Test
    void aFailingProviderReportsThatNothingRanAndShutdownClosesTheRegistry() {
        registry.register((admin, uuid, name, pid) -> { throw new IllegalStateException("read-only"); });
        assertThat(registry.rollback(null, "uuid", "name", 1)).isNegative();
        registry.stop();
        assertThat(registry.available()).isFalse();
        assertThatThrownBy(() -> registry.register((admin, uuid, name, pid) -> 0))
                .isInstanceOf(IllegalStateException.class);
    }
}
