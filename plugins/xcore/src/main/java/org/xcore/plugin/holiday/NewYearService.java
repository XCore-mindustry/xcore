package org.xcore.plugin.holiday;

import arc.graphics.Color;
import arc.math.Mathf;
import com.ospx.flubundle.mindustry.Messenger;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.content.Fx;
import mindustry.content.Weathers;
import mindustry.game.EventType;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.gen.WeatherState;
import mindustry.world.meta.Attribute;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.plugin.startup.ShutdownOrder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.state;

/**
 * New Year 2027: snow, a greeting, and fireworks after each round and each time midnight reaches
 * another time zone. Temporary: it goes quiet at {@link #END}, after which this package, its tests,
 * {@link Feature#NEW_YEAR} and the {@code new-year-*} bundle keys can be deleted.
 *
 * <p>Nothing here may touch the match. Fireworks are effects placed by each player's own camera and
 * sent to that player only, so they show nobody where another player is.
 */
@Singleton
@RequiredArgsConstructor
public class NewYearService {
    static final Instant MIDNIGHT_UTC = Instant.parse("2027-01-01T00:00:00Z");
    static final Instant END = Instant.parse("2027-01-08T00:00:00Z");

    private static final float SNOW_INTENSITY = 0.6f;
    /** Renewed every second, so the snow ends by itself if the plugin stops or the world is saved. */
    private static final float SNOW_LIFE_TICKS = 60f * 60f;
    private static final int ROUND_VOLLEYS = 8;
    private static final int MIDNIGHT_VOLLEYS = 16;
    private static final float VOLLEY_SECONDS = 0.7f;
    private static final int SPRAYS = 12;
    private static final Color[] COLORS = {
            Color.valueOf("ff4040"), Color.valueOf("ffb52e"), Color.valueOf("3fe05a"),
            Color.valueOf("35b5ff"), Color.valueOf("c45cff")
    };

    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final ScheduledTasks tasks = new ScheduledTasks(NewYearService.class);
    private final TomlXcoreConfig config;
    private final Messenger messenger;
    private final Clock clock;

    private Instant lastHour;
    private WeatherState snow;
    private float snowLight;

    @PostConstruct
    public void init() {
        if (!clock.instant().isBefore(END)) return;
        subscriptions.on(EventType.PlayerJoin.class, event -> greet(event.player));
        subscriptions.on(EventType.GameOverEvent.class, event -> {
            if (active()) fireworks(ROUND_VOLLEYS);
        });
        lastHour = currentHour();
        tasks.every(1f, 1f, this::tick);
    }

    void tick() {
        updateSnow();
        Instant hour = currentHour();
        boolean turned = !hour.equals(lastHour);
        lastHour = hour;
        if (turned && active()) midnightZone(hour).ifPresent(this::celebrateMidnight);
    }

    private Instant currentHour() {
        return clock.instant().truncatedTo(ChronoUnit.HOURS);
    }

    /** The time zone where 2027 begins at {@code hour}, such as {@code UTC+2}. */
    static Optional<String> midnightZone(Instant hour) {
        long offset = Duration.between(hour, MIDNIGHT_UTC).toHours();
        if (offset > 14 || offset < -12) return Optional.empty();
        return Optional.of(offset == 0 ? "UTC" : "UTC" + (offset > 0 ? "+" : "") + offset);
    }

    private boolean active() {
        return clock.instant().isBefore(END) && !config.runtime.disabledFeatures.contains(Feature.NEW_YEAR.key());
    }

    private void greet(Player player) {
        if (active()) messenger.to(player).send("new-year-greeting");
    }

    private void celebrateMidnight(String zone) {
        messenger.all().send("new-year-midnight", args("zone", zone));
        fireworks(MIDNIGHT_VOLLEYS);
    }

    private void updateSnow() {
        if (snow != null && !snow.isAdded()) forgetSnow(); // the world was changed
        if (snow == null) {
            // A save made during the holidays brings our snow back with up to a minute to live. Snow
            // from a map's processor is not ours: the processor renews it for fadeTime at a time.
            WeatherState saved = Weathers.snow.instance();
            if (saved != null && state.rules.weather.isEmpty()
                    && saved.life() > WeatherState.fadeTime && saved.life() <= SNOW_LIFE_TICKS) own(saved);
        }
        if (!active()) {
            if (snow != null) snow.life(Math.min(snow.life(), WeatherState.fadeTime));
            return;
        }
        if (snow != null) {
            snow.life(SNOW_LIFE_TICKS);
        } else if (state.isGame() && state.rules.weather.isEmpty() && Groups.weather.isEmpty()) {
            own(Weathers.snow.create(SNOW_INTENSITY, SNOW_LIFE_TICKS));
        }
    }

    /**
     * Snow dims solar panels by 15%. Only the server's value counts, and a map with weather of its
     * own never gets this snow, so no map loses an effect its author wanted.
     */
    private void own(WeatherState weather) {
        snowLight = Weathers.snow.attrs.get(Attribute.light);
        Weathers.snow.attrs.set(Attribute.light, 0f);
        snow = weather;
    }

    private void forgetSnow() {
        Weathers.snow.attrs.set(Attribute.light, snowLight);
        snow = null;
    }

    private void fireworks(int volleys) {
        for (int i = 0; i < volleys; i++) {
            tasks.after(i * VOLLEY_SECONDS, () -> {
                if (active()) Groups.player.each(NewYearService::burst);
            });
        }
    }

    /** One firework away from the middle of the player's screen, where their own unit is. */
    private static void burst(Player player) {
        var con = player.con;
        if (con == null || !con.hasConnected || con.viewWidth <= 0f || con.viewHeight <= 0f) return;
        float x = con.viewX + Mathf.sign(Mathf.randomBoolean()) * con.viewWidth * Mathf.random(0.2f, 0.42f);
        float y = con.viewY + Mathf.sign(Mathf.randomBoolean()) * con.viewHeight * Mathf.random(0.2f, 0.42f);
        int color = Mathf.random(COLORS.length - 1);
        // Sparks only: an effect with a ring looks like a blast that is part of the fight.
        for (int i = 0; i < SPRAYS; i++) {
            Call.effect(con, Fx.colorSparkBig, x, y, i * 360f / SPRAYS, COLORS[color]);
        }
        Call.effect(con, Fx.circleColorSpark, x, y, 0f, COLORS[(color + 1) % COLORS.length]);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        subscriptions.close();
        tasks.close();
    }
}
