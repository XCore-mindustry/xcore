package admintools.history;

import arc.util.serialization.Json;
import arc.util.serialization.JsonWriter;

/**
 * Keep primitive v2 DTOs independent from global game JSON configuration. Unknown fields are skipped, so the server
 * can add one without breaking this client; the client announces this with {@code tolerant-readers}, and a server
 * sends new fields only to clients that did. A {@code "class"} key is just another unknown field.
 */
public final class HistoryWire {
    private static final Json JSON = new Json(JsonWriter.OutputType.json);
    static {
        JSON.setTypeName(null);
        JSON.setUsePrototypes(false);
        JSON.setIgnoreUnknownFields(true);
    }
    private HistoryWire() {}
    public static String write(Object value) {
        return JSON.toJson(value, value.getClass());
    }
    public static <T> T read(Class<T> type, String text) {
        return JSON.fromJson(type, text);
    }
}
