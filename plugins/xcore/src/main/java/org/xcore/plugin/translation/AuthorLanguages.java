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
 * Remembers which authors write in a reader's language, so that their next line need not wait
 * for a provider to say so again. Only an author whose every answered line in a script was in the
 * language counts: one who mixes languages would be guessed wrong at each switch. Kept per script,
 * so a player who writes Russian in Cyrillic and English in Latin letters is known for both.
 *
 * <p>Thread-safe: answers are recorded on provider threads and read on the game thread.
 */
@Singleton
public class AuthorLanguages {

    static final int MAX_ENTRIES = 512;
    /** Providers often take shorter text for another language, so it is neither guessed nor learned from. */
    static final int MIN_LETTERS = 15;

    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final Map<Key, Boolean> onlyInLanguage = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Boolean> eldest) {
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
        if (isLongEnough(text)) {
            onlyInLanguage.merge(new Key(authorKey, script(text), language), inLanguage, Boolean::logicalAnd);
        }
    }

    synchronized boolean isLikelyIn(String authorKey, String text, String language) {
        return isLongEnough(text)
                && onlyInLanguage.getOrDefault(new Key(authorKey, script(text), language), false);
    }

    synchronized void forget(String authorKey) {
        onlyInLanguage.keySet().removeIf(key -> key.authorKey.equals(authorKey));
    }

    synchronized int size() {
        return onlyInLanguage.size();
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

    private record Key(String authorKey, UnicodeScript script, String language) {
    }
}
