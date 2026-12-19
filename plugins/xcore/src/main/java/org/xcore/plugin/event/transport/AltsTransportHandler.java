package org.xcore.plugin.event.transport;

import io.avaje.inject.PostConstruct;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.security.alts.AltLookupService;
import org.xcore.plugin.security.alts.AltsProtocol;
import org.xcore.plugin.security.alts.AltsSettings;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.protocol.generated.messages.moderation.ModerationAltsResponseV1Status;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationAltsRequestV1;

import java.time.Instant;

/**
 * Answers the bot's {@code moderation.alts.request}. The ledger is shared, so any server can answer;
 * the bot names the one it picked. The bot checks who may ask, and only its reply stream gets an
 * answer ({@code RedisNetworkBackend.isAllowedAltsReply}). Every lookup that finds an account is
 * logged before its report is sent; an unknown target or a disabled ledger reveals nothing from the
 * ledger and is answered without a log entry.
 */
@Singleton
@RequiredArgsConstructor
public class AltsTransportHandler {
    static final String UNAVAILABLE = "UNAVAILABLE";

    private final NetworkService network;
    private final AltsSettings settings;
    private final AltLookupService lookup;
    private final FindService find;
    private final Async async;

    @PostConstruct
    public void init() {
        registerListeners();
        network.registerReconnectHook(this::registerListeners);
    }

    void registerListeners() {
        network.subscribe(ModerationAltsRequestV1.class, this::handle);
    }

    void handle(ModerationAltsRequestV1 request) {
        String server = settings.server();
        if (!request.server().equals(server)) return;
        if (!settings.enabled()) {
            network.respond(request, AltsProtocol.empty(server, request.requestId(), ModerationAltsResponseV1Status.DISABLED));
            return;
        }
        var actor = request.actor();
        var viewer = new AltLookupService.Viewer(actor == null || actor.actorType() == null ? "unknown" : actor.actorType().value(),
                actor == null ? "bot" : actor.actorName(), actor == null ? null : actor.actorDiscordId(),
                "discord", request.caseNumber());
        boolean weak = Boolean.TRUE.equals(request.includeWeak());
        // The session cache is the game thread's, so the target is resolved there.
        async.main(() -> find.resolvePlayerDataAsync(request.target()).whenComplete((subject, error) -> {
            if (error != null) {
                fail(request, error);
                return;
            }
            if (subject == null) {
                network.respond(request, AltsProtocol.empty(server, request.requestId(), ModerationAltsResponseV1Status.NOT_FOUND));
                return;
            }
            async.supply(() -> lookup.lookup(subject, weak, viewer, server, Instant.now())).future().whenComplete((report, failure) -> {
                if (failure != null) {
                    fail(request, failure);
                } else {
                    network.respond(request, AltsProtocol.found(server, request.requestId(), report));
                }
            });
        }));
    }

    private void fail(ModerationAltsRequestV1 request, Throwable error) {
        PLog.err("[Alts] The lookup of '" + request.target() + "' failed", error);
        network.respondError(request, UNAVAILABLE, "The lookup failed; see the server log");
    }
}
