package org.xcore.plugin.service.network;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.lang.reflect.Method;

/**
 * Reads and writes generated protocol enums by their wire value ({@code "online"}), not by
 * their Java name ({@code ONLINE}). Gson's default enum adapter would turn every wire value into
 * {@code null}, and the generated record would then refuse the payload.
 */
final class ProtocolEnumAdapterFactory implements TypeAdapterFactory {

    private static final String GENERATED_PACKAGE = "org.xcore.protocol.generated.";

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
        Class<? super T> raw = type.getRawType();
        if (!raw.isEnum() || !raw.getName().startsWith(GENERATED_PACKAGE)) return null;
        Method fromValue;
        try {
            fromValue = raw.getMethod("fromValue", String.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
        return (TypeAdapter<T>) new WireValueAdapter((Class) raw, fromValue);
    }

    private static final class WireValueAdapter<E extends Enum<E>> extends TypeAdapter<E> {
        private final Class<E> type;
        private final Method fromValue;

        WireValueAdapter(Class<E> type, Method fromValue) {
            this.type = type;
            this.fromValue = fromValue;
        }

        @Override
        public void write(JsonWriter out, E value) throws IOException {
            if (value == null) out.nullValue();
            else out.value(value.toString());
        }

        @Override
        public E read(JsonReader in) throws IOException {
            if (in.peek() == JsonToken.NULL) {
                in.nextNull();
                return null;
            }
            String value = in.nextString();
            try {
                return type.cast(fromValue.invoke(null, value));
            } catch (ReflectiveOperationException | IllegalArgumentException e) {
                // An unknown value reads as null: the record's own checks then reject the payload.
                return null;
            }
        }
    }
}
