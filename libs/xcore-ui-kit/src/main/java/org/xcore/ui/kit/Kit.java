package org.xcore.ui.kit;

import mindustry.gen.Iconc;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.UiLayout;
import org.xcore.ui.VImage;
import org.xcore.ui.VNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The pieces every menu is put together from: a window, a header, tabs, cards, rows of a list.
 *
 * <p>Each piece takes the width it is to have and gives a width to everything inside it, so a
 * menu built from them leaves nothing to stretch (see {@link Screen}). They also carry the look
 * the menus share: a dark window, a band for a title, a colour per topic.
 */
public final class Kit {

    public static final String HEADER = "2b3040";
    public static final String CARD = "242833";
    /** Darker than a card: a surface inside one, such as a preview. */
    public static final String INSET = "14161c";
    public static final String SUCCESS = "24402b";
    public static final String ERROR = "4a2626";

    public static final float MARGIN = 8f;
    public static final float GAP = 8f;
    public static final float PAD = 10f;
    public static final float BAND_MARGIN = 6f;
    public static final float LINE = 3f;
    public static final float TAB_HEIGHT = 44f;
    public static final float TAB_GAP = 4f;
    /** What a vertical scroll bar takes from a pane, so its content never needs a horizontal one. */
    public static final float SCROLLBAR = 26f;
    public static final float FIELD_HEIGHT = 44f;
    public static final float BUTTON_HEIGHT = 42f;
    /** A button that holds one glyph, wide enough for a finger. */
    public static final float GLYPH_BUTTON = 56f;
    /** What a button keeps free around its text, both sides together. */
    public static final float BUTTON_INSET = 14f;
    /** The picture in the band of a card. */
    public static final float CARD_ICON = 30f;
    /** A picture of a list of content, such as banned blocks. */
    public static final float ROW_ICON = 32f;
    public static final float TILE_ICON = 26f;
    private static final float ICON_GAP = 4f;
    /** A caption is a couple of short words; a tile narrower than this would break them apart. */
    private static final float TILE_MIN = 140f;

    private Kit() {}

    /** Fills a piece with rows, none wider than {@code inner}. */
    public interface Content {
        void render(Ui.TableBuilder content, float inner);
    }

    /** Fills a row of a list, with {@code inner} of width to share between its cells. */
    public interface RowContent {
        void render(Ui.ButtonTableBuilder row, float inner);
    }

    /**
     * A tab.
     *
     * @param glyph an icon in the colour of {@code accent}, or 0 for none
     */
    public record Tab(char glyph, String label, String action, Accent accent, boolean selected) {
        String text() {
            return (glyph == 0 ? "" : "[#" + accent.color() + "]" + glyph + "[] ")
                    + (selected ? "[white]" : "[lightgray]") + label + "[]";
        }
    }

    /** One choice of several, as a button that stays pressed while it is the chosen one. */
    public record Option(String text, String action, boolean selected) {}

    /** Something to do, as a button. One that is not {@code enabled} is shown and cannot be pressed. */
    public record Action(String text, String action, boolean enabled) {
        public Action(String text, String action) {
            this(text, action, true);
        }
    }

    /**
     * The window of a menu. The client's dialog adds the button that closes it, so a menu has
     * none of its own.
     */
    public static VNode window(Consumer<Ui.TableBuilder> content) {
        return Ui.table(window -> {
            window.background("pane");
            window.margin(MARGIN);
            content.accept(window);
        });
    }

    /** The band at the top of a window; {@code text} may run to several lines. */
    public static VNode header(float width, String text) {
        return band(width, HEADER, MARGIN, text);
    }

    /** A strip of {@code color} with {@code text} on it. */
    public static VNode band(float width, String color, float margin, String text) {
        return Ui.table(band -> {
            band.background("whiteui");
            band.margin(margin);
            band.layout(l -> l.width(width).color(color));
            band.labelWrap(Text.raw(text), l -> l.width(width - 2f * margin));
        });
    }

    /**
     * Tabs as buttons of one group, so the pressed one stays pressed until the new page arrives.
     * As many go in a row as the widest label allows; the rows are then evened out, and each
     * fills the width.
     */
    public static VNode tabs(float width, String group, List<Tab> tabs) {
        return Ui.table(strip -> {
            strip.layout(l -> l.padTop(GAP));
            buttonRows(strip, width, tabs, Tab::text, TAB_GAP, (tab, size, gap) ->
                    Ui.button(Text.raw(buttonText(tab.text(), size)), tab.action(), b -> b
                            .style("flatTogglet").group(group).checked(tab.selected())
                            .layout(l -> l.width(size).height(TAB_HEIGHT).padRight(gap))));
        });
    }

    /** The line under the tabs, in the colour of the open one. */
    public static VNode line(float width, Accent accent) {
        return Ui.image("whiteui", l -> l.width(width).height(LINE).padBottom(GAP).color(accent.color()));
    }

    /** What the last action came to: green for done, red for refused. */
    public static VNode feedback(float width, String message, boolean success) {
        return Ui.table(band -> {
            band.background("whiteui");
            band.margin(BAND_MARGIN);
            band.layout(l -> l.width(width).padBottom(GAP).color(success ? SUCCESS : ERROR));
            band.add(centered(message, width - 2f * BAND_MARGIN));
        });
    }

    /**
     * The part of a window that scrolls. Only this can give up height, so on a short screen what
     * is above and below it stays and it scrolls.
     */
    public static void body(Ui.TableBuilder window, Screen screen, Consumer<Ui.TableBuilder> body) {
        window.add(pane(screen, body)).row();
    }

    /** The scrolling part as a node, for a place that is not a row of the window (a slot). */
    public static VNode pane(Screen screen, Consumer<Ui.TableBuilder> body) {
        return Ui.pane(pane -> {
            if (screen.columns() == 1) {
                pane.style("noBarPane");
            }
            pane.layout(l -> l.width(screen.width()));
            pane.table(body);
        });
    }

    /** A card: a band in the accent's colour with the title, and the content under it. */
    public static VNode card(float width, Accent accent, String title, Content content) {
        return cardWithHeader(width, band(width, accent.band(), BAND_MARGIN,
                "[#" + accent.color() + "]" + title + "[]"), content);
    }

    /** A card whose title band carries an icon, such as the block or unit the card is about. */
    public static VNode card(float width, Accent accent, String region, String title, Content content) {
        VNode header = Ui.table(band -> {
            band.background("whiteui");
            band.margin(BAND_MARGIN);
            band.layout(l -> l.width(width).color(accent.band()));
            band.add(icon(region, CARD_ICON, l -> l.padRight(GAP)));
            band.labelWrap(Text.raw("[#" + accent.color() + "]" + title + "[]"),
                    l -> l.width(width - 2f * BAND_MARGIN - CARD_ICON - GAP));
        });
        return cardWithHeader(width, header, content);
    }

    /** A card with no title. */
    public static VNode card(float width, Content content) {
        return cardWithHeader(width, null, content);
    }

    private static VNode cardWithHeader(float width, VNode header, Content content) {
        float inner = width - 2f * PAD;
        return Ui.table(card -> {
            card.background("whiteui");
            card.layout(l -> l.width(width).padBottom(GAP).color(CARD));
            if (header != null) card.add(header).row();
            card.add(Ui.table(body -> {
                body.layout(l -> l.width(inner).padTop(PAD).padBottom(PAD));
                content.render(body, inner);
            })).row();
        });
    }

    /** A card that says there is nothing to show. */
    public static VNode note(float width, String text) {
        return card(width, (content, inner) ->
                content.add(centered("[lightgray]" + Iconc.info + " " + text + "[]", inner)).row());
    }

    /** Wrapped text of the given width. */
    public static VNode text(String text, float width) {
        return Ui.labelWrap(Text.raw(text), l -> l.width(width));
    }

    /** Wrapped text centred in {@code width}. */
    public static VNode centered(String text, float width) {
        return Ui.labelWrap(Text.raw(text), l -> l.labelAlign("center").width(width));
    }

    /** Wrapped text set against the right edge of {@code width}. */
    public static VNode right(String text, float width) {
        return Ui.labelWrap(Text.raw(text), l -> l.labelAlign("right").width(width));
    }

    /** A square picture that keeps the proportions of its sprite; units are rarely square. */
    public static VNode icon(String region, float size) {
        return icon(region, size, l -> {
        });
    }

    /** {@link #icon(String, float)} with more to say about its cell. */
    public static VNode icon(String region, float size, Consumer<UiLayout.Builder> layout) {
        return Ui.image(region, l -> {
            l.scaling(VImage.SCALING_FIT).width(size).height(size);
            layout.accept(l);
        });
    }

    /** Pictures in rows as long as {@code width} allows, and under them their {@code names}. */
    public static void icons(Ui.TableBuilder content, List<String> regions, String names, float width) {
        int perRow = Math.max(1, (int) (width / (ROW_ICON + ICON_GAP)));
        for (int from = 0; from < regions.size(); from += perRow) {
            List<String> rowRegions = regions.subList(from, Math.min(regions.size(), from + perRow));
            content.add(Ui.table(row -> {
                row.layout(l -> l.expandX().align("left").padTop(ICON_GAP));
                for (String region : rowRegions) {
                    row.add(icon(region, ROW_ICON, l -> l.padRight(ICON_GAP)));
                }
            })).row();
        }
        if (!regions.isEmpty() && !names.isBlank()) {
            content.add(Ui.table(row -> {
                row.layout(l -> l.padTop(2f));
                row.add(text("[lightgray]" + names + "[]", width));
            })).row();
        }
    }

    /**
     * A number worth seeing before reading anything: its value, or a picture in its place, over a
     * caption that is already in the viewer's language.
     */
    public record Tile(String value, String region, String caption) {
        public static Tile number(String value, String caption) {
            return new Tile(value, null, caption);
        }

        public static Tile icon(String region, String caption) {
            return new Tile(null, region, caption);
        }
    }

    /** The key numbers of a topic as a strip of tiles in its colour, above its cards. */
    public static void tiles(Ui.TableBuilder body, Screen screen, Accent accent, List<Tile> tiles) {
        if (tiles.isEmpty()) return;
        // A caption wraps between words only, so its longest word sets how narrow a tile may be.
        float widest = TILE_MIN - 2f * BAND_MARGIN;
        for (Tile tile : tiles) {
            if (tile.value() != null) widest = Math.max(widest, TextWidth.of(tile.value()));
            for (String word : tile.caption().split("\\s+")) {
                widest = Math.max(widest, TextWidth.of(word));
            }
        }
        float tileMin = widest + 2f * BAND_MARGIN;
        int perRow = Math.max(1, Math.min(4, (int) ((screen.cards() + GAP) / (tileMin + GAP))));
        for (int from = 0; from < tiles.size(); from += perRow) {
            List<Tile> rowTiles = tiles.subList(from, Math.min(tiles.size(), from + perRow));
            float tileWidth = (screen.cards() - (rowTiles.size() - 1) * GAP) / rowTiles.size();
            body.add(Ui.table(row -> {
                row.layout(l -> l.padBottom(GAP));
                for (int i = 0; i < rowTiles.size(); i++) {
                    boolean last = i == rowTiles.size() - 1;
                    row.add(tile(accent, rowTiles.get(i), tileWidth, last ? 0f : GAP));
                }
            })).row();
        }
    }

    private static VNode tile(Accent accent, Tile tile, float width, float padRight) {
        float inner = width - 2f * BAND_MARGIN;
        return Ui.table(cell -> {
            cell.background("whiteui");
            cell.margin(BAND_MARGIN);
            cell.layout(l -> l.width(width).fillY().padRight(padRight).color(accent.band()));
            if (tile.region() != null) {
                cell.add(icon(tile.region(), TILE_ICON)).row();
            } else {
                cell.add(centered("[#" + accent.color() + "]" + tile.value() + "[]", inner)).row();
            }
            cell.add(centered("[lightgray]" + tile.caption() + "[]", inner)).row();
        });
    }

    /**
     * Choices as buttons of one size, in rows of as many as {@code width} holds at the widest
     * of {@code minWidth} and their texts; a text wider than a whole row is wrapped.
     */
    public static void options(Ui.TableBuilder content, float width, float minWidth, String group,
                               List<Option> options) {
        float widest = minWidth;
        for (Option option : options) widest = Math.max(widest, TextWidth.of(option.text()) + BUTTON_INSET);
        int perRow = Math.max(1, Math.min(options.size(), (int) ((width + TAB_GAP) / (widest + TAB_GAP))));
        float optionWidth = (width - (perRow - 1) * TAB_GAP) / perRow;
        for (int from = 0; from < options.size(); from += perRow) {
            List<Option> rowOptions = options.subList(from, Math.min(options.size(), from + perRow));
            content.add(Ui.table(row -> {
                row.layout(l -> l.expandX().align("left").padBottom(TAB_GAP));
                for (int i = 0; i < rowOptions.size(); i++) {
                    Option option = rowOptions.get(i);
                    boolean last = i == rowOptions.size() - 1;
                    String label = (option.selected() ? "[accent]" : "[lightgray]") + option.text() + "[]";
                    if (TextWidth.of(label) + BUTTON_INSET > optionWidth) {
                        row.add(Ui.buttonTable(option.action(), button -> {
                            button.style("flatTogglet").group(group).checked(option.selected()).margin(BUTTON_INSET / 2f);
                            button.layout(l -> l.width(optionWidth).minHeight(BUTTON_HEIGHT)
                                    .padRight(last ? 0f : TAB_GAP));
                            button.add(centered(TextWidth.breakWords(label, optionWidth - BUTTON_INSET), optionWidth - BUTTON_INSET));
                        }));
                    } else {
                        row.button(Text.raw(label), option.action(), b -> b
                                .style("flatTogglet").group(group).checked(option.selected())
                                .layout(l -> l.width(optionWidth).height(BUTTON_HEIGHT)
                                        .padRight(last ? 0f : TAB_GAP)));
                    }
                }
            })).row();
        }
    }

    /** Choices as buttons of one size, as many in a row as the longest of their texts allows. */
    public static void options(Ui.TableBuilder content, float width, String group, List<Option> options) {
        options(content, width, 0f, group, options);
    }

    /**
     * Actions as buttons of one size, side by side where their texts allow it and one under the
     * other where they do not.
     */
    public static VNode actions(float width, List<Action> actions) {
        return Ui.table(block -> buttonRows(block, width, actions, Action::text, 0f, Kit::button));
    }

    private interface ButtonRenderer<T> {
        VNode render(T item, float width, float gap);
    }

    /** Balance the rows, then distribute the full width even on the shorter last row. */
    private static <T> void buttonRows(Ui.TableBuilder block, float width, List<T> items,
                                       Function<T, String> label, float bottom, ButtonRenderer<T> button) {
        if (items.isEmpty()) return;
        float widest = 0f;
        for (T item : items) widest = Math.max(widest, TextWidth.of(label.apply(item)) + BUTTON_INSET);
        int fits = Math.max(1, (int) ((width + TAB_GAP) / (widest + TAB_GAP)));
        int rows = 1 + (items.size() - 1) / fits;
        int perRow = 1 + (items.size() - 1) / rows;
        for (int from = 0; from < items.size(); from += perRow) {
            int end = Math.min(items.size(), from + perRow);
            List<T> cells = items.subList(from, end);
            float size = (width - (cells.size() - 1) * TAB_GAP) / cells.size();
            block.add(Ui.table(row -> {
                row.layout(l -> l.padBottom(end == items.size() ? bottom : TAB_GAP));
                for (int i = 0; i < cells.size(); i++) {
                    row.add(button.render(cells.get(i), size, i == cells.size() - 1 ? 0f : TAB_GAP));
                }
            })).row();
        }
    }

    /** The buttons under a window. */
    public static VNode bar(float width, List<Action> actions) {
        return Ui.table(bar -> {
            bar.layout(l -> l.padTop(GAP));
            bar.add(actions(width, actions));
        });
    }

    /** One action as a button of the given width. */
    public static VNode button(Action action, float width) {
        return button(action, width, 0f);
    }

    private static String buttonText(String text, float width) {
        return TextWidth.of(text) + BUTTON_INSET <= width ? text : TextWidth.fit(text, width - BUTTON_INSET);
    }

    private static VNode button(Action action, float width, float padRight) {
        String text = buttonText(action.text(), width);
        return Ui.button(Text.raw(text), action.action(), b -> {
            if (!action.enabled()) b.disabled();
            b.style("flatBordert").layout(l -> l.width(width).height(BUTTON_HEIGHT).padRight(padRight));
        });
    }

    /**
     * A row of a list that is pressed as a whole: a row is easier to hit with a finger than a
     * button inside it.
     *
     * @param selected draws the row with the border of a chosen one
     * @param enabled  a row that is not is shown and cannot be pressed
     */
    public static VNode row(String action, float width, boolean selected, boolean enabled, RowContent content) {
        return Ui.buttonTable(action, row -> {
            // A toggle style would leave the chosen border on every row pressed until the next render.
            row.style(selected ? "flatTogglet" : "flatt").checked(selected).margin(MARGIN);
            if (!enabled) row.disabled();
            row.layout(l -> l.width(width).padBottom(TAB_GAP));
            content.render(row, width - 2f * MARGIN);
        });
    }

    /**
     * Turns the pages of a list: back, where the reader is, forth. An action that is
     * {@code null} gives a button that cannot be pressed; a {@code null} {@code refresh} gives
     * no button at all.
     */
    public static VNode pager(float width, String label, String previous, String next, String refresh) {
        float buttons = 2f * (GLYPH_BUTTON + TAB_GAP) + (refresh != null ? GLYPH_BUTTON + TAB_GAP : 0f);
        float text = width - buttons;
        return Ui.table(bar -> {
            bar.layout(l -> l.padTop(GAP));
            bar.add(glyphButton(Iconc.left, previous, TAB_GAP));
            bar.add(centered("[white]" + TextWidth.fit(label, text) + "[]", text));
            if (refresh != null) {
                bar.button(Text.raw("[sky]" + Iconc.refresh + "[]"), refresh, b -> b
                        .style("flatBordert")
                        .layout(l -> l.width(GLYPH_BUTTON).height(BUTTON_HEIGHT).padLeft(TAB_GAP)));
            }
            bar.add(Ui.table(gap -> {
                gap.layout(l -> l.padLeft(TAB_GAP));
                gap.add(glyphButton(Iconc.right, next, 0f));
            }));
        });
    }

    private static VNode glyphButton(char glyph, String action, float padRight) {
        boolean enabled = action != null;
        return Ui.button(Text.raw((enabled ? "[accent]" : "[gray]") + glyph + "[]"),
                enabled ? action : "action:none", b -> {
                    if (!enabled) b.disabled();
                    b.style("flatBordert").layout(l -> l.width(GLYPH_BUTTON).height(BUTTON_HEIGHT).padRight(padRight));
                });
    }

    /** Cards dealt left to right into the columns of the screen. */
    public static VNode columns(Screen screen, List<VNode> cards) {
        List<List<VNode>> columns = new ArrayList<>();
        for (int column = 0; column < screen.columns(); column++) {
            columns.add(new ArrayList<>());
        }
        for (int i = 0; i < cards.size(); i++) {
            columns.get(i % columns.size()).add(cards.get(i));
        }
        return columns(screen.card(), columns);
    }

    /** Two groups of cards: side by side where the screen has two columns, one after the other where it has one. */
    public static VNode columns(Screen screen, List<VNode> left, List<VNode> right) {
        if (screen.columns() > 1) {
            return columns(screen.card(), List.of(left, right));
        }
        List<VNode> all = new ArrayList<>(left);
        all.addAll(right);
        return columns(screen.card(), List.of(all));
    }

    /** Columns of cards, each packed from the top on its own. */
    private static VNode columns(float width, List<List<VNode>> columns) {
        return Ui.table(grid -> {
            for (int column = 0; column < columns.size(); column++) {
                List<VNode> cards = columns.get(column);
                boolean last = column == columns.size() - 1;
                grid.add(Ui.table(stack -> {
                    stack.layout(l -> l.width(width).align("top").padRight(last ? 0f : GAP));
                    for (VNode card : cards) {
                        stack.add(card).row();
                    }
                }));
            }
        });
    }
}
