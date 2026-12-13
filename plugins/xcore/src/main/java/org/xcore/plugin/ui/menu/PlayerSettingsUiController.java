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
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.Locale;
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

    private final PlayerSettingsForm form;
    private final PlayerProfileSettingsService profileSettings;
    private final Session session;
    private final PlayerSettingsView view;
    private final PlayerData targetData;

    public PlayerSettingsUiController(PlayerMenu menu,
                                      PlayerProfileSettingsService profileSettings,
                                      Session session,
                                      PlayerData targetData) {
        this.form = new PlayerSettingsForm(menu, profileSettings, session, targetData);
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
        boolean isSelf = session != null && session.data != null && targetData != null
                && Objects.equals(session.data.uuid, targetData.uuid);
        String color = isSelf && session.player != null && session.player.color != null
                ? session.player.color.toString() : null;
        String hex = color != null && color.length() >= 6 ? color.substring(0, 6).toUpperCase(Locale.ROOT) : null;
        if (hex != null && !"FFFFFF".equals(hex) && !"000000".equals(hex)) return hex;

        String name = targetData != null && targetData.customNickname != null && !targetData.customNickname.isBlank()
                ? targetData.customNickname
                : (targetData != null && targetData.nickname != null ? targetData.nickname : "");
        var match = HEX_COLOR_PATTERN.matcher(name);
        if (match.find()) return match.group(1).toUpperCase(Locale.ROOT);
        return hex != null ? hex : "FFD37F";
    }

    public static SettingsModel syncFormValues(SettingsModel current, MenuResult result) {
        return PlayerSettingsForm.syncFormValues(current, result);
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
        StringBuilder preview = new StringBuilder();
        if (model.isAdmin()) preview.append(Badge.ADMIN.tag()).append(" ");

        Badge badge = Badge.byId(model.previewBadge() != null && !model.previewBadge().isBlank()
                ? model.previewBadge() : model.activeBadge());
        if (badge != null) {
            preview.append(renderBadgeTagExact(badge, model.badgeSymbolColorMode(), model.playerColorHex())).append(" ");
        }

        String name = model.customNickname();
        if (name == null || name.isBlank()) name = model.nickname();
        if (name == null || name.isBlank()) name = t(local, "player-menu-player");
        if (!name.startsWith("[")) preview.append("[accent]");
        return preview.append(name).append("[white][lightgray]: [white]")
                .append(t(local, "player-settings-chat-preview-message")).append("[]").toString();
    }

    @Override
    public UpdateResult<SettingsModel> update(SettingsModel model, SettingsEvent event, ControllerContext ctx) {
        return switch (event) {
            case SettingsEvent.Save(var result) -> form.save(model, result);
            case SettingsEvent.UsernameChecked(var saving, boolean failed, String holderUuid) ->
                    form.usernameChecked(model, saving, failed, holderUuid);

            case SettingsEvent.ResetNickname(var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                profileSettings.updateCustomNickname(targetData, "", true, true);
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
                        profileSettings.updateGlobalChatVisible(targetData, visible);
                        yield updated.withGlobalChatVisible(visible);
                    }
                    case DISCORD_RELAY -> {
                        boolean visible = !updated.discordRelayVisible();
                        profileSettings.updateDiscordRelayVisible(targetData, visible);
                        yield updated.withDiscordRelayVisible(visible);
                    }
                    case LEADERBOARD -> {
                        boolean shown = !updated.leaderboard();
                        profileSettings.updateLeaderboard(targetData, shown);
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
                profileSettings.updateIdentityDisplayMode(targetData, mode);
                yield UpdateResult.rerender(updated.withIdentityDisplayMode(mode).withFeedback("", true));
            }

            case SettingsEvent.SelectSymbolColorMode(String mode) -> {
                if (symbolColorMode(model.badgeSymbolColorMode()).equals(mode)) {
                    yield UpdateResult.of(model);
                }
                profileSettings.updateBadgeSymbolColorMode(targetData, mode, true, true);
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
                profileSettings.updateActiveBadge(targetData, badge.id(), true, true);
                yield UpdateResult.rerender(model.withActiveBadge(badge.id()).withFeedback("", true));
            }

            case SettingsEvent.UnequipBadge() -> {
                profileSettings.updateActiveBadge(targetData, "", true, true);
                yield UpdateResult.rerender(model.withActiveBadge("").withFeedback("", true));
            }

            case SettingsEvent.SelectLanguage(var code, var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                profileSettings.updateLanguage(targetData, code);
                yield UpdateResult.rerender(updated.withLanguage(code).withFeedback("", true));
            }

            case SettingsEvent.SelectTranslatorLanguage(var code, var result) -> {
                SettingsModel updated = syncFormValues(model, result);
                profileSettings.updateTranslatorLanguage(targetData, code);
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

        String action = result.result;
        return switch (action) {
            case "action:save" -> new SettingsEvent.Save(result);
            case "action:reset_nick" -> new SettingsEvent.ResetNickname(result);
            case "action:unequip_badge" -> new SettingsEvent.UnequipBadge();
            default -> parseChoice(action, result);
        };
    }

    private static SettingsEvent parseChoice(String action, MenuResult result) {
        if (!action.startsWith("action:")) return null;
        int separator = action.indexOf(':', "action:".length());
        if (separator < 0) return null;
        String value = action.substring(separator + 1);
        try {
            return switch (action.substring("action:".length(), separator)) {
                case "tab" -> new SettingsEvent.SelectTab(Tab.valueOf(value.toUpperCase(Locale.ROOT)), result);
                case "toggle" -> new SettingsEvent.Toggle(Setting.valueOf(value.toUpperCase(Locale.ROOT)), result);
                case "identity_mode" -> new SettingsEvent.SelectIdentityDisplayMode(
                        IdentityDisplayMode.valueOf(value.toUpperCase(Locale.ROOT)), result);
                case "badges_filter" -> new SettingsEvent.SelectBadgesFilter(BadgesFilter.valueOf(value.toUpperCase(Locale.ROOT)));
                case "symbol_color" -> symbolColorMode(value).equals(value) ? new SettingsEvent.SelectSymbolColorMode(value) : null;
                case "preview_badge" -> new SettingsEvent.PreviewBadge(value);
                case "equip_badge" -> new SettingsEvent.EquipBadge(value);
                case "select_lang" -> new SettingsEvent.SelectLanguage(value, result);
                case "select_translator" -> new SettingsEvent.SelectTranslatorLanguage(value, result);
                default -> null;
            };
        } catch (IllegalArgumentException unknownChoice) {
            return null;
        }
    }
}
