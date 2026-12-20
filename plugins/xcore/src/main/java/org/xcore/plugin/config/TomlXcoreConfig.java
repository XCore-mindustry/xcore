package org.xcore.plugin.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-data DTO for the server-local {@code xcore.toml} configuration.
 * Mirrors the TOML section structure with sane defaults.
 *
 * <p>Each default lives in its field initializer. {@link ConfigTomlLoader} keeps it when the
 * file leaves a key out or blanks a table, and {@code normalize()} restores it when the file
 * gives a blank string or a number out of range. Blank optional strings become null.</p>
 */
public class TomlXcoreConfig implements SelfNormalizing {

    public int version = 1;
    public StatisticsConfig statistics = new StatisticsConfig();
    public static class StatisticsConfig {
        /** Enable only after every writer supports revision fencing and MongoDB transactions. */
        public boolean enabled = false;
        /** Switch readers after the initial backfill has completed. */
        public boolean readEnabled = false;
        /** map for ordinary servers/Mini-PvP; external for HexedCore-owned rounds. */
        public String historyOwner = "map";

        /** A misspelt owner would let both the map lifecycle and the satellite write history, so it stops the boot. */
        public void normalize() {
            historyOwner = historyOwner.isBlank() ? new StatisticsConfig().historyOwner : historyOwner.trim().toLowerCase(Locale.ROOT);
            if (!historyOwner.equals("map") && !historyOwner.equals("external")) {
                throw new IllegalArgumentException("statistics.history_owner must be \"map\" or \"external\", not \""
                        + historyOwner + "\"");
            }
        }
    }
    public ServerConfig server = new ServerConfig();
    public PathsConfig paths = new PathsConfig();
    public DiscordConfig discord = new DiscordConfig();
    public TransportConfig transport = new TransportConfig();
    public RuntimeConfig runtime = new RuntimeConfig();
    public EventHubConfig eventHub = new EventHubConfig();
    public TelemetryConfig telemetry = new TelemetryConfig();
    public TranslationConfig translation = new TranslationConfig();
    public AnnouncementConfig announcements = new AnnouncementConfig();
    public PermissionsConfig permissions = new PermissionsConfig();
    public PvpConfig pvp = new PvpConfig();

    public void normalize() {
        statistics.normalize();
        server.normalize();
        paths.normalize();
        discord.normalize();
        transport.normalize();
        telemetry.normalize();
        translation.normalize();
        announcements.normalize();
        pvp.normalize();
    }

    public static class PermissionsConfig {
        /**
         * The game's own admin list gives nothing: staff rights come from {@code permissions.toml}
         * and the grants of each player. Turning this on makes an entry of that list hold the
         * {@code admin} role on this server; meant for local and dev servers only.
         */
        public boolean trustNativeAdmins = false;
    }

    public static class ServerConfig {
        public String name = "server";
        public String displayName = "";
        public String publicHostOverride = "";
        public int playerLimit = 30;
        public boolean gameStartedTimer = true;
        public boolean autoStart = false;
        public String autoStartGamemode = "survival";
        /**
         * Hard ceiling on how long one connection handshake may hold the tick thread while slow
         * ingress checks run. It is per connection, so a connection wave multiplies the cost;
         * keep it well under a second and raise it only against measured check latency.
         */
        public int ingressHandshakeBudgetMillis = 2000;
        /**
         * Operator override for the per-check failure posture. {@code "closed"} honours each
         * check's own declared {@code failureMode()}; {@code "open"} makes every failed check admit
         * the connection, trading moderation integrity for availability.
         */
        public String ingressFailureMode = "closed";

        public void normalize() {
            ServerConfig defaults = new ServerConfig();
            if (name.isBlank()) {
                name = defaults.name;
            }
            if (displayName.isBlank()) {
                displayName = defaults.displayName;
            }
            // normalize() runs again on a loaded config, so the null it leaves here must be accepted.
            if (publicHostOverride != null && publicHostOverride.isBlank()) {
                publicHostOverride = null;
            }
            autoStartGamemode = autoStartGamemode.isBlank() ? defaults.autoStartGamemode : autoStartGamemode.trim().toLowerCase();
            if (ingressHandshakeBudgetMillis <= 0) {
                ingressHandshakeBudgetMillis = defaults.ingressHandshakeBudgetMillis;
            }
            ingressFailureMode = ingressFailureMode.trim().toLowerCase();
            if (!ingressFailureMode.equals("closed") && !ingressFailureMode.equals("open")) {
                ingressFailureMode = defaults.ingressFailureMode;
            }
        }

        /**
         * Whether the operator has explicitly chosen availability over moderation integrity.
         * When false, each check's own {@code failureMode()} decides.
         */
        public boolean ingressFailsOpen() {
            return "open".equals(ingressFailureMode);
        }
    }

    public static class PathsConfig {
        public String globalConfigDirectory = "";

        public void normalize() {
            if (globalConfigDirectory != null && globalConfigDirectory.isBlank()) {
                globalConfigDirectory = null;
            }
        }
    }

    public static class DiscordConfig {
        public String websiteLinkUrl = "";
        public String channelId = "0";

        public void normalize() {
            channelId = channelId.isBlank() ? new DiscordConfig().channelId : channelId.trim();
        }

        public long channelIdAsLong() {
            normalize();
            for (int i = 0; i < channelId.length(); i++) {
                char ch = channelId.charAt(i);
                if (ch < '0' || ch > '9') {
                    throw new IllegalArgumentException("discord.channel_id must contain only decimal digits");
                }
            }
            try {
                return Long.parseLong(channelId);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("discord.channel_id must fit in signed 64-bit range", e);
            }
        }
    }

    public static class TransportConfig {
        public RedisConfig redis = new RedisConfig();

        public void normalize() {
            redis.normalize();
        }
    }

    public static class RedisConfig {
        public String url = "redis://127.0.0.1:6379";
        public String groupPrefix = "xcore:cg";
        public String consumerName = "xcore-node";
        public ReclaimConfig reclaim = new ReclaimConfig();
        public DlqConfig dlq = new DlqConfig();

        public void normalize() {
            RedisConfig defaults = new RedisConfig();
            if (url.isBlank()) {
                url = defaults.url;
            }
            if (groupPrefix.isBlank()) {
                groupPrefix = defaults.groupPrefix;
            }
            if (consumerName.isBlank()) {
                consumerName = defaults.consumerName;
            }
            reclaim.normalize();
            dlq.normalize();
        }
    }

    public static class ReclaimConfig {
        public boolean enabled = true;
        public long minIdleMs = 15000;
        public int batch = 50;

        public void normalize() {
            ReclaimConfig defaults = new ReclaimConfig();
            if (minIdleMs < 0) {
                minIdleMs = defaults.minIdleMs;
            }
            if (batch <= 0) {
                batch = defaults.batch;
            }
        }
    }

    public static class DlqConfig {
        public boolean enabled = true;
        public int maxDeliveryAttempts = 3;
        public String prefix = "xcore:dlq";

        public void normalize() {
            DlqConfig defaults = new DlqConfig();
            if (maxDeliveryAttempts <= 0) {
                maxDeliveryAttempts = defaults.maxDeliveryAttempts;
            }
            if (prefix.isBlank()) {
                prefix = defaults.prefix;
            }
        }
    }

    public static class RuntimeConfig {
        public Set<String> disabledCommands = new HashSet<>();
        public Set<String> disabledFeatures = new HashSet<>();
    }

    public static class EventHubConfig {
        public boolean enabled = false;
        public String mapId = "";
    }

    public static class TelemetryConfig {
        public boolean enabled = false;
        public String nodeId = "";
        public int publishIntervalMs = 15000;
        public int sampleIntervalMs = 5000;
        public int ttlSeconds = 60;
        public int maxCompressedSnapshotBytes = 131072;
        public int maxUncompressedSnapshotBytes = 524288;

        public void normalize() {
            TelemetryConfig defaults = new TelemetryConfig();
            if (nodeId != null && nodeId.isBlank()) {
                nodeId = null;
            }
            if (publishIntervalMs <= 0) {
                publishIntervalMs = defaults.publishIntervalMs;
            }
            if (sampleIntervalMs <= 0) {
                sampleIntervalMs = defaults.sampleIntervalMs;
            }
            if (ttlSeconds <= 0) {
                ttlSeconds = defaults.ttlSeconds;
            }
            if (maxCompressedSnapshotBytes <= 0) {
                maxCompressedSnapshotBytes = defaults.maxCompressedSnapshotBytes;
            }
            if (maxUncompressedSnapshotBytes <= 0) {
                maxUncompressedSnapshotBytes = defaults.maxUncompressedSnapshotBytes;
            }
        }
    }

    public static class TranslationConfig {
        public boolean enabled = true;
        public List<String> pipeline = new ArrayList<>(List.of("google"));
        public CacheConfig cache = new CacheConfig();
        public MetricsConfig metrics = new MetricsConfig();
        public LlmConfig llm = new LlmConfig();
        public TranslationDeliveryConfig delivery = new TranslationDeliveryConfig();
        public TranslationLimitsConfig limits = new TranslationLimitsConfig();
        public TranslationPrefilterConfig prefilter = new TranslationPrefilterConfig();
        public TranslationChannelsConfig channels = new TranslationChannelsConfig();

        public void normalize() {
            if (pipeline.isEmpty()) {
                pipeline = new TranslationConfig().pipeline;
            }
            cache.normalize();
            metrics.normalize();
            llm.normalize();
            delivery.normalize();
            limits.normalize();
            prefilter.normalize();
        }
    }

    public static class CacheConfig {
        public boolean enabled = true;
        public int ttlSeconds = 1800;
        public int maxTextLength = 500;
        public int memoryEntries = 2000;
        public int memoryTtlSeconds = 600;

        public void normalize() {
            CacheConfig defaults = new CacheConfig();
            if (ttlSeconds <= 0) {
                ttlSeconds = defaults.ttlSeconds;
            }
            if (maxTextLength <= 0) {
                maxTextLength = defaults.maxTextLength;
            }
            if (memoryEntries < 0) {
                memoryEntries = defaults.memoryEntries;
            }
            if (memoryTtlSeconds <= 0) {
                memoryTtlSeconds = defaults.memoryTtlSeconds;
            }
        }
    }

    /**
     * When a translated recipient sees a message. {@code deadline}: wait up to
     * {@code deadlineMillis} for the translation, then send the original and the translation
     * as a follow-up line if it arrives within {@code lateTranslationMillis}.
     * {@code original-first}: never wait. {@code wait}: wait up to {@code lateTranslationMillis}
     * and send no follow-up.
     */
    public static class TranslationDeliveryConfig {
        public static final String MODE_DEADLINE = "deadline";
        public static final String MODE_ORIGINAL_FIRST = "original-first";
        public static final String MODE_WAIT = "wait";

        public String mode = MODE_DEADLINE;
        public int deadlineMillis = 1500;
        public int lateTranslationMillis = 10000;

        public void normalize() {
            TranslationDeliveryConfig defaults = new TranslationDeliveryConfig();
            mode = mode.trim().toLowerCase(Locale.ROOT).replace('_', '-');
            if (!mode.equals(MODE_DEADLINE) && !mode.equals(MODE_ORIGINAL_FIRST) && !mode.equals(MODE_WAIT)) {
                mode = defaults.mode;
            }
            if (deadlineMillis < 0) {
                deadlineMillis = defaults.deadlineMillis;
            }
            if (lateTranslationMillis < deadlineMillis) {
                lateTranslationMillis = Math.max(defaults.lateTranslationMillis, deadlineMillis);
            }
        }
    }

    public static class TranslationLimitsConfig {
        /** Provider calls in flight at once; further messages are delivered untranslated. */
        public int maxConcurrentRequests = 16;
        /** Messages an author can have translated in a burst. */
        public int authorBurst = 5;
        /** How many translated messages an author regains per minute. */
        public int authorRefillPerMinute = 30;
        /** Upper bound for one pipeline run, across all providers and retries. */
        public int requestTimeoutSeconds = 45;

        public void normalize() {
            TranslationLimitsConfig defaults = new TranslationLimitsConfig();
            if (maxConcurrentRequests <= 0) {
                maxConcurrentRequests = defaults.maxConcurrentRequests;
            }
            if (authorBurst <= 0) {
                authorBurst = defaults.authorBurst;
            }
            if (authorRefillPerMinute <= 0) {
                authorRefillPerMinute = defaults.authorRefillPerMinute;
            }
            if (requestTimeoutSeconds <= 0) {
                requestTimeoutSeconds = defaults.requestTimeoutSeconds;
            }
        }
    }

    public static class TranslationPrefilterConfig {
        public boolean enabled = true;
        /** Messages with fewer letters (after colour tags and icons are removed) are not translated. */
        public int minLetters = 2;
        /** Whole messages that read the same in every language, compared case-insensitively. */
        public List<String> skipWords = new ArrayList<>(List.of("gg", "ggwp", "wp", "gl", "hf", "glhf", "ok", "okay", "lol",
                "xd", "afk", "brb", "ez", "rip", "omg", "wtf", "pls", "plz", "thx", "ty", "np"));

        public void normalize() {
            if (minLetters < 0) {
                minLetters = new TranslationPrefilterConfig().minLetters;
            }
        }
    }

    /** Chat that arrives from elsewhere and can be translated for local players as well. */
    public static class TranslationChannelsConfig {
        public boolean remoteGlobal = false;
        public boolean discord = false;
    }

    public static class AnnouncementConfig {
        public boolean enabled = true;
        public int intervalSeconds = 360;
        public int firstDelaySeconds = 120;
        public boolean useCustomList = false;
        public List<String> messages = new ArrayList<>(List.of(
                "announcement-hub",
                "announcement-discord",
                "announcement-help",
                "announcement-report",
                "announcement-friends"
        ));

        public void normalize() {
            AnnouncementConfig defaults = new AnnouncementConfig();
            if (intervalSeconds <= 0) {
                intervalSeconds = defaults.intervalSeconds;
            }
            if (firstDelaySeconds < 0) {
                firstDelaySeconds = defaults.firstDelaySeconds;
            }
            if (messages.isEmpty()) {
                messages = defaults.messages;
            }
        }
    }

    public static class MetricsConfig {
        public boolean enabled = true;
        public boolean minuteBucketsEnabled = true;
        public int minuteBucketTtlSeconds = 21600;

        public void normalize() {
            if (minuteBucketTtlSeconds <= 0) {
                minuteBucketTtlSeconds = new MetricsConfig().minuteBucketTtlSeconds;
            }
        }
    }

    public static class LlmConfig {
        public boolean preserveFormattingTokens = true;
        public boolean structuredOutputRequired = true;
        public int maxInputChars = 500;
        public int maxOutputChars = 1200;
        public boolean stripControlCharacters = true;

        public void normalize() {
            LlmConfig defaults = new LlmConfig();
            if (maxInputChars <= 0) {
                maxInputChars = defaults.maxInputChars;
            }
            if (maxOutputChars <= 0) {
                maxOutputChars = defaults.maxOutputChars;
            }
        }
    }
}
