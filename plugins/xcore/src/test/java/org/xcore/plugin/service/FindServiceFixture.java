package org.xcore.plugin.service;

import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.TranslatorLanguagesProvider;
import org.xcore.plugin.session.SessionServiceFixture;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link FindService} over a real session cache from {@link SessionServiceFixture}, with
 * mocks for the rest. {@code players} backs both, so a test stubs storage in one place.
 */
public final class FindServiceFixture {
    public SessionServiceFixture sessions = new SessionServiceFixture();
    public PlayerDataRepository players = sessions.players;
    public TranslatorLanguagesProvider translatorLanguages = mock(TranslatorLanguagesProvider.class);

    public FindService build() {
        sessions.players = players;
        return new FindService(sessions.build(), players, translatorLanguages);
    }
}
