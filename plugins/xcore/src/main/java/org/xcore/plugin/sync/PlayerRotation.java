package org.xcore.plugin.sync;

import mindustry.gen.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives every player one turn per interval, a few players at a time instead of all of them at once.
 * Nobody waits longer than the interval: whoever has waited that long goes at once, and a player
 * seen for the first time counts as one who has.
 */
final class PlayerRotation {
    /** Players served together: the server writes a snapshot once for all of them. */
    static final int GROUP = 4;

    /** The longest wait first. */
    private final Deque<Player> queue = new ArrayDeque<>();
    /** When each player had their last turn. */
    private final Map<Player, Long> turns = new IdentityHashMap<>();
    /** Turns the time passed since the last call has earned. */
    private double credit;
    private long previous;

    /** The players among {@code players} whose turn it is; the caller serves them. */
    List<Player> next(long now, long interval, List<Player> players) {
        follow(players, now - interval);
        credit = Math.min(queue.size(), credit + (double) queue.size() * (now - previous) / interval);
        previous = now;

        List<Player> due = new ArrayList<>();
        if (queue.isEmpty() || credit < Math.min(GROUP, queue.size()) && !isLate(now, interval)) return due;
        while (due.size() < players.size() && (credit >= 1 || isLate(now, interval))) {
            Player player = queue.removeFirst();
            due.add(player);
            credit = Math.max(0, credit - 1);
        }
        due.forEach(player -> {
            queue.addLast(player);
            turns.put(player, now);
        });
        return due;
    }

    /** Counts everyone as served at {@code now}. */
    void allServed(long now) {
        turns.replaceAll((_, _) -> now);
        credit = 0;
        previous = now;
    }

    /** Whether the first player in the queue has waited for the whole interval. */
    private boolean isLate(long now, long interval) {
        return now - turns.get(queue.getFirst()) >= interval;
    }

    private void follow(List<Player> players, long waitingSince) {
        for (Player player : players) {
            if (turns.putIfAbsent(player, waitingSince) == null) queue.addFirst(player);
        }
        if (turns.size() == players.size()) return;
        var current = new IdentityHashMap<Player, Boolean>();
        players.forEach(player -> current.put(player, true));
        queue.removeIf(player -> !current.containsKey(player));
        turns.keySet().retainAll(current.keySet());
    }
}
