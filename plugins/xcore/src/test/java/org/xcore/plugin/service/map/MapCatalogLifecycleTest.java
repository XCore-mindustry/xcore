package org.xcore.plugin.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.service.map.MapCatalogServiceFixture;
import org.xcore.plugin.service.map.MapIdentityCatalog;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class MapCatalogLifecycleTest {
    private mindustry.core.GameState originalState;
    private Object originalMaps;

    @BeforeEach
    void setUp() throws Exception {
        var mapsField = mindustry.Vars.class.getField("maps");
        originalMaps = mapsField.get(null);
        var maps = org.mockito.Mockito.mock(mindustry.maps.Maps.class);
        var map = new mindustry.maps.Map(new arc.files.Fi("arena.msav"), 10, 20,
                arc.struct.StringMap.of("name", "Arena", "author", "Author"), true);
        org.mockito.Mockito.when(maps.customMaps()).thenReturn(arc.struct.Seq.with(map));
        mapsField.set(null, maps);
    }

    @AfterEach
    void tearDown() throws Exception {
        arc.Events.clear();
        var mapsField = mindustry.Vars.class.getField("maps");
        mapsField.set(null, originalMaps);
    }

    @Test
    void serverLoadAndMapReloadCaptureMetadataOnMainThread() {
        var captured = new java.util.ArrayDeque<List<MapIdentityCatalog.Source>>();
        var catalog = org.mockito.Mockito.mock(MapIdentityCatalog.class);
        org.mockito.Mockito.when(catalog.snapshot()).thenReturn(new MapIdentityCatalog.Snapshot(0, List.of(), java.util.Map.of()));
        org.mockito.Mockito.doAnswer(call -> {
            captured.add(call.getArgument(0));
            return java.util.concurrent.CompletableFuture.completedFuture(true);
        }).when(catalog).rebuild(any());
        var fixture = new MapCatalogServiceFixture();
        fixture.catalog = catalog;
        var service = fixture.build();

        service.rebuildIdentityCatalogAsync();

        assertThat(captured).hasSize(1);
        var sources = captured.getFirst();
        assertThat(sources).hasSize(1);
        assertThat(sources.getFirst().fileName()).isEqualTo("arena.msav");
        assertThat(sources.getFirst().name()).isEqualTo("Arena");
        assertThat(sources.getFirst().open()).isNotNull();
    }

    @Test
    void mapsWithNullFileAreSafelySkippedWithoutCrashingRebuild() throws Exception {
        var maps = org.mockito.Mockito.mock(mindustry.maps.Maps.class);
        var proceduralMap = new mindustry.maps.Map(null, 10, 20,
                arc.struct.StringMap.of("name", "Procedural", "author", "Engine"), false);
        org.mockito.Mockito.when(maps.customMaps()).thenReturn(arc.struct.Seq.with(proceduralMap));
        mindustry.Vars.class.getField("maps").set(null, maps);

        var catalog = org.mockito.Mockito.mock(MapIdentityCatalog.class);
        org.mockito.Mockito.when(catalog.snapshot()).thenReturn(new MapIdentityCatalog.Snapshot(0, List.of(), java.util.Map.of()));
        org.mockito.Mockito.when(catalog.rebuild(any())).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(true));

        var fixture = new MapCatalogServiceFixture();
        fixture.catalog = catalog;
        var service = fixture.build();

        // Should not throw NullPointerException on proceduralMap.file::read
        service.rebuildIdentityCatalogAsync();
    }

    @Test
    void postConstructRegistersCatalogTriggers() {
        arc.Events.clear();
        var captured = new java.util.ArrayDeque<List<MapIdentityCatalog.Source>>();
        var catalog = org.mockito.Mockito.mock(MapIdentityCatalog.class);
        org.mockito.Mockito.when(catalog.snapshot()).thenReturn(new MapIdentityCatalog.Snapshot(0, List.of(), java.util.Map.of()));
        org.mockito.Mockito.doAnswer(call -> {
            captured.add(call.getArgument(0));
            return java.util.concurrent.CompletableFuture.completedFuture(true);
        }).when(catalog).rebuild(any());

        var fixture = new MapCatalogServiceFixture();
        fixture.catalog = catalog;
        var service = fixture.build();
        service.registerCatalogTriggers();

        arc.Events.fire(new mindustry.game.EventType.ServerLoadEvent());

        assertThat(captured).hasSize(1);
    }
}
