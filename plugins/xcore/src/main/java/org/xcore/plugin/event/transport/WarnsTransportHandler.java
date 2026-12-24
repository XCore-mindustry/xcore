package org.xcore.plugin.event.transport;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.service.moderation.warn.WarnOrder;
import org.xcore.plugin.service.moderation.warn.WarnService;
import org.xcore.plugin.service.network.WarnProtocolMapper;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnCreatedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeRequestV1;
import org.xcore.protocol.generated.shared.ActorRefV1;

/**
 * Warns between servers and the bot: carries out the bot's requests to give or take back one, and
 * shows a player here a warn given somewhere else. Warns are shared, so any server can answer; the
 * bot names the one it picked, checks who may ask, and is the only one answered
 * ({@code RedisNetworkBackend.isAllowedBotReply}).
 */
@Singleton
@RequiredArgsConstructor
public class WarnsTransportHandler {
    static final String UNAVAILABLE = "UNAVAILABLE";
    static final String INVALID_REQUEST = "INVALID_REQUEST";

    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final PlayerDataRepository players;
    private final WarnService warns;
    private final WarnNotifier notifier;

    public void registerListeners() {
        network.subscribe(ModerationWarnRequestV1.class, this::warn);
        network.subscribe(ModerationWarnRevokeRequestV1.class, this::revoke);
        network.subscribe(ModerationWarnCreatedV1.class, this::created);
    }

    void warn(ModerationWarnRequestV1 request) {
        if (!isForThisServer(request.server())) return;
        if (isAnonymous(request.actor())) {
            network.respondError(request, INVALID_REQUEST, "The actor has no Discord ID");
            return;
        }
        var order = new WarnOrder(actor(request.actor()), request.reason(), request.requestId(), request.caseNumber(),
                request.caseActionToken());
        warns.warn(() -> players.findByUuid(request.targetUuid()), order).whenComplete((result, error) -> {
            if (error != null) {
                fail(request, "warn " + request.targetUuid(), error);
            } else if (result.isSuccess()) {
                network.respond(request, WarnProtocolMapper.toResponse(request, result.getData().orElseThrow()));
            } else if (result.isPlayerNotFound()) {
                network.respond(request, WarnProtocolMapper.playerNotFound(request));
            } else {
                network.respondError(request, UNAVAILABLE, result.getMessage().orElse("The warn was not stored"));
            }
        });
    }

    void revoke(ModerationWarnRevokeRequestV1 request) {
        if (!isForThisServer(request.server())) return;
        if (isAnonymous(request.actor())) {
            network.respondError(request, INVALID_REQUEST, "The actor has no Discord ID");
            return;
        }
        warns.revoke(request.warnId(), actor(request.actor())).whenComplete((result, error) -> {
            if (error != null) {
                fail(request, "take back warn W-" + request.warnId(), error);
            } else {
                network.respond(request, result.getData()
                        .map(revoked -> WarnProtocolMapper.toResponse(request, revoked))
                        .orElseGet(() -> WarnProtocolMapper.warnNotFound(request)));
            }
        });
    }

    void created(ModerationWarnCreatedV1 event) {
        // The server that gave the warn has shown it already.
        if (!isForThisServer(event.server())) notifier.show(event.target().playerUuid());
    }

    private boolean isForThisServer(String server) {
        return config.server.name.equals(server);
    }

    private static boolean isAnonymous(ActorRefV1 actor) {
        return actor.actorDiscordId() == null || actor.actorDiscordId().isBlank();
    }

    private static ModerationActor actor(ActorRefV1 actor) {
        return ModerationActor.onDiscord(actor.actorName(), actor.actorDiscordId());
    }

    private void fail(Object request, String what, Throwable error) {
        PLog.err("[Warns] Could not " + what + " for the bot", error);
        network.respondError(request, UNAVAILABLE, "The server could not reach its store; see the server log");
    }
}
