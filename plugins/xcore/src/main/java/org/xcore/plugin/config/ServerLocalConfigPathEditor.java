package org.xcore.plugin.config;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Updates server-local config values using TOML-oriented dotted paths.
 */
public final class ServerLocalConfigPathEditor {
    private static final Map<String, ValueType> PATH_TYPES = createPathTypes();

    private final Gson prettyGson;

    public ServerLocalConfigPathEditor(Gson prettyGson) {
        this.prettyGson = Objects.requireNonNull(prettyGson, "prettyGson must not be null");
    }

    public TomlXcoreConfig update(TomlXcoreConfig config, String fieldPath, String value) {
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(fieldPath, "fieldPath must not be null");
        Objects.requireNonNull(value, "value must not be null");

        String path = fieldPath.trim();
        ValueType valueType = PATH_TYPES.get(path);
        if (valueType == null) {
            return null;
        }

        TomlXcoreConfig workingCopy = prettyGson.fromJson(prettyGson.toJson(config), TomlXcoreConfig.class);
        workingCopy.normalize();

        JsonObject root = JsonParser.parseString(prettyGson.toJson(workingCopy)).getAsJsonObject();
        PathLocation target = resolvePath(root, path);
        if (target == null) {
            return null;
        }

        valueType.apply(target.parent(), target.key(), value, prettyGson);

        TomlXcoreConfig updatedToml = prettyGson.fromJson(root, TomlXcoreConfig.class);
        updatedToml.normalize();
        return updatedToml;
    }

    public static IllegalArgumentException invalidValue(String fieldPath, String expected, String value, Throwable cause) {
        return new IllegalArgumentException(
                "Invalid value '" + value + "' for '" + fieldPath + "' (expected " + expected + ").",
                cause
        );
    }

    public static IllegalArgumentException invalidValue(String fieldPath, String expected, String value) {
        return new IllegalArgumentException(
                "Invalid value '" + value + "' for '" + fieldPath + "' (expected " + expected + ")."
        );
    }

    private static PathLocation resolvePath(JsonObject root, String path) {
        JsonObject current = root;
        String[] segments = path.split("\\.");
        for (int i = 0; i < segments.length - 1; i++) {
            String segment = segments[i];
            if (!current.has(segment) || !current.get(segment).isJsonObject()) {
                return null;
            }
            current = current.getAsJsonObject(segment);
        }

        String key = segments[segments.length - 1];
        if (!current.has(key)) {
            return null;
        }
        return new PathLocation(current, key);
    }

    /** The keys {@code xconfig} may change; the rest of xcore.toml is edited by hand. */
    private static Map<String, ValueType> createPathTypes() {
        Map<String, ValueType> bindings = new LinkedHashMap<>();

        bindings.put("server.name", ValueType.STRING);
        bindings.put("server.public_host_override", ValueType.STRING);
        bindings.put("server.player_limit", ValueType.INT);
        bindings.put("server.game_started_timer", ValueType.BOOLEAN);
        bindings.put("server.auto_start", ValueType.BOOLEAN);
        bindings.put("server.auto_start_gamemode", ValueType.STRING);

        bindings.put("paths.global_config_directory", ValueType.STRING);
        bindings.put("discord.website_link_url", ValueType.STRING);
        bindings.put("discord.channel_id", ValueType.DISCORD_SNOWFLAKE);

        bindings.put("transport.redis.url", ValueType.STRING);
        bindings.put("transport.redis.group_prefix", ValueType.STRING);
        bindings.put("transport.redis.consumer_name", ValueType.STRING);
        bindings.put("transport.redis.reclaim.enabled", ValueType.BOOLEAN);
        bindings.put("transport.redis.reclaim.min_idle_ms", ValueType.LONG);
        bindings.put("transport.redis.reclaim.batch", ValueType.INT);
        bindings.put("transport.redis.dlq.enabled", ValueType.BOOLEAN);
        bindings.put("transport.redis.dlq.max_delivery_attempts", ValueType.INT);
        bindings.put("transport.redis.dlq.prefix", ValueType.STRING);

        bindings.put("event_hub.enabled", ValueType.BOOLEAN);
        bindings.put("event_hub.map_id", ValueType.STRING);

        bindings.put("permissions.trust_native_admins", ValueType.BOOLEAN);

        bindings.put("translation.enabled", ValueType.BOOLEAN);
        bindings.put("translation.pipeline", ValueType.STRING_LIST);
        bindings.put("translation.delivery.mode", ValueType.STRING);
        bindings.put("translation.delivery.deadline_millis", ValueType.INT);
        bindings.put("translation.delivery.late_translation_millis", ValueType.INT);
        bindings.put("translation.limits.max_concurrent_requests", ValueType.INT);
        bindings.put("translation.limits.author_burst", ValueType.INT);
        bindings.put("translation.limits.author_refill_per_minute", ValueType.INT);
        bindings.put("translation.limits.request_timeout_seconds", ValueType.INT);
        bindings.put("translation.prefilter.enabled", ValueType.BOOLEAN);
        bindings.put("translation.prefilter.min_letters", ValueType.INT);
        bindings.put("translation.prefilter.skip_words", ValueType.STRING_LIST);
        bindings.put("translation.channels.remote_global", ValueType.BOOLEAN);
        bindings.put("translation.channels.discord", ValueType.BOOLEAN);
        bindings.put("translation.cache.enabled", ValueType.BOOLEAN);
        bindings.put("translation.cache.ttl_seconds", ValueType.INT);
        bindings.put("translation.cache.max_text_length", ValueType.INT);
        bindings.put("translation.cache.memory_entries", ValueType.INT);
        bindings.put("translation.cache.memory_ttl_seconds", ValueType.INT);
        bindings.put("translation.metrics.enabled", ValueType.BOOLEAN);
        bindings.put("translation.metrics.minute_buckets_enabled", ValueType.BOOLEAN);
        bindings.put("translation.metrics.minute_bucket_ttl_seconds", ValueType.INT);
        bindings.put("translation.llm.preserve_formatting_tokens", ValueType.BOOLEAN);
        bindings.put("translation.llm.structured_output_required", ValueType.BOOLEAN);
        bindings.put("translation.llm.max_input_chars", ValueType.INT);
        bindings.put("translation.llm.max_output_chars", ValueType.INT);
        bindings.put("translation.llm.strip_control_characters", ValueType.BOOLEAN);

        bindings.put("announcements.enabled", ValueType.BOOLEAN);
        bindings.put("announcements.interval_seconds", ValueType.INT);
        bindings.put("announcements.first_delay_seconds", ValueType.INT);
        bindings.put("announcements.use_custom_list", ValueType.BOOLEAN);
        bindings.put("announcements.messages", ValueType.STRING_LIST);

        return bindings;
    }

    private record PathLocation(JsonObject parent, String key) {
    }

    private enum ValueType {
        STRING {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                parent.addProperty(key, value);
            }
        },
        BOOLEAN {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                String trimmed = value.trim();
                if ("true".equalsIgnoreCase(trimmed) || "false".equalsIgnoreCase(trimmed)) {
                    parent.addProperty(key, Boolean.parseBoolean(trimmed));
                    return;
                }

                throw invalidValue(key, "true or false", value);
            }
        },
        LONG {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                try {
                    parent.addProperty(key, Long.parseLong(value.trim()));
                } catch (NumberFormatException e) {
                    throw invalidValue(key, "integer number", value, e);
                }
            }
        },
        DISCORD_SNOWFLAKE {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                String trimmed = value.trim();
                if (trimmed.isEmpty()) {
                    parent.addProperty(key, "0");
                    return;
                }
                for (int i = 0; i < trimmed.length(); i++) {
                    char ch = trimmed.charAt(i);
                    if (ch < '0' || ch > '9') {
                        throw invalidValue(key, "decimal digits", value);
                    }
                }
                try {
                    Long.parseLong(trimmed);
                } catch (NumberFormatException e) {
                    throw invalidValue(key, "signed 64-bit decimal digits", value, e);
                }
                parent.addProperty(key, trimmed);
            }
        },
        INT {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                try {
                    parent.addProperty(key, Integer.parseInt(value.trim()));
                } catch (NumberFormatException e) {
                    throw invalidValue(key, "integer number", value, e);
                }
            }
        },
        STRING_LIST {
            @Override
            void apply(JsonObject parent, String key, String value, Gson gson) {
                parent.add(key, parseStringList(value, gson));
            }
        };

        abstract void apply(JsonObject parent, String key, String value, Gson gson);

        private static JsonArray parseStringList(String value, Gson gson) {
            String trimmed = value.trim();
            if (trimmed.startsWith("[")) {
                try {
                    String[] values = gson.fromJson(trimmed, String[].class);
                    JsonArray array = new JsonArray();
                    if (values != null) {
                        Arrays.stream(values)
                                .filter(Objects::nonNull)
                                .map(String::trim)
                                .filter(entry -> !entry.isEmpty())
                                .forEach(array::add);
                    }
                    return array;
                } catch (RuntimeException e) {
                    throw invalidValue("translation.pipeline", "a comma-separated list or JSON string array", value, e);
                }
            }

            JsonArray array = new JsonArray();
            Arrays.stream(value.split(","))
                    .map(String::trim)
                    .filter(entry -> !entry.isEmpty())
                    .forEach(array::add);
            return array;
        }
    }
}
