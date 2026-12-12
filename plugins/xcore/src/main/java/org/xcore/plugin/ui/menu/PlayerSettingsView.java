package org.xcore.plugin.ui.menu;

import arc.util.Strings;
import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.enums.IdentityDisplayMode;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Kit.Option;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.BadgesFilter;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.LanguageOption;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.Setting;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.SettingsModel;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController.Tab;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.xcore.plugin.ui.kit.Kit.BUTTON_HEIGHT;
import static org.xcore.plugin.ui.kit.Kit.FIELD_HEIGHT;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Kit.MARGIN;
import static org.xcore.plugin.ui.kit.Kit.PAD;
import static org.xcore.plugin.ui.kit.Kit.TAB_GAP;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.AVAILABLE_LANGUAGES;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.badgeLabelWithColor;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.buildChatPreviewText;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.resolveLanguageDisplay;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.resolveTranslatorDisplay;
import static org.xcore.plugin.ui.menu.PlayerSettingsUiController.symbolColorMode;

final class PlayerSettingsView {
    private static final float STATE_ICON = 24f;
    /** The narrowest a button holds the longest language name, a colour mode, a badge filter. */
    private static final float LANGUAGE_OPTION = 124f;
    private static final float COLOR_OPTION = 290f;
    private static final float FILTER_OPTION = 150f;

    private final Session session;

    PlayerSettingsView(Session session) {
        this.session = session;
    }

    /** The settings laid out for one class of screens. */
    VNode window(SettingsModel model, Screen screen) {
        Tab current = model.tab();
        float width = screen.width();

        return Kit.window(window -> {
            window.add(Kit.header(width, "[accent]" + Iconc.settings + "[] " + t(session, "player-menu-settings-title")
                    + "[]  " + playerName(model))).row();
            window.add(tabs(width, model)).row();
            window.add(Kit.line(width, current.accent)).row();

            if (model.feedbackMessage() != null && !model.feedbackMessage().isBlank()) {
                window.add(Kit.feedback(width, model.feedbackMessage(), model.isSuccess())).row();
            }

            Kit.body(window, screen, body -> {
                switch (current) {
                    case PROFILE -> profile(body, screen, model);
                    case CHAT -> chat(body, screen, model);
                    case LANGUAGE -> language(body, screen, model);
                    case BADGES -> badges(body, screen, model);
                }
            });
        });
    }

    private VNode tabs(float width, SettingsModel model) {
        List<Kit.Tab> tabs = new ArrayList<>();
        for (Tab tab : Tab.values()) {
            String count = tab == Tab.BADGES && !model.unlockedBadges().isEmpty()
                    ? " (" + model.unlockedBadges().size() + ")" : "";
            tabs.add(new Kit.Tab(tab.glyph, t(session, tab.key()) + count, tab.action(), tab.accent, tab == model.tab()));
        }
        return Kit.tabs(width, "tabs", tabs);
    }

    // ------------------------------------------------------------------ tabs

    private void profile(Ui.TableBuilder body, Screen screen, SettingsModel model) {
        VNode identity = Kit.card(screen.card(), Tab.PROFILE.accent, Iconc.pencil + " " + t(session, "player-settings-identity"),
                (content, inner) -> {
                    content.labelWrap(Text.raw("[lightgray]" + t(session, "player-menu-settings-customNickname") + "[]"),
                            l -> l.width(inner).padBottom(2f)).row();
                    content.field("field_nickname", f -> f
                            .value(model.customNickname())
                            .hint(Strings.stripColors(t(session, "player-menu-settings-customNickname-message")))
                            .maxLength(256)
                            .layout(l -> l.width(inner).height(FIELD_HEIGHT).padBottom(GAP))).row();
                    content.labelWrap(Text.raw("[lightgray]" + t(session, "player-menu-settings-description") + "[]"),
                            l -> l.width(inner).padBottom(2f)).row();
                    content.field("field_description", f -> f
                            .value(model.description())
                            .maxLength(200)
                            .layout(l -> l.width(inner).height(FIELD_HEIGHT).padBottom(GAP))).row();
                    username(content, inner, model);
                    content.add(Kit.actions(inner, List.of(
                            new Kit.Action(t(session, "player-menu-settings-customNickname-reset"), "action:reset_nick"),
                            new Kit.Action("[accent]" + Iconc.save + " " + t(session, "save") + "[]", "action:save")))).row();
                });

        VNode display = Kit.card(screen.card(), Tab.PROFILE.accent, Iconc.chartBar + " " + t(session, "player-settings-interface"),
                (content, inner) -> {
                    content.add(toggle(Setting.LEADERBOARD, model.leaderboard(),
                            "player-settings-leaderboard", inner, GAP)).row();
                    content.labelWrap(Text.raw("[lightgray]" + Strings.stripColors(t(session, "player-settings-identity-mode")) + "[]"),
                            l -> l.width(inner).padBottom(2f)).row();
                    List<Option> modes = new ArrayList<>();
                    for (IdentityDisplayMode mode : IdentityDisplayMode.values()) {
                        String name = mode.name().toLowerCase(Locale.ROOT);
                        modes.add(new Option(t(session, "player-settings-identity-mode-" + name),
                                "action:identity_mode:" + name, mode == model.identityDisplayMode()));
                    }
                    Kit.options(content, inner, "identity_mode", modes);
                });

        VNode badge = Kit.card(screen.card(), Tab.PROFILE.accent, Iconc.star + " " + t(session, "player-settings-tab-badges"),
                (content, inner) -> {
                    Badge active = Badge.byId(model.activeBadge());
                    String name = active != null
                            ? badgeLabelWithColor(locale(session), active, model.badgeSymbolColorMode(), model.playerColorHex())
                            : "[gray]" + t(session, "none") + "[]";
                    content.labelWrap(Text.raw(name), l -> l.width(inner).padBottom(GAP)).row();
                    content.button(Text.raw("[accent]" + t(session, "player-settings-manage-badges") + " " + Iconc.right + "[]"),
                            Tab.BADGES.action(), b -> b
                                    .style("flatBordert")
                                    .layout(l -> l.width(inner).height(BUTTON_HEIGHT))).row();
                });

        body.add(Kit.columns(screen, List.of(identity), List.of(display, badge))).row();
    }

    /** The username: a field while it can be changed, a line of text once it is settled. */
    private void username(Ui.TableBuilder content, float inner, SettingsModel model) {
        if (model.usernameEditable()) {
            content.labelWrap(Text.raw(t(session, "player-settings-username-editable")),
                    l -> l.width(inner).padBottom(2f)).row();
            content.field("field_username", f -> f
                    .value(model.usernameDraft())
                    .hint(Strings.stripColors(t(session, "player-settings-username-hint")))
                    .maxLength(32)
                    .layout(l -> l.width(inner).height(FIELD_HEIGHT).padBottom(GAP))).row();
            return;
        }
        Localization local = locale(session);
        // The longest username is wider than a card of a phone, and there is nowhere to break it.
        String name = TextWidth.fit(TextWidth.escape(model.username()), inner - TextWidth.of("@"));
        String line;
        if (model.username().isBlank()) {
            line = t(session, "player-settings-username-none");
        } else {
            line = t(local, "player-settings-username-locked", Map.of("username", name), "@" + name);
        }
        content.labelWrap(Text.raw(line), l -> l.width(inner).padBottom(GAP)).row();
    }

    private void chat(Ui.TableBuilder body, Screen screen, SettingsModel model) {
        VNode visibility = Kit.card(screen.card(), Tab.CHAT.accent, Iconc.chat + " " + t(session, "player-menu-settings-chat"),
                (content, inner) -> {
                    content.add(toggle(Setting.GLOBAL_CHAT, model.globalChatVisible(),
                            "player-settings-global-chat", inner, TAB_GAP)).row();
                    content.add(toggle(Setting.DISCORD_RELAY, model.discordRelayVisible(),
                            "player-settings-discord-relay", inner, 0f)).row();
                });

        boolean off = isTranslatorOff(model.translatorLanguage());
        List<Option> options = new ArrayList<>();
        options.add(new Option(t(session, "player-settings-translator-off"), "action:select_translator:off", off));
        for (LanguageOption language : AVAILABLE_LANGUAGES) {
            options.add(new Option(language.displayName(), "action:select_translator:" + language.code(),
                    !off && language.code().equalsIgnoreCase(model.translatorLanguage())));
        }
        VNode translator = Kit.card(screen.card(), Tab.CHAT.accent,
                Iconc.bookOpen + " " + t(session, "player-settings-translator-lang") + ": [white]"
                        + resolveTranslatorDisplay(model.translatorLanguage(), locale(session)),
                (content, inner) -> {
                    content.labelWrap(Text.raw("[lightgray]" + t(session, "player-settings-translator-hint") + "[]"),
                            l -> l.width(inner).padBottom(GAP)).row();
                    Kit.options(content, inner, LANGUAGE_OPTION, "translator", options);
                });

        body.add(Kit.columns(screen, List.of(visibility), List.of(translator))).row();
    }

    private void language(Ui.TableBuilder body, Screen screen, SettingsModel model) {
        List<Option> options = new ArrayList<>();
        options.add(new Option(t(session, "auto"), "action:select_lang:auto", "auto".equalsIgnoreCase(model.language())));
        for (LanguageOption language : AVAILABLE_LANGUAGES) {
            options.add(new Option(language.displayName(), "action:select_lang:" + language.code(),
                    language.code().equalsIgnoreCase(model.language())));
        }
        body.add(Kit.card(screen.cards(), Tab.LANGUAGE.accent,
                Iconc.planet + " " + t(session, "player-settings-language") + ": [white]" + resolveLanguageDisplay(model.language(), locale(session)),
                (content, inner) -> {
                    content.labelWrap(Text.raw("[lightgray]" + t(session, "player-settings-language-hint") + "[]"),
                            l -> l.width(inner).padBottom(GAP)).row();
                    Kit.options(content, inner, LANGUAGE_OPTION, "language", options);
                })).row();
    }

    private void badges(Ui.TableBuilder body, Screen screen, SettingsModel model) {
        float full = screen.cards();

        body.add(Kit.card(full, Tab.BADGES.accent, Iconc.eye + " " + t(session, "player-settings-chat-preview"), (content, inner) -> {
            content.add(Ui.table(line -> {
                line.background("whiteui");
                line.margin(MARGIN);
                line.layout(l -> l.width(inner).color(Kit.INSET));
                line.labelWrap(Text.raw(buildChatPreviewText(model, locale(session))), l -> l.width(inner - 2f * MARGIN));
            })).row();
            Badge shown = Badge.byId(model.previewBadge() != null && !model.previewBadge().isBlank()
                    ? model.previewBadge() : model.activeBadge());
            if (shown != null) {
                boolean worn = shown.id().equals(model.activeBadge());
                content.labelWrap(Text.raw(worn
                                ? "[lightgray]" + t(session, "badge-state-active") + ": [lime]" + t(session, shown.nameKey()) + "[]"
                                : "[lightgray]" + t(session, "player-settings-chat-preview-sample") + ": [accent]"
                                + t(session, shown.nameKey()) + "[]"),
                        l -> l.width(inner).padTop(TAB_GAP)).row();
            }
        })).row();

        String colorMode = symbolColorMode(model.badgeSymbolColorMode());
        body.add(Kit.card(full, Tab.BADGES.accent, Iconc.pick + " " + t(session, "player-settings-symbol-color-mode"), (content, inner) ->
                Kit.options(content, inner, COLOR_OPTION, "symbol", List.of(
                        new Option("[white]● []" + t(session, "badge-menu-symbol-color-default"),
                                "action:symbol_color:default", colorMode.equals("default")),
                        new Option("[#" + model.playerColorHex() + "]● []" + t(session, "badge-menu-symbol-color-player-color"),
                                "action:symbol_color:player-color", colorMode.equals("player-color")),
                        new Option("[#" + model.playerColorHex() + "]● []" + t(session, "badge-menu-symbol-color-player-color-full"),
                                "action:symbol_color:player-color-full", colorMode.equals("player-color-full")))))).row();

        List<Badge> mine = new ArrayList<>();
        for (Badge badge : Badge.selectableManualBadges()) {
            if (model.unlockedBadges().contains(badge.id())) {
                mine.add(badge);
            }
        }
        boolean onlyMine = model.badgesFilter() == BadgesFilter.MY;
        body.add(Ui.table(filter -> {
            filter.layout(l -> l.padBottom(GAP - TAB_GAP));
            Kit.options(filter, full, FILTER_OPTION, "filter", List.of(
                    new Option(t(session, "player-settings-badges-my") + " (" + mine.size() + ")",
                            "action:badges_filter:my", onlyMine),
                    new Option(t(session, "player-settings-badges-all") + " (" + Badge.values().length + ")",
                            "action:badges_filter:all", !onlyMine)));
        })).row();

        if (onlyMine && mine.isEmpty()) {
            body.add(Kit.note(full, t(session, "player-settings-badges-empty"))).row();
            return;
        }

        List<VNode> cards = new ArrayList<>();
        for (Badge badge : onlyMine ? mine : List.of(Badge.values())) {
            cards.add(badgeCard(screen, badge, model));
        }
        body.add(Kit.columns(screen, cards)).row();
    }

    // ------------------------------------------------------------------ pieces

    /**
     * A switch that takes effect when pressed: the whole row is the button, since a row is easier
     * to hit with a finger than a check box. Its texts are the bundle keys {@code key} and
     * {@code key-hint}.
     */
    private VNode toggle(Setting setting, boolean on, String key, float width, float padBottom) {
        float text = width - 2f * MARGIN - STATE_ICON - GAP;
        return Ui.buttonTable(setting.action(), row -> {
            row.style("flatTogglet").checked(on).margin(MARGIN);
            row.layout(l -> l.width(width).padBottom(padBottom));
            row.label(Text.raw(on ? "[lime]" + Iconc.ok + "[]" : "[gray]" + Iconc.cancel + "[]"),
                    l -> l.width(STATE_ICON).padRight(GAP));
            row.add(Ui.labelWrap(Text.raw((on ? "[white]" : "[lightgray]") + t(session, key) + "[]\n[gray]"
                    + t(session, key + "-hint") + "[]"), l -> l.width(text)));
        });
    }

    /** A badge: how it looks in chat, whether the player has it, and what can be done with it. */
    private VNode badgeCard(Screen screen, Badge badge, SettingsModel model) {
        float width = screen.card();
        float inner = width - 2f * PAD;
        boolean equipped = badge.id().equals(model.activeBadge());
        boolean unlocked = badge.system() || model.unlockedBadges().contains(badge.id());
        boolean previewing = badge.id().equals(model.previewBadge());

        String status;
        if (badge.system()) {
            status = model.isAdmin()
                    ? "[coral]" + Iconc.admin + " " + t(session, "badge-state-system-active") + "[]"
                    : "[gray]" + Iconc.lock + " " + t(session, "badge-state-system") + "[]";
        } else if (equipped) {
            status = "[lime]" + Iconc.ok + " " + t(session, "badge-state-active") + "[]";
        } else if (unlocked) {
            status = "[accent]" + Iconc.lockOpen + " " + t(session, "badge-state-unlocked") + "[]";
        } else {
            status = "[gray]" + Iconc.lock + " " + t(session, "badge-state-locked") + "[]";
        }
        String description = t(session, badge.descriptionKey());

        List<Kit.Action> actions = new ArrayList<>();
        boolean canWear = equipped || (unlocked && badge.selectable() && !badge.system());
        actions.add(new Kit.Action(previewing
                ? t(session, "player-settings-badge-previewing")
                : "[sky]" + Iconc.eye + " " + t(session, "player-settings-badge-preview") + "[]",
                "action:preview_badge:" + badge.id(), !previewing));
        if (equipped) {
            actions.add(new Kit.Action("[scarlet]" + t(session, "player-settings-badge-unequip") + "[]",
                    "action:unequip_badge"));
        } else if (canWear) {
            actions.add(new Kit.Action("[accent]" + t(session, "player-settings-badge-equip") + "[]",
                    "action:equip_badge:" + badge.id()));
        }

        return Ui.table(card -> {
            card.background("whiteui");
            card.layout(l -> l.width(width).padBottom(GAP).color(Kit.CARD));

            card.add(Ui.table(band -> {
                band.background("whiteui");
                band.margin(Kit.BAND_MARGIN);
                band.layout(l -> l.width(width).color(equipped ? Tab.BADGES.accent.band() : Kit.HEADER));
                band.labelWrap(Text.raw(badgeLabelWithColor(locale(session), badge, model.badgeSymbolColorMode(),
                        model.playerColorHex())), l -> l.width(width - 2f * Kit.BAND_MARGIN));
            })).row();

            card.labelWrap(Text.raw(description.isBlank() ? status : status + "\n[lightgray]" + description + "[]"),
                    l -> l.width(inner).padTop(GAP).padBottom(GAP)).row();
            card.add(Ui.table(row -> {
                row.layout(l -> l.width(inner).padBottom(PAD));
                row.add(Kit.actions(inner, actions));
            })).row();
        });
    }

    /** The name the player joined with, in white unless it brings its own colour. */
    private static String playerName(SettingsModel model) {
        String name = model.nickname() == null ? "" : model.nickname();
        return name.startsWith("[") ? name : "[white]" + name;
    }

    private static boolean isTranslatorOff(String code) {
        return code == null || code.isBlank() || "off".equalsIgnoreCase(code);
    }
}
