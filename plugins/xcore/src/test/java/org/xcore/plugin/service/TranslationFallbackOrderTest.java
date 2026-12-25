package org.xcore.plugin.service;

import arc.util.Log;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.localization.TranslationFailure;
import org.xcore.plugin.localization.TranslationOutcome;
import org.xcore.plugin.localization.TranslationProvider;
import org.xcore.plugin.localization.TranslationProviderPipeline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** What happens to the order of the providers while one of them does not work. */
@Timeout(20)
class TranslationFallbackOrderTest {

    private final AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 1);
    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final List<String> logged = new CopyOnWriteArrayList<>();
    private final Log.LogHandler previousLogger = Log.logger;
    private final FakeProvider first = new FakeProvider("first");
    private final FakeProvider second = new FakeProvider("second");

    @BeforeEach
    void captureLog() {
        Log.logger = (level, text) -> {
            if (text.contains("Translation provider '")) {
                logged.add(text);
            }
        };
    }

    @AfterEach
    void restoreLog() {
        Log.logger = previousLogger;
    }

    @Test
    @DisplayName("a provider that never answers costs three lines, then the others answer at once")
    void hangingProvider_isAskedLastAfterThreeLines() {
        config.translation.delivery.lateTranslationMillis = 50;
        first.mode = Mode.HANG;
        TranslationFallbackService service = service(first, second);

        for (int line = 0; line < 10; line++) {
            assertThat(translate(service, "ru")).containsEntry("ru", "second");
        }

        assertThat(first.requests).hasSize(3);
        assertThat(second.requests).hasSize(10);
        assertThat(logged).singleElement().asString().contains("'first'", "no answer within 50 ms");
    }

    @Test
    @DisplayName("a provider that fails quickly is asked last after three failures in a row")
    void failingProvider_isAskedLast() {
        first.mode = Mode.DOWN;
        TranslationFallbackService service = service(first, second);

        for (int line = 0; line < 10; line++) {
            assertThat(translate(service, "ru")).containsEntry("ru", "second");
        }

        assertThat(first.requests).hasSize(3);
    }

    @Test
    @DisplayName("an answer in between starts the count again")
    void failuresThatAreNotInARow_changeNothing() {
        TranslationFallbackService service = service(first, second);

        for (int line = 0; line < 12; line++) {
            first.mode = line % 3 == 2 ? Mode.OK : Mode.DOWN;
            translate(service, "ru");
        }

        assertThat(first.requests).hasSize(12);
        assertThat(logged).isEmpty();
    }

    @Test
    @DisplayName("one failing language and unusable answers do not count against the provider")
    void failuresOfTheText_changeNothing() {
        first.failing = Set.of("de");
        TranslationFallbackService service = service(first, second);
        for (int line = 0; line < 5; line++) {
            translate(service, "ru", "de");
        }

        first.mode = Mode.UNUSABLE;
        for (int line = 0; line < 5; line++) {
            translate(service, "ru");
        }

        assertThat(first.requests).hasSize(10);
        assertThat(logged).isEmpty();
    }

    @Test
    @DisplayName("a sole provider is asked for every line, however often it fails, and gets its own time")
    void soleProvider_isNeverLeftOut() {
        config.translation.delivery.lateTranslationMillis = 20;
        first.mode = Mode.DOWN;
        TranslationFallbackService service = service(first);
        for (int line = 0; line < 10; line++) {
            translate(service, "ru");
        }
        assertThat(first.requests).hasSize(10);
        assertThat(logged).isEmpty();

        first.mode = Mode.SLOW;
        assertThat(translate(service, "ru")).containsEntry("ru", "first");
    }

    @Test
    @DisplayName("when every provider fails, each line still asks all of them in the configured order")
    void allFailing_keepsTheConfiguredOrder() {
        List<String> asked = new ArrayList<>();
        first.log = asked;
        second.log = asked;
        first.mode = Mode.DOWN;
        second.mode = Mode.DOWN;
        TranslationFallbackService service = service(first, second);
        for (int line = 0; line < 3; line++) {
            translate(service, "ru");
        }

        asked.clear();
        clock.addAndGet(TimeUnit.MINUTES.toNanos(5));
        translate(service, "ru");
        assertThat(asked).containsExactly("first", "second");

        second.mode = Mode.OK;
        assertThat(translate(service, "ru")).containsEntry("ru", "second");
        translate(service, "ru");
        asked.clear();
        translate(service, "ru");
        assertThat(asked).containsExactly("second");
    }

    @Test
    @DisplayName("a resting provider still gets the lines nobody else can translate")
    void restingProvider_isTheLastResort() {
        second.unsupported = Set.of("de");
        first.mode = Mode.DOWN;
        TranslationFallbackService service = service(first, second);
        for (int line = 0; line < 3; line++) {
            translate(service, "ru");
        }
        first.mode = Mode.OK;

        assertThat(translate(service, "ru", "de")).containsEntry("ru", "second").containsEntry("de", "first");
        assertThat(first.requests.getLast()).containsExactly("de");

        // That answer ended the rest, so the first provider is first again.
        assertThat(translate(service, "ru")).containsEntry("ru", "first");
    }

    @Test
    @DisplayName("a resting provider is tried once every 30 s without holding up the line, and comes back when it answers")
    void restingProvider_comesBackAfterOneTrial() {
        first.mode = Mode.DOWN;
        TranslationFallbackService service = service(first, second);
        for (int line = 0; line < 3; line++) {
            translate(service, "ru");
        }

        first.mode = Mode.HANG;
        clock.addAndGet(TimeUnit.SECONDS.toNanos(29));
        translate(service, "ru");
        assertThat(first.requests).hasSize(3);

        clock.addAndGet(TimeUnit.SECONDS.toNanos(1));
        for (int line = 0; line < 5; line++) {
            assertThat(service.translate(request("ru")).toCompletableFuture()).isCompletedWithValueMatching(
                    outcome -> outcome.translations().get("ru").equals("second"));
        }
        assertThat(first.requests).hasSize(4);

        first.mode = Mode.OK;
        clock.addAndGet(TimeUnit.SECONDS.toNanos(30));
        assertThat(translate(service, "ru")).containsEntry("ru", "second");
        assertThat(translate(service, "ru")).containsEntry("ru", "first");
        assertThat(first.requests).hasSize(6);
        assertThat(logged).hasSize(2);
        assertThat(logged.getLast()).contains("'first' answers again");
    }

    @Test
    @DisplayName("lines that arrive together share one trial")
    void trial_isSentOnce_whenManyLinesArriveTogether() throws Exception {
        first.mode = Mode.DOWN;
        TranslationFallbackService service = service(first, second);
        for (int line = 0; line < 3; line++) {
            translate(service, "ru");
        }
        first.mode = Mode.HANG;
        clock.addAndGet(TimeUnit.SECONDS.toNanos(31));

        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            threads.add(Thread.ofVirtual().start(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                translate(service, "ru");
            }));
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join();
        }

        assertThat(first.requests).hasSize(4);
        assertThat(second.requests).hasSize(35);
    }

    @Test
    @DisplayName("a slow provider keeps its place while its answers can still be shown")
    void slowProvider_keepsItsPlace() {
        config.translation.delivery.lateTranslationMillis = 5000;
        first.mode = Mode.SLOW;
        TranslationFallbackService service = service(first, second);

        for (int line = 0; line < 5; line++) {
            assertThat(translate(service, "ru")).containsEntry("ru", "first");
        }

        assertThat(second.requests).isEmpty();
    }

    private TranslationFallbackService service(TranslationProvider... providers) {
        return new TranslationFallbackService(new TranslationProviderPipeline(Arrays.asList(providers)),
                mock(TranslationMetricsService.class), config, clock::get);
    }

    private static Map<String, String> translate(TranslationFallbackService service, String... targets) {
        return service.translate(request(targets)).toCompletableFuture()
                .orTimeout(5, TimeUnit.SECONDS).join().translations();
    }

    private static TranslationProvider.Request request(String... targets) {
        return new TranslationProvider.Request("hello", "auto", List.of(targets));
    }

    private enum Mode { OK, DOWN, UNUSABLE, HANG, SLOW }

    /** Translates every target to its own name, or fails in the way it is told to. */
    private static final class FakeProvider implements TranslationProvider {
        private final String name;
        private final List<List<String>> requests = new CopyOnWriteArrayList<>();
        private volatile Mode mode = Mode.OK;
        private Set<String> failing = Set.of();
        private Set<String> unsupported = Set.of();
        private List<String> log = new CopyOnWriteArrayList<>();

        private FakeProvider(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean supports(String languageCode) {
            return !unsupported.contains(languageCode);
        }

        @Override
        public CompletionStage<TranslationOutcome> translate(Request request) {
            requests.add(request.targetLanguages());
            log.add(name);
            return switch (mode) {
                case HANG -> new CompletableFuture<>();
                case DOWN -> CompletableFuture.completedFuture(TranslationOutcome.failed(request.targetLanguages(),
                        TranslationFailure.http(name, 503)));
                case UNUSABLE -> CompletableFuture.completedFuture(TranslationOutcome.failed(request.targetLanguages(),
                        TranslationFailure.http(name, 400)));
                case OK -> CompletableFuture.completedFuture(answer(request));
                case SLOW -> CompletableFuture.supplyAsync(() -> answer(request),
                        CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS));
            };
        }

        private TranslationOutcome answer(Request request) {
            Map<String, String> translations = new HashMap<>();
            Map<String, TranslationFailure> failures = new HashMap<>();
            for (String target : request.targetLanguages()) {
                if (failing.contains(target)) {
                    failures.put(target, TranslationFailure.down(name, "language is failing"));
                } else {
                    translations.put(target, name);
                }
            }
            return new TranslationOutcome(null, translations, failures);
        }
    }
}
