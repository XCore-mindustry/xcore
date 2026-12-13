package org.xcore.plugin.config;

import arc.files.Fi;
import com.fasterxml.jackson.annotation.Nulls;
import tools.jackson.core.JacksonException;
import tools.jackson.dataformat.toml.TomlMapper;

import java.io.IOException;
import java.nio.file.Files;

/**
 * Helper for locating, loading, and defaulting TOML configuration files.
 *
 * <p>Resolution order for each config:</p>
 * <ol>
 *   <li>If the TOML file exists, load it via Jackson TOML.</li>
 *   <li>Else write a commented default TOML template, then load it.</li>
 * </ol>
 *
 * <p>This class is stateless and performs no logging. Callers are responsible
 * for reporting the {@link Source} to startup logs.</p>
 */
public final class ConfigTomlLoader {
    private static final String XCORE_TOML = "xcore.toml";
    private static final String SECRETS_TOML = "secrets.toml";

    /**
     * Jackson binds {@code key = ""} on a table or list field to null; skipping that null keeps the
     * field default, which is what the file means. Bare {@code channel_id = 123} needs no help: an
     * integer binds to the String field as its exact digits.
     */
    private static final TomlMapper MAPPER = PluginConfigLoader.lenientTomlMapper().rebuild()
            .changeDefaultNullHandling(nulls -> nulls.withValueNulls(Nulls.SKIP))
            .build();

    private ConfigTomlLoader() {
    }

    /**
     * Identifies which source was used to produce a configuration object.
     */
    public enum Source {
        /** Loaded from an existing {@code xcore.toml} or {@code secrets.toml}. */
        TOML,
        /** Created from a default template because no config file existed. */
        DEFAULT_TEMPLATE
    }

    /**
     * Result of a config load operation, carrying the resolved object, the
     * source that was used, and the file that was read or created.
     *
     * @param <T> the configuration type, such as {@link TomlXcoreConfig} or {@link TomlSecretsConfig}
     */
    public static final class LoadResult<T> {
        public final T config;
        public final Source source;
        public final Fi file;

        LoadResult(T config, Source source, Fi file) {
            this.config = config;
            this.source = source;
            this.file = file;
        }
    }

    // ------------------------------------------------------------------
    // File resolution
    // ------------------------------------------------------------------

    /**
     * Returns the {@code xcore.toml} file handle inside {@code dataDirectory}.
     *
     * @param dataDirectory the Mindustry data directory
     * @return a {@link Fi} pointing to {@code <dataDirectory>/xcore.toml}
     */
    public static Fi resolveXcoreToml(Fi dataDirectory) {
        return dataDirectory.child(XCORE_TOML);
    }

    /**
     * Returns the {@code secrets.toml} file handle inside the resolved global
     * config directory.
     *
     * @param globalConfigDirectory explicit global directory, or {@code null} to use the user home
     * @return a {@link Fi} pointing to {@code <globalDir>/secrets.toml}
     */
    public static Fi resolveSecretsToml(String globalConfigDirectory) {
        return resolveGlobalDir(globalConfigDirectory).child(SECRETS_TOML);
    }

    // ------------------------------------------------------------------
    // Loading
    // ------------------------------------------------------------------

    /**
     * Loads the server-local configuration following the TOML resolution order.
     *
     * <p>The returned {@link TomlXcoreConfig} is fully normalized.</p>
     *
     * @param dataDirectory the Mindustry data directory
     * @return a {@link LoadResult} containing the resolved {@link TomlXcoreConfig}
     */
    public static LoadResult<TomlXcoreConfig> loadXcoreConfig(Fi dataDirectory) {
        Fi tomlFile = resolveXcoreToml(dataDirectory);
        if (tomlFile.exists()) {
            TomlXcoreConfig toml = readXcoreToml(tomlFile);
            return new LoadResult<>(toml, Source.TOML, tomlFile);
        }

        ConfigTomlTemplateWriter.writeDefaultXcoreToml(tomlFile);
        TomlXcoreConfig toml = readXcoreToml(tomlFile);
        return new LoadResult<>(toml, Source.DEFAULT_TEMPLATE, tomlFile);
    }

    /** Parses and normalizes an existing file without creating templates or writing anything. */
    public static TomlXcoreConfig readXcoreToml(Fi file) {
        TomlXcoreConfig config = readToml(file, TomlXcoreConfig.class);
        config.normalize();
        return config;
    }

    /**
     * Loads the shared global/secrets configuration as the structured TOML DTO following the TOML resolution order.
     *
     * <p>The returned {@link TomlSecretsConfig} is fully normalized.</p>
     *
     * @param globalConfigDirectory explicit global directory, or {@code null} to use the user home
     * @return a {@link LoadResult} containing the resolved {@link TomlSecretsConfig}
     */
    public static LoadResult<TomlSecretsConfig> loadTomlSecretsConfig(String globalConfigDirectory) {
        Fi tomlFile = resolveSecretsToml(globalConfigDirectory);
        if (tomlFile.exists()) {
            return new LoadResult<>(readSecretsToml(tomlFile), Source.TOML, tomlFile);
        }

        ConfigTomlTemplateWriter.writeDefaultSecretsToml(tomlFile);
        return new LoadResult<>(readSecretsToml(tomlFile), Source.DEFAULT_TEMPLATE, tomlFile);
    }

    /** Parses and normalizes an existing file without creating templates or writing anything. */
    public static TomlSecretsConfig readSecretsToml(Fi file) {
        TomlSecretsConfig config = readToml(file, TomlSecretsConfig.class);
        config.normalize();
        return config;
    }

    // ------------------------------------------------------------------
    // Internal helpers
    // ------------------------------------------------------------------

    private static Fi resolveGlobalDir(String globalConfigDirectory) {
        return Fi.get(globalConfigDirectory == null
                ? System.getProperty("user.home")
                : globalConfigDirectory);
    }

    private static <T> T readToml(Fi file, Class<T> type) {
        try {
            return MAPPER.readValue(Files.readString(file.file().toPath()), type);
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException(
                    "Failed to read TOML from " + file.absolutePath() + ": " + e.getMessage(), e);
        }
    }
}
