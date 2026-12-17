package org.xcore.plugin.gamemode.pvp.balance;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.game.Team;
import mindustry.game.Teams.TeamData;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.PvpConfig.BalanceConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.gamemode.pvp.balance.TeamBalancer.Candidate;
import org.xcore.plugin.gamemode.pvp.rating.MiniPvPLadder;
import org.xcore.plugin.gamemode.pvp.rating.MiniPvPMatchTracker;
import org.xcore.plugin.rating.ladder.Ladder;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.SessionService;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.xcore.plugin.common.PLog.info;

/**
 * Rating-balanced teams for Mini-PvP. When a map starts, the game sets its players aside and
 * empties the player group, loads the map, fires PlayEvent and then hands out every player's team
 * in one go. {@link #startRound()} marks that reload; the first {@link #teamFor} of it works the
 * line-ups out from the roster the game passes along, and every call gives them out. A player
 * joining a running round goes to one of the smallest teams, the one that evens the chances most.
 *
 * <p>Ratings are read from the ladder's cache only: the game thread never waits on storage. A
 * player the cache does not know yet counts as provisional, at the starting rating.</p>
 *
 * <p>Call on the game thread.</p>
 */
@Singleton
@RequiredArgsConstructor
public class MiniPvPBalance {
    private final TomlXcoreConfig config;
    private final MiniPvPLadder miniPvPLadder;
    private final SessionService sessionService;
    private final ObserverService observerService;
    private final MiniPvPMatchTracker matchTracker;

    /** The line-ups the running reload hands out, by player. */
    private final Map<String, Team> plan = new HashMap<>();
    /** Between PlayEvent and the next tick: the game is handing out the teams of a new map. */
    private boolean reloading;
    /** Whether the running reload has worked its line-ups out. */
    private boolean planned;

    /** A team that won although its chance was low. */
    public record Upset(Team team, int percent) {
    }

    /**
     * On PlayEvent, before the game hands out the teams of the new map. The player group is empty
     * at this point, so the line-ups wait for the roster the game hands to the team assigner.
     */
    public void startRound() {
        plan.clear();
        reloading = true;
        planned = false;
    }

    private void plan(Iterable<Player> roster) {
        BalanceConfig settings = settings();
        if (!settings.enabled || excludedMap()) return;
        List<Team> teams = eligibleTeams();
        if (teams.size() < 2) return;

        List<Candidate> players = new ArrayList<>();
        for (Player player : roster) {
            // A spectator by choice stays one; a player knocked out last round plays again.
            if (player.con != null && !observerService.isObserving(sessionService.get(player))) {
                players.add(candidate(player.uuid()));
            }
        }
        if (players.size() < 2) return;

        List<List<Candidate>> game = TeamBalancer.inJoinOrder(players, teams.size());
        List<List<Candidate>> balanced = TeamBalancer.split(players, teams.size());
        double gameSpread = TeamBalancer.spread(TeamBalancer.ratings(game));
        double balancedSpread = TeamBalancer.spread(TeamBalancer.ratings(balanced));
        // Close enough already: the line-ups stay as the game makes them, so nobody is moved for nothing.
        boolean keep = gameSpread <= settings.maxSpreadPercent / 100.0 + 1e-9 || balancedSpread >= gameSpread;
        List<List<Candidate>> chosen = keep ? game : balanced;

        info("MiniPvP balance@: @ players, game order @, balanced @ -> @",
                settings.shadow ? " (shadow)" : "", players.size(), odds(game), odds(balanced),
                keep ? "kept the game order" : "balanced");
        if (settings.shadow) return;
        for (int i = 0; i < teams.size(); i++) {
            for (Candidate player : chosen.get(i)) {
                plan.put(player.uuid(), teams.get(i));
            }
        }
    }

    /** Every tick: the reload is over once the game runs a frame of the new map. */
    public void endReload() {
        if (!reloading) return;
        reloading = false;
        plan.clear();
    }

    /**
     * The team for a player the game is placing, or null to let the game pick. A reconnect is
     * the caller's to handle first: it returns the player to the team the match rates them for.
     *
     * @param players the players the game places together, as its team assigner receives them:
     *                during a map change, everyone it set aside
     */
    public @Nullable Team teamFor(Player player, Iterable<Player> players) {
        if (reloading) {
            if (!planned) {
                planned = true;
                plan(players);
            }
            Team planned = plan.remove(player.uuid());
            return planned != null && planned.data().hasCore() ? planned : null;
        }
        BalanceConfig settings = settings();
        if (!settings.enabled || settings.shadow || excludedMap() || !matchTracker.isInProgress()) return null;
        List<Team> teams = eligibleTeams();
        if (teams.size() < 2) return null;
        int index = TeamBalancer.joinTeam(ratingsOnTeams(teams, player), candidate(player.uuid()).rating());
        return index < 0 ? null : teams.get(index);
    }

    /** Whether players are placed by rating on the map being played. */
    public boolean balancesTeams() {
        return settings().enabled && !settings().shadow && !excludedMap();
    }

    public boolean showOdds() {
        return settings().showOdds;
    }

    /** Each team's chance to win, in percent, from the players on it now; empty with fewer than two teams playing. */
    public Map<Team, Integer> percents(Collection<Team> teams) {
        List<Team> ordered = List.copyOf(teams);
        int[][] ratings = ratingsOnTeams(ordered, null);
        Map<Team, Integer> percents = new LinkedHashMap<>();
        if (playing(ratings) < 2) return percents;
        double[] chances = TeamBalancer.winChances(ratings);
        for (int i = 0; i < ordered.size(); i++) {
            percents.put(ordered.get(i), (int) Math.round(chances[i] * 100));
        }
        return percents;
    }

    /**
     * The win of a team that had little chance, judged by the players who were there from the
     * start, as the round looked when it began. Call before the match is settled, while the
     * cached ratings are still the ones it was played at.
     */
    public Optional<Upset> upset(Team winner) {
        int threshold = settings().upsetPercent;
        if (winner == null || threshold <= 0) return Optional.empty();
        Map<Integer, List<Integer>> byTeam = new TreeMap<>();
        long started = matchTracker.startedAt();
        for (MiniPvPMatchTracker.ParticipantInfo participant : matchTracker.participants().values()) {
            if (participant.joinTime() - started > MiniPvPMatchTracker.PRESENT_AT_START_MS) continue;
            Team team = Team.get(participant.teamId());
            if (team == Team.derelict || observerService.isObserverTeam(team)) continue;
            byTeam.computeIfAbsent(team.id, id -> new ArrayList<>()).add(candidate(participant.uuid()).rating());
        }
        if (byTeam.size() < 2 || !byTeam.containsKey(winner.id)) return Optional.empty();

        List<Integer> ids = List.copyOf(byTeam.keySet());
        int[][] ratings = new int[ids.size()][];
        for (int i = 0; i < ids.size(); i++) {
            ratings[i] = byTeam.get(ids.get(i)).stream().mapToInt(Integer::intValue).toArray();
        }
        double chance = TeamBalancer.winChances(ratings)[ids.indexOf(winner.id)];
        int percent = (int) Math.round(chance * 100);
        return chance * 100 < threshold ? Optional.of(new Upset(winner, percent)) : Optional.empty();
    }

    private BalanceConfig settings() {
        return config.pvp.balance;
    }

    private boolean excludedMap() {
        return Vars.state.map != null && settings().excludes(Vars.state.map.plainName());
    }

    /** The teams the game itself would place a player on, in the game's order. */
    private List<Team> eligibleTeams() {
        List<Team> teams = new ArrayList<>();
        for (TeamData data : Vars.state.teams.getActive()) {
            boolean waveTeam = Vars.state.rules.waves && Vars.state.rules.waveTeam == data.team;
            if (!waveTeam && data.hasCore() && data.team != Team.derelict && !observerService.isObserverTeam(data.team)) {
                teams.add(data.team);
            }
        }
        return teams;
    }

    /** The ratings of the players on each team now, leaving out spectators and {@code placing}. */
    private int[][] ratingsOnTeams(List<Team> teams, @Nullable Player placing) {
        int[][] ratings = new int[teams.size()][];
        for (int i = 0; i < teams.size(); i++) {
            Team team = teams.get(i);
            List<Integer> onTeam = new ArrayList<>();
            Groups.player.each(player -> {
                if (player != placing && player.team() == team && !observerService.isObserving(player)) {
                    onTeam.add(candidate(player.uuid()).rating());
                }
            });
            ratings[i] = onTeam.stream().mapToInt(Integer::intValue).toArray();
        }
        return ratings;
    }

    private Candidate candidate(String uuid) {
        Ladder ladder = miniPvPLadder.ladder();
        boolean provisional = ladder.cachedStanding(uuid)
                .map(standing -> standing.matches() < settings().provisionalMatches)
                .orElse(true);
        return new Candidate(uuid, ladder.cachedRating(uuid), provisional);
    }

    private static int playing(int[][] ratings) {
        int playing = 0;
        for (int[] team : ratings) {
            if (team.length > 0) playing++;
        }
        return playing;
    }

    private static String odds(List<List<Candidate>> lineUps) {
        double[] chances = TeamBalancer.winChances(TeamBalancer.ratings(lineUps));
        StringBuilder text = new StringBuilder();
        for (double chance : chances) {
            if (!text.isEmpty()) text.append('/');
            text.append(String.format(Locale.ROOT, "%.0f", chance * 100));
        }
        return text.toString();
    }
}
