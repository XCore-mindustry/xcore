package org.xcore.plugin.translation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorLanguagesTest {

    private final AuthorLanguages languages = new AuthorLanguages();

    @Test
    @DisplayName("an author who writes two languages in two scripts is known for both")
    void isLikelyIn_keepsScriptsApart() {
        languages.record("a", "нужен кремний на базу", "ru", true);
        languages.record("a", "need silicon at the base", "en", true);
        languages.record("a", "need silicon at the base", "ru", false);

        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "gg строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "build a wall on the left", "en")).isTrue();
        assertThat(languages.isLikelyIn("a", "build a wall on the left", "ru")).isFalse();
    }

    @Test
    @DisplayName("an author's first line is not guessed")
    void isLikelyIn_doesNotGuessFirstLine() {
        assertThat(languages.isLikelyIn("a", "всем привет, строим базу", "ru")).isFalse();
    }

    @Test
    @DisplayName("an author who has mixed languages of one script is not guessed again")
    void isLikelyIn_givesUpOnMixedLanguages() {
        languages.record("a", "нужен кремний на базу", "ru", true);
        languages.record("a", "потрібен кремній на базу", "ru", false);
        for (int i = 0; i < 10; i++) {
            languages.record("a", "нужен кремний на базу", "ru", true);
        }

        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isFalse();
    }

    @Test
    @DisplayName("short lines are neither guessed nor learned from")
    void isLikelyIn_ignoresShortLines() {
        languages.record("a", "титан", "ru", true);
        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isFalse();

        languages.record("a", "нужен кремний на базу", "ru", true);
        languages.record("a", "титан", "ru", false);
        assertThat(languages.isLikelyIn("a", "строим стену слева", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "титан 1234567890 !!!!", "ru")).isFalse();
    }

    @Test
    @DisplayName("what is remembered is bounded and goes away with the author")
    void remembersBounded() {
        for (int i = 0; i < AuthorLanguages.MAX_ENTRIES + 50; i++) {
            languages.record("discord:" + i, "hello there everyone", "en", true);
        }
        languages.record("a", "hello there everyone", "en", true);
        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES);

        languages.forget("a");

        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES - 1);
        assertThat(languages.isLikelyIn("a", "hello again everyone", "en")).isFalse();
    }
}
