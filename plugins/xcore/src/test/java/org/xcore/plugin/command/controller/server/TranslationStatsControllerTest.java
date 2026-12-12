package org.xcore.plugin.command.controller.server;

import arc.util.Log;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.TranslationMetricsService;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class TranslationStatsControllerTest {

    @Test
    @DisplayName("trstats returns before metrics arrive and prints providers in pipeline order")
    void translationStats_printsMetricsAfterAsyncReads() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        config.translation.pipeline = List.of("nvidia-mistral-small", "missing-provider", "google");

        TomlSecretsConfig secretsConfig = new TomlSecretsConfig();
        secretsConfig.translation.providers = new LinkedHashMap<>();
        TomlSecretsConfig.TranslationSection.ProviderConfig nvidia = new TomlSecretsConfig.TranslationSection.ProviderConfig();
        nvidia.type = "openai";
        secretsConfig.translation.providers.put("nvidia-mistral-small", nvidia);
        TomlSecretsConfig.TranslationSection.ProviderConfig google = new TomlSecretsConfig.TranslationSection.ProviderConfig();
        google.type = "google";
        secretsConfig.translation.providers.put("google", google);

        TranslationMetricsService translationMetricsService = mock(TranslationMetricsService.class);
        CompletableFuture<Map<String, String>> totals = new CompletableFuture<>();
        when(translationMetricsService.readGlobalTotalsAsync()).thenReturn(totals);
        when(translationMetricsService.readCurrentMinuteGlobalAsync()).thenReturn(completedFuture(Map.of("requests_total", "2")));
        when(translationMetricsService.readProviderTotalsAsync("nvidia-mistral-small")).thenReturn(completedFuture(Map.of("attempts_total", "3")));
        when(translationMetricsService.readCurrentMinuteProviderAsync("nvidia-mistral-small")).thenReturn(completedFuture(Map.of("attempts_total", "1")));
        when(translationMetricsService.readProviderTotalsAsync("google")).thenReturn(completedFuture(Map.of("attempts_total", "2")));
        when(translationMetricsService.readCurrentMinuteProviderAsync("google")).thenReturn(completedFuture(Map.of("attempts_total", "1")));

        List<Runnable> mainThread = new ArrayList<>();
        Async async = new Async(mock(StorageExecutor.class), mainThread::add);
        TranslationStatsController controller = new TranslationStatsController(config, secretsConfig, translationMetricsService, async);
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> controller.translationStats(mock(XCoreSender.class)));
            assertThat(mainThread).isEmpty();
        } finally {
            totals.complete(Map.of("requests_total", "5"));
        }

        assertThat(mainThread).hasSize(1);
        List<String> messages = new ArrayList<>();
        var previousLogger = Log.logger;
        var previousLevel = Log.level;
        Log.logger = (level, text) -> messages.add(text);
        Log.level = Log.LogLevel.info;
        try {
            mainThread.getFirst().run();
        } finally {
            Log.logger = previousLogger;
            Log.level = previousLevel;
        }
        assertThat(messages).contains("  requests_total=5 current_minute=2");
        assertThat(messages.stream().filter(message -> message.startsWith("  - ")))
                .extracting(message -> message.split(" ")[3])
                .containsExactly("nvidia-mistral-small", "missing-provider", "google");

        verify(translationMetricsService).readGlobalTotalsAsync();
        verify(translationMetricsService).readCurrentMinuteGlobalAsync();
        verify(translationMetricsService).readProviderTotalsAsync("nvidia-mistral-small");
        verify(translationMetricsService).readCurrentMinuteProviderAsync("nvidia-mistral-small");
        verify(translationMetricsService).readProviderTotalsAsync("google");
        verify(translationMetricsService).readCurrentMinuteProviderAsync("google");
        verifyNoMoreInteractions(translationMetricsService);
    }
}
