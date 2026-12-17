package org.xcore.plugin.gamemode.pvp.balance;

import mindustry.Vars;
import mindustry.core.GameState;
import mindustry.game.Team;
import mindustry.game.Teams.TeamData;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.world.blocks.storage.CoreBlock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.gamemode.pvp.rating.MiniPvPLadder;
import org.xcore.plugin.gamemode.pvp.rating.MiniPvPMatchTracker;
import org.xcore.plugin.rating.ladder.Ladder;
import org.xcore.plugin.rating.ladder.LadderStanding;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MiniPvPBalanceTest {
    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final Ladder ladder = mock(Ladder.class);
    private final SessionService sessions = mock(SessionService.class);
    private final ObserverService observers = mock(ObserverService.class);
    private final MiniPvPMatchTracker tracker = new MiniPvPMatchTracker();
    private final Map<String, Integer> ratings = new HashMap<>();
    private MiniPvPBalance balance;
    private GameState originalState;

    @BeforeEach
    void setUp() {
        originalState = Vars.state;
        Vars.state = new GameState();
        Groups.init();
        MiniPvPLadder miniPvPLadder = mock(MiniPvPLadder.class);
        when(miniPvPLadder.ladder()).thenReturn(ladder);
        when(ladder.cachedRating(anyString())).thenAnswer(call -> ratings.getOrDefault(call.<String>getArgument(0), 1000));
        // Everyone the test rates has played enough to count by rating.
        when(ladder.cachedStanding(anyString())).thenAnswer(call -> {
            String uuid = call.getArgument(0);
            return ratings.containsKey(uuid)
                    ? Optional.of(new LadderStanding("minipvp", 1, uuid, ratings.get(uuid), ratings.get(uuid), 20, 10, Map.of(), null))
                    : Optional.empty();
        });
        balance = new MiniPvPBalance(config, miniPvPLadder, sessions, observers, tracker);
        withCore(Team.sharded);
        withCore(Team.crux);
    }

    @AfterEach
    void tearDown() {
        Vars.state = originalState;
        Groups.player.clear();
    }

    private static void withCore(Team team) {
        TeamData data = Vars.state.teams.get(team);
        data.cores.add(mock(CoreBlock.CoreBuild.class));
        // Looking the data up may already have made the team active.
        if (!Vars.state.teams.active.contains(data)) Vars.state.teams.active.add(data);
    }

    private Player join(String uuid, int rating, Team team) {
        ratings.put(uuid, rating);
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        player.con.uuid = uuid;
        player.team(team);
        Groups.player.add(player);
        return player;
    }

    /**
     * A map change as the game runs it: the players are set aside and the player group emptied,
     * PlayEvent fires, and then each set-aside player is placed with the whole roster passed along.
     */
    private Map<String, Team> reload(List<Player> players) {
        Groups.player.clear();
        balance.startRound();
        Map<String, Team> teams = new HashMap<>();
        for (Player player : players) {
            Team team = balance.teamFor(player, players);
            teams.put(player.uuid(), team);
            if (team != null) player.team(team);
        }
        // Each player is back in the group once their client confirms the new world.
        players.forEach(Groups.player::add);
        balance.endReload();
        return teams;
    }

    @Test
    @DisplayName("a new map splits the worked example by rating: the two best players end up apart")
    void newMapIsBalanced() {
        // Join order the game would split 1500+1400+1300 against 1000+1100+1200: 85% for one side.
        List<Player> players = List.of(join("a", 1500, Team.crux), join("b", 1000, Team.crux),
                join("c", 1400, Team.crux), join("d", 1100, Team.crux),
                join("e", 1300, Team.crux), join("f", 1200, Team.crux));

        Map<String, Team> teams = reload(players);

        assertThat(teams.values()).containsOnly(Team.sharded, Team.crux);
        assertThat(teams.values().stream().filter(team -> team == Team.sharded)).hasSize(3);
        assertThat(teams.get("a")).isNotEqualTo(teams.get("c"));
        assertThat(balance.percents(List.of(Team.sharded, Team.crux)).values())
                .allSatisfy(percent -> assertThat(percent).isBetween(40, 60));
    }

    @Test
    @DisplayName("line-ups that are close already stay as the game makes them")
    void closeLineUpsStay() {
        List<Player> players = List.of(join("a", 1000, Team.crux), join("b", 1010, Team.crux),
                join("c", 990, Team.crux), join("d", 1000, Team.crux));

        Map<String, Team> teams = reload(players);

        // The game alternates: the first and third player on one team, the second and fourth on the other.
        Team first = Vars.state.teams.getActive().first().team;
        Team second = first == Team.sharded ? Team.crux : Team.sharded;
        assertThat(teams).containsEntry("a", first).containsEntry("b", second)
                .containsEntry("c", first).containsEntry("d", second);
    }

    @Test
    @DisplayName("in shadow mode and when disabled the game places everyone")
    void shadowAndDisabledLeaveTheGameToIt() {
        List<Player> players = List.of(join("a", 1500, Team.crux), join("b", 1000, Team.crux),
                join("c", 1400, Team.crux), join("d", 1100, Team.crux));

        config.pvp.balance.shadow = true;
        assertThat(reload(players).values()).containsOnlyNulls();
        assertThat(balance.balancesTeams()).isFalse();

        config.pvp.balance.shadow = false;
        config.pvp.balance.enabled = false;
        assertThat(reload(players).values()).containsOnlyNulls();
        tracker.startMatch();
        assertThat(balance.teamFor(join("late", 1500, Team.derelict), Groups.player)).isNull();
    }

    @Test
    @DisplayName("a spectator by choice stays one: the game, not the plan, places them")
    void voluntarySpectatorIsNotPlanned() {
        Player watcher = join("watcher", 1800, Team.crux);
        Session session = mock(Session.class);
        when(sessions.get(watcher)).thenReturn(session);
        when(observers.isObserving(session)).thenReturn(true);
        List<Player> players = List.of(join("a", 1500, Team.crux), join("b", 1000, Team.crux), watcher);

        assertThat(reload(players)).containsEntry("watcher", null);
    }

    @Test
    @DisplayName("a late joiner goes to the smaller team, and between equal ones to the weaker")
    void lateJoinerEvensTheChances() {
        join("a", 1400, Team.sharded);
        join("b", 1300, Team.sharded);
        join("c", 1000, Team.crux);
        join("d", 1100, Team.crux);
        tracker.startMatch();
        balance.endReload();

        assertThat(balance.teamFor(join("strong", 1500, Team.derelict), Groups.player)).isEqualTo(Team.crux);
        join("e", 900, Team.crux);
        assertThat(balance.teamFor(join("next", 1000, Team.derelict), Groups.player)).isEqualTo(Team.sharded);
    }

    @Test
    @DisplayName("nobody is placed by the balance between rounds")
    void noMatchNoPlacement() {
        join("a", 1400, Team.sharded);
        join("c", 1000, Team.crux);
        balance.endReload();

        assertThat(balance.teamFor(join("late", 1500, Team.derelict), Groups.player)).isNull();
    }

    @Test
    @DisplayName("a win by the team that had little chance at the start is an upset, the favourite's is not")
    void upsets() {
        tracker.startMatch();
        long start = tracker.startedAt();
        for (String uuid : List.of("s1", "s2")) {
            ratings.put(uuid, 1500);
            tracker.trackParticipant(new MiniPvPMatchTracker.ParticipantInfo(uuid, uuid, Team.sharded.id, start, 0L));
        }
        for (String uuid : List.of("c1", "c2")) {
            ratings.put(uuid, 1100);
            tracker.trackParticipant(new MiniPvPMatchTracker.ParticipantInfo(uuid, uuid, Team.crux.id, start, 0L));
        }
        // A strong late joiner does not change how the round looked when it began.
        ratings.put("late", 2500);
        tracker.trackParticipant(new MiniPvPMatchTracker.ParticipantInfo("late", "late", Team.crux.id, start + 60_000L, 0L));

        assertThat(balance.upset(Team.crux)).hasValueSatisfying(upset -> {
            assertThat(upset.team()).isEqualTo(Team.crux);
            assertThat(upset.percent()).isEqualTo(9);
        });
        assertThat(balance.upset(Team.sharded)).isEmpty();

        config.pvp.balance.upsetPercent = 0;
        assertThat(balance.upset(Team.crux)).isEmpty();
    }

    @Test
    @DisplayName("chances need two teams with players on them")
    void percentsNeedTwoTeams() {
        join("a", 1400, Team.sharded);

        assertThat(balance.percents(List.of(Team.sharded, Team.crux))).isEmpty();

        join("b", 1400, Team.crux);
        assertThat(balance.percents(List.of(Team.sharded, Team.crux)))
                .containsEntry(Team.sharded, 50).containsEntry(Team.crux, 50);
    }

    @Test
    @DisplayName("players the cache does not know yet count at the starting rating, spread by count")
    void unknownPlayersAreProvisional() {
        when(ladder.cachedRating(any())).thenReturn(1000);
        List<Player> players = List.of(join("a", 1000, Team.crux), join("b", 1000, Team.crux));
        ratings.clear();

        Map<String, Team> teams = reload(players);

        assertThat(teams.values()).containsExactlyInAnyOrder(Team.sharded, Team.crux);
    }
}
