package admintools.auth;

import arc.Settings;

/** Keeps the existing installation keys. Plaintext credentials are read only for migration. */
final class AuthPreferences {
    private static final String TOKEN = "admintools-auth-token";
    private static final String LEGACY = "admintools-auth-password";
    private static final String AUTO = "admintools-auth-autologin";
    private final Settings settings;

    AuthPreferences(Settings settings) {
        this.settings = settings;
    }

    String token() {
        return settings.getString(TOKEN, "");
    }

    String legacyPassword() {
        return settings.getString(LEGACY, "");
    }

    boolean remembered() {
        return !token().isEmpty() || !legacyPassword().isEmpty();
    }

    boolean autoLogin() {
        return settings.getBool(AUTO, true);
    }

    void autoLogin(boolean enabled) {
        settings.put(AUTO, enabled);
        settings.saveValues();
    }

    void success(boolean remember, boolean auto, String token) {
        settings.remove(LEGACY);
        if (!remember) settings.remove(TOKEN);
        else if (token != null && !token.isEmpty()) settings.put(TOKEN, token);
        autoLogin(auto);
    }

    void clear() {
        settings.remove(TOKEN);
        settings.remove(LEGACY);
        settings.saveValues();
    }
}
