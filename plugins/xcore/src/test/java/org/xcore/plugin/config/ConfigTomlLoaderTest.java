package org.xcore.plugin.config;

import arc.files.Fi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigTomlLoaderTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("loadXcoreConfig returns TOML source when xcore.toml exists")
    void loadXcoreConfig_returnsTomlSource_whenTomlExists() throws IOException {
        Path tomlPath = tempDir.resolve("xcore.toml");
        Files.writeString(tomlPath, """
                version = 1

                [server]
                name = "test-server"
                player_limit = 42
                """);

        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> result = ConfigTomlLoader.loadXcoreConfig(dataDir);

        assertThat(result.source).isEqualTo(ConfigTomlLoader.Source.TOML);
        assertThat(result.file.name()).isEqualTo("xcore.toml");
        assertThat(result.config.server.name).isEqualTo("test-server");
        assertThat(result.config.server.playerLimit).isEqualTo(42);
    }

    @Test
    @DisplayName("loadXcoreConfig preserves bare numeric Discord snowflake from existing TOML")
    void loadXcoreConfig_preservesBareNumericDiscordSnowflake() throws IOException {
        Path tomlPath = tempDir.resolve("xcore.toml");
        Files.writeString(tomlPath, """
                version = 1

                [discord]
                channel_id = 1099650307396476958
                """);

        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> result = ConfigTomlLoader.loadXcoreConfig(dataDir);

        assertThat(result.config.discord.channelId).isEqualTo("1099650307396476958");
        assertThat(result.config.discord.channelIdAsLong()).isEqualTo(1099650307396476958L);
    }

    @Test
    @DisplayName("loadXcoreConfig returns DEFAULT_TEMPLATE source and creates file when neither exists")
    void loadXcoreConfig_returnsDefaultTemplateSource_whenNeitherExists() {
        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> result = ConfigTomlLoader.loadXcoreConfig(dataDir);

        assertThat(result.source).isEqualTo(ConfigTomlLoader.Source.DEFAULT_TEMPLATE);
        assertThat(result.file.name()).isEqualTo("xcore.toml");
        assertThat(result.file.exists()).isTrue();
        assertThat(result.config.server.name).isEqualTo("server");
        assertThat(result.config.server.playerLimit).isEqualTo(30);
        assertThat(result.config.server.autoStart).isFalse();
        assertThat(result.config.server.autoStartGamemode).isEqualTo("survival");
    }

    @Test
    @DisplayName("loadXcoreConfig reads auto_start and auto_start_gamemode from TOML")
    void loadXcoreConfig_readsAutoStartFromToml() throws IOException {
        Path tomlPath = tempDir.resolve("xcore.toml");
        Files.writeString(tomlPath, """
                version = 1

                [server]
                auto_start = true
                auto_start_gamemode = "pvp"
                """);

        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> result = ConfigTomlLoader.loadXcoreConfig(dataDir);

        assertThat(result.source).isEqualTo(ConfigTomlLoader.Source.TOML);
        assertThat(result.config.server.autoStart).isTrue();
        assertThat(result.config.server.autoStartGamemode).isEqualTo("pvp");
    }

    @Test
    @DisplayName("loadTomlSecretsConfig returns TOML source when secrets.toml exists")
    void loadTomlSecretsConfig_returnsTomlSource_whenTomlExists() throws IOException {
        Path tomlPath = tempDir.resolve("secrets.toml");
        Files.writeString(tomlPath, """
                version = 1

                [database]
                mongo_connection_string = "mongodb://toml:27017"
                name = "toml-db"
                """);

        ConfigTomlLoader.LoadResult<TomlSecretsConfig> result = ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString());

        assertThat(result.source).isEqualTo(ConfigTomlLoader.Source.TOML);
        assertThat(result.file.name()).isEqualTo("secrets.toml");
        assertThat(result.config.database.mongoConnectionString).isEqualTo("mongodb://toml:27017");
        assertThat(result.config.database.name).isEqualTo("toml-db");
    }

    @Test
    @DisplayName("loadTomlSecretsConfig returns DEFAULT_TEMPLATE source and creates file when neither exists")
    void loadTomlSecretsConfig_returnsDefaultTemplateSource_whenNeitherExists() {
        ConfigTomlLoader.LoadResult<TomlSecretsConfig> result = ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString());

        assertThat(result.source).isEqualTo(ConfigTomlLoader.Source.DEFAULT_TEMPLATE);
        assertThat(result.file.name()).isEqualTo("secrets.toml");
        assertThat(result.file.exists()).isTrue();
        assertThat(result.config.database.mongoConnectionString).isEqualTo("");
        assertThat(result.config.database.name).isEqualTo("");
    }

    @Test
    @DisplayName("loaders ignore the legacy [ip_reputation] section removed in v4.4.0")
    void loaders_ignoreLegacyIpReputationSection() throws IOException {
        Files.writeString(tempDir.resolve("xcore.toml"), """
                version = 1

                [ip_reputation]
                enabled = true
                block_proxy = false
                cache_ttl_seconds = 7200

                [server]
                name = "legacy-ip-rep"
                """);
        Files.writeString(tempDir.resolve("secrets.toml"), """
                version = 1

                [ip_reputation.provider]
                base_url = "http://ip-api.example.com/json"
                timeout_seconds = 20
                max_retries = 5
                rate_limit_per_minute = 60

                [database]
                mongo_connection_string = "mongodb://toml:27017"
                name = "toml-db"
                """);

        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> xcore = ConfigTomlLoader.loadXcoreConfig(dataDir);
        ConfigTomlLoader.LoadResult<TomlSecretsConfig> secrets =
                ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString());

        assertThat(xcore.source).isEqualTo(ConfigTomlLoader.Source.TOML);
        assertThat(xcore.config.server.name).isEqualTo("legacy-ip-rep");
        assertThat(secrets.source).isEqualTo(ConfigTomlLoader.Source.TOML);
        assertThat(secrets.config.database.mongoConnectionString).isEqualTo("mongodb://toml:27017");
    }

    @Test
    @DisplayName("loaders tolerate unknown sections and default missing ones")
    void loaders_tolerateUnknownSectionsAndMissingFields() throws IOException {
        Files.writeString(tempDir.resolve("xcore.toml"), """
                version = 1

                [some_future_section]
                yet_unknown_key = "value"

                [server]
                name = "lenient-load"
                """);
        Files.writeString(tempDir.resolve("secrets.toml"), """
                version = 1

                [brand_new_section]
                mystery = true
                """);

        Fi dataDir = new Fi(tempDir.toFile());
        ConfigTomlLoader.LoadResult<TomlXcoreConfig> xcore = ConfigTomlLoader.loadXcoreConfig(dataDir);
        ConfigTomlLoader.LoadResult<TomlSecretsConfig> secrets =
                ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString());

        assertThat(xcore.config.server.name).isEqualTo("lenient-load");
        assertThat(xcore.config.translation.enabled).isTrue();
        assertThat(secrets.config.externalLinks.discordUrl).isEqualTo("https://discord.gg/RUMCCa9QAC");
    }

    private static final String EVERY_XCORE_SECTION_EMPTY = """
            [statistics]
            [server]
            [paths]
            [discord]
            [transport]
            [transport.redis]
            [transport.redis.reclaim]
            [transport.redis.dlq]
            [runtime]
            [event_hub]
            [telemetry]
            [translation]
            [translation.cache]
            [translation.metrics]
            [translation.llm]
            [translation.delivery]
            [translation.limits]
            [translation.prefilter]
            [translation.channels]
            [announcements]
            [permissions]
            """;

    private static final String EVERY_SECRETS_SECTION_EMPTY = """
            [database]
            [external_links]
            [moderation]
            [moderation.votekick]
            [chat]
            [chat.global]
            [maps]
            [maps.voting]
            [maps.checks]
            [maps.checks.severities]
            [maps.checks.profiles]
            [maps.trash]
            [pagination]
            [messages]
            [messages.history]
            [messages.private]
            [translation]
            [translation.providers]
            [rating]
            [rating.seasons]
            [cases]
            [cases.reports]
            [cases.notices]
            """;

    // TOML has no null, but Jackson binds `key = ""` on a table or list field to null.
    private static final String EVERY_XCORE_TABLE_BLANK = """
            statistics = ""
            server = ""
            paths = ""
            discord = ""
            transport = ""
            runtime = ""
            event_hub = ""
            telemetry = ""
            translation = ""
            announcements = ""
            permissions = ""
            """;

    private static final String EVERY_NESTED_XCORE_TABLE_BLANK = """
            [transport]
            redis = ""
            [runtime]
            disabled_commands = ""
            disabled_features = ""
            [translation]
            pipeline = ""
            cache = ""
            metrics = ""
            llm = ""
            delivery = ""
            limits = ""
            prefilter = ""
            channels = ""
            [announcements]
            messages = ""
            """;

    private static final String EVERY_LEAF_XCORE_TABLE_BLANK = """
            [transport.redis]
            reclaim = ""
            dlq = ""
            [translation.prefilter]
            skip_words = ""
            """;

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"", EVERY_XCORE_SECTION_EMPTY, EVERY_XCORE_TABLE_BLANK, EVERY_NESTED_XCORE_TABLE_BLANK,
            EVERY_LEAF_XCORE_TABLE_BLANK})
    @DisplayName("an empty xcore.toml, or one with every section empty or blank, loads the defaults")
    void emptyXcoreToml_loadsDefaults(String content) throws IOException {
        Files.writeString(tempDir.resolve("xcore.toml"), content);

        TomlXcoreConfig config = ConfigTomlLoader.loadXcoreConfig(new Fi(tempDir.toFile())).config;

        TomlXcoreConfig expected = new TomlXcoreConfig();
        expected.normalize();
        assertThat(config).usingRecursiveComparison().isEqualTo(expected);
        // Blank optional strings become null; everything else keeps the field default.
        assertThat(config.server.publicHostOverride).isNull();
        assertThat(config.paths.globalConfigDirectory).isNull();
        assertThat(config.telemetry.nodeId).isNull();
        assertThat(config.server.name).isEqualTo("server");
        assertThat(config.statistics.historyOwner).isEqualTo("map");
        assertThat(config.discord.channelIdAsLong()).isZero();
        assertThat(config.transport.redis.reclaim.minIdleMs).isEqualTo(15000L);
        assertThat(config.transport.redis.dlq.prefix).isEqualTo("xcore:dlq");
        assertThat(config.runtime.disabledCommands).isEmpty();
        assertThat(config.translation.pipeline).containsExactly("google");
        assertThat(config.translation.delivery.lateTranslationMillis).isEqualTo(10000);
        assertThat(config.translation.prefilter.skipWords).hasSize(21).contains("gg", "np");
        assertThat(config.announcements.messages).containsExactlyElementsOf(new TomlXcoreConfig.AnnouncementConfig().messages);
        assertThat(config.permissions.trustNativeAdmins).isFalse();
    }

    private static final String EVERY_SECRETS_TABLE_BLANK = """
            database = ""
            external_links = ""
            moderation = ""
            chat = ""
            maps = ""
            pagination = ""
            messages = ""
            translation = ""
            rating = ""
            cases = ""
            """;

    private static final String EVERY_NESTED_SECRETS_TABLE_BLANK = """
            [moderation]
            votekick = ""
            [chat]
            global = ""
            [maps]
            voting = ""
            checks = ""
            trash = ""
            [messages]
            history = ""
            private = ""
            [translation]
            providers = ""
            [rating]
            seasons = ""
            [cases]
            reports = ""
            notices = ""
            """;

    private static final String EVERY_LEAF_SECRETS_TABLE_BLANK = """
            [maps.checks]
            severities = ""
            profiles = ""
            [translation.providers]
            google = ""
            [rating.seasons]
            notice_thresholds = ""
            """;

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"", EVERY_SECRETS_SECTION_EMPTY, EVERY_SECRETS_TABLE_BLANK, EVERY_NESTED_SECRETS_TABLE_BLANK,
            EVERY_LEAF_SECRETS_TABLE_BLANK})
    @DisplayName("an empty secrets.toml, or one with every section empty or blank, loads the defaults")
    void emptySecretsToml_loadsDefaults(String content) throws IOException {
        Files.writeString(tempDir.resolve("secrets.toml"), content);

        TomlSecretsConfig config = ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString()).config;

        TomlSecretsConfig expected = new TomlSecretsConfig();
        expected.normalize();
        assertThat(config).usingRecursiveComparison().isEqualTo(expected);
        assertThat(config.database.name).isEmpty();
        assertThat(config.moderation.votekick.minPlayTimeMinutes).isEqualTo(60);
        assertThat(config.chat.global.minPlayTimeMinutes).isEqualTo(240);
        assertThat(config.maps.voting.switchDelaySeconds).isEqualTo(10);
        assertThat(config.maps.checks.severities).isEmpty();
        assertThat(config.maps.checks.profiles).containsOnlyKeys("tower-defense");
        assertThat(config.maps.checks.profiles.get("tower-defense").roadFloor).isEqualTo("metal-tiles-2");
        assertThat(config.maps.trash.retentionDays).isEqualTo(30);
        assertThat(config.messages.privateMessages.maxLength).isEqualTo(300);
        assertThat(config.translation.providers).containsOnlyKeys("google");
        assertThat(config.translation.providers.get("google").timeoutSeconds).isEqualTo(15);
        assertThat(config.rating.seasons.noticeThresholds).containsExactly("7d", "3d", "24h", "1h");
        assertThat(config.cases.reports.enabled).isFalse();
        assertThat(config.cases.notices.maxPerJoin).isEqualTo(5);
    }

    @Test
    @DisplayName("a blank list in a translation provider loads as no languages")
    void blankProviderLanguages_loadAsEmpty() throws IOException {
        Files.writeString(tempDir.resolve("secrets.toml"), """
                [translation.providers.google]
                supported_languages = ""
                """);

        TomlSecretsConfig config = ConfigTomlLoader.loadTomlSecretsConfig(tempDir.toString()).config;

        assertThat(config.translation.providers.get("google").supportedLanguages).isNotNull().isEmpty();
    }

    @Test
    @DisplayName("resolveXcoreToml points to xcore.toml in data directory")
    void resolveXcoreToml_pointsToCorrectFile() {
        Fi dataDir = new Fi(tempDir.toFile());
        Fi resolved = ConfigTomlLoader.resolveXcoreToml(dataDir);
        assertThat(resolved.name()).isEqualTo("xcore.toml");
        assertThat(resolved.parent().file().toPath()).isEqualTo(tempDir);
    }

    @Test
    @DisplayName("resolveSecretsToml points to secrets.toml in specified directory")
    void resolveSecretsToml_pointsToCorrectFile() {
        Fi resolved = ConfigTomlLoader.resolveSecretsToml(tempDir.toString());
        assertThat(resolved.name()).isEqualTo("secrets.toml");
        assertThat(resolved.parent().file().toPath()).isEqualTo(tempDir);
    }
}
