package org.xcore.plugin.session;

import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.ui.MenuService;

import static org.mockito.Mockito.mock;

/** Real sessions without a server startup. */
public final class SessionFixture {
    private SessionFixture() {}

    /** Messages go to a mock {@link Localization}, for a test to verify or ignore. */
    public static Session create(Player player, PlayerData data, MenuService menus) {
        return create(player, data, menus, mock(PlayerDataRepository.class));
    }

    public static Session create(Player player, PlayerData data, MenuService menus, PlayerDataRepository players) {
        var session = new Session(new TomlSecretsConfig(), mock(Bundle.class), menus, players, player, data);
        session.localization = mock(Localization.class);
        return session;
    }

    /** Messages are looked up in {@code bundle}. */
    public static Session withBundle(Bundle bundle, Player player, PlayerData data, MenuService menus) {
        return new Session(new TomlSecretsConfig(), bundle, menus, mock(PlayerDataRepository.class), player, data);
    }
}
