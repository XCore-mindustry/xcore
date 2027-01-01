package org.xcore.scene;

import arc.graphics.Color;
import arc.util.Reflect;
import mindustry.content.UnitTypes;
import mindustry.game.MapObjectives.LineMarker;
import mindustry.game.MapObjectives.ObjectiveMarker;
import mindustry.game.MapObjectives.ShapeMarker;
import mindustry.game.MapObjectives.TextMarker;
import mindustry.game.MapObjectives.TextureMarker;
import mindustry.game.Team;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.util.Arrays;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.xcore.scene.Expr.cycle;
import static org.xcore.scene.Expr.spin;
import static org.xcore.scene.Expr.time;
import static org.xcore.scene.Expr.wave;

@WithHeadlessWorld(width = 80, height = 60)
class SceneCompilerTest {
    private final Scene scene = new Scene();

    static Stream<Expr> formulas() {
        return Stream.of(time(), time().times(-3.7).mod(11), spin(7), spin(-13), cycle(3.3, 0.4), wave(-4, 9, 2.7, 0.3),
                cycle(5).within(0.2, 0.7).smooth(), cycle(4).pulse(0.1, 0.8), time().minus(3).abs().min(2).max(0.5),
                time().div(3).floor(), time().sin().times(time().cos()).minus(time()), time().below(4).mix(-1, 6));
    }

    @ParameterizedTest
    @MethodSource("formulas")
    void theClientWorksOutTheSameAsTheServer(Expr formula) {
        scene.root().sprite(Image.game("flare")).at(formula, Expr.ZERO);
        var client = new SceneFixture(scene);

        for (double seconds : new double[]{0, 0.4, 3.1, 7.77, 1234.5}) {
            client.frame(seconds);
            TextureMarker marker = client.marker(0);
            double expected = formula.eval(at(seconds)) + SceneFixture.ORIGIN_X;
            assertThat((double) marker.pos.x / 8).as("at %s s", seconds).isCloseTo(expected, within(0.001 + Math.abs(expected) * 1e-6));
        }
    }

    @Test
    void whatStaysTheSameNeedsNoProgram() {
        Group group = scene.root().group().at(3, 4).scale(2).rotate(Expr.of(90));
        group.sprite(Image.game("flare")).at(1, 0).size(2, 3).rotate(10);
        group.beam(0, 0, 1, 0).color("ff0000").alpha(0.5);
        group.ring(2).stroke(0.25);
        var client = new SceneFixture(scene);

        assertThat(client.compiled.programs()).isEmpty();
        TextureMarker sprite = client.marker(0);
        assertThat(sprite.pos.x / 8).isCloseTo(43, within(0.001f));
        assertThat(sprite.pos.y / 8).isCloseTo(36, within(0.001f));
        assertThat(sprite.width / 8).isCloseTo(4, within(0.01f));
        assertThat(sprite.rotation).isCloseTo(100, within(0.001f));
        LineMarker beam = client.marker(1);
        assertThat(beam.endPos.y / 8).isCloseTo(36, within(0.001f));
        assertThat(beam.color1.a).isCloseTo(0.5f, within(0.01f));
        ShapeMarker ring = client.marker(2);
        assertThat(ring.radius).as("the client adds a pixel").isCloseTo(2 * 2 * 8 - 1, within(0.001f));
        assertThat(ring.stroke).isCloseTo(4, within(0.001f));
    }

    @Test
    void aGroupCarriesWhatIsInIt() {
        scene.root().group().rotate(spin(4)).scale(2).alpha(cycle(8)).sprite(Image.game("flare")).at(5, 0).alpha(0.5);
        var client = new SceneFixture(scene);

        client.frame(1);
        TextureMarker sprite = client.marker(0);
        assertThat(sprite.pos.x / 8).isCloseTo(40, within(0.01f));
        assertThat(sprite.pos.y / 8).isCloseTo(40, within(0.01f));
        assertThat(sprite.rotation).isCloseTo(90, within(0.01f));
        client.frame(4);
        assertThat(sprite.color.a).isCloseTo(0.25f, within(0.01f));
    }

    @Test
    void aSignalMovesTheSceneAtTheGivenSpeed() {
        Signal.Num progress = scene.number("progress", 0);
        scene.root().ring(3).arc(Expr.ZERO, progress.value().steady(0.5).mix(0, 360));
        var client = new SceneFixture(scene);
        ShapeMarker ring = client.marker(0);

        client.run(1);
        assertThat(ring.endAngle).isZero();
        client.set(progress, 1);
        client.run(1);
        assertThat(ring.endAngle).isCloseTo(180, within(4f));
        client.run(1.2);
        assertThat(ring.endAngle).isCloseTo(360, within(0.01f));
        client.set(progress, 0);
        client.run(0.5);
        assertThat(ring.endAngle).isCloseTo(270, within(4f));
    }

    @Test
    void aClockSetBackMovesNothing() {
        Signal.Num progress = scene.number("progress", 0);
        scene.root().sprite(Image.game("flare")).at(progress.value().steady(1), progress.value().eased(5));
        var client = new SceneFixture(scene);

        client.run(2);
        client.frame(0.5);
        TextureMarker marker = client.marker(0);
        assertThat(marker.pos.x / 8).isEqualTo(40);
        assertThat(marker.pos.y / 8).isEqualTo(30);
    }

    @Test
    void anEasedValueArrives() {
        Signal.Num size = scene.number("size", 0);
        scene.root().sprite(Image.game("flare")).size(size.value().eased(5), Expr.ONE);
        var client = new SceneFixture(scene);

        client.set(size, 4);
        client.run(0.3);
        assertThat(client.<TextureMarker>marker(0).width / 8).isBetween(2.5f, 3.5f);
        client.run(3);
        assertThat(client.<TextureMarker>marker(0).width / 8).isCloseTo(4, within(0.01f));
    }

    @Test
    void aLabelShowsItsSignals() {
        Signal.Num online = scene.number("online", 7);
        Signal.Text map = scene.text("map", "Glacier");
        scene.root().label("a \"quoted\" \\ back\nslash ", online, " on ", map).color("ff0000");
        var client = new SceneFixture(scene);
        TextMarker label = client.marker(0);

        client.frame(1);
        assertThat(label.text).isEqualTo("[#ff0000]a \"quoted\" \\ back\nslash 7 on Glacier");
        client.set(map, "Veins");
        client.frame(2);
        assertThat(label.text).endsWith("7 on Veins");
    }

    @Test
    void anUnchangedLabelIsNotLaidOutAgain() {
        scene.root().label(scene.number("online", 7));
        var client = new SceneFixture(scene);
        TextMarker label = client.marker(0);

        client.frame(1);
        label.text = "untouched";
        client.frame(2);
        assertThat(label.text).isEqualTo("untouched");
    }

    @Test
    void eachPlayerSeesTheirOwnDistance(HeadlessWorld world) {
        Group planet = scene.root().group().at(10, 0);
        planet.sprite(Image.game("flare")).size(scene.viewerDistance(planet).below(5).mix(1, 2), Expr.ONE);
        var client = new SceneFixture(scene);
        TextureMarker sprite = client.marker(0);
        Unit unit = world.spawnUnit(UnitTypes.alpha, Team.sharded, 51 * 8, 30 * 8);

        SceneFixture.global("@clientUnit").setconst(unit);
        client.frame(1);
        assertThat(sprite.width / 8).isCloseTo(2, within(0.01f));
        unit.set(20 * 8, 30 * 8);
        client.frame(2);
        assertThat(sprite.width / 8).isCloseTo(1, within(0.01f));
        // The dead are nowhere near, even if the planet is at the map's corner.
        SceneFixture.global("@clientUnit").setconst(null);
        client.frame(3);
        assertThat(sprite.width / 8).isCloseTo(1, within(0.01f));
    }

    @Test
    void aLargeSceneIsSplitIntoProgramsThatFitAFrame() {
        for (int i = 0; i < 300; i++) {
            scene.root().sprite(Image.game("flare")).orbit(5 + i, spin(10 + i)).rotate(spin(3 + i)).alpha(wave(0, 1, 5 + i));
        }
        var client = new SceneFixture(scene);

        assertThat(client.compiled.programs()).hasSizeGreaterThan(5);
        client.frame(2.5);
        TextureMarker last = client.marker(299);
        double angle = Math.toRadians(360 / 309.0 * 2.5);
        assertThat((double) last.pos.x / 8).isCloseTo(40 + 304 * Math.cos(angle), within(0.01));
    }

    @Test
    void aNodeThatDoesNotFitAnyMoreGetsAProgramOfItsOwn() {
        Signal.Num signal = scene.number("signal", 7);
        for (int length : new int[]{350, 700}) {
            Object[] parts = new Object[length + 1];
            Arrays.fill(parts, "");
            parts[length] = signal;
            scene.root().label(parts);
        }

        SceneFixture client = new SceneFixture(scene);
        client.frame(1);

        assertThat(client.compiled.programs()).hasSize(2);
        assertThat(client.compiled.markers()).hasSize(2);
        assertThat(client.<TextMarker>marker(0).text).isEqualTo("7");
        assertThat(client.<TextMarker>marker(1).text).isEqualTo("7");
    }

    @Test
    void theServerSleepsThroughIt() {
        scene.root().sprite(Image.game("flare")).at(time(), Expr.ZERO);
        var client = new SceneFixture(scene);

        client.client(false);
        client.frame(5);
        assertThat(client.<TextureMarker>marker(0).pos.x / 8).isEqualTo(40);
    }

    @Test
    void laterNodesAreDrawnOnTop() throws Exception {
        scene.root().sprite(Image.game("flare"));
        scene.root().label("x").color(Color.red);
        var client = new SceneFixture(scene);
        var layer = mindustry.game.MapObjectives.ObjectiveMarker.class.getDeclaredField("drawLayer");
        layer.setAccessible(true);

        assertThat(layer.getFloat(client.marker(1))).isGreaterThan(layer.getFloat(client.marker(0)));
    }

    @Test
    void refusesWhatCouldNotBePlayed() {
        assertThatThrownBy(() -> scene.root().label(5)).hasMessageContaining("strings and signals");
        assertThatThrownBy(() -> Image.png("x", new byte[30])).hasMessageContaining("Not a PNG");
        scene.number("a", 0);
        assertThatThrownBy(() -> scene.text("a", "")).hasMessageContaining("named a");
        scene.root().label(new Scene().number("b", 0));
        assertThatThrownBy(() -> new SceneFixture(scene)).hasMessageContaining("another scene");
    }

    private static Expr.Inputs at(double seconds) {
        return new Expr.Inputs() {
            @Override
            public double read(Expr.Input input) {
                assertThat(input).isEqualTo(Expr.Input.TIME);
                return seconds;
            }

            @Override
            public double live(Signal.Num signal) {
                throw new AssertionError(signal);
            }
        };
    }

    private static float layer(ObjectiveMarker marker) {
        return Reflect.get(ObjectiveMarker.class, marker, "drawLayer");
    }

    @Test
    void aGlowingGroupIsDrawnOverTheLighting() {
        Group lamp = scene.root().group().glowing();
        lamp.group().ring(1);
        scene.root().ring(1);
        SceneFixture client = new SceneFixture(scene);

        assertThat(layer(client.marker(0))).isGreaterThan(Layer.light);
        assertThat(layer(client.marker(1))).isLessThan(Layer.flyingUnitLow);
    }
}
