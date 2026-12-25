package org.xcore.plugin.service;

import arc.util.Log;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.localization.TranslationFailure;
import org.xcore.plugin.localization.TranslationOutcome;
import org.xcore.plugin.localization.TranslationProvider;
import org.xcore.plugin.localization.TranslationProviderPipeline;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Runs the configured providers in order. Fallback is per target: only the targets the
 * previous provider could not translate (or does not support) move on to the next one.
 *
 * <p>A provider that keeps failing goes to the end of the order until it answers again. It is
 * never left out: a sole provider, or one of several that all fail, is asked as before.
 */
@Singleton
public class TranslationFallbackService implements TranslationProvider {

    private final List<TranslationProvider> translationProviders;
    private final TranslationMetricsService translationMetricsService;
    private final TomlXcoreConfig config;
    private final LongSupplier nanoTime;
    private final Map<TranslationProvider, TranslationProviderHealth> health = new HashMap<>();

    @Inject
    public TranslationFallbackService(TranslationProviderPipeline translationProviderPipeline,
                                      TranslationMetricsService translationMetricsService,
                                      TomlXcoreConfig config,
                                      @Named("nanoTime") LongSupplier nanoTime) {
        this.translationProviders = translationProviderPipeline.providers();
        this.translationMetricsService = translationMetricsService;
        this.config = config;
        this.nanoTime = nanoTime;
        this.translationProviders.forEach(provider -> health.put(provider, new TranslationProviderHealth()));

        if (this.translationProviders.isEmpty()) {
            PLog.err("Translation fallback initialized without configured providers");
        }
    }

    @Override
    public String name() {
        return "fallback";
    }

    @Override
    public String signature() {
        return pipelineSignature();
    }

    @Override
    public CompletionStage<TranslationOutcome> translate(Request request) {
        if (translationProviders.isEmpty()) {
            translationMetricsService.incrementGlobal("unavailable_total");
            Log.debug("[Translation] No providers configured for targets @", request.targetLanguages());
            return CompletableFuture.completedFuture(TranslationOutcome.failed(request.targetLanguages(),
                    TranslationFailure.unavailable(name(), "translation is unavailable: no providers configured")));
        }

        Log.debug("[Translation] Starting fallback pipeline for '@' -> @ using @ provider(s)",
                request.sourceLanguage(), request.targetLanguages(), translationProviders.size());
        return translate(request, order(request), 0, new TranslationOutcome(null, Map.of(), Map.of()));
    }

    @Override
    public boolean supports(String languageCode) {
        for (TranslationProvider translationProvider : translationProviders) {
            if (translationProvider.supports(languageCode)) {
                return true;
            }
        }

        return false;
    }

    public String pipelineSignature() {
        if (translationProviders.isEmpty()) {
            return "none";
        }

        return translationProviders.stream()
                .map(TranslationProvider::signature)
                .collect(Collectors.joining(","));
    }

    private List<TranslationProvider> order(Request request) {
        Map<Boolean, List<TranslationProvider>> byResting = translationProviders.stream()
                .collect(Collectors.partitioningBy(provider -> health.get(provider).isResting()));
        List<TranslationProvider> order = new ArrayList<>(byResting.get(false));
        List<TranslationProvider> resting = byResting.get(true);
        resting.forEach(provider -> tryAgain(provider, request, byResting.get(false)));
        order.addAll(resting);
        return order;
    }

    /**
     * Sends a resting provider a copy of a request that {@code working} providers take care of,
     * only to see whether it answers, so that no chat line waits for the trial.
     */
    private void tryAgain(TranslationProvider resting, Request request, List<TranslationProvider> working) {
        List<String> targets = request.targetLanguages().stream()
                .filter(target -> resting.supports(target) && working.stream().anyMatch(provider -> provider.supports(target)))
                .toList();
        if (targets.isEmpty() || !health.get(resting).takeTrial(nanoTime.getAsLong())) {
            return;
        }

        translationMetricsService.incrementProvider(resting.name(), "attempts_total");
        long startNanos = System.nanoTime();
        invoke(resting, new Request(request.text(), request.sourceLanguage(), targets), true)
                .thenAccept(outcome -> record(resting, outcome, elapsedMillis(startNanos)));
    }

    private CompletionStage<TranslationOutcome> translate(Request request,
                                                          List<TranslationProvider> order,
                                                          int providerIndex,
                                                          TranslationOutcome accumulated) {
        List<String> remaining = request.targetLanguages().stream()
                .filter(target -> !accumulated.translations().containsKey(target))
                .toList();
        if (remaining.isEmpty()) {
            return CompletableFuture.completedFuture(accumulated);
        }

        if (providerIndex >= order.size()) {
            translationMetricsService.incrementGlobal("all_failed_total");
            Log.debug("[Translation] All providers failed for @", remaining);
            TranslationOutcome failed = TranslationOutcome.failed(remaining,
                    TranslationFailure.unavailable(name(), "all translation providers failed"));
            return CompletableFuture.completedFuture(accumulated.merge(failed));
        }

        TranslationProvider translationProvider = order.get(providerIndex);
        List<String> supported = remaining.stream().filter(translationProvider::supports).toList();
        if (supported.isEmpty()) {
            Log.debug("[Translation] Skipping provider '@' for unsupported targets @", translationProvider.name(), remaining);
            return translate(request, order, providerIndex + 1, accumulated);
        }

        Log.debug("[Translation] Trying provider '@' (type='@') for @", translationProvider.name(), translationProvider.type(), supported);
        translationMetricsService.incrementProvider(translationProvider.name(), "attempts_total");
        long startNanos = System.nanoTime();
        Request providerRequest = new Request(request.text(), request.sourceLanguage(), supported);

        boolean replaceable = order.stream().skip(providerIndex + 1L)
                .anyMatch(next -> !health.get(next).isResting() && supported.stream().anyMatch(next::supports));
        return invoke(translationProvider, providerRequest, replaceable)
                .thenCompose(outcome -> {
                    record(translationProvider, outcome, elapsedMillis(startNanos));
                    return translate(request, order, providerIndex + 1, accumulated.merge(outcome));
                });
    }

    /**
     * A provider that throws or completes exceptionally fails its targets instead of the pipeline.
     * With {@code limited} it also fails once its answer would come too late for chat to show it.
     */
    private CompletionStage<TranslationOutcome> invoke(TranslationProvider translationProvider, Request request, boolean limited) {
        CompletionStage<TranslationOutcome> stage;
        try {
            stage = translationProvider.translate(request);
        } catch (RuntimeException exception) {
            stage = CompletableFuture.failedFuture(exception);
        }

        if (limited) {
            long limitMillis = config.translation.delivery.lateTranslationMillis;
            TranslationFailure noAnswer = TranslationFailure.down(translationProvider.name(), "no answer within " + limitMillis + " ms");
            stage = stage.toCompletableFuture().copy().completeOnTimeout(
                    TranslationOutcome.failed(request.targetLanguages(), noAnswer), limitMillis, TimeUnit.MILLISECONDS);
        }

        return stage.exceptionally(error -> TranslationOutcome.failed(request.targetLanguages(),
                TranslationFailure.failed(translationProvider.name(), unwrap(error))));
    }

    private void record(TranslationProvider translationProvider, TranslationOutcome outcome, long latencyMs) {
        String providerName = translationProvider.name();
        translationMetricsService.recordProviderLatency(providerName, latencyMs);
        updateHealth(translationProvider, outcome);
        if (outcome.allSucceeded()) {
            translationMetricsService.incrementProvider(providerName, "success_total");
            translationMetricsService.incrementGlobal("provider_success_total");
            translationMetricsService.markProviderSuccess(providerName);
            Log.debug("[Translation] Provider '@' succeeded in @ ms", providerName, latencyMs);
            return;
        }

        String reason = outcome.failures().values().iterator().next().reason();
        translationMetricsService.incrementProvider(providerName, "failure_total");
        translationMetricsService.incrementGlobal("provider_failure_total");
        translationMetricsService.markProviderFailure(providerName, reason);
        Log.debug("[Translation] Provider '@' failed for @ in @ ms: @", providerName, outcome.failures().keySet(), latencyMs, reason);
    }

    /** One translated target is enough to say that the provider works; an unusable answer says nothing. */
    private void updateHealth(TranslationProvider provider, TranslationOutcome outcome) {
        if (translationProviders.size() < 2) {
            return;
        }

        if (!outcome.translations().isEmpty()) {
            if (health.get(provider).recordAnswer()) {
                PLog.info("Translation provider '@' answers again and is back in its place", provider.name());
            }
            return;
        }

        outcome.failures().values().stream().filter(TranslationFailure::providerDown).findFirst().ifPresent(failure -> {
            if (health.get(provider).recordFailure(nanoTime.getAsLong())) {
                PLog.warn("Translation provider '@' failed @ times in a row (@), the others are asked first until it answers again",
                        provider.name(), TranslationProviderHealth.MAX_FAILURES,
                        failure.reason() == null ? failure.cause() : failure.reason());
            }
        });
    }

    private static Throwable unwrap(Throwable error) {
        return error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
    }

    private long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
