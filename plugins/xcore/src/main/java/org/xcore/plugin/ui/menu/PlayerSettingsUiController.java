package org.xcore.plugin.ui.menu;

import lombok.With;
import mindustry.gen.Iconc;
import mindustry.gen.Player;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.enums.IdentityDisplayMode;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.ui.Lens;
import org.xcore.ui.VNode;
import org.xcore.ui.form.FormSchema;
import org.xcore.ui.form.ValueCodec;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The player settings: profile, chat, language and badges, on four tabs of cards, laid out once
 * per {@link Screen}.
 */
public class PlayerSettingsUiController implements UiController<PlayerSettingsUiController.SettingsModel, PlayerSettingsUiController.SettingsEvent> {

    /** A tab of the settings; each has its own colour so the cards of a topic read as one group. */
    public enum Tab {
        PROFILE(Accent.GOLD, Iconc.players),
        CHAT(Accent.BLUE, Iconc.chat),
        LANGUAGE(Accent.GREEN, Iconc.planet),
        BADGES(Accent.PURPLE, Iconc.star);

        final Accent accent;
        final char glyph;

        Tab(Accent accent, char glyph) {
            this.accent = accent;
            this.glyph = glyph;
        }

        String key() {
            return "player-settings-tab-" + name().toLowerCase(Locale.ROOT);
        }

        String action() {
            return "action:tab:" + name().toLowerCase(Locale.ROOT);
        }
    }

    /** A setting that is either on or off and changes the moment its switch is pressed. */
    public enum Setting {
        GLOBAL_CHAT,
        DISCORD_RELAY,
        LEADERBOARD;

        String action() {
            return "action:toggle:" + name().toLowerCase(Locale.ROOT);
        }
    }

    public enum BadgesFilter {
        MY,
        ALL
    }

    public record LanguageOption(String code, String displayName) {}

    /** The languages, each named in itself; "auto", the language of the player's client, is offered apart. */
    public static final List<LanguageOption> AVAILABLE_LANGUAGES = List.of(
            new LanguageOption("be", "Беларуская"),
            new LanguageOption("cs", "Čeština"),
            new LanguageOption("de", "Deutsch"),
            new LanguageOption("en", "English"),
            new LanguageOption("es", "Español"),
            new LanguageOption("fr", "Français"),
            new LanguageOption("it", "Italiano"),
            new LanguageOption("pl", "Polski"),
            new LanguageOption("pt_BR", "Português"),
            new LanguageOption("ru", "Русский"),
            new LanguageOption("uk_UA", "Українська")
    );

    private static final java.util.regex.Pattern HEX_COLOR_PATTERN =
            java.util.regex.Pattern.compile("\\[#([0-9a-fA-F]{6})");

    public record SettingsModel(
            String targetUuid,
            String nickname,
            String username,
            /** What is typed into the username field; {@link #username} is what is saved. */
            @With String usernameDraft,
            @With boolean canChangeUsername,
            @With IdentityDisplayMode identityDisplayMode,
            @With String customNickname,
            @With String description,
            @With boolean globalChatVisible,
            @With boolean discordRelayVisible,
            @With boolean leaderboard,
            String activeBadge,
            @With String previewBadge,
            @With String language,
            @With String translatorLanguage,
            @With String badgeSymbolColorMode,
            Set<String> unlockedBadges,
            boolean isAdmin,
            String playerColorHex,
            Tab tab,
            BadgesFilter badgesFilter,
            String feedbackMessage,
            boolean isSuccess
    ) {
        public SettingsModel withTab(Tab newTab) {
            return new SettingsModel(targetUuid, nickname, username, usernameDraft, canChangeUsername,
                    identityDisplayMode, customNickname, description, globalChatVisible,
                    discordRelayVisible, leaderboard, activeBadge, previewBadge, language, translatorLanguage,
                    badgeSymbolColorMode, unlockedBadges, isAdmin, playerColorHex, newTab, badgesFilter,
                    "", true);
        }

        public SettingsModel withBadgesFilter(BadgesFilter filter) {
            return new SettingsModel(targetUuid, nickname, username, usernameDraft, canChangeUsername,
                    identityDisplayMode, customNickname, description, globalChatVisible,
                    discordRelayVisible, leaderboard, activeBadge, previewBadge, language, translatorLanguage,
                    badgeSymbolColorMode, unlockedBadges, isAdmin, playerColorHex, tab, filter,
                    "", true);
        }

        /** The saved username; the field shows it from then on. */
        public SettingsModel withUsername(String name) {
            return new SettingsModel(targetUuid, nickname, name, name, canChangeUsername,
                    identityDisplayMode, customNickname, description, globalChatVisible,
                    discordRelayVisible, leaderboard, activeBadge, previewBadge, language, translatorLanguage,
                    badgeSymbolColorMode, unlockedBadges, isAdmin, playerColorHex, tab, badgesFilter,
                    feedbackMessage, isSuccess);
        }

        /** Whether the username can be typed: once after it is granted, and always by an admin. */
        public boolean usernameEditable() {
            return canChangeUsername || isAdmin;
        }

        public SettingsModel withActiveBadge(String badge) {
            return new SettingsModel(targetUuid, nickname, username, usernameDraft, canChangeUsername,
                    identityDisplayMode, customNickname, description, globalChatVisible,
                    discordRelayVisible, leaderboard, badge, badge, language, translatorLanguage,
                    badgeSymbolColorMode, unlockedBadges, isAdmin, playerColorHex, tab, badgesFilter,
                    feedbackMessage, isSuccess);
        }

        public SettingsModel withFeedback(String msg, boolean success) {
            return new SettingsModel(targetUuid, nickname, username, usernameDraft, canChangeUsername,
                    identityDisplayMode, customNickname, description, globalChatVisible,
                    discordRelayVisible, leaderboard, activeBadge, previewBadge, language, translatorLanguage,
                    badgeSymbolColorMode, unlockedBadges, isAdmin, playerColorHex, tab, badgesFilter,
                    msg, success);
        }
    }

    public sealed interface SettingsEvent {
        record Save(MenuResult result) implements SettingsEvent {}
        record ResetNickname(MenuResult result) implements SettingsEvent {}
        record SelectTab(Tab tab, MenuResult result) implements SettingsEvent {}
        record SelectBadgesFilter(BadgesFilter filter) implements SettingsEvent {}
        record Toggle(Setting setting, MenuResult result) implements SettingsEvent {}
        record SelectSymbolColorMode(String mode) implements SettingsEvent {}
        record SelectIdentityDisplayMode(IdentityDisplayMode mode, MenuResult result) implements SettingsEvent {}
        record PreviewBadge(String badgeId) implements SettingsEvent {}
        record EquipBadge(String badgeId) implements SettingsEvent {}
        record UnequipBadge() implements SettingsEvent {}
        record SelectLanguage(String code, MenuResult result) implements SettingsEvent {}
        record SelectTranslatorLanguage(String code, MenuResult result) implements SettingsEvent {}
        record Close() implements SettingsEvent {}
        /** Who holds the username being saved, read off the game thread; {@code holderUuid} is null when nobody does. */
        record UsernameChecked(SettingsModel saving, boolean failed, String holderUuid) implements SettingsEvent {}
    }

    static final String USERNAME_CHECK = "username-check";

    private final PlayerMenu menu;
    private final PlayerProfileSettingsService profileSettings;
    private final Session session;
    private final PlayerSettingsView view;
    private final PlayerData targetData;

    public PlayerSettingsUiController(PlayerMenu menu,
                                      PlayerProfileSettingsService profileSettings,
                                      Session session,
                                      PlayerData targetData) {
        this.menu = menu;
        this.profileSettings = profileSettings;
        this.session = session;
        this.view = new PlayerSettingsView(session);
        this.targetData = targetData;
    }

    public static SettingsModel createModel(Session session, PlayerData targetData) {
        return createModel(session, targetData, Tab.PROFILE);
    }

    public static SettingsModel createModel(Session session, PlayerData targetData, Tab initialTab) {
        boolean isSelf = session != null && session.data != null && targetData != null
                && Objects.equals(session.data.uuid, targetData.uuid);
        return createModel(session, targetData, initialTab, isSelf ? session.player : null);
    }

    public static SettingsModel createModel(Session session, PlayerData targetData, Tab initialTab, Player targetPlayer) {
        Objects.requireNonNull(targetData, "targetData");
        String customNick = targetData.customNickname != null ? targetData.customNickname : "";
        String desc = targetData.description != null ? targetData.description : "";
        String playerColorHex = resolvePlayerColorHex(session, targetData);

        Set<String> unlocked = targetData.unlockedBadges != null ? targetData.unlockedBadges : Set.of();
        boolean admin = targetPlayer != null && targetPlayer.admin;

        String activeBadge = targetData.activeBadge != null ? targetData.activeBadge : "";
        String initialPreview = !activeBadge.isBlank()
                ? activeBadge
                : (!unlocked.isEmpty() ? unlocked.iterator().next() : Badge.DEVELOPER.id());

        boolean globalChat = targetData.globalChatVisible != null ? targetData.globalChatVisible : true;
        boolean discordRelay = targetData.discordRelayVisible != null ? targetData.discordRelayVisible : false;
        boolean leaderboard = targetData.leaderboard;
        String username = targetData.username != null ? targetData.username : "";
        IdentityDisplayMode identityMode = targetData.identityDisplayMode != null
                ? targetData.identityDisplayMode
                : IdentityDisplayMode.PID;

        return new SettingsModel(
                targetData.uuid,
                targetData.nickname != null ? targetData.nickname : "",
                username,
                username,
                targetData.canChangeUsername,
                identityMode,
                customNick,
                desc,
                globalChat,
                discordRelay,
                leaderboard,
                activeBadge,
                initialPreview,
                targetData.language != null ? targetData.language : "auto",
                targetData.translatorLanguage != null ? targetData.translatorLanguage : "off",
                targetData.badgeSymbolColorMode != null ? targetData.badgeSymbolColorMode : "default",
                unlocked,
                admin,
                playerColorHex,
                initialTab != null ? initialTab : Tab.PROFILE,
                BadgesFilter.MY,
                "",
                false
        );
    }

    public static String resolvePlayerColorHex(Session session, PlayerData targetData) {
        boolean isSelf = session != null && session.data != null && targetData != null && Objects.equals(session.data.uuid, targetData.uuid);
        if (isSelf && session.player != null && session.player.color != null) {
            String colStr = session.player.color.toString();
            if (colStr != null && colStr.length() >= 6) {
                String hex = colStr.substring(0, 6);
                if (!"ffffff".equalsIgnoreCase(hex) && !"000000".equalsIgnoreCase(hex)) {
                    return hex.toUpperCase(Locale.ROOT);
                }
            }
        }
        String name = targetData != null && targetData.customNickname != null && !targetData.customNickname.isBlank()
                ? targetData.customNickname
                : (targetData != null && targetData.nickname != null ? targetData.nickname : "");
        var m = HEX_COLOR_PATTERN.matcher(name);
        if (m.find()) {
            return m.group(1).toUpperCase(Locale.ROOT);
        }
        if (isSelf && session.player != null && session.player.color != null) {
            String colStr = session.player.color.toString();
            if (colStr != null && colStr.length() >= 6) {
                return colStr.substring(0, 6).toUpperCase(Locale.ROOT);
            }
        }
        return "FFD37F";
    }

    /**
     * The text fields of the settings. A press carries the fields of the build its button came
     * from (a button a patch built, only that patch's); the rest keep their value.
     */
    private static final FormSchema<SettingsModel> FORM = new FormSchema<SettingsModel>()
            .bind("field_nickname", Lens.of(SettingsModel::customNickname, SettingsModel::withCustomNickname),
                    ValueCodec.string(), List.of())
            .bind("field_description", Lens.of(SettingsModel::description, SettingsModel::withDescription),
                    ValueCodec.string(), List.of())
            .bind("field_username", Lens.of(SettingsModel::usernameDraft, SettingsModel::withUsernameDraft),
                    ValueCodec.string(), List.of());

    public static SettingsModel syncFormValues(SettingsModel current, MenuResult result) {
        return result == null ? current : FORM.apply(current, result).model();
    }

    public static String resolveLanguageDisplay(String code, Localization local) {
        if (code == null || code.isBlank() || "auto".equalsIgnoreCase(code)) {
            return t(local, "auto");
        }
        for (LanguageOption opt : AVAILABLE_LANGUAGES) {
            if (opt.code().equalsIgnoreCase(code)) {
                return opt.displayName();
            }
        }
        return code;
    }

    public static String resolveTranslatorDisplay(String code, Localization local) {
        if (code == null || code.isBlank() || "off".equalsIgnoreCase(code)) {
            return t(local, "player-settings-translator-off");
        }
        return resolveLanguageDisplay(code, local);
    }

    public static String activeBadgeName(Localization local, PlayerData targetData) {
        if (targetData == null) return t(local, "none");
        Badge badge = Badge.byId(targetData.activeBadge);
        if (badge == null || targetData.unlockedBadges == null || !targetData.unlockedBadges.contains(badge.id())) {
            return t(local, "none");
        }
        return badgeLabel(local, badge);
    }

    public static String badgeLabel(Localization local, Badge badge) {
        if (badge == null) return "";
        String name = t(local, badge.nameKey(), badge.name());
        return badge.tag() + " [white]" + name + "[]";
    }

    public static String badgeLabelWithColor(Localization local, Badge badge, String symbolColorMode, String playerColorHex) {
        if (badge == null) return "";
        String name = t(local, badge.nameKey(), badge.name());
        String tag = renderBadgeTagExact(badge, symbolColorMode, playerColorHex);
        return tag + " [white]" + name + "[]";
    }

    public static String renderBadgeTagExact(Badge badge, String symbolColorMode, String playerColorHex) {
        if (badge == null) return "";
        return badge.tag(symbolColorMode, playerColorHex == null || playerColorHex.isBlank() ? "" : "[#" + playerColorHex + "]");
    }

    /** The stored mode as one of the menu's choices; an unknown value draws the badge in its own colour. */
    public static String symbolColorMode(String mode) {
        String lower = mode == null ? "" : mode.toLowerCase(Locale.ROOT);
        return lower.equals("player-color") || lower.equals("player-color-full") ? lower : "default";
    }

    public static String buildChatPreviewText(SettingsModel model, Localization local) {
        StringBuilder sb = new StringBuilder();

        // 1. Admin badge (if admin)
        if (model.isAdmin()) {
            sb.append(Badge.ADMIN.tag()).append(" ");
        }

        // 2. Active or previewed badge
        String badgeId = model.previewBadge() != null && !model.previewBadge().isBlank()
                ? model.previewBadge()
                : model.activeBadge();

        if (badgeId != null && !badgeId.isBlank()) {
            Badge b = Badge.byId(badgeId);
            if (b != null) {
                sb.append(renderBadgeTagExact(b, model.badgeSymbolColorMode(), model.playerColorHex())).append(" ");
            }
        }

        // 3. Player name (preserving existing color tags, or prepending [accent] if plain)
        String rawName = model.customNickname() != null && !model.customNickname().isBlank()
                ? model.customNickname()
                : (model.nickname() != null && !model.nickname().isBlank() ? model.nickname() : t(local, "player-menu-player"));

        if (rawName.startsWith("[")) {
            sb.append(rawName);
        } else {
            sb.append("[accent]").append(rawName);
        }

        // 4. Message suffix
        sb.append("[white][lightgray]: [white]").append(t(local, "player-settings-chat-preview-message")).append("[]");

        return sb.toString();
    }

    /** Saves what the profile tab holds; {@code renamed} once the new username is known to be free. */
    private UpdateResult<SettingsModel> commitSave(SettingsModel updated, boolean renamed) {
        String newNick = updated.customNickname() != null ? updated.customNickname().trim() : "";
        updated = updated.withCustomNickname(newNick);

        if (renamed) {
            String newUsername = updated.usernameDraft().trim();
            profileSettings.updateUsername(targetData, newUsername);
            updated = updated.withUsername(newUsername).withCanChangeUsername(false);
        }

        if (profileSettings != null) {
            profileSettings.updateCustomNickname(targetData, newNick, true, true);
            profileSettings.updateDescription(targetData, updated.description() != null ? updated.description().trim() : "");
        }

        String successMsg = t(session, "player-settings-saved");
        return UpdateResult.rerender(updated.withFeedback(successMsg, true));
    }

    @Override
    public UpdateResult<SettingsModel> update(SettingsModel model, SettingsEvent event, ControllerContext ctx) {
        return switch (event) {
            case SettingsEvent.Save(MenuResult result) -> {
                SettingsModel updated = syncFormValues(model, result);

                String newNick = updated.customNickname() != null ? updated.customNickname().trim() : "";
                if (!newNick.isEmpty() && profileSettings != null) {
                    var validation = profileSettings.validateCustomNickname(newNick);
                    if (!validation.valid()) {
                        String errKey = validation.errorKey() != null ? validation.errorKey() : "error-nickname-invalid";
                        String localizedErr = t(session, errKey, Map.of("max", validation.maxBytes()));
                        yield UpdateResult.rerender(updated.withFeedback("[scarlet]⚠ " + localizedErr + "[]", false));
                    }
                }

                String newUsername = updated.usernameDraft() != null ? updated.usernameDraft().trim() : "";
                boolean renamed = updated.usernameEditable() && profileSettings != null
                        && !newUsername.isEmpty() && !newUsername.equalsIgnoreCase(model.username());
                if (renamed) {
                    var validation = profileSettings.validateUsername(newUsername);
                    if (!validation.valid()) {
                        yield UpdateResult.rerender(updated.withFeedback(
                                "[scarlet]⚠ " + t(session, validation.errorKey()) + "[]", false));
                    }
                    // Whether another player holds the name is read off the game thread; the save goes on in UsernameChecked.
                    yield UpdateResult.of(updated).effect(USERNAME_CHECK, menu.checkUsername(newUsername, updated));
                }
                yield commitSave(updated, false);
            }

            case SettingsEvent.UsernameChecked(SettingsModel saving, boolean failed, String holderUuid) -> {
                if (failed) {
                    yield UpdateResult.rerender(saving.withFeedback(
                            "[scarlet]⚠ " + t(session, "error-processing-request") + "[]", false));
                }
                if (holderUuid != null && !Objects.equals(holderUuid, targetData.uuid)) {
                    yield UpdateResult.rerender(saving.withFeedback(
                            "[scarlet]⚠ " + t(session, "error-username-taken") + "[]", false));
                }
                yield commitSave(saving, true);
            }

            case SettingsEvent.ResetNickname(var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                if (profileSettings != null) {
                    profileSettings.updateCustomNickname(targetData, "", true, true);
                }
                String resetMsg = t(session, "player-settings-reset-feedback");
                yield UpdateResult.rerender(updated.withCustomNickname("").withFeedback(resetMsg, true));
            }

            case SettingsEvent.SelectTab(Tab tab, MenuResult result) -> {
                SettingsModel updated = syncFormValues(model, result);
                yield UpdateResult.rerender(updated.withTab(tab));
            }

            case SettingsEvent.SelectBadgesFilter(BadgesFilter filter) ->
                    UpdateResult.rerender(model.withBadgesFilter(filter));

            case SettingsEvent.Toggle(Setting setting, MenuResult result) -> {
                // What is typed on the tab but not saved yet must survive the page being built again.
                SettingsModel updated = syncFormValues(model, result);
                updated = switch (setting) {
                    case GLOBAL_CHAT -> {
                        boolean visible = !updated.globalChatVisible();
                        if (profileSettings != null) profileSettings.updateGlobalChatVisible(targetData, visible);
                        yield updated.withGlobalChatVisible(visible);
                    }
                    case DISCORD_RELAY -> {
                        boolean visible = !updated.discordRelayVisible();
                        if (profileSettings != null) profileSettings.updateDiscordRelayVisible(targetData, visible);
                        yield updated.withDiscordRelayVisible(visible);
                    }
                    case LEADERBOARD -> {
                        boolean shown = !updated.leaderboard();
                        if (profileSettings != null) profileSettings.updateLeaderboard(targetData, shown);
                        yield updated.withLeaderboard(shown);
                    }
                };
                yield UpdateResult.rerender(updated.withFeedback("", true));
            }

            case SettingsEvent.SelectIdentityDisplayMode(IdentityDisplayMode mode, MenuResult result) -> {
                // What is typed on the tab but not saved yet must survive the page being built again.
                SettingsModel updated = syncFormValues(model, result);
                if (updated.identityDisplayMode() == mode) {
                    yield UpdateResult.of(updated);
                }
                if (profileSettings != null) profileSettings.updateIdentityDisplayMode(targetData, mode);
                yield UpdateResult.rerender(updated.withIdentityDisplayMode(mode).withFeedback("", true));
            }

            case SettingsEvent.SelectSymbolColorMode(String mode) -> {
                if (symbolColorMode(model.badgeSymbolColorMode()).equals(mode)) {
                    yield UpdateResult.of(model);
                }
                if (profileSettings != null) {
                    profileSettings.updateBadgeSymbolColorMode(targetData, mode, true, true);
                }
                yield UpdateResult.rerender(model.withBadgeSymbolColorMode(mode).withFeedback("", true));
            }

            case SettingsEvent.PreviewBadge(var badgeId) ->
                    UpdateResult.rerender(model.withPreviewBadge(badgeId));

            case SettingsEvent.EquipBadge(var badgeId) -> {
                Badge badge = Badge.byId(badgeId);
                boolean isOwned = model.unlockedBadges() != null && model.unlockedBadges().contains(badgeId);
                if (badge == null || !badge.selectable() || badge.system() || !isOwned) {
                    String err = t(session, "error-badge-not-unlocked");
                    yield UpdateResult.rerender(model.withFeedback("[scarlet]⚠ " + err + "[]", false));
                }
                if (profileSettings != null) {
                    profileSettings.updateActiveBadge(targetData, badge.id(), true, true);
                }
                yield UpdateResult.rerender(model.withActiveBadge(badge.id()).withFeedback("", true));
            }

            case SettingsEvent.UnequipBadge() -> {
                if (profileSettings != null) {
                    profileSettings.updateActiveBadge(targetData, "", true, true);
                }
                yield UpdateResult.rerender(model.withActiveBadge("").withFeedback("", true));
            }

            case SettingsEvent.SelectLanguage(var code, var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                if (profileSettings != null) {
                    profileSettings.updateLanguage(targetData, code);
                }
                yield UpdateResult.rerender(updated.withLanguage(code).withFeedback("", true));
            }

            case SettingsEvent.SelectTranslatorLanguage(var code, var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                if (profileSettings != null) {
                    profileSettings.updateTranslatorLanguage(targetData, code);
                }
                yield UpdateResult.rerender(updated.withTranslatorLanguage(code).withFeedback("", true));
            }

            case SettingsEvent.Close() -> {
                yield UpdateResult.close(model);
            }
        };
    }

    @Override
    public VNode render(SettingsModel model) {
        return Screen.each(screen -> view.window(model, screen));
    }

    @Override
    public SettingsEvent parseEvent(MenuResult result) {
        // A close of the dialog never reaches here; the session ends it.
        if (result == null || result.wasCancelled()) return null;

        String res = result.result;

        if ("action:save".equals(res)) return new SettingsEvent.Save(result);
        if ("action:reset_nick".equals(res)) return new SettingsEvent.ResetNickname(result);
        if ("action:symbol_color:default".equals(res)) return new SettingsEvent.SelectSymbolColorMode("default");
        if ("action:symbol_color:player-color".equals(res)) return new SettingsEvent.SelectSymbolColorMode("player-color");
        if ("action:symbol_color:player-color-full".equals(res)) return new SettingsEvent.SelectSymbolColorMode("player-color-full");
        if ("action:unequip_badge".equals(res)) return new SettingsEvent.UnequipBadge();

        if (res.startsWith("action:tab:")) {
            String tabStr = res.substring("action:tab:".length()).toUpperCase(Locale.ROOT);
            try {
                Tab tab = Tab.valueOf(tabStr);
                return new SettingsEvent.SelectTab(tab, result);
            } catch (IllegalArgumentException ignored) {}
        }

        if (res.startsWith("action:toggle:")) {
            String name = res.substring("action:toggle:".length()).toUpperCase(Locale.ROOT);
            try {
                return new SettingsEvent.Toggle(Setting.valueOf(name), result);
            } catch (IllegalArgumentException ignored) {}
        }

        if (res.startsWith("action:identity_mode:")) {
            String name = res.substring("action:identity_mode:".length()).toUpperCase(Locale.ROOT);
            try {
                return new SettingsEvent.SelectIdentityDisplayMode(IdentityDisplayMode.valueOf(name), result);
            } catch (IllegalArgumentException ignored) {}
        }

        if (res.startsWith("action:badges_filter:")) {
            String fStr = res.substring("action:badges_filter:".length()).toUpperCase(Locale.ROOT);
            try {
                BadgesFilter f = BadgesFilter.valueOf(fStr);
                return new SettingsEvent.SelectBadgesFilter(f);
            } catch (IllegalArgumentException ignored) {}
        }

        if (res.startsWith("action:preview_badge:")) {
            return new SettingsEvent.PreviewBadge(res.substring("action:preview_badge:".length()));
        }

        if (res.startsWith("action:equip_badge:")) {
            return new SettingsEvent.EquipBadge(res.substring("action:equip_badge:".length()));
        }

        if (res.startsWith("action:select_lang:")) {
            return new SettingsEvent.SelectLanguage(res.substring("action:select_lang:".length()), result);
        }

        if (res.startsWith("action:select_translator:")) {
            return new SettingsEvent.SelectTranslatorLanguage(res.substring("action:select_translator:".length()), result);
        }

        return null;
    }
}
