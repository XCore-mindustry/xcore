package tilelogger;

import arc.util.serialization.Json;
import arc.util.serialization.JsonWriter;

/**
 * Game-thread-only wire codec. No polymorphic class hints or omitted default version. It ignores fields it does not
 * know, so a newer client may add optional ones; released strict clients only get fields they know.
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
