package org.xcore.plugin.ui.menu.main;

import mindustry.gen.Iconc;
import org.xcore.ui.kit.Accent;

/**
 * A place the main menu leads to, in the order it is listed.
 *
 * @param command the command that opens the same place; a server that has it disabled does not list it
 * @param title   the bundle key of its name; what it is for is at {@link #hintKey()}
 */
enum Destination {
    SERVERS(Section.PLAY, Iconc.host, "servers", "main-menu-servers"),
    MAPS(Section.PLAY, Iconc.map, "maps", "map-maps"),
    PLAYERS(Section.PLAY, Iconc.players, "players", "player-menu-players"),
    EVENTS(Section.PLAY, Iconc.play, "events", "event-events"),
    PVP_GUIDE(Section.PLAY, Iconc.modePvp, "pvp", "pvp-guide-menu-button"),
    TOP(Section.RATING, Iconc.chartBar, "top", "main-menu-top"),
    SEASON(Section.RATING, Iconc.star, "season", "season-menu-title"),
    PROFILE(Section.YOU, Iconc.admin, "player", "main-menu-profile"),
    FRIENDS(Section.YOU, Iconc.add, "friends", "main-menu-friends"),
    MESSAGES(Section.YOU, Iconc.chat, "inbox", "main-menu-messages"),
    SETTINGS(Section.YOU, Iconc.settings, "settings", "player-stats-btn-settings"),
    COMMANDS(Section.HELP, Iconc.bookOpen, "help", "main-menu-commands"),
    DISCORD(Section.HELP, Iconc.discord, "discord", "discord"),
    ABOUT(Section.HELP, Iconc.info, "information", "main-menu-about");

    /** A card of the menu. */
    enum Section {
        PLAY(Iconc.play, Accent.GREEN),
        RATING(Iconc.star, Accent.PURPLE),
        YOU(Iconc.admin, Accent.GOLD),
        HELP(Iconc.info, Accent.BLUE);

        final char glyph;
        final Accent accent;

        Section(char glyph, Accent accent) {
            this.glyph = glyph;
            this.accent = accent;
        }

        String titleKey() {
            return "main-menu-section-" + id(this);
        }
    }

    final Section section;
    final char glyph;
    final String command;
    final String titleKey;

    Destination(Section section, char glyph, String command, String titleKey) {
        this.section = section;
        this.glyph = glyph;
        this.command = command;
        this.titleKey = titleKey;
    }

    String hintKey() {
        return "main-menu-" + id(this) + "-hint";
    }

    private static String id(Enum<?> constant) {
        return constant.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }
}
