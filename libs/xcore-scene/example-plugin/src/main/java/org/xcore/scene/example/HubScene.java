package org.xcore.scene.example;

import arc.graphics.Color;
import arc.math.Mathf;
import mindustry.gen.Iconc;
import mindustry.gen.Player;
import org.xcore.scene.Expr;
import org.xcore.scene.Group;
import org.xcore.scene.Image;
import org.xcore.scene.Label;
import org.xcore.scene.Scene;
import org.xcore.scene.Signal;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.xcore.scene.Expr.cycle;
import static org.xcore.scene.Expr.entrance;
import static org.xcore.scene.Expr.spin;
import static org.xcore.scene.Expr.wave;

/**
 * The hub as a star system: XCore's core is the star, every server a planet on one of two orbits.
 * All of it is worked out by the clients; the server only sends {@link Port}'s signals.
 */
final class HubScene {
    static final int WIDTH = 176, HEIGHT = 104;
    /** How long a player has to stay at a planet before they are sent there. */
    static final float DOCKING_SECONDS = 2.5f;

    private static final double INNER_X = 31, INNER_Y = 20.5, OUTER_X = 62, OUTER_Y = 30;
    private static final double PLANET = 4.8;
    private static final Color GOLD = Color.valueOf("ffd37f");

    /** What changes about a planet, and what players do at it. */
    static final class Port {
        final HubServer server;
        final Signal.Num online, docking;
        final Signal.Text map, stats;
        BiConsumer<Port, Player> arrived, left, tapped;
        int players;

        private Port(Scene scene, HubServer server) {
            this.server = server;
            online = scene.number(server.id + ".online", 0);
            docking = scene.number(server.id + ".docking", 0);
            map = scene.text(server.id + ".map", "[lightgray]...");
            stats = scene.text(server.id + ".stats", "");
        }
    }

    final Scene scene = new Scene();
    final Map<String, Port> ports = new LinkedHashMap<>();
    final Signal.Num population = scene.number("population", 0);
    private final Art art = new Art();
    private int seed;

    HubScene(HubServer[] servers) {
        Group sky = scene.root();
        sky.sprite(art.space).size(WIDTH, HEIGHT).alpha(entrance(1.5));
        twinkles(sky);
        orbit(sky, INNER_X, INNER_Y);
        orbit(sky, OUTER_X, OUTER_Y);
        comets(sky);
        asteroids(sky);
        star(sky);

        int inner = Math.min(5, servers.length), outer = servers.length - inner;
        double[] outerAngles = {0, 38, 142, 180, 218, 322};
        for (int i = 0; i < servers.length; i++) {
            boolean near = i < inner;
            double angle = near ? 90 + i * 360.0 / inner
                    : outer <= outerAngles.length ? outerAngles[i - inner] : (i - inner) * 360.0 / outer;
            planet(sky, servers[i], angle, near ? INNER_X : OUTER_X, near ? INNER_Y : OUTER_Y, i);
        }

        Group sign = sky.group().at(0, 35.4).scale(entrance(1.2).smooth().mix(0.6, 1)).alpha(entrance(1.2));
        sign.sprite(art.glow).size(46, 14).color(GOLD).alpha(wave(0.12, 0.24, 5));
        sign.sprite(art.title).size(27, 6.9);
        sky.label("[lightgray]Fly to a planet or tap it", "   [accent]" + Iconc.players + " [white]", population)
                .at(0, -41).size(2.2);
    }

    private float random(float from, float to) {
        return Mathf.randomSeed(++seed * 7349L, from, to);
    }

    private void twinkles(Group sky) {
        String[] tints = {"ffffff", "ffe2b0", "a9d4ff"};
        for (int i = 0; i < 26; i++) {
            float size = random(0.8f, 2.6f);
            sky.sprite(art.star).at(random(-84, 84), random(-48, 48)).size(size).color(tints[i % 3])
                    .alpha(wave(0.1, 0.9, random(2.5f, 7), random(0, 1)));
        }
    }

    /** A dashed ellipse. Nothing in it moves, so it costs the clients no instructions. */
    private void orbit(Group sky, double radiusX, double radiusY) {
        int dashes = 72;
        for (int i = 0; i < dashes; i++) {
            double from = Math.PI * 2 * i / dashes, to = from + Math.PI * 1.1 / dashes;
            sky.beam(Math.cos(from) * radiusX, Math.sin(from) * radiusY, Math.cos(to) * radiusX, Math.sin(to) * radiusY)
                    .stroke(0.12).color("8fa3d9").alpha(0.28);
        }
    }

    private void comets(Group sky) {
        for (int i = 0; i < 2; i++) {
            Expr flight = cycle(17 + i * 9, i * 0.4);
            double angle = i == 0 ? -24 : 205;
            Expr along = flight.within(0, 0.22).mix(-100, 100);
            Group path = sky.group().at(0, i == 0 ? 12 : -14).rotate(Expr.of(angle));
            path.sprite(art.comet).at(along, Expr.ZERO).size(13, 1.6).alpha(flight.pulse(0, 0.22));
        }
    }

    private void asteroids(Group sky) {
        for (int i = 0; i < 16; i++) {
            float lane = random(0.93f, 1.08f), size = random(0.7f, 2f);
            Expr angle = spin(random(420, 560)).plus(i * 22.5 + random(-7, 7));
            sky.sprite(art.rocks[i % 3]).orbit(46 * lane, 24 * lane, angle).size(size)
                    .rotate(spin(random(14, 40) * (i % 2 == 0 ? 1 : -1)));
        }
    }

    private void star(Group sky) {
        Group star = sky.group().scale(entrance(1).smooth());
        Expr breath = wave(0.94, 1.06, 6);
        star.sprite(art.glow).size(breath.times(52), breath.times(52)).color("ff9d42").alpha(0.5);
        star.sprite(art.glow).size(breath.times(30), breath.times(30)).color("ffe0a0").alpha(0.9);
        star.sprite(art.rays).size(34).color("ffcf7a").alpha(wave(0.45, 0.85, 7)).rotate(spin(90));
        star.sprite(art.rays).size(26).color("fff0cc").alpha(wave(0.85, 0.4, 5)).rotate(spin(-60));
        // Rings that turn against each other, each broken so the turning shows.
        for (int i = 0; i < 3; i++) {
            Expr turn = spin((i % 2 == 0 ? 1 : -1) * (14 + i * 7));
            for (int part = 0; part < 3; part++) {
                star.ring(8 + i * 1.15).stroke(0.34 - i * 0.07).color(GOLD).alpha(0.95 - i * 0.25)
                        .rotate(turn.plus(part * 120)).arc(Expr.ZERO, Expr.of(88 - i * 22));
            }
        }
        star.sprite(art.emblem).size(wave(9.6, 10, 3), wave(9.6, 10, 3));
        // A spark that runs around the core.
        Expr run = spin(3.2);
        star.sprite(art.star).orbit(8, run).size(3.4).color("fff4d6");
        star.sprite(art.star).orbit(8, run.plus(180)).size(3.4).color("fff4d6");
    }

    private void planet(Group sky, HubServer server, double angle, double radiusX, double radiusY, int index) {
        Port port = new Port(scene, server);
        ports.put(server.id, port);
        Color tint = Color.valueOf(server.color);

        // Planets sway along their orbits instead of circling: alive, yet always where you left them.
        Expr where = wave(angle - 2.2, angle + 2.2, 38 + index * 3, index * 0.37);
        Group place = sky.group().orbit(radiusX, radiusY, where);
        place.hotspot(PLANET + 1.2)
                .onEnter(player -> port.arrived.accept(port, player))
                .onLeave(player -> port.left.accept(port, player))
                .onTap(player -> port.tapped.accept(port, player));

        Expr near = scene.viewerDistance(place).below(PLANET + 1.2).eased(6);
        Expr online = port.online.value().eased(3);
        Expr appear = entrance(1 + index * 0.18).smooth();
        Group body = place.group().scale(near.mix(1, 1.18).times(appear));

        body.sprite(art.glow).size(PLANET * 5).color(tint).alpha(online.mix(0.05, 0.3).plus(near.times(0.35)));
        decorBehind(body, server.id, tint, online);
        double toStar = Math.toDegrees(Math.atan2(-Math.sin(Math.toRadians(angle)) * radiusY, -Math.cos(Math.toRadians(angle)) * radiusX));
        body.sprite(art.air).size(PLANET * 2.72).color(tint).rotate(toStar).alpha(online.mix(0.25, 1));
        body.sprite(Art.planet(server.id, surface(server.id, index))).size(PLANET * 2).rotate(spin((index % 2 == 0 ? 1 : -1) * (46 + index * 5)));
        body.sprite(art.shade).size(PLANET * 2.03).rotate(toStar);
        // A server that is down goes dark.
        body.ring(PLANET * 1.01).filled().color("07080c").alpha(online.mix(0.62, 0));
        decorFront(body, server.id, tint, online);

        docking(place, port, tint);

        place.label("[#" + server.color + "]" + server.name).at(0, PLANET + 3.4).size(near.mix(2.3, 2.6).times(appear));
        Label map = place.label(port.map).at(0, -PLANET - 2.6).size(appear.times(1.6));
        Label stats = place.label(port.stats).at(0, -PLANET - 4.7).size(appear.times(1.6));
        map.alpha(appear);
        stats.alpha(appear);
    }

    /** The bar that fills around a planet while a player waits to be sent: each sees only their own. */
    private void docking(Group place, Port port, Color tint) {
        Expr progress = port.docking.value().steady(1 / DOCKING_SECONDS);
        Expr shown = progress.times(12).min(1);
        double radius = PLANET * 1.18 + 1.1;
        place.ring(radius).stroke(0.22).color(tint).alpha(shown.times(0.25));
        place.ring(radius).stroke(0.42).color("ffffff").alpha(shown).rotate(Expr.of(90))
                .arc(progress.mix(0, -360), Expr.ZERO);
    }

    private static Art.Surface surface(String id, int index) {
        return switch (id) {
            case "mini-pvp" -> Surfaces.lava(11, "1d0b10", "4a1620", "7d2a2c", "a8483a");
            case "hexedcore" -> Surfaces.hexes(4, "e8c4ff", "1c0f33", "3b2167", "6d3fae", "9c6be0");
            case "mini-attack" -> Surfaces.land(23, "4a2416", "8a4a24", "c9824a", "e8b77a", "fbe3b8");
            case "mini-surv" -> Surfaces.ocean(8);
            case "sandbox" -> Surfaces.gas(31, "7a3f72", "c76fa6", "f0b5b0", "ffe3bd");
            case "quadset" -> Surfaces.plates(6, "8ff7ff", "14252b", "23424b", "3d6a74", "6fa5ac");
            case "rvsb" -> Surfaces.front(14);
            case "siege" -> Surfaces.fortress(19, "d6d9c8", "12322a", "24584a", "3f8a63", "8cc487");
            case "tower-defence" -> Surfaces.hexes(41, "7be0ff", "191230", "332457", "50398a", "8160c2");
            case "event" -> Surfaces.gas(52, "2c5a1e", "6fae2c", "c6f05a", "fbffc9");
            case "asthosus" -> Surfaces.land(63, "1f2a14", "40502a", "74803c", "a8a45a", "d8c88a");
            default -> Surfaces.land(100 + index, "26313d", "4b5f6f", "8296a0", "c7d2d4");
        };
    }

    private void decorBehind(Group body, String id, Color tint, Expr online) {
        if (id.equals("event")) belt(body, art.beltBack, 1, tint, online);
    }

    private void decorFront(Group body, String id, Color tint, Expr online) {
        switch (id) {
            case "mini-pvp", "rvsb" -> duel(body, online);
            case "mini-attack", "asthosus" -> raid(body, online);
            case "mini-surv", "tower-defence", "siege" -> shield(body, tint, online);
            case "event" -> belt(body, art.beltFront, -1, tint, online);
            case "hexedcore" -> body.ring(PLANET * 1.3).sides(6).stroke(0.2).color(tint)
                    .alpha(online.times(0.8)).rotate(spin(30));
            default -> body.sprite(art.rocks[2]).orbit(PLANET * 1.55, spin(21)).size(1.5).rotate(spin(9)).alpha(online);
        }
    }

    private void belt(Group body, Image half, int side, Color tint, Expr online) {
        double width = PLANET * 4, height = width * 0.13;
        body.group().rotate(Expr.of(18)).sprite(half).at(0, side * height / 2).size(width, height)
                .color(tint.cpy().lerp(Color.white, 0.35f)).alpha(online.mix(0.3, 0.95));
    }

    /** Two flares that chase each other and trade shots. */
    private void duel(Group body, Expr online) {
        Expr turn = spin(9);
        for (int i = 0; i < 2; i++) {
            Color color = Color.valueOf(i == 0 ? "ffd37f" : "ff7a6b");
            Group pilot = body.group().rotate(turn.plus(i * 180)).alpha(online);
            pilot.sprite(art.glow).at(PLANET * 1.42, 0).size(2.4).color(color).alpha(0.6);
            pilot.sprite(Image.game("flare")).at(PLANET * 1.42, 0).size(1.5);
            Expr shot = cycle(1.7, i * 0.5);
            pilot.beam(Expr.of(PLANET * 1.42), Expr.of(0.8),
                            shot.within(0, 0.25).mix(PLANET * 1.42, PLANET * 0.5), shot.within(0, 0.25).mix(0.8, PLANET * 1.3))
                    .stroke(0.2).color(color).alpha(shot.pulse(0, 0.3)).fadeTo(Color.white, 1);
        }
    }

    /** Horizons that fly over and drop bombs. */
    private void raid(Group body, Expr online) {
        for (int i = 0; i < 3; i++) {
            Expr flight = cycle(8, i / 3.0);
            Group wing = body.group().rotate(Expr.of(35 + i * 118)).alpha(online);
            wing.sprite(Image.game("horizon")).at(flight.mix(-PLANET * 2, PLANET * 2), Expr.of(0.5)).size(1.7)
                    .rotate(-90).alpha(flight.pulse(0, 1).times(2).min(1));
            Expr blast = flight.pulse(0.5, 0.62);
            wing.sprite(art.glow).at(-0.3, 0.5).size(blast.times(4), blast.times(4)).color("ffb347");
            wing.sprite(art.star).at(-0.3, 0.5).size(blast.times(2.6), blast.times(2.6)).color("fff3c9");
        }
    }

    /** A force field that flashes where something hits it. */
    private void shield(Group body, Color tint, Expr online) {
        body.ring(PLANET * 1.32).sides(6).stroke(0.16).color(tint).alpha(online.times(wave(0.35, 0.7, 3))).rotate(spin(-50));
        for (int i = 0; i < 3; i++) {
            Expr flight = cycle(3.6, i / 3.0);
            Group side = body.group().rotate(Expr.of(20 + i * 128)).alpha(online);
            side.beam(flight.within(0, 0.4).mix(PLANET * 2.3, PLANET * 1.3), Expr.ZERO,
                            flight.within(0, 0.4).mix(PLANET * 2.6, PLANET * 1.5), Expr.ZERO)
                    .stroke(0.26).color("ff8f7a").alpha(flight.pulse(0, 0.44));
            side.sprite(art.star).at(PLANET * 1.28, 0).size(2.4).color(tint).alpha(flight.pulse(0.38, 0.6));
        }
    }
}
