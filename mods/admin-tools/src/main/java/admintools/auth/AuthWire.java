package admintools.auth;

import arc.util.serialization.Json;
import arc.util.serialization.JsonWriter;

/** The plugin uses Gson. Keep the mod's packet codec separate from the global game serializer. */
public final class AuthWire {
    private static final Json json = new Json(JsonWriter.OutputType.json);

    static {
        json.setTypeName(null);
        json.setUsePrototypes(false);
        json.setIgnoreUnknownFields(true);
    }

    private AuthWire() {}

    public static String write(Object packet) {
        return json.toJson(packet, packet.getClass());
    }

    public static <T> T read(Class<T> type, String text) {
        return json.fromJson(type, text);
    }
}
