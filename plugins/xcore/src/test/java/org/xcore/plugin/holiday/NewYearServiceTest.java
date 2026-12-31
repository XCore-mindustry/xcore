package org.xcore.plugin.holiday;

import arc.Events;
import arc.files.Fi;
import com.ospx.flubundle.Bundle;
import com.ospx.flubundle.mindustry.Messenger;
import mindustry.Vars;
import mindustry.content.Weathers;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.EffectCallPacket;
import mindustry.gen.Groups;
import mindustry.gen.WeatherState;
import mindustry.type.Weather;
import mindustry.world.meta.Attribute;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.ManualTimer;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@WithHeadlessWorld
class NewYearServiceTest {
    private static final Instant EVENING = Instant.parse("2026-12-31T20:59:59Z");

    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final Clock clock = mock(Clock.class);
    private HeadlessWorld world;
    private ManualTimer timer;
    private NewYearService service;
    private float light;

    @BeforeEach
    void setUp(HeadlessWorld world) {
        this.world = world;
        timer = world.timer();
        light = Weathers.snow.attrs.get(Attribute.light);
        when(clock.instant()).thenReturn(EVENING);
        Bundle bundle = new Bundle();
        bundle.addSource(new Fi("src/main/resources/bundles"));
        service = new NewYearService(config, Messenger.of(bundle), clock);
        service.init();
    }

    @AfterEach
    void tearDown() {
        service.stop();
        Weathers.snow.attrs.set(Attribute.light, light);
    }

    private MockPlayer viewer(String name) {
        MockPlayer player = world.addPlayer(name, Team.sharded);
        player.con().hasConnected = true;
        player.con().viewX = 1000f;
        player.con().viewY = 500f;
        player.con().viewWidth = 800f;
        player.con().viewHeight = 400f;
        return player;
    }

    private static List<EffectCallPacket> bursts(MockPlayer player) {
        return player.sentPackets(EffectCallPacket.class);
    }

    @Test
    @DisplayName("snow falls without dimming solar panels, and the game's own snow gets its effect back")
    void snowLeavesTheMatchAlone() {
        assertThat(light).isNegative();

        timer.advance(1f);

        WeatherState snow = Weathers.snow.instance();
        assertThat(snow).isNotNull();
        assertThat(Weathers.snow.attrs.get(Attribute.light)).isZero();

        Groups.clear(); // a world change
        Vars.state.rules.weather.add(new Weather.WeatherEntry(Weathers.snow));
        timer.advance(1f);

        assertThat(Weathers.snow.isActive()).isFalse();
        assertThat(Weathers.snow.attrs.get(Attribute.light)).isEqualTo(light);
    }

    @Test
    @DisplayName("snow is kept alive by the second, and fades out when the feature is disabled")
    void snowFades() {
        timer.advance(1f);
        WeatherState snow = Weathers.snow.instance();
        snow.life(10f);
        timer.advance(1f);
        assertThat(snow.life()).isGreaterThan(WeatherState.fadeTime);

        config.runtime.disabledFeatures.add("new-year");
        timer.advance(1f);
        assertThat(snow.life()).isEqualTo(WeatherState.fadeTime);
    }

    @Test
    @DisplayName("snow that a save brought back does not dim solar panels either, even with the feature off")
    void savedSnow() {
        config.runtime.disabledFeatures.add("new-year");
        WeatherState saved = Weathers.snow.create(0.6f, 3000f);

        timer.advance(1f);

        assertThat(Weathers.snow.attrs.get(Attribute.light)).isZero();
        assertThat(saved.life()).isEqualTo(WeatherState.fadeTime);
    }

    @Test
    @DisplayName("snow that a map's processor started is left alone")
    void processorSnow() {
        WeatherState snow = Weathers.snow.create(1f, WeatherState.fadeTime);

        timer.advance(1f);

        assertThat(Weathers.snow.attrs.get(Attribute.light)).isEqualTo(light);
        assertThat(snow.life()).isEqualTo(WeatherState.fadeTime);
        assertThat(Groups.weather.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("a server that starts a second before midnight does not miss it")
    void startsJustBeforeMidnight() {
        MockPlayer player = viewer("Early");
        when(clock.instant()).thenReturn(EVENING.plusSeconds(1));

        timer.advance(1f);

        assertThat(player.con().messages()).anyMatch(text -> text.contains("UTC+3"));
    }

    @Test
    @DisplayName("turning the feature off stops a show that is already running")
    void disabledDuringShow() {
        MockPlayer player = viewer("Tired");
        Events.fire(new EventType.GameOverEvent(Team.sharded));
        timer.advance(1f);
        int seen = bursts(player).size();
        assertThat(seen).isPositive();

        config.runtime.disabledFeatures.add("new-year");
        timer.advance(10f);

        assertThat(bursts(player)).hasSize(seen);
    }

    @Test
    @DisplayName("when midnight reaches a time zone everybody is told and gets fireworks inside their own view")
    void midnight() {
        MockPlayer player = viewer("Snowman");
        timer.advance(1f);
        assertThat(bursts(player)).isEmpty();

        when(clock.instant()).thenReturn(EVENING.plusSeconds(1));
        timer.advance(1f);
        assertThat(player.con().messages()).anyMatch(text -> text.contains("UTC+3"));
        timer.advance(15f);

        assertThat(bursts(player)).hasSize(16 * 13).allSatisfy(burst -> {
            assertThat(burst.x).isBetween(600f, 1400f);
            assertThat(burst.y).isBetween(300f, 700f);
        });
        assertThat(player.con().messages()).hasSize(1);
    }

    @Test
    @DisplayName("a finished round gets fireworks, but not on a server that turned the feature off")
    void roundEnd() {
        MockPlayer player = viewer("Winner");
        config.runtime.disabledFeatures.add("new-year");
        Events.fire(new EventType.GameOverEvent(Team.sharded));
        timer.advance(10f);
        assertThat(bursts(player)).isEmpty();

        config.runtime.disabledFeatures.clear();
        Events.fire(new EventType.GameOverEvent(Team.sharded));
        timer.advance(10f);
        assertThat(bursts(player)).hasSize(8 * 13);
    }

    @Test
    @DisplayName("when the holidays end the snow fades and nothing else happens")
    void over() {
        timer.advance(1f);
        WeatherState snow = Weathers.snow.instance();
        MockPlayer player = viewer("Late");

        when(clock.instant()).thenReturn(NewYearService.END);
        timer.advance(1f);
        Events.fire(new EventType.GameOverEvent(Team.sharded));
        timer.advance(10f);

        assertThat(snow.life()).isEqualTo(WeatherState.fadeTime);
        assertThat(bursts(player)).isEmpty();
        assertThat(player.con().messages()).isEmpty();
    }

    @Test
    void zones() {
        assertThat(NewYearService.midnightZone(Instant.parse("2026-12-31T09:00:00Z"))).isEmpty();
        assertThat(NewYearService.midnightZone(Instant.parse("2026-12-31T10:00:00Z"))).contains("UTC+14");
        assertThat(NewYearService.midnightZone(Instant.parse("2026-12-31T22:00:00Z"))).contains("UTC+2");
        assertThat(NewYearService.midnightZone(NewYearService.MIDNIGHT_UTC)).contains("UTC");
        assertThat(NewYearService.midnightZone(Instant.parse("2027-01-01T05:00:00Z"))).contains("UTC-5");
        assertThat(NewYearService.midnightZone(Instant.parse("2027-01-01T13:00:00Z"))).isEmpty();
    }
}
