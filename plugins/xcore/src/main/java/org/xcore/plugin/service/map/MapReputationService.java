package org.xcore.plugin.service.map;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.gen.Player;
import mindustry.maps.Map;
import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ForkJoinPool;

/** Players' likes and dislikes of a map: applied at once, saved in the background, undone if saving fails. */
@Singleton
@RequiredArgsConstructor
public class MapReputationService {
    private static final int NEW_VOTE_REPUTATION_DELTA = 1;
    private static final int CHANGED_VOTE_REPUTATION_DELTA = 2;
    private static final double POPULARITY_PER_REPUTATION = 2.0;

    private final MapDataRepository mapDataRepository;
    private final SessionService sessionService;
    private final PlayerDataRepository playerDataRepository;

    /** Rates the map being played, creating its record first if it has none. */
    public void handleReputation(Player player, boolean like) {
        if (Vars.state.map == null || player == null) return;
        Map currentMap = Vars.state.map;
        String name = currentMap.plainName();
        String file = currentMap.file != null ? currentMap.file.name() : name;
        String author = currentMap.author();
        String mode = (Vars.state.rules != null && Vars.state.rules.mode() != null)
                ? Vars.state.rules.mode().name()
                : "survival";

        mapDataRepository.findExistingAsync(name, file, author, mode)
                .thenCompose(existing -> existing != null
                        ? CompletableFuture.completedFuture(existing)
                        : CompletableFuture.supplyAsync(
                                () -> mapDataRepository.findOrCreate(name, file, author, mode),
                                ForkJoinPool.commonPool()))
                .thenAccept(map -> MainThreadDispatcher.mindustry().execute(() -> handleReputation(player, like, false, map)))
                .exceptionally(err -> {
                    arc.util.Log.err("Failed to resolve map for reputation vote: @", err.getMessage());
                    return null;
                });
    }

    public void handleReputation(Player player, boolean like, boolean isRevoking, MapData map) {
        if (player == null || map == null || map.id == null) return;
        var session = sessionService.get(player.uuid());
        if (session == null || session.data == null || session.data.mapVotes == null) return;
        String mapKey = map.id.toString();
        Boolean previousVote = session.data.mapVotes.get(mapKey);

        VoteDelta delta;
        if (isRevoking) {
            if (previousVote == null) return;
            int reputationDelta = previousVote ? -NEW_VOTE_REPUTATION_DELTA : NEW_VOTE_REPUTATION_DELTA;
            delta = new VoteDelta(reputationDelta, reputationDelta * POPULARITY_PER_REPUTATION,
                    previousVote ? -1 : 0, previousVote ? 0 : -1, "like-map-revoked");
        } else if (Boolean.valueOf(like).equals(previousVote)) {
            session.locale().send("error-already-voted");
            return;
        } else {
            delta = buildVoteDelta(previousVote, like);
        }

        applyVoteDelta(map, delta, 1);
        session.locale().send(delta.messageKey());
        if (isRevoking) {
            session.data.mapVotes.remove(mapKey);
            playerDataRepository.removeMapVoteAsync(session.data.uuid, mapKey);
        } else {
            session.data.mapVotes.put(mapKey, like);
            playerDataRepository.putMapVoteAsync(session.data.uuid, mapKey, like);
        }

        mapDataRepository.applyVoteAsync(map.id, delta.reputationDelta(), delta.popularityDelta(), delta.likeDelta(), delta.dislikeDelta())
                .exceptionally(err -> {
                    arc.util.Log.err(isRevoking ? "Failed to persist vote revocation for @: @" : "Failed to persist map vote for @: @",
                            map.id, err.getMessage());
                    MainThreadDispatcher.mindustry().execute(() -> {
                        applyVoteDelta(map, delta, -1);
                        if (session.data != null && session.data.mapVotes != null) {
                            if (previousVote == null) session.data.mapVotes.remove(mapKey);
                            else session.data.mapVotes.put(mapKey, previousVote);
                        }
                    });
                    return false;
                });
    }

    private VoteDelta buildVoteDelta(Boolean previousVote, boolean like) {
        int reputationMagnitude = previousVote == null ? NEW_VOTE_REPUTATION_DELTA : CHANGED_VOTE_REPUTATION_DELTA;
        int reputationDelta = like ? reputationMagnitude : -reputationMagnitude;
        double popularityDelta = reputationDelta * POPULARITY_PER_REPUTATION;
        int likeDelta = like ? 1 : previousVote != null ? -1 : 0;
        int dislikeDelta = like ? previousVote != null ? -1 : 0 : 1;
        String messageKey = like
                ? previousVote != null ? "like-map-changed" : "like-map-success"
                : previousVote != null ? "dislike-map-changed" : "dislike-map-success";
        return new VoteDelta(reputationDelta, popularityDelta, likeDelta, dislikeDelta, messageKey);
    }

    /** {@code sign} -1 undoes a delta applied earlier. */
    private static void applyVoteDelta(MapData map, VoteDelta delta, int sign) {
        map.reputation += sign * delta.reputationDelta();
        map.popularity += sign * delta.popularityDelta();
        map.like += sign * delta.likeDelta();
        map.dislike += sign * delta.dislikeDelta();
    }

    private record VoteDelta(int reputationDelta, double popularityDelta, int likeDelta, int dislikeDelta, String messageKey) {
    }
}
