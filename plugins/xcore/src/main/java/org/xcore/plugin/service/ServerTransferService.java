package org.xcore.plugin.service;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Call;
import org.xcore.plugin.service.ServerRegistryService.ServerStatus;
import org.xcore.plugin.session.Session;

import java.util.Map;

import static com.ospx.flubundle.Bundle.args;

/**
 * Moves a player to another server of the network. The server browser, the friends list,
 * {@code /join} and {@code /follow} all go through here, so they refuse for the same reasons.
 * <p>
 * The player count comes from the target's last heartbeat and can be a few seconds old; the
 * target's own ingress check has the last word, as it always had.
 */
@Singleton
@RequiredArgsConstructor
public class ServerTransferService {

    private final ServerRegistryService registry;

    /** Whether a player could move to a server right now, and if not, why. */
    public sealed interface Check {
        /** The server can be joined. */
        record Allowed(ServerStatus target) implements Check {}
        /** No server by that name is online. */
        record Unknown(String server) implements Check {}
        /** The player is already there. */
        record AlreadyHere(ServerStatus target) implements Check {}
        /** The server stopped sending heartbeats. */
        record Offline(ServerStatus target) implements Check {}
        /** Every slot is taken and the player is not an admin. */
        record Full(ServerStatus target) implements Check {}

        default boolean allowed() {
            return this instanceof Allowed;
        }

        /** The bundle key that explains a refusal, or {@code null} when the move is allowed. */
        default String refusalKey() {
            return switch (this) {
                case Allowed ignored -> null;
                case Unknown ignored -> "player-servers-not-found";
                case AlreadyHere ignored -> "player-servers-already-connected";
                case Offline ignored -> "player-servers-offline";
                case Full ignored -> "player-servers-full";
            };
        }

        default Map<String, Object> refusalArgs() {
            return switch (this) {
                case Allowed a -> args("server", a.target().template().name());
                case Unknown u -> args("server", u.server());
                case AlreadyHere a -> args("server", a.target().template().name());
                case Offline o -> args("server", o.target().template().name());
                case Full f -> args("server", f.target().template().name());
            };
        }
    }

    /** Checks a move without making it, for menus that show why a button is disabled. */
    public Check check(String server, boolean admin) {
        var found = registry.findServer(server);
        if (found.isEmpty()) return new Check.Unknown(server == null ? "" : server);
        ServerStatus target = found.get();
        if (target.isCurrent()) return new Check.AlreadyHere(target);
        if (!target.online()) return new Check.Offline(target);
        if (target.isFull() && !admin) return new Check.Full(target);
        return new Check.Allowed(target);
    }

    /**
     * Checks the move and makes it when allowed. A refusal is returned untold: the caller
     * decides whether it goes to chat, to a menu, or both.
     */
    public Check transfer(Session session, String server) {
        Check check = check(server, session.player.admin);
        if (check instanceof Check.Allowed(ServerStatus target) && session.player.con != null) {
            session.locale().send("player-servers-transferring", args("server", target.template().name()));
            Log.info("Transferring player @ to @ (@:@)", session.player.plainName(), target.template().name(),
                    target.host(), target.template().port());
            Call.connect(session.player.con, target.host(), target.template().port());
        }
        return check;
    }
}
