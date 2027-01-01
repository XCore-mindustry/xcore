package org.xcore.scene;

import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/**
 * A number that may change over time. Every animated property of a scene is one of these.
 *
 * <p>An expression is a formula, not a value: it is compiled into world processor code that each
 * client runs every frame, so motion is as smooth as the client's frame rate and costs no traffic.
 * The server can work the same formula out with {@link #eval} (that is how a {@link Hotspot} on a
 * moving node knows where it is).
 *
 * <p>Angles are in degrees, time in seconds, distances in tiles.
 */
public sealed interface Expr {

    /** A fixed number. */
    record Const(double value) implements Expr {}

    /** Something read from the client: see {@link Input}. */
    record Read(Input input) implements Expr {}

    /** The current value of a signal the server sets. */
    record Live(Signal.Num signal) implements Expr {}

    /** One processor {@code op}. {@code b} is {@code null} for the unary ones. */
    record Apply(Op op, Expr a, Expr b) implements Expr {}

    /**
     * Follows {@code target} at no more than {@code perSecond} units a second, or, when
     * {@code eased}, by that share of the remaining distance. Starts at 0 when a client opens the world.
     */
    record Follow(Expr target, double perSecond, boolean eased) implements Expr {}

    enum Input {
        /** Seconds of world time. The client counts it by itself between frames. */
        TIME,
        VIEWER_X, VIEWER_Y, VIEWER_ALIVE
    }

    enum Op {
        ADD("add", (a, b) -> a + b),
        SUB("sub", (a, b) -> a - b),
        MUL("mul", (a, b) -> a * b),
        DIV("div", (a, b) -> a / b),
        /** Remainder with the sign of the divisor, so a phase never goes negative. */
        EMOD("emod", (a, b) -> ((a % b) + b) % b),
        MIN("min", Math::min),
        MAX("max", Math::max),
        LESS("lessThan", (a, b) -> a < b ? 1 : 0),
        LEN("len", (a, b) -> (float) Math.hypot(a, b)),
        ABS("abs", Math::abs),
        FLOOR("floor", Math::floor),
        SIN("sin", a -> Math.sin(Math.toRadians(a))),
        COS("cos", a -> Math.cos(Math.toRadians(a)));

        final String code;
        final boolean unary;
        private final DoubleBinaryOperator function;

        Op(String code, DoubleBinaryOperator function) {
            this.code = code;
            this.unary = false;
            this.function = function;
        }

        Op(String code, DoubleUnaryOperator function) {
            this.code = code;
            this.unary = true;
            this.function = (a, b) -> function.applyAsDouble(a);
        }

        double apply(double a, double b) {
            return function.applyAsDouble(a, b);
        }
    }

    /** What the server knows when it works an expression out. */
    interface Inputs {
        double read(Input input);

        double live(Signal.Num signal);
    }

    Expr ZERO = new Const(0);
    Expr ONE = new Const(1);

    static Expr of(double value) {
        return value == 0 ? ZERO : value == 1 ? ONE : new Const(value);
    }

    /** Seconds of world time. */
    static Expr time() {
        return new Read(Input.TIME);
    }

    /** Where the watching player's unit is, in tiles from the scene's origin; means nothing while they are dead. */
    static Expr viewerX() {
        return new Read(Input.VIEWER_X);
    }

    static Expr viewerY() {
        return new Read(Input.VIEWER_Y);
    }

    /** 1 while the watching player has a unit, 0 while they are dead. */
    static Expr viewerAlive() {
        return new Read(Input.VIEWER_ALIVE);
    }

    /** A value that runs from 0 to 1 every {@code period} seconds and starts over. */
    static Expr cycle(double period) {
        return cycle(period, 0);
    }

    /** {@link #cycle(double)} that starts {@code phase} (0..1) of a period ahead. */
    static Expr cycle(double period, double phase) {
        return time().div(period).plus(phase).mod(1);
    }

    /** Degrees of a steady turn, one full circle every {@code period} seconds; negative turns clockwise. */
    static Expr spin(double period) {
        return time().times(360 / period).mod(360);
    }

    /** A sine wave between {@code from} and {@code to}. {@code phase} is 0..1 of the period. */
    static Expr wave(double from, double to, double period, double phase) {
        return time().times(360 / period).plus(phase * 360).sin()
                .times((to - from) / 2).plus((from + to) / 2);
    }

    static Expr wave(double from, double to, double period) {
        return wave(from, to, period, 0);
    }

    /** Goes from 0 to 1 in {@code seconds} after a client opens the world, then stays: an entrance. */
    static Expr entrance(double seconds) {
        return new Follow(ONE, 1 / seconds, false);
    }

    default Expr plus(Expr other) {
        if (equals(ZERO)) return other;
        if (other.equals(ZERO)) return this;
        return apply(Op.ADD, this, other);
    }

    default Expr plus(double value) {
        return plus(of(value));
    }

    default Expr minus(Expr other) {
        return other.equals(ZERO) ? this : apply(Op.SUB, this, other);
    }

    default Expr minus(double value) {
        return minus(of(value));
    }

    default Expr times(Expr other) {
        if (equals(ZERO) || other.equals(ZERO)) return ZERO;
        if (equals(ONE)) return other;
        if (other.equals(ONE)) return this;
        return apply(Op.MUL, this, other);
    }

    default Expr times(double value) {
        return times(of(value));
    }

    default Expr div(double value) {
        return value == 1 ? this : apply(Op.DIV, this, of(value));
    }

    /** Remainder that is never negative for a positive divisor. */
    default Expr mod(double value) {
        return apply(Op.EMOD, this, of(value));
    }

    default Expr min(double value) {
        return apply(Op.MIN, this, of(value));
    }

    default Expr max(double value) {
        return apply(Op.MAX, this, of(value));
    }

    default Expr clamp(double low, double high) {
        return max(low).min(high);
    }

    default Expr abs() {
        return apply(Op.ABS, this, null);
    }

    default Expr floor() {
        return apply(Op.FLOOR, this, null);
    }

    default Expr sin() {
        return apply(Op.SIN, this, null);
    }

    default Expr cos() {
        return apply(Op.COS, this, null);
    }

    /** 1 while this is below {@code value}, 0 otherwise. */
    default Expr below(double value) {
        return apply(Op.LESS, this, of(value));
    }

    /** {@code from} while this is 0, {@code to} while it is 1, and in between on the way. */
    default Expr mix(double from, double to) {
        return times(to - from).plus(from);
    }

    /** This 0..1 value with a soft start and end (smoothstep). */
    default Expr smooth() {
        Expr t = clamp(0, 1);
        return t.times(t).times(t.times(-2).plus(3));
    }

    /** Where this 0..1 value is within {@code from..to}, cut to 0..1: a keyframe in a longer cycle. */
    default Expr within(double from, double to) {
        return minus(from).div(to - from).clamp(0, 1);
    }

    /** A bump: 0 at both ends of {@code from..to} and outside it, 1 in the middle. */
    default Expr pulse(double from, double to) {
        return within(from, to).times(180).sin();
    }

    /** Follows this value at a steady speed, so a signal that jumps moves the scene smoothly. */
    default Expr steady(double perSecond) {
        return this instanceof Const ? this : new Follow(this, perSecond, false);
    }

    /** Follows this value quickly at first, then slower; {@code speed} 5 settles in about a second. */
    default Expr eased(double speed) {
        return this instanceof Const ? this : new Follow(this, speed, true);
    }

    private static Expr apply(Op op, Expr a, Expr b) {
        if (a instanceof Const x && (b == null || b instanceof Const)) {
            return of(op.apply(x.value, b == null ? 0 : ((Const) b).value));
        }
        return new Apply(op, a, b);
    }

    /** Works this out from {@code inputs}. A {@link Follow} counts as having arrived. */
    default double eval(Inputs inputs) {
        return switch (this) {
            case Const c -> c.value;
            case Read r -> inputs.read(r.input);
            case Live l -> inputs.live(l.signal);
            case Apply a -> a.op.apply(a.a.eval(inputs), a.b == null ? 0 : a.b.eval(inputs));
            case Follow f -> f.target.eval(inputs);
        };
    }
}
