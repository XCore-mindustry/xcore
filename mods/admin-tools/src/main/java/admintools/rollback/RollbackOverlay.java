package admintools.rollback;

import arc.Core;
import arc.Events;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.InputEvent;
import arc.scene.event.ClickListener;
import mindustry.Vars;
import mindustry.core.World;
import mindustry.game.EventType;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import org.xcore.protocol.packet.rollback.RollbackPackets.Kind;

import java.util.EnumMap;
import java.util.function.BooleanSupplier;

import static mindustry.Vars.tilesize;

/** This hit surface sits below the dock and windows. Own map clicks only during an explicit edit. */
final class RollbackOverlay extends Element {
    private final RollbackSession session;
    private final BooleanSupplier active;
    private final EnumMap<Kind, Color> colors = new EnumMap<>(Kind.class);

    RollbackOverlay(RollbackSession session, BooleanSupplier active, Runnable changed) {
        this.session = session;
        this.active = active;
        for (Kind k : Kind.values()) colors.put(k, Color.valueOf(RollbackPanel.accent(k).color()));
        setFillParent(true);
        addListener(new ClickListener() {
            @Override public void clicked(InputEvent event, float x, float y) {
                if (event.pointer != 0 || !inTapSquare(x, y) || comparing()) return;
                var world = Core.input.mouseWorld(event.stageX, event.stageY);
                int tx = World.toTile(world.x), ty = World.toTile(world.y);
                if (Vars.world.tile(tx, ty) != null) {
                    Core.scene.setKeyboardFocus(null);
                    session.tap(tx, ty);
                    changed.run();
                }
            }
        });
        Events.run(EventType.Trigger.draw, this::drawWorld);
    }

    private boolean comparing() {
        return session.view().compare() || !Core.scene.hasField() && Core.input.keyDown(KeyCode.space);
    }

    @Override public Element hit(float x, float y, boolean touchable) {
        if (!active.getAsBoolean() || Core.scene.hasDialog() || session.busy()) return null;
        if (session.picking()) return this;
        var selection = session.view().selection();
        if (selection == null) return null;
        var world = Core.input.mouseWorld(x, y);
        return selection.at(World.toTile(world.x), World.toTile(world.y)) >= 0 ? this : null;
    }

    private void drawWorld() {
        if (!active.getAsBoolean()) return;
        var view = session.view();
        if (view.area() == null) return;
        float previous = Draw.z();
        Draw.z(Layer.overlayUI + 1);
        try {
            int tx = World.toTile(Core.input.mouseWorldX()), ty = World.toTile(Core.input.mouseWorldY());
            var area = view.area();
            if (session.picking()) area = RollbackSession.Area.between(area.x1(), area.y1(), tx, ty);
            float x = (area.x1() - .5f) * tilesize, y = (area.y1() - .5f) * tilesize;
            float w = (area.x2() - area.x1() + 1) * tilesize, h = (area.y2() - area.y1() + 1) * tilesize;
            Draw.color(Pal.accent);
            Lines.stroke(.55f);
            Lines.rect(x, y, w, h);
            Drawf.text(area.size(), x + w / 2, y + h + 6, Pal.accent);
            var selection = view.selection();
            if (selection == null || comparing()) return;
            int hover = Core.scene.getHoverElement() == this ? selection.at(tx, ty) : -1;
            for (int i = 0; i < selection.rows().size(); i++)
                marker(selection.rows().get(i), selection.selected(i), i == hover);
        } finally {
            Draw.reset();
            Draw.z(previous);
        }
    }

    private void marker(Selection.Row row, boolean selected, boolean hover) {
        var color = colors.get(row.kind());
        float size = row.size() * tilesize;
        float x = (row.left() - .5f) * tilesize, y = (row.bottom() - .5f) * tilesize;
        float cx = x + size / 2, cy = y + size / 2;
        if (selected && (row.kind() == Kind.RESTORE || row.kind() == Kind.REPLACE)) {
            var block = Vars.content.blocks().get(row.to());
            Draw.color(Color.white, .72f);
            Draw.rect(block.fullIcon, row.x() * tilesize + block.offset, row.y() * tilesize + block.offset,
                    block.size * tilesize, block.size * tilesize, block.rotate ? row.rotation() * 90f : 0f);
        }
        Draw.color(color, selected ? .35f : .09f);
        Fill.crect(x, y, size, size);
        Draw.color(hover ? Color.white : color, selected || !row.kind().selectable() || hover ? 1f : .33f);
        Lines.stroke(hover ? .9f : .5f);
        Lines.rect(x + .3f, y + .3f, size - .6f, size - .6f);
        if (selected) {
            float dy = row.kind() == Kind.REMOVE ? 1.7f : 0;
            Lines.line(cx - 1.7f, cy - dy, cx + 1.7f, cy + dy);
            if (row.kind() == Kind.RESTORE) Lines.line(cx, cy - 1.7f, cx, cy + 1.7f);
            if (row.kind() == Kind.REMOVE) Lines.line(cx + 1.7f, cy - dy, cx - 1.7f, cy + dy);
            if (row.kind() == Kind.REPLACE) {
                Lines.line(cx + .5f, cy + 1.2f, cx + 1.7f, cy);
                Lines.line(cx + .5f, cy - 1.2f, cx + 1.7f, cy);
            }
            if (row.kind() == Kind.CONFIGURE) Lines.line(cx - 1.7f, cy + 1.5f, cx + 1.7f, cy + 1.5f);
        }
        if (hover) {
            Draw.color();
            String block = Vars.content.blocks().get(row.to() == 0 ? row.from() : row.to()).localizedName;
            if (row.kind() == Kind.REPLACE)
                block = Vars.content.blocks().get(row.from()).localizedName + " → " + block;
            String action = !selected && row.kind().selectable() ? RollbackPanel.t("excluded") : RollbackPanel.label(row.kind());
            Drawf.text(block + " · " + action, cx, y + size + 6, color);
        }
    }
}
