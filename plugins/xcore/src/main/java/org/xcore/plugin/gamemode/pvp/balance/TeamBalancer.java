package org.xcore.plugin.gamemode.pvp.balance;

import org.xcore.plugin.rating.math.EloMath;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Splits players into teams of the sizes the game would give them, so that the teams' chances to
 * win come as close together as they can. Pure: ratings in, line-ups out.
 *
 * <p>A team's chance follows the rating calculator: each team plays at
 * {@link EloMath#effectiveTeamRating its effective rating}, and with more than two teams each
 * wins in proportion to {@code 10^(rating/400)}, which for two teams is
 * {@link EloMath#expectedScore exactly the Elo expectation}.</p>
 */
public final class TeamBalancer {
    /** Up to this many players on two teams every split is tried; beyond it, and with more teams, swaps improve a draft. */
    static final int EXHAUSTIVE_LIMIT = 18;
    private static final int MAX_SWAP_ROUNDS = 64;
    private static final double EPSILON = 1e-9;

    /**
     * A player to place.
     *
     * @param provisional whether the rating says little yet: such players are spread evenly by count
     */
    public record Candidate(String uuid, int rating, boolean provisional) {
    }

    private TeamBalancer() {
    }

    /**
     * The sizes the game gives {@code players} players over {@code teams} teams: each joins the
     * smallest team, the first on a tie, so the first teams take the remainder.
     */
    public static int[] sizes(int players, int teams) {
        if (teams < 1) throw new IllegalArgumentException("teams must be positive");
        int[] sizes = new int[teams];
        for (int i = 0; i < teams; i++) {
            sizes[i] = players / teams + (i < players % teams ? 1 : 0);
        }
        return sizes;
    }

    /**
     * Each team's chance to win, from the ratings of its players. An empty team has no chance;
     * with no players at all every chance is 0.
     */
    public static double[] winChances(int[][] ratingsByTeam) {
        int teams = ratingsByTeam.length;
        double[] effective = new double[teams];
        double best = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < teams; i++) {
            int[] ratings = ratingsByTeam[i];
            if (ratings.length == 0) continue;
            double sum = 0;
            for (int rating : ratings) sum += rating;
            effective[i] = EloMath.effectiveTeamRating(sum / ratings.length, ratings.length);
            best = Math.max(best, effective[i]);
        }
        double[] chances = new double[teams];
        double total = 0;
        for (int i = 0; i < teams; i++) {
            if (ratingsByTeam[i].length == 0) continue;
            // Scaled by the strongest team, so a high rating cannot overflow the power.
            chances[i] = Math.pow(10.0, (effective[i] - best) / 400.0);
            total += chances[i];
        }
        if (total > 0) {
            for (int i = 0; i < teams; i++) chances[i] /= total;
        }
        return chances;
    }

    /** How far apart the chances are: the strongest team's minus the weakest one's, over teams with players. */
    public static double spread(int[][] ratingsByTeam) {
        double[] chances = winChances(ratingsByTeam);
        double max = 0;
        double min = 1;
        int playing = 0;
        for (int i = 0; i < chances.length; i++) {
            if (ratingsByTeam[i].length == 0) continue;
            playing++;
            max = Math.max(max, chances[i]);
            min = Math.min(min, chances[i]);
        }
        return playing < 2 ? 0 : max - min;
    }

    /** The ratings of each line-up, in the shape {@link #winChances} reads. */
    public static int[][] ratings(List<List<Candidate>> teams) {
        int[][] ratings = new int[teams.size()][];
        for (int i = 0; i < teams.size(); i++) {
            ratings[i] = teams.get(i).stream().mapToInt(Candidate::rating).toArray();
        }
        return ratings;
    }

    /**
     * The line-ups the game itself would make from players in this order: each joins the
     * smallest team, the first on a tie.
     */
    public static List<List<Candidate>> inJoinOrder(List<Candidate> players, int teams) {
        List<List<Candidate>> lineUps = emptyTeams(teams);
        for (Candidate player : players) {
            List<Candidate> smallest = lineUps.getFirst();
            for (List<Candidate> team : lineUps) {
                if (team.size() < smallest.size()) smallest = team;
            }
            smallest.add(player);
        }
        return lineUps;
    }

    /**
     * Line-ups of {@link #sizes the game's sizes} whose chances are as close as they can be, with
     * provisional players spread so that no team has two more of them than another.
     */
    public static List<List<Candidate>> split(List<Candidate> players, int teams) {
        int[] sizes = sizes(players.size(), teams);
        if (teams == 2 && players.size() <= EXHAUSTIVE_LIMIT) {
            return exhaustive(players, sizes);
        }
        return improved(players, sizes);
    }

    /**
     * The team a player joining a match in progress should take: one of the smallest, as the game
     * would pick, and among those the one that leaves the chances closest together.
     *
     * @return index into {@code ratingsByTeam}
     */
    public static int joinTeam(int[][] ratingsByTeam, int rating) {
        int smallest = Integer.MAX_VALUE;
        for (int[] team : ratingsByTeam) smallest = Math.min(smallest, team.length);
        int best = -1;
        double bestSpread = Double.MAX_VALUE;
        for (int i = 0; i < ratingsByTeam.length; i++) {
            if (ratingsByTeam[i].length != smallest) continue;
            int[][] joined = ratingsByTeam.clone();
            int[] team = Arrays.copyOf(ratingsByTeam[i], smallest + 1);
            team[smallest] = rating;
            joined[i] = team;
            double spread = spread(joined);
            if (spread < bestSpread - EPSILON) {
                best = i;
                bestSpread = spread;
            }
        }
        return best;
    }

    private static List<List<Candidate>> exhaustive(List<Candidate> players, int[] sizes) {
        int n = players.size();
        int firstSize = sizes[0];
        int provisional = (int) players.stream().filter(Candidate::provisional).count();
        long bestMask = -1;
        double bestSpread = Double.MAX_VALUE;
        long bestFallbackMask = -1;
        double bestFallbackSpread = Double.MAX_VALUE;
        for (long mask : masksOfSize(n, firstSize)) {
            // Equal halves are the same split either way round: keep the first player on the first team.
            if (sizes[0] == sizes[1] && n > 0 && (mask & 1L) == 0) continue;
            double spread = spread(maskRatings(players, mask, sizes));
            int provisionalFirst = 0;
            for (int i = 0; i < n; i++) {
                if ((mask >> i & 1L) == 1 && players.get(i).provisional()) provisionalFirst++;
            }
            boolean even = Math.abs(provisionalFirst - (provisional - provisionalFirst)) <= 1;
            if (even && spread < bestSpread - EPSILON) {
                bestSpread = spread;
                bestMask = mask;
            }
            if (spread < bestFallbackSpread - EPSILON) {
                bestFallbackSpread = spread;
                bestFallbackMask = mask;
            }
        }
        long chosen = bestMask >= 0 ? bestMask : bestFallbackMask;
        List<List<Candidate>> lineUps = emptyTeams(2);
        for (int i = 0; i < n; i++) {
            lineUps.get((chosen >> i & 1L) == 1 ? 0 : 1).add(players.get(i));
        }
        return lineUps;
    }

    private static List<Long> masksOfSize(int n, int size) {
        List<Long> masks = new ArrayList<>();
        if (size == 0) {
            masks.add(0L);
            return masks;
        }
        long mask = (1L << size) - 1;
        long limit = 1L << n;
        while (mask < limit) {
            masks.add(mask);
            // Gosper's hack: the next larger number with as many bits set.
            long lowest = mask & -mask;
            long ripple = mask + lowest;
            mask = (((ripple ^ mask) >>> 2) / lowest) | ripple;
        }
        return masks;
    }

    private static int[][] maskRatings(List<Candidate> players, long mask, int[] sizes) {
        int[][] ratings = {new int[sizes[0]], new int[sizes[1]]};
        int first = 0;
        int second = 0;
        for (int i = 0; i < players.size(); i++) {
            if ((mask >> i & 1L) == 1) ratings[0][first++] = players.get(i).rating();
            else ratings[1][second++] = players.get(i).rating();
        }
        return ratings;
    }

    /** A greedy draft, then swaps of like for like while any of them brings the chances closer. */
    private static List<List<Candidate>> improved(List<Candidate> players, int[] sizes) {
        List<List<Candidate>> lineUps = emptyTeams(sizes.length);
        List<Candidate> byRating = new ArrayList<>(players);
        byRating.sort(Comparator.comparingInt(Candidate::rating).reversed());
        // Provisional players first, one each in turn, so their count stays even.
        int next = 0;
        for (Candidate player : byRating) {
            if (!player.provisional()) continue;
            while (lineUps.get(next).size() >= sizes[next]) next = (next + 1) % sizes.length;
            lineUps.get(next).add(player);
            next = (next + 1) % sizes.length;
        }
        // The strongest established player goes to the weakest team with room left.
        for (Candidate player : byRating) {
            if (player.provisional()) continue;
            int target = -1;
            double weakest = Double.MAX_VALUE;
            for (int i = 0; i < sizes.length; i++) {
                if (lineUps.get(i).size() >= sizes[i]) continue;
                double average = lineUps.get(i).stream().mapToInt(Candidate::rating).average().orElse(0);
                if (average < weakest) {
                    weakest = average;
                    target = i;
                }
            }
            lineUps.get(target).add(player);
        }
        settle(lineUps);
        // The game's own order is a second start: swaps from it can never end worse than it.
        List<List<Candidate>> joinOrder = inJoinOrder(players, sizes.length);
        if (provisionalEven(joinOrder)) {
            settle(joinOrder);
            if (spread(ratings(joinOrder)) < spread(ratings(lineUps)) - EPSILON) return joinOrder;
        }
        return lineUps;
    }

    private static void settle(List<List<Candidate>> lineUps) {
        for (int round = 0; round < MAX_SWAP_ROUNDS && swapOnce(lineUps); round++) {
            // Each round makes one improving swap; the cap bounds a pathological case.
        }
    }

    private static boolean provisionalEven(List<List<Candidate>> lineUps) {
        long max = 0;
        long min = Long.MAX_VALUE;
        for (List<Candidate> team : lineUps) {
            long count = team.stream().filter(Candidate::provisional).count();
            max = Math.max(max, count);
            min = Math.min(min, count);
        }
        return max - min <= 1;
    }

    private static boolean swapOnce(List<List<Candidate>> lineUps) {
        double current = spread(ratings(lineUps));
        for (int a = 0; a < lineUps.size(); a++) {
            for (int b = a + 1; b < lineUps.size(); b++) {
                List<Candidate> first = lineUps.get(a);
                List<Candidate> second = lineUps.get(b);
                for (int i = 0; i < first.size(); i++) {
                    for (int j = 0; j < second.size(); j++) {
                        Candidate x = first.get(i);
                        Candidate y = second.get(j);
                        if (x.provisional() != y.provisional() || x.rating() == y.rating()) continue;
                        first.set(i, y);
                        second.set(j, x);
                        if (spread(ratings(lineUps)) < current - EPSILON) return true;
                        first.set(i, x);
                        second.set(j, y);
                    }
                }
            }
        }
        return false;
    }

    private static List<List<Candidate>> emptyTeams(int teams) {
        List<List<Candidate>> lineUps = new ArrayList<>(teams);
        for (int i = 0; i < teams; i++) lineUps.add(new ArrayList<>());
        return lineUps;
    }
}
