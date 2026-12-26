package org.xcore.plugin.sync;

import mindustry.gen.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PlayerRotationTest {
    private static final long INTERVAL = 200;
    private static final long TICK = 17;

    private final PlayerRotation rotation = new PlayerRotation();
    private final Map<Player, Long> lastTurn = new HashMap<>();
    private long now = 1_000_000;

    @Test
    @DisplayName("a full server is served evenly: everyone once per interval, a few players per tick")
    void spreadsPlayersOverTheInterval() {
        List<Player> players = players(60);
        for (int i = 0; i < 24; i++) tick(players);

        Map<Player, Integer> turns = new HashMap<>();
        int ticks = 600;
        for (int i = 0; i < ticks; i++) {
            List<Player> due = tick(players);
            assertThat(due).hasSizeBetween(5, 6).doesNotHaveDuplicates();
            due.forEach(p -> turns.merge(p, 1, Integer::sum));
        }
        long expected = ticks * TICK / INTERVAL;
        assertThat(turns.values()).hasSize(60).allSatisfy(n -> assertThat((long) n).isBetween(expected, expected + 1));
    }

    @Test
    @DisplayName("players are served in groups, so that a snapshot is not written once for each of them")
    void servesGroups() {
        List<Player> players = players(10);
        tick(players);

        int turns = 0;
        int intervals = 50;
        for (long t = 0; t < intervals * INTERVAL; t += TICK) {
            List<Player> due = tick(players);
            assertThat(due.size()).isLessThanOrEqualTo(2 * PlayerRotation.GROUP);
            if (!due.isEmpty()) turns++;
        }
        assertThat(turns).isBetween(2 * intervals, 3 * intervals + 1);
    }

    @Test
    @DisplayName("nobody waits longer than the interval while players join and leave and ticks are uneven")
    void nobodyWaitsLongerWhileTheLineUpChanges() {
        var random = new Random(5);
        List<Player> players = players(30);
        tick(players);

        for (int i = 0; i < 5000; i++) {
            if (random.nextInt(4) == 0) players.add(random.nextInt(players.size() + 1), mock(Player.class));
            if (random.nextInt(4) == 0 && !players.isEmpty()) players.remove(random.nextInt(players.size()));
            if (random.nextInt(300) == 0) players.clear();
            long step = random.nextInt(50) == 0 ? 90 : TICK;
            Map<Player, Long> before = new HashMap<>(lastTurn);
            List<Player> due = tick(players, step);

            assertThat(players).containsAll(due);
            for (Player player : players) {
                assertThat(before.containsKey(player) || due.contains(player)).as("a new player goes at once").isTrue();
                assertThat(now - lastTurn.get(player)).isLessThan(INTERVAL);
            }
        }
    }

    @Test
    @DisplayName("a burst sent by Mindustry counts as everyone's turn and is spread again afterwards")
    void spreadsAfterABurst() {
        List<Player> players = players(48);
        assertThat(tick(players)).as("a new line-up goes at once").hasSize(48);
        rotation.allServed(now);

        for (int i = 0; i < 40; i++) assertThat(tick(players)).hasSizeBetween(4, 5);
    }

    private List<Player> tick(List<Player> players) {
        return tick(players, TICK);
    }

    private List<Player> tick(List<Player> players, long step) {
        now += step;
        List<Player> due = rotation.next(now, INTERVAL, players);
        due.forEach(p -> lastTurn.put(p, now));
        return due;
    }

    private static List<Player> players(int count) {
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < count; i++) players.add(mock(Player.class));
        return players;
    }
}
