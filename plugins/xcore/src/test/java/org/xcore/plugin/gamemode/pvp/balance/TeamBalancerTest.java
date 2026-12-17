package org.xcore.plugin.gamemode.pvp.balance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.gamemode.pvp.balance.TeamBalancer.Candidate;
import org.xcore.plugin.rating.math.EloMath;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class TeamBalancerTest {

    private static List<Candidate> players(int... ratings) {
        List<Candidate> players = new ArrayList<>();
        for (int i = 0; i < ratings.length; i++) players.add(new Candidate("p" + i, ratings[i], false));
        return players;
    }

    private static int[] ratingsOf(List<Candidate> team) {
        return team.stream().mapToInt(Candidate::rating).sorted().toArray();
    }

    @Test
    @DisplayName("sizes follow the game: as even as possible, the first teams take the remainder")
    void sizesFollowTheGame() {
        assertThat(TeamBalancer.sizes(6, 2)).containsExactly(3, 3);
        assertThat(TeamBalancer.sizes(7, 2)).containsExactly(4, 3);
        assertThat(TeamBalancer.sizes(7, 3)).containsExactly(3, 2, 2);
        assertThat(TeamBalancer.sizes(1, 2)).containsExactly(1, 0);
    }

    @Test
    @DisplayName("two teams get exactly the Elo expectation the rating calculator uses")
    void twoTeamChancesAreTheEloExpectation() {
        double[] chances = TeamBalancer.winChances(new int[][]{{1500, 1300}, {1100}});

        double expected = EloMath.expectedScore(
                EloMath.effectiveTeamRating(1400, 2), EloMath.effectiveTeamRating(1100, 1));
        assertThat(chances[0]).isCloseTo(expected, offset(1e-12));
        assertThat(chances[0] + chances[1]).isCloseTo(1.0, offset(1e-12));
    }

    @Test
    @DisplayName("an empty team has no chance and the others share it all")
    void emptyTeamHasNoChance() {
        double[] chances = TeamBalancer.winChances(new int[][]{{1000}, {}, {1000}});

        assertThat(chances).containsExactly(new double[]{0.5, 0.0, 0.5}, offset(1e-12));
        assertThat(TeamBalancer.winChances(new int[][]{{}, {}})).containsExactly(0.0, 0.0);
        assertThat(TeamBalancer.spread(new int[][]{{1200}, {}})).isZero();
    }

    @Test
    @DisplayName("very high ratings do not overflow the chance")
    void highRatingsStayFinite() {
        double[] chances = TeamBalancer.winChances(new int[][]{{400_000}, {399_600}});

        assertThat(chances[0]).isCloseTo(10.0 / 11.0, offset(1e-9));
    }

    @Test
    @DisplayName("the join order 1500, 1000, 1400, 1100, 1300, 1200 gives the game 85% for one side; balanced it is 45/55")
    void theWorkedExample() {
        List<Candidate> joinOrder = players(1500, 1000, 1400, 1100, 1300, 1200);

        List<List<Candidate>> game = TeamBalancer.inJoinOrder(joinOrder, 2);
        assertThat(ratingsOf(game.get(0))).containsExactly(1300, 1400, 1500);
        assertThat(TeamBalancer.winChances(TeamBalancer.ratings(game))[0]).isCloseTo(0.849, offset(0.001));

        List<List<Candidate>> balanced = TeamBalancer.split(joinOrder, 2);
        assertThat(balanced).allSatisfy(team -> assertThat(team).hasSize(3));
        assertThat(TeamBalancer.spread(TeamBalancer.ratings(balanced))).isCloseTo(0.0, offset(0.1));
        // 1500 + 1000 + 1200 against 1400 + 1100 + 1300 is one of the two best splits (3700 v 3800).
        assertThat(TeamBalancer.spread(TeamBalancer.ratings(balanced)))
                .isCloseTo(TeamBalancer.spread(new int[][]{{1500, 1000, 1200}, {1400, 1100, 1300}}), offset(1e-12));
    }

    @Test
    @DisplayName("with an odd count the bigger team gets the weaker players, because numbers count too")
    void biggerTeamGetsWeakerPlayers() {
        List<List<Candidate>> balanced = TeamBalancer.split(players(1600, 1500, 1000, 1000, 900), 2);

        assertThat(balanced.get(0)).hasSize(3);
        assertThat(balanced.get(1)).hasSize(2);
        assertThat(TeamBalancer.spread(TeamBalancer.ratings(balanced))).isLessThan(0.1);
    }

    @Test
    @DisplayName("every player is placed exactly once and the sizes are the game's")
    void everyPlayerPlacedOnce() {
        Random random = new Random(7);
        for (int n = 0; n <= 22; n++) {
            for (int teams = 2; teams <= 4; teams++) {
                List<Candidate> players = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    players.add(new Candidate("p" + i, 600 + random.nextInt(1400), random.nextInt(4) == 0));
                }
                List<List<Candidate>> lineUps = TeamBalancer.split(players, teams);
                int[] sizes = TeamBalancer.sizes(n, teams);
                for (int t = 0; t < teams; t++) assertThat(lineUps.get(t)).hasSize(sizes[t]);
                assertThat(lineUps.stream().flatMap(List::stream).map(Candidate::uuid))
                        .containsExactlyInAnyOrderElementsOf(players.stream().map(Candidate::uuid).toList());
            }
        }
    }

    @Test
    @DisplayName("provisional players are spread by count, however their placeholder rating would pull")
    void provisionalPlayersSpreadByCount() {
        List<Candidate> players = List.of(
                new Candidate("a", 1400, false), new Candidate("b", 1400, false),
                new Candidate("c", 1000, false), new Candidate("d", 1000, false),
                new Candidate("new1", 1000, true), new Candidate("new2", 1000, true),
                new Candidate("new3", 1000, true), new Candidate("new4", 1000, true));

        for (int teams : new int[]{2, 3, 4}) {
            List<List<Candidate>> lineUps = TeamBalancer.split(players, teams);
            long[] provisional = lineUps.stream().mapToLong(t -> t.stream().filter(Candidate::provisional).count()).toArray();
            long max = java.util.Arrays.stream(provisional).max().orElse(0);
            long min = java.util.Arrays.stream(provisional).min().orElse(0);
            assertThat(max - min).as("provisional per team over %d teams", teams).isLessThanOrEqualTo(1);
        }
    }

    @Test
    @DisplayName("the search beats the game's order on random lobbies, for two teams and more")
    void searchBeatsJoinOrder() {
        Random random = new Random(42);
        for (int round = 0; round < 200; round++) {
            int teams = 2 + random.nextInt(3);
            int n = teams + random.nextInt(14);
            List<Candidate> players = IntStream.range(0, n)
                    .mapToObj(i -> new Candidate("p" + i, 700 + random.nextInt(1000), false)).toList();
            double game = TeamBalancer.spread(TeamBalancer.ratings(TeamBalancer.inJoinOrder(players, teams)));
            double balanced = TeamBalancer.spread(TeamBalancer.ratings(TeamBalancer.split(players, teams)));
            assertThat(balanced).isLessThanOrEqualTo(game + 1e-9);
        }
    }

    @Test
    @DisplayName("two teams beyond the exhaustive limit still come out close")
    void largeLobbyIsClose() {
        Random random = new Random(3);
        List<Candidate> players = IntStream.range(0, 30)
                .mapToObj(i -> new Candidate("p" + i, 700 + random.nextInt(1000), false)).toList();

        double spread = TeamBalancer.spread(TeamBalancer.ratings(TeamBalancer.split(players, 2)));

        assertThat(spread).isLessThan(0.02);
    }

    @Test
    @DisplayName("a late joiner takes a smallest team, and of those the one that evens the chances")
    void lateJoinerEvensTheChances() {
        // Equal sizes: the strong newcomer goes to the weaker side.
        assertThat(TeamBalancer.joinTeam(new int[][]{{1400, 1300}, {1000, 1100}}, 1500)).isEqualTo(1);
        // Smaller team first, whatever the ratings say, as the game would.
        assertThat(TeamBalancer.joinTeam(new int[][]{{1000, 1000}, {1800}}, 1500)).isEqualTo(1);
        // Equal chances: the first team, as the game would.
        assertThat(TeamBalancer.joinTeam(new int[][]{{1000}, {1000}}, 1000)).isEqualTo(0);
        assertThat(TeamBalancer.joinTeam(new int[][]{{1200}, {}, {}}, 1000)).isEqualTo(1);
    }
}
