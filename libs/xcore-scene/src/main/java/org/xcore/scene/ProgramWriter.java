package org.xcore.scene;

import arc.graphics.Color;
import mindustry.logic.LMarkerControl;
import org.xcore.scene.Expr.Apply;
import org.xcore.scene.Expr.Const;
import org.xcore.scene.Expr.Follow;
import org.xcore.scene.Expr.Live;
import org.xcore.scene.Expr.Read;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes one world processor program: a pass over all its nodes, then {@code wait 0}, which ends the
 * pass for this frame. A formula used twice is worked out once.
 */
final class ProgramWriter {
    /** On the server the processor sleeps: only clients have something to draw. */
    private static final String HEADER = """
            jump 3 equal @client 1
            wait 1
            jump 0 always 0 0
            setrate 1000
            """;
    private static final int HEADER_LENGTH = 4;

    private final Map<Signal, String> signalNames;
    private final int originX, originY;
    private final StringBuilder body = new StringBuilder();
    private final Map<Expr, String> done = new HashMap<>();
    private final Map<Signal, String> used = new LinkedHashMap<>();
    private int length, names, labels;
    private boolean clocked;

    ProgramWriter(Map<Signal, String> signalNames, int originX, int originY) {
        this.signalNames = signalNames;
        this.originX = originX;
        this.originY = originY;
    }

    int length() {
        return HEADER_LENGTH + length + 1;
    }

    boolean isEmpty() {
        return length == 0;
    }

    Map<Signal, String> signals() {
        return used;
    }

    String finish() {
        return HEADER + body + "wait 0\n";
    }

    void set(int id, LMarkerControl property, Expr... values) {
        String[] p = {"0", "0", "0"};
        for (int i = 0; i < values.length; i++) p[i] = value(values[i]);
        line("setmarker " + property + " " + id + " " + String.join(" ", p));
    }

    void color(int id, Color color, Expr alpha) {
        line("setmarker color " + id + " " + packed(color, alpha) + " 0 0");
    }

    void lineColor(int id, int end, Color color, Expr alpha) {
        line("setmarker colori " + id + " " + end + " " + packed(color, alpha) + " 0");
    }

    /** Rewrites the text only when one of its signals changed: laying text out is the costly part. */
    void text(int id, String tint, List<Object> parts) {
        String same = name(), label = "l" + labels++;
        Map<String, String> seen = new LinkedHashMap<>();
        for (Object part : parts) {
            if (part instanceof Signal signal) seen.computeIfAbsent(signal(signal), s -> name());
        }
        boolean first = true;
        for (var entry : seen.entrySet()) {
            String result = first ? same : name();
            line("op strictEqual " + result + " " + entry.getKey() + " " + entry.getValue());
            if (!first) line("op land " + same + " " + same + " " + result);
            first = false;
        }
        line("jump " + label + " equal " + same + " 1");
        if (!tint.isEmpty()) line("print " + quote(tint));
        for (Object part : parts) {
            line("print " + (part instanceof Signal signal ? signal(signal) : quote((String) part)));
        }
        line("setmarker flushText " + id + " 1 0 0");
        seen.forEach((now, before) -> line("set " + before + " " + now));
        body.append(label).append(":\n");
    }

    private String packed(Color color, Expr alpha) {
        String a = value(alpha), result = name();
        line("packcolor " + result + " " + number(color.r) + " " + number(color.g) + " " + number(color.b) + " " + a);
        return result;
    }

    /** The variable or the number that holds the expression, written out first if it was not yet. */
    private String value(Expr expr) {
        if (expr instanceof Const c) return number(c.value());
        if (expr instanceof Live live) return signal(live.signal());
        String known = done.get(expr);
        if (known != null) return known;
        String result = switch (expr) {
            case Read read -> read(read.input());
            case Apply apply -> {
                String a = value(apply.a());
                String b = apply.op().unary ? "0" : value(apply.b());
                String to = name();
                line("op " + apply.op().code + " " + to + " " + a + " " + b);
                yield to;
            }
            case Follow follow -> follow(follow);
            case Const c -> throw new AssertionError(c);
            case Live live -> throw new AssertionError(live);
        };
        done.put(expr, result);
        return result;
    }

    private String read(Expr.Input input) {
        String to = name();
        switch (input) {
            case TIME -> line("op div " + to + " @tick 60");
            case VIEWER_X -> {
                line("sensor " + to + " @clientUnit @x");
                line("op sub " + to + " " + to + " " + originX);
            }
            case VIEWER_Y -> {
                line("sensor " + to + " @clientUnit @y");
                line("op sub " + to + " " + to + " " + originY);
            }
            case VIEWER_ALIVE -> {
                line("sensor " + to + " @clientUnit @dead");
                line("op equal " + to + " " + to + " 0");
            }
        }
        return to;
    }

    private String follow(Follow follow) {
        String target = value(follow.target());
        if (!clocked) {
            clocked = true;
            String time = value(Expr.time());
            line("op sub dt " + time + " t0");
            // A lag spike must not throw everything to its target, nor a clock set back drive it away.
            line("op min dt dt 0.1");
            line("op max dt dt 0");
            line("set t0 " + time);
        }
        String state = name(), step = name(), most = name();
        line("op mul " + most + " dt " + number(follow.perSecond()));
        line("op sub " + step + " " + target + " " + state);
        if (follow.eased()) {
            line("op min " + most + " " + most + " 1");
            line("op mul " + step + " " + step + " " + most);
        } else {
            line("op min " + step + " " + step + " " + most);
            line("op mul " + most + " " + most + " -1");
            line("op max " + step + " " + step + " " + most);
        }
        line("op add " + state + " " + state + " " + step);
        return state;
    }

    private String signal(Signal signal) {
        String name = signalNames.get(signal);
        if (name == null) throw new IllegalArgumentException(signal + " belongs to another scene");
        used.put(signal, name);
        return name;
    }

    private String name() {
        return "v" + names++;
    }

    private void line(String code) {
        body.append(code).append('\n');
        length++;
    }

    static String number(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Not a number a scene can use: " + value);
        return BigDecimal.valueOf(value).setScale(10, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString();
    }

    private static String quote(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + '"';
    }
}
