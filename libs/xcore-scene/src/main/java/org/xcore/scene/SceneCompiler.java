package org.xcore.scene;

import arc.graphics.Color;
import mindustry.game.MapObjectives.LineMarker;
import mindustry.game.MapObjectives.ObjectiveMarker;
import mindustry.game.MapObjectives.PosMarker;
import mindustry.game.MapObjectives.ShapeMarker;
import mindustry.game.MapObjectives.TextMarker;
import mindustry.game.MapObjectives.TextureMarker;
import mindustry.logic.LMarkerControl;
import org.xcore.scene.Expr.Input;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static mindustry.Vars.tilesize;

/**
 * Turns a {@link Scene} into what a vanilla client plays: one marker per node, plus world processor
 * code that moves them. What never changes is written into the marker and costs nothing afterwards.
 */
final class SceneCompiler {
    /**
     * A program longer than this is followed by another one. All of a program runs in one frame as
     * long as it is under 1000 / (fps / 60) instructions, so this keeps up with 150 fps.
     */
    static final int PROGRAM_LENGTH = 400;
    /** The client discards instructions after this many ({@code LExecutor.maxInstructions}). */
    private static final int MAX_INSTRUCTIONS = 1000;
    /** Above blocks and the darkness over them, below building plans and flying units. */
    static final float LAYER = 81f, LAYER_STEP = 0.001f;
    /** Above the lighting of the map, below what the client draws as part of its interface. */
    static final float GLOWING_LAYER = 141f;
    private static final int MAX_NODES = 3000;
    /** A texture marker of size 0 is drawn at the picture's own size, so an animated one never gets there. */
    private static final double NOT_ZERO = 0.0005;

    /** @param signals the variable each signal it uses lives in */
    record Program(String code, Map<Signal, String> signals) {}

    record Compiled(Map<Integer, ObjectiveMarker> markers, List<Program> programs, Set<Image.Png> images) {}

    private final int originX, originY, firstId;
    private final Map<Signal, String> signalNames = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, ObjectiveMarker> markers = new LinkedHashMap<>();
    private final Set<Image.Png> images = new LinkedHashSet<>();
    private final List<Program> programs = new ArrayList<>();
    /** What {@link #out} holds so far. */
    private final List<Runnable> nodes = new ArrayList<>();
    private ProgramWriter out;

    private SceneCompiler(Scene scene, int originX, int originY, int firstId) {
        this.originX = originX;
        this.originY = originY;
        this.firstId = firstId;
        for (Signal signal : scene.signals.values()) signalNames.put(signal, "s" + signalNames.size());
        out = new ProgramWriter(signalNames, originX, originY);
    }

    static Compiled compile(Scene scene, int originX, int originY, int firstId) {
        SceneCompiler compiler = new SceneCompiler(scene, originX, originY, firstId);
        compiler.group(scene.root, Transform.IDENTITY);
        compiler.finishProgram();
        return new Compiled(compiler.markers, compiler.programs, compiler.images);
    }

    private void group(Group group, Transform around) {
        Transform at = around.enter(group);
        for (Node<?> child : group.children) {
            switch (child) {
                case Group inner -> group(inner, at);
                case Sprite sprite -> node(() -> sprite(sprite, at));
                case Ring ring -> node(() -> ring(ring, at));
                case Beam beam -> node(() -> beam(beam, at));
                case Label label -> node(() -> label(label, at));
            }
        }
    }

    private void node(Runnable compile) {
        if (markers.size() >= MAX_NODES) throw new IllegalStateException("A scene has " + MAX_NODES + " nodes at most");
        if (out.length() > PROGRAM_LENGTH) finishProgram();
        nodes.add(compile);
        compile.run();
        if (out.length() > MAX_INSTRUCTIONS && nodes.size() > 1) moveLastNode();
    }

    /** The last node did not fit any more: writes the program again without it, and it into a new one. */
    private void moveLastNode() {
        for (int i = 0; i < nodes.size(); i++) markers.pollLastEntry();
        Runnable last = nodes.removeLast();
        out = new ProgramWriter(signalNames, originX, originY);
        nodes.forEach(Runnable::run);
        finishProgram();
        node(last);
    }

    private void finishProgram() {
        nodes.clear();
        if (!out.isEmpty()) {
            if (out.length() > MAX_INSTRUCTIONS) {
                throw new IllegalStateException("One node takes " + out.length() + " instructions; its formulas are too long");
            }
            programs.add(new Program(out.finish(), out.signals()));
        }
        out = new ProgramWriter(signalNames, originX, originY);
    }

    private void sprite(Sprite sprite, Transform at) {
        if (sprite.image instanceof Image.Png png) images.add(png);
        TextureMarker marker = new TextureMarker();
        marker.texture.value = sprite.image.region();
        int id = add(marker, sprite, at);
        set(id, marker, LMarkerControl.textureSize,
                sprite.width.times(at.scale()).plus(NOT_ZERO), sprite.height.times(at.scale()).plus(NOT_ZERO));
        Expr rotation = sprite.rotation.plus(at.rotation());
        set(id, marker, LMarkerControl.rotation, wrap(rotation));
        color(id, marker, sprite.color, sprite.alpha.times(at.alpha()));
    }

    private void ring(Ring ring, Transform at) {
        ShapeMarker marker = new ShapeMarker();
        marker.sides = ring.sides;
        marker.fill = ring.fill;
        marker.outline = false;
        int id = add(marker, ring, at);
        // The client draws an outline one game pixel further out than it is told.
        set(id, marker, LMarkerControl.radius, pixels(ring.radius, at).minus(ring.fill ? 0 : 1).max(0));
        if (!ring.fill) set(id, marker, LMarkerControl.stroke, pixels(ring.stroke, at));
        set(id, marker, LMarkerControl.rotation, wrap(ring.rotation.plus(at.rotation())));
        set(id, marker, LMarkerControl.arc, ring.from, ring.to);
        color(id, marker, ring.color, ring.alpha.times(at.alpha()));
    }

    private void beam(Beam beam, Transform at) {
        LineMarker marker = new LineMarker();
        marker.outline = false;
        int id = add(marker, beam, at);
        set(id, marker, LMarkerControl.endPos,
                at.pointX(beam.endX, beam.endY).plus(originX), at.pointY(beam.endX, beam.endY).plus(originY));
        set(id, marker, LMarkerControl.stroke, pixels(beam.stroke, at));
        Expr alpha = beam.alpha.times(at.alpha());
        Color end = beam.endColor == null ? beam.color : beam.endColor;
        lineColor(id, marker, 0, beam.color, alpha);
        lineColor(id, marker, 1, end, alpha.times(beam.endAlpha));
    }

    private void label(Label label, Transform at) {
        TextMarker marker = new TextMarker();
        marker.flags = label.flags;
        String tint = label.color.equals(Color.white) ? "" : "[#" + label.color.toString().substring(0, 6) + "]";
        marker.text = tint;
        if (!label.live()) for (Object part : label.parts) marker.text += part;
        int id = add(marker, label, at);
        Expr shown = label.alpha.times(at.alpha()).times(2).min(1);
        set(id, marker, LMarkerControl.fontSize, label.size.times(at.scale()).times(shown));
        if (label.live()) out.text(id, tint, label.parts);
    }

    private int add(PosMarker marker, Node<?> node, Transform at) {
        int id = firstId + markers.size();
        marker.control(LMarkerControl.drawLayer, (at.glowing() ? GLOWING_LAYER : LAYER) + markers.size() * LAYER_STEP, 0, 0);
        markers.put(id, marker);
        set(id, marker, LMarkerControl.pos,
                at.pointX(node.x, node.y).plus(originX), at.pointY(node.x, node.y).plus(originY));
        return id;
    }

    private void set(int id, ObjectiveMarker marker, LMarkerControl property, Expr... values) {
        boolean moves = false;
        double[] now = new double[3];
        for (int i = 0; i < values.length; i++) {
            now[i] = values[i].eval(AT_START);
            moves |= !(values[i] instanceof Expr.Const);
        }
        marker.control(property, now[0], now[1], now[2]);
        if (moves) out.set(id, property, values);
    }

    private void color(int id, ObjectiveMarker marker, Color color, Expr alpha) {
        marker.control(LMarkerControl.color, packed(color, alpha), 0, 0);
        if (!(alpha instanceof Expr.Const)) out.color(id, color, alpha);
    }

    private void lineColor(int id, LineMarker marker, int end, Color color, Expr alpha) {
        marker.control(LMarkerControl.colori, end, packed(color, alpha), 0);
        if (!(alpha instanceof Expr.Const)) out.lineColor(id, end, color, alpha);
    }

    private static double packed(Color color, Expr alpha) {
        return Color.toDoubleBits(color.r, color.g, color.b, (float) Math.clamp(alpha.eval(AT_START), 0, 1));
    }

    private static Expr pixels(Expr tiles, Transform at) {
        return tiles.times(at.scale()).times(tilesize);
    }

    /** Markers keep angles as floats: after days of uptime an unwrapped one would turn in visible steps. */
    private static Expr wrap(Expr degrees) {
        return degrees.mod(360);
    }

    private static final Expr.Inputs AT_START = new Expr.Inputs() {
        @Override
        public double read(Input input) {
            return 0;
        }

        @Override
        public double live(Signal.Num signal) {
            return signal.initial;
        }
    };
}
