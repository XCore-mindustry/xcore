package org.xcore.plugin.vote;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.game.Gamemode;
import mindustry.gen.Player;
import mindustry.maps.Map;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.RoundScope;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.plugin.service.GameStateService;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.session.SessionService;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.state;

/** Starts the votes that skip to another map (rtv) or to the next wave (vnw), or forces them for an admin. */
@Singleton
@RequiredArgsConstructor
public class SkipVoteService {
    private final SessionService sessionService;
    private final TomlXcoreConfig config;
    private final TomlSecretsConfig secretsConfig;
    private final VoteService voteService;
    private final VoteNewWaveFactory voteNewWaveFactory;
    private final VoteRtvFactory voteRtvFactory;
    private final GameStateService gameStateService;
    private final RoundScope roundScope;
    private final MapService mapService;

    public void startRtvSession(Player player, Map target, boolean isManual, boolean forced) {
        var session = sessionService.get(player.uuid());

        if (isFeatureDisabled(Feature.RTV)) {
            session.locale().send("error-feature-disabled");
            return;
        }

        if (voteService.shouldBlockVoteStart(VoteRtv.class, forced)) {
            session.locale().send("error-vote-in-progress");
            return;
        }

        if (forced && voteService.isVoting()) {
            voteService.endVote();
        }

        if (target == null) {
            session.locale().send("error-map-not-found");
            return;
        }

        if (!mapService.isAllowedEventMap(target)) {
            session.locale().send("error-map-not-event");
            return;
        }

        if (forced) {
            switchMapImmediately(target);
            sessionService.broadcast("commands-artv-map-skipped",
                    args("name", target.name(), "nickname", player.coloredName()));
        } else {
            var vote = voteRtvFactory.create(target, isManual);
            voteService.startVote(vote);
            vote.vote(player, 1);
        }
    }

    public void startNewWaveSession(Player player, boolean forced) {
        var session = sessionService.get(player.uuid());

        if (isFeatureDisabled(Feature.VNW)) {
            session.locale().send("error-feature-disabled");
            return;
        }

        if (!state.rules.waves) {
            session.locale().send("error-wave-vote-unavailable");
            return;
        }

        if (voteService.shouldBlockVoteStart(VoteNewWave.class, forced)) {
            session.locale().send("error-vote-in-progress");
            return;
        }

        if (forced && voteService.isVoting()) {
            voteService.endVote();
        }

        if (forced) {
            Vars.logic.skipWave();
            sessionService.broadcast("notification-admin-wave-skip", args("admin", player.coloredName()));
            return;
        }

        var vote = voteNewWaveFactory.create(state.wave);
        voteService.startVote(vote);
        vote.vote(player, 1);
    }

    private void switchMapImmediately(Map target) {
        // Round-scoped: if the world changes during the delay, this switch is no longer wanted.
        roundScope.after(
                secretsConfig.maps.voting.switchDelaySeconds,
                () -> gameStateService.reloadWorld(() -> {
                    Gamemode mode = Gamemode.valueOf(arc.Core.settings.getString("lastServerMode", "survival"));
                    Vars.world.loadMap(target, target.applyRules(mode));
                })
        );
    }

    private boolean isFeatureDisabled(Feature feature) {
        return config.runtime.disabledFeatures.contains(feature.key());
    }
}
