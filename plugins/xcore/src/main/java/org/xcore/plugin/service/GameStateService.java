package org.xcore.plugin.service;

import arc.Core;
import arc.Events;
import arc.util.Log;
import arc.util.Reflect;
import arc.util.Timer;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.Vars;
import mindustry.game.EventType.RulesLoadEvent;
import mindustry.game.Gamemode;
import mindustry.maps.Map;
import mindustry.maps.MapException;
import mindustry.net.Administration;
import mindustry.net.WorldReloader;
import mindustry.server.ServerControl;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.map.SharedWorldReloader;
import org.xcore.plugin.model.enums.Feature;

@Singleton
@RequiredArgsConstructor
public class GameStateService {

    private final TomlXcoreConfig config;

    public void reloadWorld(Runnable loadAction) {
        reloadWorld(loadAction, null);
    }

    public void reloadWorld(Runnable loadAction, Runnable afterLoadAction) {
        if (loadAction == null) return;
        WorldReloader reloader = newReloader();
        try {
            reloader.begin();

            loadAction.run();

            Vars.logic.play();

            if (afterLoadAction != null) {
                afterLoadAction.run();
            }

            reloader.end();
        } catch (MapException e) {
            Log.err("Error loading map @: @", e.map == null ? "unknown" : e.map.name(), e.getMessage());
        } catch (Throwable t) {
            Log.err("Unexpected error during world reload", t);
        }
    }

    /**
     * {@link ServerControl#play(Runnable)} with the world shared between the players: after the usual
     * pause, loads the next map and starts it. {@code ServerControl.cancelPlayTask()} cancels it too.
     */
    public void playNextMap(Runnable loadAction) {
        ServerControl control = ServerControl.instance;
        if (!sharesWorld()) {
            control.play(loadAction);
            return;
        }
        control.inGameOverWait = true;
        control.cancelPlayTask();
        Timer.Task task = Timer.schedule(() -> playNow(control, loadAction), Administration.Config.roundExtraTime.num());
        try {
            Reflect.set(ServerControl.class, control, "lastTask", task);
        } catch (RuntimeException e) {
            // A task that the console's "stop" cannot cancel would start a match on a stopped server.
            Log.err("Cannot schedule the next map; leaving it to the server", e);
            task.cancel();
            control.play(loadAction);
        }
    }

    /** What {@code ServerControl.play} runs after the pause. */
    private void playNow(ServerControl control, Runnable loadAction) {
        try {
            WorldReloader reloader = newReloader();
            reloader.begin();
            loadAction.run();
            Vars.state.rules = Vars.state.map.applyRules(control.lastMode);
            Events.fire(new RulesLoadEvent(Vars.state.rules));
            Vars.logic.play();
            reloader.end();
            control.inGameOverWait = false;
        } catch (MapException e) {
            Log.err("@: @", e.map.plainName(), e.getMessage());
            Vars.net.closeServer();
        }
    }

    private WorldReloader newReloader() {
        return sharesWorld() ? new SharedWorldReloader() : new WorldReloader();
    }

    private boolean sharesWorld() {
        return !config.runtime.disabledFeatures.contains(Feature.SHARED_WORLD.key());
    }

    public void loadMap(Map map) {
        loadMap(map, resolveCurrentGamemode());
    }

    public void loadMap(Map map, Gamemode mode) {
        if (map == null) {
            Log.err("Cannot load null map");
            return;
        }
        Gamemode resolvedMode = mode != null ? mode : resolveCurrentGamemode();
        reloadWorld(() -> Vars.world.loadMap(map, map.applyRules(resolvedMode)));
    }

    private Gamemode resolveCurrentGamemode() {
        String modeName = Core.settings != null ? Core.settings.getString("lastServerMode", "survival") : "survival";
        if (modeName == null || modeName.isBlank()) {
            return Gamemode.survival;
        }
        try {
            return Gamemode.valueOf(modeName.trim().toLowerCase(java.util.Locale.ROOT));
        } catch (Exception ignored) {
            return Gamemode.survival;
        }
    }
}