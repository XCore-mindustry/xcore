package org.xcore.plugin.translation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthorLanguagesTest {

    private final AuthorLanguages languages = new AuthorLanguages();

    @Test
    @DisplayName("an author who writes two languages in two scripts is known for both")
    void isLikelyIn_keepsScriptsApart() {
        languages.record("a", "нужен кремний", "ru", true);
        languages.record("a", "need silicon", "en", true);
        languages.record("a", "need silicon", "ru", false);

        assertThat(languages.isLikelyIn("a", null, "строим стену", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", null, "gg строим стену", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", null, "build a wall", "en")).isTrue();
        assertThat(languages.isLikelyIn("a", null, "build a wall", "ru")).isFalse();
    }

    @Test
    @DisplayName("the client's locale decides an author's first line, except in Latin letters")
    void isLikelyIn_usesLocaleForFirstLine() {
        assertThat(languages.isLikelyIn("a", "ru_RU", "всем привет", "ru")).isTrue();
        assertThat(languages.isLikelyIn("a", "ru_RU", "всем привет", "uk")).isFalse();
        assertThat(languages.isLikelyIn("a", "en", "witam wszystkich", "en")).isFalse();
        assertThat(languages.isLikelyIn("a", null, "всем привет", "ru")).isFalse();

        languages.record("a", "усім привіт", "ru", false);
        assertThat(languages.isLikelyIn("a", "ru_RU", "добрий вечір", "ru")).isFalse();
    }

    @Test
    @DisplayName("after a line in another language it takes two lines to be sure again")
    void isLikelyIn_isCarefulAfterSwitch() {
        languages.record("a", "нужен титан", "ru", true);
        languages.record("a", "потрібен титан", "ru", false);
        assertThat(languages.isLikelyIn("a", "ru", "ещё строка", "ru")).isFalse();

        languages.record("a", "нужен кремний", "ru", true);
        assertThat(languages.isLikelyIn("a", "ru", "ещё строка", "ru")).isFalse();

        languages.record("a", "нужна медь", "ru", true);
        assertThat(languages.isLikelyIn("a", "ru", "ещё строка", "ru")).isTrue();
    }

    @Test
    @DisplayName("what is remembered is bounded and goes away with the author")
    void remembersBounded() {
        for (int i = 0; i < AuthorLanguages.MAX_ENTRIES + 50; i++) {
            languages.record("discord:" + i, "hello there", "en", true);
        }
        languages.record("a", "hello there", "en", true);
        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES);

        languages.forget("a");

        assertThat(languages.size()).isEqualTo(AuthorLanguages.MAX_ENTRIES - 1);
        assertThat(languages.isLikelyIn("a", null, "hello again", "en")).isFalse();
    }
}
