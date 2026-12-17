package org.xcore.plugin.gamemode.pvp.balance;

import org.xcore.plugin.rating.match.MatchParticipant;
import org.xcore.plugin.rating.match.MatchRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * How well the win chances the balance works with would have predicted past matches. Each team
 * of a rated match gets the chance {@link TeamBalancer#winChances} gives it from the ratings its
 * counted players brought in, and the report sets those chances against who won. A chance that
 * holds up says, for example, that teams given 70% won about 70% of the time.
 *
 * <p>Pure: matches in, figures out.</p>
 *
 * @param matches          rated matches with at least two teams and a winner
 * @param buckets          chance bands of ten points, from 0-10% up
 * @param brier            mean squared error of the chances; lower is better
 * @param brierEven        the same for a guess of even chances, the bar to beat
 * @param favouriteMatches two-team matches with a favourite
 * @param favouriteChance  the favourite's mean chance in those
 * @param favouriteWins    how often the favourite won them
 * @param sizeGaps         two-team matches by how many players one team had more
 */
public record MiniPvPCalibration(
        int matches,
        List<Bucket> buckets,
        double brier,
        double brierEven,
        int favouriteMatches,
        double favouriteChance,
        double favouriteWins,
        Map<Integer, SizeGap> sizeGaps
) {
    /** Teams whose chance fell in {@code [from, from + 10)} percent. */
    public record Bucket(int from, int teams, double meanChance, double winRate) {
    }

    /** Two-team matches where one team had {@code gap} more players (the last one gathers the rest). */
    public record SizeGap(int gap, int matches, double biggerChance, double biggerWins) {
    }

    /** Gaps of this many players and more are counted together. */
    static final int SIZE_GAP_CAP = 2;

    public static MiniPvPCalibration of(List<MatchRecord> history) {
        int[] bucketTeams = new int[10];
        double[] bucketChance = new double[10];
        int[] bucketWins = new int[10];
        double brier = 0;
        double brierEven = 0;
        int teams = 0;
        int used = 0;
        int favouriteMatches = 0;
        double favouriteChance = 0;
        int favouriteWins = 0;
        int[] gapMatches = new int[SIZE_GAP_CAP + 1];
        double[] gapChance = new double[SIZE_GAP_CAP + 1];
        int[] gapWins = new int[SIZE_GAP_CAP + 1];

        for (MatchRecord match : history) {
            if (!match.rated()) continue;
            List<Side> sides = sides(match);
            if (sides.size() < 2 || sides.stream().noneMatch(Side::won)) continue;
            used++;
            int[][] ratings = new int[sides.size()][];
            for (int i = 0; i < sides.size(); i++) ratings[i] = sides.get(i).ratings();
            double[] chances = TeamBalancer.winChances(ratings);
            double even = 1.0 / sides.size();
            for (int i = 0; i < sides.size(); i++) {
                double actual = sides.get(i).won() ? 1 : 0;
                int bucket = Math.min(9, (int) (chances[i] * 10));
                bucketTeams[bucket]++;
                bucketChance[bucket] += chances[i];
                bucketWins[bucket] += (int) actual;
                brier += (chances[i] - actual) * (chances[i] - actual);
                brierEven += (even - actual) * (even - actual);
                teams++;
            }
            if (sides.size() != 2) continue;
            Side first = sides.get(0);
            Side second = sides.get(1);
            if (Math.abs(chances[0] - chances[1]) > 1e-9) {
                int favourite = chances[0] > chances[1] ? 0 : 1;
                favouriteMatches++;
                favouriteChance += chances[favourite];
                favouriteWins += sides.get(favourite).won() ? 1 : 0;
            }
            int gap = Math.min(SIZE_GAP_CAP, Math.abs(first.ratings().length - second.ratings().length));
            // With equal sizes the "bigger" team is the first one; the figures then read as a plain check.
            int bigger = first.ratings().length >= second.ratings().length ? 0 : 1;
            gapMatches[gap]++;
            gapChance[gap] += chances[bigger];
            gapWins[gap] += sides.get(bigger).won() ? 1 : 0;
        }

        List<Bucket> buckets = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            if (bucketTeams[i] == 0) continue;
            buckets.add(new Bucket(i * 10, bucketTeams[i], bucketChance[i] / bucketTeams[i],
                    (double) bucketWins[i] / bucketTeams[i]));
        }
        Map<Integer, SizeGap> gaps = new TreeMap<>();
        for (int gap = 0; gap <= SIZE_GAP_CAP; gap++) {
            if (gapMatches[gap] == 0) continue;
            gaps.put(gap, new SizeGap(gap, gapMatches[gap], gapChance[gap] / gapMatches[gap],
                    (double) gapWins[gap] / gapMatches[gap]));
        }
        return new MiniPvPCalibration(used, List.copyOf(buckets),
                teams == 0 ? 0 : brier / teams, teams == 0 ? 0 : brierEven / teams,
                favouriteMatches, favouriteMatches == 0 ? 0 : favouriteChance / favouriteMatches,
                favouriteMatches == 0 ? 0 : (double) favouriteWins / favouriteMatches, gaps);
    }

    /** The report as console lines. */
    public List<String> lines() {
        List<String> lines = new ArrayList<>();
        if (matches == 0) {
            lines.add("No rated MiniPvP match with two teams and a winner in the history yet.");
            return lines;
        }
        lines.add(String.format(Locale.ROOT, "MiniPvP win chances against %d rated matches:", matches));
        lines.add(String.format(Locale.ROOT, "  Brier score %.3f (even chances: %.3f; lower is better)", brier, brierEven));
        if (favouriteMatches > 0) {
            lines.add(String.format(Locale.ROOT, "  Favourite won %s of %d two-team matches, predicted %s",
                    percent(favouriteWins), favouriteMatches, percent(favouriteChance)));
        }
        lines.add("  Chance band   teams   predicted   won");
        for (Bucket bucket : buckets) {
            lines.add(String.format(Locale.ROOT, "  %3d-%3d%%   %7d   %9s   %s",
                    bucket.from(), bucket.from() + 10, bucket.teams(), percent(bucket.meanChance()), percent(bucket.winRate())));
        }
        if (!sizeGaps.isEmpty()) {
            lines.add("  Bigger team in two-team matches (size gap, matches, predicted, won):");
            for (SizeGap gap : sizeGaps.values()) {
                lines.add(String.format(Locale.ROOT, "  %s   %7d   %9s   %s",
                        gap.gap() == SIZE_GAP_CAP ? gap.gap() + "+" : String.valueOf(gap.gap()),
                        gap.matches(), percent(gap.biggerChance()), percent(gap.biggerWins())));
            }
        }
        return lines;
    }

    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.0f%%", share * 100);
    }

    /** A team of a match: the ratings its counted players brought in, and whether it won. */
    private record Side(int[] ratings, boolean won) {
    }

    private static List<Side> sides(MatchRecord match) {
        Map<Integer, List<MatchParticipant>> byTeam = new TreeMap<>();
        for (MatchParticipant participant : match.participants()) {
            // Only those the match counted for: a late joiner who changed nothing did not shape it.
            if (participant.team() == null || !participant.counted()) continue;
            byTeam.computeIfAbsent(participant.team(), team -> new ArrayList<>()).add(participant);
        }
        List<Side> sides = new ArrayList<>();
        for (List<MatchParticipant> team : byTeam.values()) {
            int[] ratings = team.stream().mapToInt(MatchParticipant::ratingBefore).toArray();
            sides.add(new Side(ratings, team.stream().anyMatch(participant -> participant.placement() == 1)));
        }
        return sides;
    }
}
