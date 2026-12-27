package org.xcore.plugin.translation;

import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import mindustry.game.EventType;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.startup.ShutdownOrder;

import java.lang.Character.UnicodeScript;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Remembers the language each author writes in, so that readers of it need not wait for a provider
 * to say so again. An author who has written two languages in one script would be guessed wrong at
 * each switch and is not guessed at all. Kept per script, so a player who writes Russian in
 * Cyrillic and English in Latin letters is known for both.
 *
 * <p>Thread-safe: answers are recorded on provider threads and read on the game thread.
 */
@Singleton
public class AuthorLanguages {

    static final int MAX_ENTRIES = 512;
    /** Providers often take shorter text for another language, so it is neither guessed nor learned from. */
    static final int MIN_LETTERS = 15;
    private static final String MIXED = "";

    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final Map<Key, String> languages = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, String> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    @PostConstruct
    void start() {
        subscriptions.on(EventType.PlayerLeave.class, event -> forget(event.player.uuid()));
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    void stop() {
        subscriptions.close();
    }

    /**
     * Learns from one answer: {@code text} was recognised as {@code detected}, and translating it
     * into {@code target} did or did not change it.
     */
    synchronized void record(String authorKey, String text, String detected, String target, boolean changed) {
        if (detected == null || detected.isBlank() || !isLongEnough(text)) {
            return;
        }

        boolean inTarget = ChatTranslationService.sameLanguage(detected, target);
        if (!changed && !inTarget) {
            return; // A name or the like, the same in every language.
        }

        // Changed although already in the target language: Russian in Latin letters, for one.
        // Its readers want the translation, so the language alone does not decide.
        String language = changed && inTarget ? MIXED : ChatTranslationService.primaryLanguage(detected);
        languages.merge(new Key(authorKey, script(text)), language, (known, next) -> known.equals(next) ? known : MIXED);
    }

    synchronized boolean isLikelyIn(String authorKey, String text, String language) {
        return isLongEnough(text) && ChatTranslationService.primaryLanguage(language)
                .equals(languages.get(new Key(authorKey, script(text))));
    }

    synchronized void forget(String authorKey) {
        languages.keySet().removeIf(key -> key.authorKey.equals(authorKey));
    }

    synchronized int size() {
        return languages.size();
    }

    private static boolean isLongEnough(String text) {
        return text.codePoints().filter(Character::isLetter).count() >= MIN_LETTERS;
    }

    /** The script most letters of the text are in. */
    private static UnicodeScript script(String text) {
        Map<UnicodeScript, Long> letters = text.codePoints()
                .filter(Character::isLetter)
                .mapToObj(UnicodeScript::of)
                .collect(Collectors.groupingBy(Function.identity(), () -> new EnumMap<>(UnicodeScript.class),
                        Collectors.counting()));
        return letters.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(UnicodeScript.UNKNOWN);
    }

    private record Key(String authorKey, UnicodeScript script) {
    }
}
