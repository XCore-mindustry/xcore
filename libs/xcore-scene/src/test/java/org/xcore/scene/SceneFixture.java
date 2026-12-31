package org.xcore.scene;

import arc.Core;
import arc.mock.MockFiles;
import mindustry.Vars;
import mindustry.game.MapObjectives.ObjectiveMarker;
import mindustry.logic.GlobalVars;
import mindustry.logic.LAssembler;
import mindustry.logic.LExecutor;
import mindustry.logic.LVar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plays a compiled scene the way a client does: the game's own assembler and executor run the
 * programs, one pass a frame. Needs a {@code HeadlessWorld} around it.
 */
final class SceneFixture {
    static final int ORIGIN_X = 40, ORIGIN_Y = 30, FIRST_ID = 1000;

    final SceneCompiler.Compiled compiled;
    private final List<LExecutor> clients = new ArrayList<>();
    private final Map<Signal, String> names;
    private double seconds;

    SceneFixture(Scene scene) {
        globals();
        compiled = SceneCompiler.compile(scene, ORIGIN_X, ORIGIN_Y, FIRST_ID);
        compiled.markers().forEach(Vars.state.markers::add);
        names = new HashMap<>();
        for (var program : compiled.programs()) {
            LExecutor executor = new LExecutor();
            executor.privileged = true;
            LAssembler code = LAssembler.assemble(program.code(), true);
            long lines = program.code().lines().filter(line -> !line.endsWith(":")).count();
            assertThat(code.instructions).as("the game keeps every line").hasSize((int) lines);
            assertThat(code.instructions).hasSizeLessThanOrEqualTo(LExecutor.maxInstructions);
            executor.load(code);
            clients.add(executor);
            names.putAll(program.signals());
        }
        scene.signals.values().forEach(signal -> set(signal, signal.initial()));
        client(true);
    }

    private static void globals() {
        if (Core.files == null) Core.files = new MockFiles();
        // Players and units come without a core here, and with it without a unit cap.
        Vars.state.rules.unitCap = 100;
        if (Vars.logicVars == null) Vars.logicVars = new GlobalVars();
        if (Vars.logicVars.get("@tick") == null) Vars.logicVars.init();
    }

    static LVar global(String name) {
        return Vars.logicVars.get(name, true);
    }

    void client(boolean client) {
        global("@client").numval = client ? 1 : 0;
    }

    void set(Signal signal, Object value) {
        for (LExecutor client : clients) {
            LVar variable = names.containsKey(signal) ? client.optionalVar(names.get(signal)) : null;
            if (variable == null) continue;
            if (value instanceof Number number) variable.setnum(number.doubleValue());
            else variable.setobj(value);
        }
    }

    /** One frame at a time of the world. */
    void frame(double seconds) {
        this.seconds = seconds;
        global("@tick").numval = seconds * 60;
        for (LExecutor client : clients) {
            client.yield = false;
            for (int i = 0; i < 2000 && !client.yield; i++) client.runOnce();
            assertThat(client.yield).as("the pass ends within a frame").isTrue();
        }
    }

    void run(double length) {
        double until = seconds + length;
        while (seconds < until - 1e-9) frame(Math.min(until, seconds + 1 / 60.0));
    }

    @SuppressWarnings("unchecked")
    <M extends ObjectiveMarker> M marker(int index) {
        return (M) Vars.state.markers.get(FIRST_ID + index);
    }
}
