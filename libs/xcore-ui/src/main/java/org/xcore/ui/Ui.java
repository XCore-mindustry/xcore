package org.xcore.ui;

import org.xcore.ui.component.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Fluent entry points for constructing {@link VNode} trees.
 *
 * <pre>{@code
 * Ui.table(t -> {
 *     t.label(Text.t("title"), l -> l.growX().wrap());
 *     t.row();
 *     t.slot(SLOT_TAB, tab -> tab.grow());
 * });
 * }</pre>
 */
public final class Ui {

    private Ui() {
    }

    public static UiLayout.Builder layout() {
        return new UiLayout.Builder();
    }

    // ------------------------------------------------------------------
    // Containers
    // ------------------------------------------------------------------

    /** Builds a table; children and {@code row()} markers are added inside the consumer. */
    public static VTable table(Consumer<TableBuilder> consumer) {
        TableBuilder b = new TableBuilder();
        consumer.accept(b);
        return b.build();
    }

    /** Builds a pane (scrollable). */
    public static VPane pane(Consumer<PaneBuilder> consumer) {
        PaneBuilder b = new PaneBuilder();
        consumer.accept(b);
        return b.build();
    }

    /** Builds a stack (layered). */
    public static VStack stack(Consumer<StackBuilder> consumer) {
        StackBuilder b = new StackBuilder();
        consumer.accept(b);
        return b.build();
    }

    /** Builds a clickable container button (buttonTable). */
    public static VButtonTable buttonTable(String clicked, Consumer<ButtonTableBuilder> consumer) {
        ButtonTableBuilder b = new ButtonTableBuilder(clicked);
        if (consumer != null) consumer.accept(b);
        return b.build();
    }

    // ------------------------------------------------------------------
    // Leaves
    // ------------------------------------------------------------------

    /** A label; the spec takes its layout and, ahead of it in a chain, {@code labelAlign} and {@code style}. */
    public static VLabel label(Text text, Consumer<? super LabelSpec> spec) {
        return label(text, false, spec);
    }

    public static VLabel label(Text text) {
        return label(text, null);
    }

    /** A label that wraps its text to the width of its cell. */
    public static VLabel labelWrap(Text text, Consumer<? super LabelSpec> spec) {
        return label(text, true, spec);
    }

    public static VLabel labelWrap(Text text) {
        return labelWrap(text, null);
    }

    private static VLabel label(Text text, boolean wrap, Consumer<? super LabelSpec> spec) {
        LabelSpec s = new LabelSpec();
        if (wrap) s.wrap();
        if (spec != null) spec.accept(s);
        return s.toNode(text);
    }

    /** An image; the spec takes its layout and, ahead of it in a chain, {@code scaling} and {@code placeholder}. */
    public static VImage image(String region, Consumer<? super ImageSpec> spec) {
        ImageSpec s = new ImageSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(region);
    }

    public static VImage image(String region) {
        return image(region, null);
    }

    public static VButton button(Text text, String clicked, Consumer<ButtonSpec> spec) {
        ButtonSpec s = new ButtonSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(text, clicked);
    }

    public static VImageButton imageButton(String icon, String clicked, Consumer<ImageButtonSpec> spec) {
        ImageButtonSpec s = new ImageButtonSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(icon, clicked);
    }

    public static VField field(String id, Consumer<FieldSpec> spec) {
        FieldSpec s = new FieldSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(id);
    }

    public static VCheck check(Text text, Consumer<CheckSpec> spec) {
        CheckSpec s = new CheckSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(text);
    }

    public static VSlider slider(float min, float max, float step, Consumer<SliderSpec> spec) {
        SliderSpec s = new SliderSpec();
        if (spec != null) spec.accept(s);
        return s.toNode(min, max, step);
    }

    public static VSpace space(Consumer<UiLayout.Builder> layout) {
        return new VSpace(null, buildLayout(layout));
    }

    /** Embeds a component with fixed props. */
    public static <P> VNode component(Component<P> component, P props) {
        return component.with(props);
    }
    private static UiLayout buildLayout(Consumer<UiLayout.Builder> consumer) {
        if (consumer == null) return UiLayout.DEFAULT;
        UiLayout.Builder b = new UiLayout.Builder();
        consumer.accept(b);
        return b.build();
    }

    // ==================================================================
    // Builders
    // ==================================================================

    public abstract static sealed class ContainerBuilder<B extends ContainerBuilder<B>>
            permits PaneBuilder, StackBuilder, RowBuilder {
        String id;
        final UiLayout.Builder layout = new UiLayout.Builder();

        abstract B self();
        public abstract B add(VNode node);

        public B id(String id) { this.id = id; return self(); }
        public B layout(Consumer<UiLayout.Builder> spec) { spec.accept(layout); return self(); }

        public B label(Text text, Consumer<? super LabelSpec> spec) {
            return add(Ui.label(text, spec));
        }

        public B label(Text text) {
            return add(Ui.label(text));
        }

        public B labelWrap(Text text, Consumer<? super LabelSpec> spec) {
            return add(Ui.labelWrap(text, spec));
        }

        public B labelWrap(Text text) {
            return add(Ui.labelWrap(text));
        }

        public B image(String region, Consumer<? super ImageSpec> spec) {
            return add(Ui.image(region, spec));
        }

        public B image(String region) {
            return add(Ui.image(region));
        }
    }

    public abstract static sealed class RowBuilder<B extends RowBuilder<B>> extends ContainerBuilder<B>
            permits TableBuilder, ButtonTableBuilder {
        Float margin;
        final List<Object> entries = new ArrayList<>();

        public B margin(float margin) { this.margin = margin; return self(); }

        @Override
        public B add(VNode node) {
            entries.add(node);
            return self();
        }

        /** Cell defaults for every cell added after this in the table (the client's {@code defaults}). */
        public B defaults(Consumer<UiLayout.Builder> l) {
            UiLayout.Builder b = new UiLayout.Builder();
            l.accept(b);
            entries.add(new VTable.Defaults(b.build()));
            return self();
        }

        public B row() {
            entries.add(VTable.RowMarker.ROW);
            return self();
        }

        public B stack(Consumer<StackBuilder> consumer) {
            return add(Ui.stack(consumer));
        }

        public B space(Consumer<UiLayout.Builder> layout) {
            return add(Ui.space(layout));
        }
    }

    /** Mutable builder for {@link VTable}; rows carry explicit {@code row()} markers. */
    public static final class TableBuilder extends RowBuilder<TableBuilder> {
        private String background;
        private Boolean wrap;

        @Override
        TableBuilder self() { return this; }

        public TableBuilder background(String bg) { this.background = bg; return this; }
        public TableBuilder wrap() { this.wrap = true; return this; }

        public TableBuilder button(Text text, String clicked, Consumer<ButtonSpec> spec) {
            return add(Ui.button(text, clicked, spec));
        }

        public TableBuilder button(Text text, String clicked) {
            return button(text, clicked, b -> {});
        }

        public TableBuilder buttonTable(String clicked, Consumer<ButtonTableBuilder> consumer) {
            return add(Ui.buttonTable(clicked, consumer));
        }

        public TableBuilder field(String id, Consumer<FieldSpec> spec) {
            return add(Ui.field(id, spec));
        }

        public TableBuilder check(Text text, Consumer<CheckSpec> spec) {
            return add(Ui.check(text, spec));
        }

        public TableBuilder slider(float min, float max, float step, Consumer<SliderSpec> spec) {
            return add(Ui.slider(min, max, step, spec));
        }

        /** Declares a dynamic slot in this table. */
        public TableBuilder slot(String slotKey, Consumer<TableBuilder> body) {
            return add(UiSlot.slot(slotKey, body));
        }

        /** Declares a dynamic slot in this table under {@code key}, the key a patch names. */
        public TableBuilder slot(org.xcore.ui.runtime.SlotKey<?> key, Consumer<TableBuilder> body) {
            return slot(key.path(), body);
        }

        public TableBuilder pane(Consumer<PaneBuilder> consumer) {
            return add(Ui.pane(consumer));
        }

        public <P> TableBuilder component(Component<P> component, P props) {
            return add(component.with(props));
        }

        VTable build() {
            return new VTable(id, layout.build(), background, margin, wrap, entries);
        }
    }

    /** Mutable builder for {@link VPane}. */
    public static final class PaneBuilder extends ContainerBuilder<PaneBuilder> {
        private String style;
        private final List<VNode> children = new ArrayList<>();

        @Override
        PaneBuilder self() { return this; }

        public PaneBuilder style(String style) { this.style = style; return this; }

        @Override
        public PaneBuilder add(VNode node) { children.add(node); return this; }

        public PaneBuilder table(Consumer<TableBuilder> consumer) {
            return add(Ui.table(consumer));
        }

        VPane build() {
            return new VPane(id, layout.build(), style, children);
        }
    }

    /** Mutable builder for {@link VStack}. */
    public static final class StackBuilder extends ContainerBuilder<StackBuilder> {
        private final List<VNode> children = new ArrayList<>();

        @Override
        StackBuilder self() { return this; }

        @Override
        public StackBuilder add(VNode node) { children.add(node); return this; }

        VStack build() {
            return new VStack(id, layout.build(), children);
        }
    }

    // ------------------------------------------------------------------
    // Leaf spec objects
    // ------------------------------------------------------------------

    /** Spec for labels: what only a label has, then its layout. */
    public static final class LabelSpec extends UiLayout.Builder {
        private boolean wrap;
        private String labelAlign;
        private String style;

        LabelSpec() {
        }

        /** Wraps the text to the width of the cell. */
        public LabelSpec wrap() { this.wrap = true; return this; }
        /** Where the text sits inside the label: {@code center}, {@code left}, {@code right}, {@code top}, ... */
        public LabelSpec labelAlign(String align) { this.labelAlign = align; return this; }
        public LabelSpec style(String style) { this.style = style; return this; }

        VLabel toNode(Text text) {
            return new VLabel(null, build(), text, wrap, style, labelAlign);
        }
    }

    /** Spec for images: what only an image has, then its layout. */
    public static final class ImageSpec extends UiLayout.Builder {
        private String scaling;
        private String placeholder;

        ImageSpec() {
        }

        /** How the drawable fills the cell: {@link VImage#SCALING_FIT}, {@link VImage#SCALING_FILL}, ... */
        public ImageSpec scaling(String scaling) { this.scaling = scaling; return this; }
        /** Shown until a server-streamed region has arrived. */
        public ImageSpec placeholder(String placeholder) { this.placeholder = placeholder; return this; }

        VImage toNode(String region) {
            return new VImage(null, build(), region, placeholder, scaling);
        }
    }

    public abstract static sealed class ControlSpec<S extends ControlSpec<S>>
            permits FieldSpec, SliderSpec, ToggleSpec {
        String style;
        boolean disabled;
        final UiLayout.Builder layout = new UiLayout.Builder();

        abstract S self();

        public S style(String style) { this.style = style; return self(); }
        public S disabled() { disabled = true; return self(); }
        public S layout(Consumer<UiLayout.Builder> spec) { spec.accept(layout); return self(); }
    }

    public abstract static sealed class ToggleSpec<S extends ToggleSpec<S>> extends ControlSpec<S>
            permits ButtonSpec, ImageButtonSpec, CheckSpec {
        String id;
        String group;
        Boolean checked;

        public S id(String id) { this.id = id; return self(); }
        public S group(String group) { this.group = group; return self(); }
        public S checked(boolean checked) { this.checked = checked; return self(); }
    }

    /** Fluent spec for buttons. */
    public static final class ButtonSpec extends ToggleSpec<ButtonSpec> {
        String icon;
        String iconPlaceholder;

        @Override
        ButtonSpec self() { return this; }

        public ButtonSpec icon(String icon) { this.icon = icon; return this; }
        public ButtonSpec iconPlaceholder(String p) { this.iconPlaceholder = p; return this; }
        public ButtonSpec width(float w) { layout.width(w); return this; }
        public ButtonSpec height(float h) { layout.height(h); return this; }
        public ButtonSpec size(float s) { layout.size(s); return this; }
        public ButtonSpec size(float w, float h) { layout.width(w); layout.height(h); return this; }
        public ButtonSpec growX() { layout.growX(); return this; }

        VButton toNode(Text text, String clicked) {
            return new VButton(id, layout.build(), text, icon, iconPlaceholder, style, clicked, group, checked, disabled);
        }
    }

    /** Fluent spec for image buttons. */
    public static final class ImageButtonSpec extends ToggleSpec<ImageButtonSpec> {
        String iconPlaceholder;

        @Override
        ImageButtonSpec self() { return this; }

        public ImageButtonSpec placeholder(String p) { this.iconPlaceholder = p; return this; }
        public ImageButtonSpec size(float s) { layout.size(s); return this; }

        VImageButton toNode(String icon, String clicked) {
            return new VImageButton(id, layout.build(), icon, iconPlaceholder, style, clicked, group, checked, disabled);
        }
    }

    /** Fluent spec for text fields. */
    public static final class FieldSpec extends ControlSpec<FieldSpec> {
        Text value = Text.empty();
        Text hint = Text.empty();
        Integer maxLength;
        String enter;

        @Override
        FieldSpec self() { return this; }

        public FieldSpec value(Text value) { this.value = value; return this; }
        public FieldSpec value(String raw) { this.value = Text.raw(raw); return this; }
        public FieldSpec hint(Text hint) { this.hint = hint; return this; }
        public FieldSpec hint(String raw) { this.hint = Text.raw(raw); return this; }
        public FieldSpec maxLength(int len) { this.maxLength = len; return this; }
        public FieldSpec enter(String result) { this.enter = result; return this; }
        public FieldSpec growX() { layout.growX(); return this; }
        public FieldSpec width(float w) { layout.width(w); return this; }

        VField toNode(String id) {
            return new VField(id, layout.build(), value, hint, maxLength, style, enter, disabled);
        }
    }

    /** Fluent spec for checkboxes. */
    public static final class CheckSpec extends ToggleSpec<CheckSpec> {

        @Override
        CheckSpec self() { return this; }

        VCheck toNode(Text text) {
            return new VCheck(id, layout.build(), text, checked, style, group, disabled);
        }
    }

    /** Fluent spec for sliders. */
    public static final class SliderSpec extends ControlSpec<SliderSpec> {
        String id;
        Float defaultValue;

        @Override
        SliderSpec self() { return this; }

        public SliderSpec id(String id) { this.id = id; return this; }
        public SliderSpec defaultValue(float v) { this.defaultValue = v; return this; }
        public SliderSpec growX() { layout.growX(); return this; }

        VSlider toNode(float min, float max, float step) {
            return new VSlider(id, layout.build(), min, max, step, defaultValue, style, disabled);
        }
    }

    /** Fluent builder for clickable container buttons (buttonTable). */
    public static final class ButtonTableBuilder extends RowBuilder<ButtonTableBuilder> {
        private String style;
        private String clicked;
        private Boolean disabled;
        private String group;
        private Boolean checked;

        @Override
        ButtonTableBuilder self() { return this; }

        public ButtonTableBuilder(String clicked) {
            this.clicked = clicked;
        }

        public ButtonTableBuilder style(String style) { this.style = style; return this; }
        public ButtonTableBuilder clicked(String clicked) { this.clicked = clicked; return this; }
        public ButtonTableBuilder disabled(boolean disabled) { this.disabled = disabled; return this; }
        public ButtonTableBuilder disabled() { this.disabled = true; return this; }
        public ButtonTableBuilder group(String group) { this.group = group; return this; }
        public ButtonTableBuilder checked(boolean checked) { this.checked = checked; return this; }
        public ButtonTableBuilder growX() { layout.growX(); return this; }
        public ButtonTableBuilder growY() { layout.growY(); return this; }
        public ButtonTableBuilder pad(float p) { layout.pad(p); return this; }
        public ButtonTableBuilder pad(float top, float left, float bottom, float right) {
            layout.padTop(top).padLeft(left).padBottom(bottom).padRight(right);
            return this;
        }
        public ButtonTableBuilder padTop(float p) { layout.padTop(p); return this; }
        public ButtonTableBuilder padBottom(float p) { layout.padBottom(p); return this; }
        public ButtonTableBuilder padLeft(float p) { layout.padLeft(p); return this; }
        public ButtonTableBuilder padRight(float p) { layout.padRight(p); return this; }
        public ButtonTableBuilder height(float h) { layout.height(h); return this; }
        public ButtonTableBuilder size(float w, float h) { layout.width(w); layout.height(h); return this; }
        public ButtonTableBuilder uniform() { layout.uniform(); return this; }

        public ButtonTableBuilder table(Consumer<TableBuilder> consumer) {
            return add(Ui.table(consumer));
        }

        VButtonTable build() {
            return new VButtonTable(id, layout.build(), style, clicked, margin, disabled, group, checked, entries);
        }
    }
}
