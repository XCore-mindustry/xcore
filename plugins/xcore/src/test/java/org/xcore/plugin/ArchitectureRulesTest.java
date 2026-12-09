package org.xcore.plugin;

import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the plugin from growing back into the shapes the 2026-12 cleanup removes.
 * Each allowlist may only shrink: when a listed class or file is fixed, the test fails
 * until it is removed from the list.
 */
class ArchitectureRulesTest {

    /** Beans that still have test-only constructors. Do not add to this list. */
    private static final Set<String> MULTI_CONSTRUCTOR_BEANS = Set.of(
            "org.xcore.plugin.cases.RecentChatBuffer",
            "org.xcore.plugin.cases.RecentPlayers",
            "org.xcore.plugin.cases.ReportRateLimiter",
            "org.xcore.plugin.chat.ChatDeliveryService",
            "org.xcore.plugin.command.controller.client.AuthController",
            "org.xcore.plugin.command.controller.client.BroadcastController",
            "org.xcore.plugin.command.controller.client.EventController",
            "org.xcore.plugin.command.controller.client.MapController",
            "org.xcore.plugin.command.controller.client.ModerationController",
            "org.xcore.plugin.command.controller.client.PlayerController",
            "org.xcore.plugin.command.controller.client.TeleportController",
            "org.xcore.plugin.command.controller.server.DataController",
            "org.xcore.plugin.command.controller.server.MaintainController",
            "org.xcore.plugin.concurrent.Async",
            "org.xcore.plugin.concurrent.StorageExecutor",
            "org.xcore.plugin.database.migration.MigrationService",
            "org.xcore.plugin.database.repository.AuditRecordRepository",
            "org.xcore.plugin.database.repository.BanDataRepository",
            "org.xcore.plugin.database.repository.EventDataRepository",
            "org.xcore.plugin.database.repository.GameDataRepository",
            "org.xcore.plugin.database.repository.MapDataRepository",
            "org.xcore.plugin.database.repository.MapEntityRepository",
            "org.xcore.plugin.database.repository.MuteDataRepository",
            "org.xcore.plugin.database.repository.PlayerDataRepository",
            "org.xcore.plugin.database.repository.PrivateMessageRepository",
            "org.xcore.plugin.event.TransportService",
            "org.xcore.plugin.event.handler.ConnectionHandler",
            "org.xcore.plugin.event.net.chat.ChatMessageHandler",
            "org.xcore.plugin.event.transport.MapTransportHandler",
            "org.xcore.plugin.event.transport.RatingTransportHandler",
            "org.xcore.plugin.event.transport.SeasonTransportPublisher",
            "org.xcore.plugin.gamemode.pvp.MiniPvP",
            "org.xcore.plugin.gamemode.pvp.rating.MiniPvPLadder",
            "org.xcore.plugin.integration.AdminModIntegration",
            "org.xcore.plugin.localization.GoogleTranslationProvider",
            "org.xcore.plugin.localization.SessionLocaleResolver",
            "org.xcore.plugin.localization.TranslatorLanguagesProvider",
            "org.xcore.plugin.metrics.MainThreadMetricSampler",
            "org.xcore.plugin.permission.PermissionService",
            "org.xcore.plugin.permission.PermissionSessions",
            "org.xcore.plugin.permission.grant.MongoGrantStore",
            "org.xcore.plugin.permission.role.PermissionRoles",
            "org.xcore.plugin.rating.ladder.LadderService",
            "org.xcore.plugin.rating.ladder.MongoLadderStore",
            "org.xcore.plugin.rating.match.MongoMatchStore",
            "org.xcore.plugin.rating.prize.PrizeService",
            "org.xcore.plugin.rating.season.SeasonAnnouncer",
            "org.xcore.plugin.rating.season.SeasonLifecycleService",
            "org.xcore.plugin.rating.view.LadderViews",
            "org.xcore.plugin.service.AccountMergeService",
            "org.xcore.plugin.service.PlayerDisplayService",
            "org.xcore.plugin.service.ServerDiscoveryService",
            "org.xcore.plugin.service.TopMenuService",
            "org.xcore.plugin.service.map.MapBlobStore",
            "org.xcore.plugin.service.map.MapIdentityCatalog",
            "org.xcore.plugin.service.map.MapSummaryCache",
            "org.xcore.plugin.service.map.MapTrash",
            "org.xcore.plugin.service.map.MapVoteObserverService",
            "org.xcore.plugin.service.map.inspect.MapDownloader",
            "org.xcore.plugin.service.moderation.ModerationService",
            "org.xcore.plugin.service.network.RedisNetworkBackend",
            "org.xcore.plugin.service.stats.PlayerTotalsStore",
            "org.xcore.plugin.session.ObserverService",
            "org.xcore.plugin.session.SessionService",
            "org.xcore.plugin.translation.TranslationAdmission",
            "org.xcore.plugin.translation.TranslationMemoryCache",
            "org.xcore.plugin.ui.XcoreImageService",
            "org.xcore.plugin.ui.menu.BanMenu",
            "org.xcore.plugin.ui.menu.EventMenu",
            "org.xcore.plugin.ui.menu.MapMenu",
            "org.xcore.plugin.ui.menu.MatchHistoryMenu",
            "org.xcore.plugin.ui.menu.PlayerMenu",
            "org.xcore.plugin.vote.VoteService"
    );

    /** Source files over {@link #MAX_FILE_LINES} lines. Do not add to this list. */
    private static final Set<String> LONG_FILES = Set.of(
            "org/xcore/plugin/config/TomlSecretsConfig.java",
            "org/xcore/plugin/config/TomlXcoreConfig.java",
            "org/xcore/plugin/database/repository/PlayerDataRepository.java",
            "org/xcore/plugin/event/transport/MapTransportHandler.java",
            "org/xcore/plugin/rating/season/SeasonLifecycleService.java",
            "org/xcore/plugin/service/AccountMergeService.java",
            "org/xcore/plugin/service/MapService.java",
            "org/xcore/plugin/service/moderation/ModerationService.java",
            "org/xcore/plugin/service/network/RedisNetworkBackend.java",
            "org/xcore/plugin/session/SessionService.java",
            "org/xcore/plugin/ui/MenuService.java",
            "org/xcore/plugin/ui/kit/Kit.java",
            "org/xcore/plugin/ui/menu/AuditHistoryUiController.java",
            "org/xcore/plugin/ui/menu/MatchHistoryUiController.java",
            "org/xcore/plugin/ui/menu/PlayerProfileUiController.java",
            "org/xcore/plugin/ui/menu/PlayerSettingsUiController.java",
            "org/xcore/plugin/ui/menu/TopUiController.java",
            "org/xcore/plugin/ui/menu/event/EventUiController.java",
            "org/xcore/plugin/ui/menu/map/MapUiController.java"
    );

    private static final int MAX_FILE_LINES = 500;

    @Test
    void beansHaveOneConstructor() throws Exception {
        var offenders = new TreeSet<String>();
        for (Class<?> type : pluginClasses()) {
            if (!type.isAnnotationPresent(Singleton.class) || Modifier.isAbstract(type.getModifiers())) continue;
            long constructors = Stream.of(type.getDeclaredConstructors()).filter(c -> !c.isSynthetic()).count();
            if (constructors > 1) offenders.add(type.getName());
        }
        assertThat(offenders)
                .as("@Singleton classes need exactly one constructor. Tests build them with mocks or a fixture"
                        + " instead of extra constructors.")
                .isEqualTo(new TreeSet<>(MULTI_CONSTRUCTOR_BEANS));
    }

    @Test
    void sourceFilesStayShort() throws IOException {
        var root = Path.of("src/main/java");
        var offenders = new TreeSet<String>();
        try (var files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                long lines;
                try (var content = Files.lines(file)) {
                    lines = content.count();
                }
                if (lines > MAX_FILE_LINES) offenders.add(root.relativize(file).toString().replace('\\', '/'));
            }
        }
        assertThat(offenders)
                .as("Source files over %d lines should be split.", MAX_FILE_LINES)
                .isEqualTo(new TreeSet<>(LONG_FILES));
    }

    private static Set<Class<?>> pluginClasses() throws IOException, URISyntaxException, ClassNotFoundException {
        var root = Path.of(XcorePlugin.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var loader = XcorePlugin.class.getClassLoader();
        var classes = new java.util.HashSet<Class<?>>();
        try (var files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                String name = root.relativize(file).toString().replace('/', '.').replace('\\', '.');
                name = name.substring(0, name.length() - ".class".length());
                if (!name.startsWith("org.xcore.plugin.") || name.endsWith("$DI") || name.equals("org.xcore.plugin.XcoreModule")) continue;
                classes.add(Class.forName(name, false, loader));
            }
        }
        return classes;
    }
}
