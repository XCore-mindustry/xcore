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
 * Remembers whether an author's last line was already in a reader's language, so that the next
 * one need not wait for a provider to say so again. Kept per script: a player who writes Russian
 * in Cyrillic and English in Latin letters is known for both. One line is enough to start with,
 * but after a line in another language it takes two: a player who mixes languages of one script
 * would otherwise be guessed wrong every time they switch.
 *
 * <p>Thread-safe: answers are recorded on provider threads and read on the game thread.
 */
@Singleton
public class AuthorLanguages {

    static final int MAX_ENTRIES = 512;

    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final Map<Key, Integer> scores = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Integer> eldest) {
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

    synchronized void record(String authorKey, String text, String language, boolean inLanguage) {
        scores.merge(new Key(authorKey, script(text), language), inLanguage ? 1 : -1,
                (score, step) -> inLanguage ? Math.min(1, score + 1) : -1);
    }

    /**
     * An author without an answered line is judged by their client's locale, but only in a script
     * other than Latin: Latin letters are typed on clients of every language.
     */
    synchronized boolean isLikelyIn(String authorKey, String authorLocale, String text, String language) {
        UnicodeScript script = script(text);
        Integer score = scores.get(new Key(authorKey, script, language));
        if (score != null) {
            return score > 0;
        }

        return authorLocale != null && script != UnicodeScript.LATIN && script != UnicodeScript.UNKNOWN
                && ChatTranslationService.sameLanguage(authorLocale, language);
    }

    synchronized void forget(String authorKey) {
        scores.keySet().removeIf(key -> key.authorKey.equals(authorKey));
    }

    synchronized int size() {
        return scores.size();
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

    private record Key(String authorKey, UnicodeScript script, String language) {
    }
}
