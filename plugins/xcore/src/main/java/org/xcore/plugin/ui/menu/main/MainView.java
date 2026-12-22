package org.xcore.plugin.ui.menu.main;

import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.main.Destination.Section;
import org.xcore.plugin.ui.menu.main.MainModel.Link;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.SlotKey;

import java.util.ArrayList;
import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.ui.kit.Kit.GAP;

/**
 * Lays out the main menu: the places to go as rows of a few cards, each with a line on what is
 * there, and the page about the server.
 */
final class MainView {

    /** The card whose rows say what is new, sent again once storage has answered. */
    static final SlotKey<Object> SLOT_YOU = SlotKey.of("slot_main_you");

    private static final float GLYPH = 24f;
    private static final float ARROW = 24f;

    private final Session session;

    MainView(Session session) {
        this.session = session;
    }

    VNode window(MainModel model, Screen screen) {
        return switch (model.page()) {
            case MENU -> menu(model, screen);
            case ABOUT -> about(model, screen);
        };
    }

    private VNode menu(MainModel model, Screen screen) {
        Localization local = locale(session);
        float width = screen.width();
        return Kit.window(window -> {
            window.add(Kit.header(width, "[accent]" + Iconc.menu + "[] [white]" + t(local, "main-menu-title") + "[]\n"
                    + "[lightgray]" + TextWidth.fit(model.server(), width / 2f) + "[]  [lime]●[] [lightgray]"
                    + t(local, "main-menu-online", args("online", model.online())) + "[]")).row();
            window.add(Kit.line(width, Accent.GOLD)).row();
            Kit.body(window, screen, body -> body.add(Kit.columns(screen,
                    cards(model, screen, local, Section.PLAY, Section.RATING),
                    cards(model, screen, local, Section.YOU, Section.HELP))).row());
        });
    }

    private List<VNode> cards(MainModel model, Screen screen, Localization local, Section... sections) {
        List<VNode> cards = new ArrayList<>();
        for (Section section : sections) {
            List<Destination> rows = model.destinations().stream().filter(d -> d.section == section).toList();
            if (rows.isEmpty()) continue;
            VNode card = Kit.card(screen.card(), section.accent, section.glyph + " " + t(local, section.titleKey()),
                    (content, inner) -> {
                        for (Destination destination : rows) {
                            content.add(row("action:open:" + destination.name(), destination.glyph, section.accent,
                                    title(destination, model.news(destination), local),
                                    t(local, destination.hintKey()), Iconc.right, inner)).row();
                        }
                    });
            cards.add(section != Section.YOU ? card : Ui.table(place ->
                    place.slot(screen.slot(SLOT_YOU), slot -> slot.add(card))));
        }
        return cards;
    }

    /** The name of a place, and how much is new there. */
    private static String title(Destination destination, int news, Localization local) {
        String title = "[white]" + t(local, destination.titleKey) + "[]";
        return news == 0 ? title : title + "  [accent]" + t(local, "main-menu-new", args("count", news)) + "[]";
    }

    /** What the server is and where else the project lives. */
    private VNode about(MainModel model, Screen screen) {
        Localization local = locale(session);
        float width = screen.width();
        return Kit.window(window -> {
            window.add(Kit.header(width, "[accent]" + Iconc.info + "[] [white]" + t(local, "main-menu-about") + "[]\n"
                    + "[lightgray]" + TextWidth.fit(model.server(), width - 2f * Kit.MARGIN) + "[]")).row();
            window.add(Kit.line(width, Accent.BLUE)).row();
            Kit.body(window, screen, body -> body.add(Kit.columns(screen,
                    List.of(Kit.card(screen.card(), (content, inner) -> content.add(Kit.text(
                            t(local, "main-menu-about-text", args("version", model.version())), inner)).row()),
                            links(model, Accent.BLUE, Iconc.players, "main-menu-community", true, screen, local)),
                    List.of(links(model, Accent.GREEN, Iconc.wrench, "main-menu-project", false, screen, local)))).row());
            window.add(Kit.bar(width, List.of(new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "main-menu-title"),
                    "action:menu")))).row();
        });
    }

    /** The pages where players meet, or those where the project is made. */
    private static VNode links(MainModel model, Accent accent, char glyph, String titleKey, boolean community,
                               Screen screen, Localization local) {
        return Kit.card(screen.card(), accent, glyph + " " + t(local, titleKey), (content, inner) -> {
            for (int i = 0; i < model.links().size(); i++) {
                Link link = model.links().get(i);
                if (link.community() != community) continue;
                content.add(row("action:link:" + i, link.glyph(), accent, "[white]" + t(local, link.key()) + "[]",
                        t(local, "main-menu-" + link.key() + "-link"), Iconc.link, inner)).row();
            }
        });
    }

    /** A place to go: its sign, its name over what is there, and a mark that a press leads on. */
    private static VNode row(String action, char glyph, Accent accent, String title, String hint, char mark, float width) {
        return Kit.row(action, width, false, true, (row, inner) -> {
            float text = inner - GLYPH - ARROW - GAP;
            row.add(Kit.centered("[#" + accent.color() + "]" + glyph + "[]", GLYPH));
            row.labelWrap(Text.raw(title + "\n[lightgray]" + hint + "[]"),
                    l -> l.width(text).padLeft(GAP));
            row.add(Kit.right("[gray]" + mark + "[]", ARROW));
        });
    }
}
