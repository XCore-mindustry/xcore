package org.xcore.plugin.translation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorLanguagesTest {

    private final AuthorLanguages languages = new AuthorLanguages();

    /** An answer that says {@code text} is in {@code language}, given for a reader of English. */
    private void wrote(String authorKey, String text, String language) {
        languages.record(authorKey, text, language, "en", !language.equals("en"));
    }

    @Test
    @DisplayName("an author who writes two languages in two scripts is known for both")
    void isLikelyIn_keepsScriptsApart() {
        wrote("a", "нужен кремний на базу", "ru");
        wrote("a", "need silicon at the base", "en");

        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "gg строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "build a wall on the left", "en")).isTrue();
        assertThat(languages.isLikelyIn("a", "build a wall on the left", "ru")).isFalse();
        assertThat(languages.isLikelyIn("b", "строим стену слева", "ru")).isFalse();
    }

    @Test
    @DisplayName("an author who has mixed languages of one script is not guessed again, whoever was reading")
    void isLikelyIn_givesUpOnMixedLanguages() {
        wrote("a", "потрібен кремній на базу", "uk");
        for (int i = 0; i < 10; i++) {
            languages.record("a", "нужен кремний на базу", "ru", "ru", false);
        }

        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isFalse();
        assertThat(languages.isLikelyIn("a", "будуємо стіну зліва", "uk")).isFalse();
    }

    @Test
    @DisplayName("text that its own readers get translated is not guessed: Russian in Latin letters")
    void isLikelyIn_givesUpOnTransliteration() {
        wrote("a", "stroim zashitu sleva", "ru");
        languages.record("a", "stroim zashitu sleva", "ru", "ru", true);

        assertThat(languages.isLikelyIn("a", "nuzhen kremniy na bazu", "ru")).isFalse();
    }

    @Test
    @DisplayName("text that is the same in every language, and an answer without a language, teach nothing")
    void record_ignoresAnswersWithoutEvidence() {
        languages.record("a", "Rosco Bobberson Junior", "pl", "en", false);
        languages.record("a", "need silicon at the base", null, "ru", true);
        languages.record("a", "need silicon at the base", "", "en", false);
        assertThat(languages.size()).isZero();

        wrote("a", "need silicon at the base", "en");
        languages.record("a", "Rosco Bobberson Junior", "pl", "en", false);
        assertThat(languages.isLikelyIn("a", "build a wall on the left", "en")).isTrue();
    }

    @Test
    @DisplayName("short lines are neither guessed nor learned from")
    void isLikelyIn_ignoresShortLines() {
        wrote("a", "титан", "ru");
        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isFalse();

        wrote("a", "нужен кремний на базу", "ru");
        wrote("a", "титан", "bg");
        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "титан 1234567890 !!!!", "ru")).isFalse();
    }

    @Test
    @DisplayName("what is remembered is bounded and goes away with the author")
    void remembersBounded() {
        for (int i = 0; i < AuthorLanguages.MAX_ENTRIES + 50; i++) {
            wrote("discord:" + i, "hello there everyone", "en");
        }
        wrote("a", "hello there everyone", "en");
        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES);

        languages.forget("a");

        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES - 1);
        assertThat(languages.isLikelyIn("a", "hello again everyone", "en")).isFalse();
    }
}
