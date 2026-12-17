package org.xcore.plugin.gamemode.pvp.balance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.rating.match.MatchParticipant;
import org.xcore.plugin.rating.match.MatchRecord;
import org.xcore.plugin.rating.match.MatchReport;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class MiniPvPCalibrationTest {
    private static final Instant T0 = Instant.parse("2026-11-01T12:00:00Z");
    private int next;

    /** A rated match: each team as its players' ratings, the first team listed wins. */
    private MatchRecord match(int[]... teams) {
        List<MatchParticipant> participants = new ArrayList<>();
        for (int team = 0; team < teams.length; team++) {
            boolean won = team == 0;
            for (int rating : teams[team]) {
                participants.add(MatchParticipant.counted("p" + next++, "P", team + 1, won ? 1 : 2, won,
                        rating, won ? 10 : -10, won ? "winner" : "defeated"));
            }
        }
        Instant ended = T0.plusSeconds(next);
        return MatchRecord.of("minipvp", 1, "m" + next, "v1", null,
                new MatchReport(ended.minusSeconds(300), ended, null, "Glacier", participants));
    }

    @Test
    @DisplayName("an empty history says so")
    void emptyHistory() {
        MiniPvPCalibration report = MiniPvPCalibration.of(List.of());

        assertThat(report.matches()).isZero();
        assertThat(report.lines()).singleElement().asString().contains("No rated");
    }

    @Test
    @DisplayName("chances that came true beat even chances, and the bands add up")
    void calibratedChancesBeatEven() {
        List<MatchRecord> history = new ArrayList<>();
        // The 400-point favourite (91%) wins nine times in ten.
        for (int i = 0; i < 9; i++) history.add(match(new int[]{1400}, new int[]{1000}));
        history.add(match(new int[]{1000}, new int[]{1400}));

        MiniPvPCalibration report = MiniPvPCalibration.of(history);

        assertThat(report.matches()).isEqualTo(10);
        assertThat(report.brier()).isLessThan(report.brierEven());
        assertThat(report.favouriteMatches()).isEqualTo(10);
        assertThat(report.favouriteChance()).isCloseTo(10.0 / 11.0, offset(1e-9));
        assertThat(report.favouriteWins()).isCloseTo(0.9, offset(1e-9));
        assertThat(report.buckets()).extracting(MiniPvPCalibration.Bucket::from).containsExactly(0, 90);
        assertThat(report.buckets().stream().mapToInt(MiniPvPCalibration.Bucket::teams).sum()).isEqualTo(20);
        assertThat(report.lines()).anyMatch(line -> line.contains("Favourite won 90% of 10"));
    }

    @Test
    @DisplayName("matches by size gap: the bigger team's chance carries its numbers")
    void sizeGaps() {
        MiniPvPCalibration report = MiniPvPCalibration.of(List.of(
                match(new int[]{1000, 1000}, new int[]{1000}),
                match(new int[]{1000}, new int[]{1000, 1000, 1000, 1000}),
                match(new int[]{1000}, new int[]{1000})));

        assertThat(report.sizeGaps()).containsOnlyKeys(0, 1, 2);
        assertThat(report.sizeGaps().get(1).biggerChance()).isCloseTo(2.0 / 3.0, offset(1e-9));
        assertThat(report.sizeGaps().get(1).biggerWins()).isEqualTo(1.0);
        assertThat(report.sizeGaps().get(2).biggerWins()).isZero();
    }

    @Test
    @DisplayName("unrated matches, one-team matches and uncounted players are left out")
    void leavesOutWhatSaysNothing() {
        MatchRecord unrated = MatchRecord.of("minipvp", 1, "u", "v1", "not_enough_players",
                new MatchReport(T0, T0.plusSeconds(60), null, "Glacier", List.of(
                        MatchParticipant.uncounted("a", "A", 1, 1, true, 1000, "match_unrated"),
                        MatchParticipant.uncounted("b", "B", 2, 2, false, 1000, "match_unrated"))));
        MatchRecord oneCounted = MatchRecord.of("minipvp", 1, "o", "v1", null,
                new MatchReport(T0, T0.plusSeconds(60), null, "Glacier", List.of(
                        MatchParticipant.counted("a", "A", 1, 1, true, 1000, 10, "winner"),
                        MatchParticipant.uncounted("b", "B", 2, 2, false, 1000, "late_join"))));

        assertThat(MiniPvPCalibration.of(List.of(unrated, oneCounted)).matches()).isZero();
    }
}
