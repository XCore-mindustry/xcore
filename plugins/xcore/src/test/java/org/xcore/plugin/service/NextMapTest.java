package org.xcore.plugin.service;

import arc.Events;
import arc.files.Fi;
import arc.struct.StringMap;
import arc.util.Reflect;
import arc.util.Timer;
import mindustry.Vars;
import mindustry.core.Logic;
import mindustry.game.EventType.PlayEvent;
import mindustry.game.EventType.RulesLoadEvent;
import mindustry.game.Gamemode;
import mindustry.game.Waves;
import mindustry.maps.Map;
import mindustry.maps.MapException;
import mindustry.net.Net;
import mindustry.server.ServerControl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.ManualTimer;
import org.xcore.testkit.fixtures.MockPlayer;

import java.util.ArrayList;
import java.util.List;

import static mindustry.net.Administration.Config.roundExtraTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/** {@link GameStateService#playNextMap} does what {@code ServerControl.play} does. */
class NextMapTest {
    private final Logic previousLogic = Vars.logic;
    private final ServerControl previousControl = ServerControl.instance;
    private final Fi previousMaps = Vars.customMapDirectory;
    private final Waves previousWaves = Vars.waves;
    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final GameStateService service = new GameStateService(config);
    private final List<String> steps = new ArrayList<>();
    private HeadlessWorld world;
    private ManualTimer timer;
    private ServerControl control;

    @BeforeEach
    void setUp() {
        world = HeadlessWorld.create(20, 20);
        timer = world.timer();
        Vars.customMapDirectory = new Fi("maps");
        Vars.state.map = new Map(new Fi("test.msav"), 20, 20, StringMap.of("name", "Test"), true);
        Vars.waves = new Waves(); // a map's rules need them
        Vars.logic = mock(Logic.class);
        doAnswer(_ -> steps.add("reset")).when(Vars.logic).reset();
        doAnswer(_ -> {
            steps.add("play");
            Events.fire(new PlayEvent());
            return null;
        }).when(Vars.logic).play();
        Events.on(RulesLoadEvent.class, e -> steps.add("rules sandbox=" + e.rules.infiniteResources + " wait=" + control.inGameOverWait));
        control = mock(ServerControl.class, CALLS_REAL_METHODS);
        control.lastMode = Gamemode.sandbox;
        ServerControl.instance = control;
    }

    @AfterEach
    void tearDown() {
        ServerControl.instance = previousControl;
        Vars.logic = previousLogic;
        Vars.waves = previousWaves;
        Vars.customMapDirectory = previousMaps;
        world.close();
    }

    @Test
    @DisplayName("the same steps, packets, pause and flags as ServerControl.play")
    void sameAsServerControl() {
        List<MockPlayer> players = List.of(world.addPlayer(b -> b.name("One")), world.addPlayer(b -> b.name("Two")));

        List<String> expected = change(players, () -> control.play(() -> steps.add("load")));
        List<String> actual = change(players, () -> service.playNextMap(() -> steps.add("load")));

        assertThat(actual).isEqualTo(expected);
        assertThat(actual).contains("load", "rules sandbox=true wait=true", "play", "waiting=false");
        verify(control).play(any());
    }

    @Test
    @DisplayName("ServerControl can cancel the next map, and a second game over replaces the first")
    void canBeCancelled() {
        service.playNextMap(() -> steps.add("first"));
        service.playNextMap(() -> steps.add("second"));
        timer.advance(roundExtraTime.num());
        assertThat(steps).contains("second").doesNotContain("first");

        steps.clear();
        service.playNextMap(() -> steps.add("third"));
        control.cancelPlayTask();
        timer.advance(roundExtraTime.num() * 2);
        assertThat(steps).isEmpty();
        assertThat((Object) Reflect.<Timer.Task>get(ServerControl.class, control, "lastTask")).isNotNull();
    }

    @Test
    @DisplayName("a map that cannot be loaded closes the server, as before")
    void brokenMap() {
        Vars.net = spy(Vars.net);
        Net net = Vars.net;
        service.playNextMap(() -> {
            throw new MapException(Vars.state.map, "broken");
        });

        timer.advance(roundExtraTime.num());

        verify(net).closeServer();
        assertThat(steps).doesNotContain("play");
    }

    @Test
    @DisplayName("disable-feature shared-world gives the map change back to ServerControl")
    void killSwitch() {
        config.runtime.disabledFeatures.add("shared-world");
        service.playNextMap(() -> steps.add("load"));
        verify(control).play(any());

        config.runtime.disabledFeatures.clear();
        control = mock(ServerControl.class, CALLS_REAL_METHODS);
        ServerControl.instance = control;
        service.playNextMap(() -> steps.add("load"));
        verify(control, never()).play(any());
    }

    private List<String> change(List<MockPlayer> players, Runnable gameOver) {
        steps.clear();
        players.forEach(p -> p.con().clearTranscript());
        gameOver.run();
        assertThat(control.inGameOverWait).isTrue();
        timer.advance(roundExtraTime.num() - 0.1f);
        assertThat(steps).as("still the pause").isEmpty();
        timer.advance(0.1f);
        List<String> seen = new ArrayList<>(steps);
        seen.add("waiting=" + control.inGameOverWait);
        for (MockPlayer player : players) {
            seen.add(player.name() + " " + player.sentPackets().stream().map(p -> p.getClass().getSimpleName()).toList());
        }
        return seen;
    }
}
