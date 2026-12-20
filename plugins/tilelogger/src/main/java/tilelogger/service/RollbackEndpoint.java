package tilelogger.service;

import arc.func.Cons2;
import arc.util.Log;
import arc.util.Strings;
import mindustry.core.NetServer;
import mindustry.gen.Call;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.xcore.plugin.cloud.exception.XCoreCommandException;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.session.SessionService;
import tilelogger.HistoryWire;
import tilelogger.PlayerDescriptor;
import tilelogger.Rect;
import tilelogger.TileLogger;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.xcore.plugin.model.PlayerPids;

import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

/** One in-flight lookup or one single-use preview per connection. All state belongs to the game thread. */
final class RollbackEndpoint {
    private record Ticket(String token, long expires, PlayerDescriptor target, Rect area, long cutoff,
                          List<RollbackPlan.Row> rows) {}
    private static final class Slot {
        final long started = System.nanoTime();
        final NetConnection owner;
        Ticket ticket;

        Slot(NetConnection owner) { this.owner = owner; }
    }

    private final TileLoggerService service;
    private final PlayerDataRepository repository;
    private final SessionService sessions;
    private final Async async;
    private final Map<String, Slot> slots = new HashMap<>();
    private final Cons2<Player, String> hello = this::announce;
    private final Cons2<Player, String> preview = (p, data) -> handle(p, data, false);
    private final Cons2<Player, String> apply = (p, data) -> handle(p, data, true);

    RollbackEndpoint(TileLoggerService service, PlayerDataRepository repository, SessionService sessions, Async async) {
        this.service = service;
        this.repository = repository;
        this.sessions = sessions;
        this.async = async;
    }

    void register(NetServer server) {
        server.addPacketHandler(HELLO, hello);
        server.addPacketHandler(PREVIEW, preview);
        server.addPacketHandler(APPLY, apply);
    }

    void unregister(NetServer server) {
        server.getPacketHandlers(HELLO).remove(hello, true);
        server.getPacketHandlers(PREVIEW).remove(preview, true);
        server.getPacketHandlers(APPLY).remove(apply, true);
        clear();
    }

    private void announce(Player player, String session) {
        if (service.useAdminTools(player) && TileLogger.isLive() && TileLogger.sessionId().equals(session))
            Call.clientPacketReliable(player.con, READY, session);
    }

    void remove(String uuid) { slots.remove(uuid); }
    void clear() { slots.clear(); }

    private boolean allowed(Player player) {
        var session = sessions.get(player.uuid());
        return player.admin && session != null && session.player == player && service.useAdminTools(player)
                && session.has(PermissionNodes.MINDUSTRY_ADMIN);
    }

    private void handle(Player player, String data, boolean applying) {
        if (!allowed(player)) {
            remove(player.uuid());
            return;
        }
        if (data == null || data.length() > 1024) return;
        Preview query;
        Apply confirm;
        try {
            query = applying ? null : HistoryWire.read(Preview.class, data);
            confirm = applying ? HistoryWire.read(Apply.class, data) : null;
        } catch (RuntimeException invalid) {
            return;
        }
        if (query == null && confirm == null) return;
        Result reply = new Result();
        reply.id = applying ? confirm.id : query.id;
        reply.session = applying ? confirm.session : query.session;
        if (reply.id <= 0 || reply.session == null || reply.session.length() > 64) return;
        if (!TileLogger.isLive() || !reply.session.equals(TileLogger.sessionId())) {
            send(player, reply, "stale");
            return;
        }
        try {
            service.requireWritable();
            if (applying) commit(player, confirm, reply);
            else request(player, query, reply);
        } catch (RuntimeException error) {
            failure(player, reply, error);
        }
    }

    private void request(Player player, Preview query, Result reply) {
        if (!PlayerPids.isAssigned(query.pid) || query.minutes < 1 || query.minutes > MAX_MINUTES
                || query.x1 > query.x2 || query.y1 > query.y2) {
            send(player, reply, "invalid");
            return;
        }
        Rect area = TileLoggerService.checkedRect(new Rect(query.x1, query.y1, query.x2, query.y2));
        String owner = player.uuid();
        var last = slots.get(owner);
        var slot = new Slot(player.con);
        if (last != null && slot.owner == last.owner && slot.started - last.started < TimeUnit.MILLISECONDS.toNanos(500)) {
            send(player, reply, "busy");
            return;
        }
        slots.put(owner, slot);
        long cutoff = Math.max(0, TileLogger.duration() - query.minutes * 60L);
        // A numeric name must never shadow a PID. No "all", UUID or name fallback here.
        async.onMain(repository.findByPidAsync(query.pid), (target, error) -> {
            if (slots.get(owner) != slot || player.con != slot.owner || !allowed(player)) return;
            if (error != null || target == null || target.uuid == null || target.uuid.isBlank()
                    || target.pid != query.pid) {
                send(player, reply, error != null ? "error" : "missing");
                return;
            }
            try {
                service.requireWritable();
                try (var plan = RollbackPlan.open(area, target.uuid, -1, cutoff)) {
                    String name = Strings.stripColors(target.nickname == null ? "" : target.nickname)
                            .replace('\n', ' ').replace('\r', ' ');
                    reply.name = name.substring(0, Math.min(64, name.length()));
                    reply.rows = plan.displayRows();
                    reply.token = UUID.randomUUID().toString();
                    long expires = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(PREVIEW_TTL_MILLIS);
                    slot.ticket = new Ticket(reply.token, expires,
                            new PlayerDescriptor(reply.name, target.uuid, query.pid), area, cutoff, plan.rows());
                    send(player, reply, "preview");
                }
            } catch (RuntimeException failure) {
                failure(player, reply, failure);
            }
        });
    }

    private void commit(Player player, Apply request, Result reply) {
        var slot = slots.get(player.uuid());
        Ticket ticket = slot == null || slot.owner != player.con ? null : slot.ticket;
        if (ticket == null || !ticket.token.equals(request.token)) {
            send(player, reply, "stale");
            return;
        }
        slot.ticket = null;
        if (System.nanoTime() - ticket.expires >= 0 || !RollbackPlan.validMask(ticket.rows, request.mask)) {
            send(player, reply, "stale");
            return;
        }
        try (var plan = RollbackPlan.open(ticket.area, ticket.target.uuid, -1, ticket.cutoff)) {
            if (!ticket.rows.equals(plan.rows())) {
                send(player, reply, "stale");
                return;
            }
            reply.applied = service.execute(player, ticket.target, plan, request.mask, false);
            send(player, reply, "done");
        }
    }

    private static void failure(Player player, Result reply, RuntimeException failure) {
        String status = "error";
        if (failure instanceof XCoreCommandException command) {
            status = switch (command.getKey()) {
                case "tilelogger-error-payload" -> "payload";
                case "tilelogger-error-mutations", "tilelogger-error-plan" -> "limit";
                case "tilelogger-error-coordinates" -> "invalid";
                default -> "error";
            };
        } else Log.err("[TileLogger] Visual rollback failed", failure);
        send(player, reply, status);
    }

    private static void send(Player player, Result reply, String status) {
        reply.status = status;
        String encoded = HistoryWire.write(reply);
        if (encoded.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            reply.rows = null;
            reply.status = "limit";
            encoded = HistoryWire.write(reply);
        }
        Call.clientPacketReliable(player.con, RESULT, encoded);
    }
}
