package admintools.ban;

import admintools.ban.BanModel.Draft;
import admintools.ban.BanModel.Past;
import admintools.ban.BanModel.Target;
import admintools.client.ClientSession;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter;
import org.xcore.protocol.packet.mod.ModFeatures;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Only the original target can be submitted.
 *
 * @param rollback how the current server rolls a banned player back, read when the form opens and when it is sent
 */
public record BanTransport(BooleanSupplier connected, BiConsumer<String, String> packet, Consumer<String> chat,
                           Supplier<Rollback> rollback) {
    static final Set<String> PAST_ACTIONS = Set.of("BAN", "MUTE", "KICK", "WARN", "QUARANTINE");

    public enum Rollback {
        /**
         * {@code take_ban_data} says {@code "rollback": true}. The server rolls back the uuid it banned, and only once
         * the ban went through.
         */
        PACKET,
        /**
         * Servers from before the feature handshake: TileLogger's {@code /rollback <pid>} in chat. The command looks
         * the player up by name first, so a nickname that is that number wins.
         */
        CHAT,
        /** The server announced its features and cannot roll back. */
        NONE;

        public static Rollback of(ClientSession session) {
            if (session.supports(ModFeatures.BAN_ROLLBACK)) return PACKET;
            return session.announcedFeatures() ? NONE : CHAT;
        }
    }

    static Target decode(String text) {
        JsonValue json = new JsonReader().parse(text);
        if (json == null || !json.isObject()) throw new IllegalArgumentException("Missing target");
        JsonValue id = json.get("pid");
        if (id == null || !id.isLong() || id.asLong() <= 0 || id.asLong() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid player id");
        }
        String name = optional(json, "name", 1000);
        return new Target(id.asInt(), name == null ? "" : name,
                optional(json, "reason", 1000), optional(json, "duration", 64), history(json.get("history")));
    }

    /** Past sanctions are extra context: a malformed list is dropped rather than blocking the ban form. */
    private static List<Past> history(JsonValue list) {
        if (list == null || !list.isArray()) return List.of();
        var result = new ArrayList<Past>();
        try {
            for (JsonValue item = list.child; item != null && result.size() < 5; item = item.next) {
                String action = optional(item, "action", 16);
                if (action == null || !PAST_ACTIONS.contains(action)) continue;
                JsonValue duration = item.get("duration"), at = item.get("at");
                result.add(new Past(action, text(optional(item, "reason", 1000)), text(optional(item, "admin", 200)),
                        duration != null && duration.isLong() ? duration.asLong() : null,
                        at != null && at.isLong() ? at.asLong() : 0L));
            }
        } catch (IllegalArgumentException invalid) {
            return List.of();
        }
        return result;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String optional(JsonValue json, String key, int maxLength) {
        JsonValue value = json.get(key);
        if (value == null || value.isNull()) return null;
        if (!value.isString() || value.asString().length() > maxLength) throw new IllegalArgumentException(key);
        return value.asString();
    }

    private static String encode(Target target, String reason, String duration, boolean rollback) {
        var json = new JsonValue(JsonValue.ValueType.object);
        json.addChild("pid", new JsonValue(target.pid()));
        json.addChild("name", new JsonValue(target.name()));
        if (reason != null) json.addChild("reason", new JsonValue(reason));
        if (duration != null) json.addChild("duration", new JsonValue(duration));
        if (rollback) json.addChild("rollback", new JsonValue(true));
        return json.toJson(JsonWriter.OutputType.json);
    }

    void cancel(Target target) {
        if (connected.getAsBoolean()) {
            packet.accept("cancel_ban_data", encode(target, target.reason(), target.duration(), false));
        }
    }

    void submit(Target target, Draft draft) {
        if (!connected.getAsBoolean()) return;
        var mode = draft.rollback() ? rollback.get() : Rollback.NONE;
        String payload = encode(target, draft.reason(), draft.duration(), mode == Rollback.PACKET);
        if (mode == Rollback.CHAT) chat.accept("/rollback " + target.pid());
        if (connected.getAsBoolean()) packet.accept("take_ban_data", payload);
    }

    boolean offersRollback() {
        return rollback.get() != Rollback.NONE;
    }
}
