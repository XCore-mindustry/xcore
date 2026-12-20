package admintools.ban;

import admintools.ban.BanModel.Draft;
import admintools.ban.BanModel.Target;
import arc.util.serialization.JsonReader;
import arc.util.serialization.JsonValue;
import arc.util.serialization.JsonWriter;

import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Only the original target can be submitted. A rollback is a separate TileLogger command. */
public record BanTransport(BooleanSupplier connected, BiConsumer<String, String> packet, Consumer<String> chat) {
    static Target decode(String text) {
        JsonValue json = new JsonReader().parse(text);
        if (json == null || !json.isObject()) throw new IllegalArgumentException("Missing target");
        JsonValue id = json.get("pid");
        if (id == null || !id.isLong() || id.asLong() <= 0 || id.asLong() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid player id");
        }
        String name = optional(json, "name", 1000);
        return new Target(id.asInt(), name == null ? "" : name,
                optional(json, "reason", 1000), optional(json, "duration", 64));
    }

    private static String optional(JsonValue json, String key, int maxLength) {
        JsonValue value = json.get(key);
        if (value == null || value.isNull()) return null;
        if (!value.isString() || value.asString().length() > maxLength) throw new IllegalArgumentException(key);
        return value.asString();
    }

    private static String encode(Target target, String reason, String duration) {
        var json = new JsonValue(JsonValue.ValueType.object);
        json.addChild("pid", new JsonValue(target.pid()));
        json.addChild("name", new JsonValue(target.name()));
        if (reason != null) json.addChild("reason", new JsonValue(reason));
        if (duration != null) json.addChild("duration", new JsonValue(duration));
        return json.toJson(JsonWriter.OutputType.json);
    }

    void cancel(Target target) {
        if (connected.getAsBoolean()) {
            packet.accept("cancel_ban_data", encode(target, target.reason(), target.duration()));
        }
    }

    void submit(Target target, Draft draft) {
        if (!connected.getAsBoolean()) return;
        String payload = encode(target, draft.reason(), draft.duration());
        if (draft.rollback()) chat.accept("/rollback " + target.pid());
        if (connected.getAsBoolean()) packet.accept("take_ban_data", payload);
    }
}
