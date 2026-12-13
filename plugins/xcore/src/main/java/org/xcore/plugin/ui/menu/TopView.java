package org.xcore.plugin.ui.menu;

import arc.util.Strings;
import jakarta.inject.Singleton;
import mindustry.gen.Iconc;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.integration.top.LeaderboardEntry;
import org.xcore.plugin.integration.top.TopCategoryProvider;
import org.xcore.plugin.integration.top.TopScope;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.rating.RatingLeague;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.TopUiController.CategoryTab;
import org.xcore.plugin.ui.menu.TopUiController.TopModel;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.TopUiController.SLOT_ENTRIES;
import static org.xcore.plugin.ui.menu.TopUiController.SLOT_PAGINATION;
import static org.xcore.plugin.ui.menu.TopUiController.SLOT_SELF_RANK;

/**
 * The window of the leaderboard: the category tabs, the season switcher, the players of a page
 * as rows, the viewer's own place under them and the pager.
 */
@Singleton
public class TopView {

    /** What the rank takes of a row, and the value on a screen wide enough to keep it on the name's line. */
    private static final float RANK_WIDTH = 60f;
    private static final float VALUE_WIDTH = 250f;
    private static final float STRIPE = 4f;
    /** Letters of a nickname kept before it is measured against the row; no nickname needs more. */
    private static final int NICKNAME_BUDGET = 64;

    /**
     * The leaderboard laid out for one class of screens.
     *
     * @param provider the selected category, {@code null} when no provider has its id
     */
    VNode window(TopModel model, Screen screen, Session session, @Nullable TopCategoryProvider provider) {
        Localization local = locale(session);
        float width = screen.width();
        String categoryName = model.categories().stream()
                .filter(c -> Objects.equals(c.id(), model.selectedCategoryId()))
                .findFirst()
                .map(CategoryTab::displayName)
                .orElse(model.selectedCategoryId());

        List<Kit.Tab> tabs = new ArrayList<>();
        Accent accent = Accent.GOLD;
        for (int i = 0; i < model.categories().size(); i++) {
            CategoryTab category = model.categories().get(i);
            boolean selected = Objects.equals(category.id(), model.selectedCategoryId());
            if (selected) accent = Accent.at(i);
            char glyph = category.iconGlyph() == null || category.iconGlyph().isEmpty()
                    ? 0 : category.iconGlyph().charAt(0);
            tabs.add(new Kit.Tab(glyph, category.displayName(), "action:tab:" + category.id(), Accent.at(i), selected));
        }
        Accent lineAccent = accent;

        return Kit.window(window -> {
            String title = t(local, "top-menu-title", args("category", categoryName));
            String total = "";
            if (model.totalEntries() != null && model.totalEntries() > 0) {
                total = "\n[lightgray]" + t(local, "top-menu-total-count", args("count", model.totalEntries())) + "[]";
            }
            window.add(Kit.header(width, "[gold]" + Iconc.star + "[] [white]" + title + "[]" + total)).row();

            window.add(Kit.tabs(width, "tabs", tabs)).row();
            // A category with several leaderboards (rating seasons) steps through them here.
            if (model.scopes().size() > 1) {
                window.add(scopeSwitcher(model, width, local, provider)).row();
            }
            window.add(Kit.line(width, lineAccent)).row();

            // The parts a turned page changes are slots, so the rest of the window stays as it is.
            window.slot(screen.slot(SLOT_ENTRIES), slot ->
                    slot.add(Kit.pane(screen, list -> entries(list, model, screen, local, categoryName, provider)))).row();
            window.slot(screen.slot(SLOT_SELF_RANK), slot -> {
                slot.layout(l -> l.padTop(GAP));
                slot.add(Kit.band(width, Kit.HEADER, Kit.BAND_MARGIN, selfRank(model, local)));
            }).row();

            window.slot(screen.slot(SLOT_PAGINATION), slot -> {
                boolean canPrev = !model.cursorBackStack().isEmpty() && model.currentPage() > 1;
                boolean canNext = model.hasNext() && model.nextCursor() != null;
                slot.add(Kit.pager(width, model.currentPage() + " / " + model.totalPages(),
                        canPrev ? "action:page:prev" : null, canNext ? "action:page:next" : null, "action:refresh"));
            }).row();
        });
    }

    /** "◀ Season 3 ▶": scopes run newest first, so the left arrow steps to an older one. */
    private VNode scopeSwitcher(TopModel model, float width, Localization local,
                                @Nullable TopCategoryProvider provider) {
        List<TopScope> scopes = model.scopes();
        int index = 0;
        for (int i = 0; i < scopes.size(); i++) {
            if (scopes.get(i).id().equals(model.selectedScopeId())) {
                index = i;
            }
        }
        TopScope selected = scopes.get(index);
        TopScope older = index + 1 < scopes.size() ? scopes.get(index + 1) : null;
        TopScope newer = index > 0 ? scopes.get(index - 1) : null;

        String label = selected.id();
        if (provider != null && local != null) {
            try {
                label = provider.formatScope(selected, local);
            } catch (Exception ignored) {
                // The raw scope id is still a usable label.
            }
        }
        return Kit.pager(width, (selected.current() ? "[accent]" : "[lightgray]") + label + "[]",
                older != null ? "action:scope:" + older.id() : null,
                newer != null ? "action:scope:" + newer.id() : null, null);
    }

    private void entries(Ui.TableBuilder list, TopModel model, Screen screen, Localization local,
                         String categoryName, @Nullable TopCategoryProvider provider) {
        float width = screen.cards();
        if (model.entries().isEmpty()) {
            list.add(Kit.note(width, t(local, "top-menu-empty", args("category", categoryName)))).row();
            return;
        }
        for (LeaderboardEntry entry : model.entries()) {
            list.add(entryRow(entry, model, screen, local, provider)).row();
        }
    }

    /**
     * A player of the list; pressing the row opens their profile. A wide screen keeps the value on
     * the name's line, a phone puts it under the name.
     */
    private VNode entryRow(LeaderboardEntry entry, TopModel model, Screen screen, Localization local,
                           @Nullable TopCategoryProvider provider) {
        boolean isViewer = Objects.equals(entry.playerUuid(), model.viewerUuid());
        Map<String, String> attrs = entry.attributes() != null ? entry.attributes() : Map.of();
        String stripeColor = switch (entry.rank()) {
            case 1 -> "ffd700";
            case 2 -> "c0c0c0";
            case 3 -> "d99058";
            default -> isViewer ? "ffd37f" : "3b4252";
        };

        StringBuilder identity = new StringBuilder();
        if (attrs.containsKey("activeBadge")) {
            Badge badge = Badge.byId(attrs.get("activeBadge"));
            if (badge != null) {
                identity.append(PlayerSettingsUiController.renderBadgeTagExact(badge,
                        attrs.getOrDefault("badgeColorMode", "default"), attrs.get("playerColorHex"))).append(' ');
            }
        }
        if ("true".equalsIgnoreCase(attrs.get("admin"))) {
            identity.append("[scarlet]").append(Iconc.admin).append("[] ");
        }
        identity.append(isViewer ? "[accent]" : "[white]").append(resolveNickname(entry, attrs, NICKNAME_BUDGET, local));

        StringBuilder value = new StringBuilder();
        if (attrs.containsKey("leagueIcon")) {
            value.append(attrs.get("leagueIcon")).append(' ');
        } else if (attrs.containsKey("leagueName")) {
            String league = attrs.get("leagueName");
            try {
                RatingLeague rl = RatingLeague.valueOf(league.toUpperCase());
                league = t(local, rl.localizationKey(), rl.name());
            } catch (Exception ignored) {
                // An unknown league is shown as it was stored.
            }
            value.append("[purple]").append(TextWidth.escape(league)).append("[] ");
        }
        if (attrs.containsKey("rankName")) {
            String rankName = attrs.get("rankName");
            value.append("[purple]").append(TextWidth.escape(
                    t(local, "hexed-ranks-" + rankName, rankName))).append("[] ");
        }
        value.append(entry.rank() <= 3 ? "[gold]" : "[sky]")
                .append(provider != null ? provider.formatValue(entry, local) : entry.primaryValue()).append("[]");

        String rank = formatRankBadge(entry.rank());
        float rankWidth = Math.max(RANK_WIDTH, TextWidth.of(rank) + 4f);

        return Kit.row("action:inspect:" + entry.playerUuid(), screen.cards(), isViewer, true, (row, inner) -> {
            float rest = inner - STRIPE - GAP - rankWidth;
            row.image("whiteui", l -> l.width(STRIPE).growY().padRight(GAP).color(stripeColor));
            row.label(Text.raw(rank), l -> l.width(rankWidth));
            if (screen.columns() > 1) {
                float name = rest - VALUE_WIDTH - GAP;
                row.label(Text.raw(TextWidth.fit(identity.toString(), name)), l -> l.width(name).padRight(GAP));
                row.add(Kit.right(TextWidth.fit(value.toString(), VALUE_WIDTH), VALUE_WIDTH));
            } else {
                row.add(Kit.text(TextWidth.fit(identity.toString(), rest) + "[]\n"
                        + TextWidth.fit(value.toString(), rest), rest));
            }
        });
    }

    /** Where the viewer stands in the category, whatever page is open. */
    private String selfRank(TopModel model, Localization local) {
        if (model.selfRank() == null) {
            return "[gray]" + Iconc.info + " " + t(local, "top-menu-unranked") + "[]";
        }
        String rank = "[#ffd37f]#" + model.selfRank() + "[]";
        String line = "[lime]●[] " + t(local, "top-menu-self-rank-line", args("rank", rank));
        boolean onPage = model.entries().stream().anyMatch(e -> Objects.equals(e.playerUuid(), model.viewerUuid()));
        if (onPage) {
            return line + "  [gray](" + t(local, "top-menu-on-this-page") + ")[]";
        }
        if (model.selfPrimaryValue() != null) {
            return line + "  [gray]|[] [sky]" + model.selfPrimaryValue() + "[]";
        }
        return line;
    }

    static String formatRankBadge(int rank) {
        return switch (rank) {
            case 1 -> "[#FFD700]" + Iconc.star + " #1[]";
            case 2 -> "[#C0C0C0]#2[]";
            case 3 -> "[#D99058]#3[]";
            default -> "[gray]#" + rank + "[]";
        };
    }

    static String resolveNickname(LeaderboardEntry entry, Map<String, String> attrs, int maxPlainLen, Localization local) {
        String raw = attrs != null && attrs.containsKey("customNickname") ? attrs.get("customNickname") : (entry != null ? entry.displayName() : null);
        if (raw == null || raw.isBlank()) {
            return unnamed(entry, local);
        }
        String clean = raw.replace('\n', ' ').trim();

        String stripped = Strings.stripColors(clean).trim();
        if (stripped.isEmpty()) {
            return unnamed(entry, local);
        }

        // If stripped plain length is within limit, preserve original colors and formatting intact
        if (stripped.length() <= maxPlainLen) {
            return clean;
        }

        // Otherwise truncate visible plain text cleanly to avoid broken color tags, overflow, or color bleeding
        return stripped.substring(0, maxPlainLen) + "...";
    }

    /** A player with no name to show, told apart by the place they hold. */
    private static String unnamed(LeaderboardEntry entry, Localization local) {
        String name = t(local, "player-menu-player");
        return entry != null && entry.rank() > 0 ? name + " #" + entry.rank() : name;
    }
}
