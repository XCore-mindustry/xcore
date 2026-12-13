package org.xcore.plugin.map;

import arc.Core;
import arc.Events;
import arc.Settings;
import arc.files.Fi;
import arc.struct.StringMap;
import mindustry.Vars;
import mindustry.game.EventType.PlayEvent;
import mindustry.game.Gamemode;
import mindustry.maps.Map;
import mindustry.maps.Maps;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.service.EventRotation;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.session.SessionService;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@WithHeadlessWorld
class SmartMapSelectorHistoryTest {
    private final Maps previousMaps = Vars.maps;

    @AfterEach
    void restore() {
        Vars.maps = previousMaps;
    }

    private static Map map(String path) {
        return new Map(new Fi(path), 50, 50, new StringMap(), true);
    }

    private static Settings settingsIn(Path dir) {
        // Arc copies a backup on its own thread, which would still write while the temp dir is deleted.
        var settings = new Settings() {
            {
                executor = mock(ExecutorService.class);
            }
        };
        settings.setDataDirectory(new Fi(dir.toFile()));
        settings.load();
        return settings;
    }

    private static SmartMapSelector selector() {
        var maps = mock(MapDataRepository.class);
        when(maps.findAll()).thenReturn(List.of());
        return new SmartMapSelector(new TomlXcoreConfig(), mock(EventRotation.class),
                new MapRecords(maps, new Async(InlineStorageExecutor.create(), Runnable::run)));
    }

    @Test
    void choosingTheNextMapReadsTheRecordsLoadedAtRoundStartNotStorage(@TempDir Path dir) {
        Map a = map("a.msav"), b = map("b.msav");
        Vars.maps = new Maps();
        Vars.maps.all().addAll(a, b);
        Core.settings = settingsIn(dir);
        var records = mock(MapDataRepository.class);
        when(records.findAll()).thenReturn(List.of());
        var selector = new SmartMapSelector(new TomlXcoreConfig(), mock(EventRotation.class),
                new MapRecords(records, new Async(InlineStorageExecutor.create(), Runnable::run)));

        selector.start();
        Vars.state.map = a;
        Events.fire(new PlayEvent());
        verify(records, times(2)).findAll();

        assertThat(selector.next(Gamemode.survival, a)).isSameAs(b);
        verify(records, times(2)).findAll();
        selector.stop();
    }

    @Test
    void playedMapsAreSavedToDiskAndAvoidedAfterARestart(@TempDir Path dir) {
        Map a = map("a/maze.msav"), b = map("b/maze.msav"), c = map("c.msav");
        Vars.maps = new Maps();
        Vars.maps.all().addAll(a, b, c);
        Core.settings = settingsIn(dir);

        var beforeRestart = selector();
        beforeRestart.start();
        Vars.state.map = a;
        Events.fire(new PlayEvent());
        Vars.state.map = b;
        Events.fire(new PlayEvent());
        Events.fire(new PlayEvent()); // the same map again is not a second entry
        beforeRestart.stop();

        assertThat(settingsIn(dir).getString("xcore-recent-maps")).isEqualTo("a/maze.msav\nb/maze.msav");

        Core.settings = settingsIn(dir);
        assertThat(selector().next(Gamemode.survival, null))
                .as("both maps sharing a file name are remembered apart, and the one running at the restart is skipped")
                .isSameAs(c);
    }

    @Test
    void anEventMapCreatedAfterTheRoundStartIsReadFromStorage() {
        var maps = mock(MapDataRepository.class);
        when(maps.findAll()).thenReturn(List.of());
        var id = new ObjectId();
        var created = new MapData();
        created.id = id;
        when(maps.findById(id)).thenReturn(created);
        var storage = new DeferredStorageExecutor();
        var records = new MapRecords(maps, new Async(storage.executor(), Runnable::run));
        records.refresh();
        storage.runAll();
        assertThat(records.record(id)).isNull();
        assertThat(records.record(id)).isNull();
        verify(maps, never()).findById(id);
        storage.runAll();
        assertThat(records.record(id)).isSameAs(created);
        verify(maps).findById(id);
    }

    @Test
    void coldRotationFallsBackThenPrefetchesAndActivatesANewScheduledMap(@TempDir Path dir) {
        var fallback = map("fallback.msav");
        Vars.maps = new Maps();
        Vars.maps.all().add(fallback);
        Core.settings = settingsIn(dir);
        var config = new TomlXcoreConfig();
        config.server.name = "event";
        var storage = new DeferredStorageExecutor();
        var async = new Async(storage.executor(), Runnable::run);
        var events = mock(EventDataRepository.class);
        var maps = mock(MapDataRepository.class);
        var records = new MapRecords(maps, async);
        var rotation = new EventRotation(events, records, async, mock(SessionService.class), config);
        var selector = new SmartMapSelector(config, rotation, records);
        var service = new MapService(rotation, records, config);
        selector.start();
        try {
            assertThat(selector.next(Gamemode.survival, null)).isSameAs(fallback);
            assertThat(service.isAllowedEventMap(fallback)).isFalse();
            verifyNoInteractions(events, maps);
            storage.runAll();
            assertThat(service.isAllowedEventMap(fallback)).isTrue();

            var installed = new Map(new Fi("event.msav"), 50, 50,
                    StringMap.of("name", "Race", "author", "Author"), true);
            Vars.maps.all().add(installed);
            var record = new MapData("Race", "event.msav", "Author", "survival");
            record.id = new ObjectId();
            var next = EventData.builder().id(new ObjectId()).map(record.id).plannedStartTime(2).build();
            // An earlier event whose map is gone does not hold up the ones after it.
            var lost = EventData.builder().id(new ObjectId()).map(new ObjectId()).plannedStartTime(1).build();
            when(events.findScheduled()).thenReturn(java.util.List.of(lost, next));
            when(maps.findById(record.id)).thenReturn(record);
            rotation.refresh();
            storage.runAll();

            assertThat(selector.next(Gamemode.survival, fallback)).isSameAs(installed);
            assertThat(service.isAllowedEventMap(fallback)).isFalse();
            assertThat(service.isAllowedEventMap(installed)).isTrue();
            verify(events, never()).activateEvent(any(), anyLong());
            storage.runAll();
            verify(events).activateEvent(next.id, next.startTime);
            verify(maps).findById(record.id);
        } finally {
            selector.stop();
        }
    }
}
