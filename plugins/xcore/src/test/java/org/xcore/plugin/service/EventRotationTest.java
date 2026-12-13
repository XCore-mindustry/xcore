package org.xcore.plugin.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.map.MapRecords;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.session.SessionService;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EventRotationTest {
    private final DeferredStorageExecutor storage = new DeferredStorageExecutor();
    private final ArrayDeque<Runnable> main = new ArrayDeque<>();
    private final EventDataRepository events = mock(EventDataRepository.class);
    private final MapRecords maps = mock(MapRecords.class);
    private final SessionService sessions = mock(SessionService.class);
    private final EventRotation rotation = new EventRotation(events, maps, new Async(storage.executor(), main::add), sessions,
            config("event"));

    private static TomlXcoreConfig config(String server) {
        var config = new TomlXcoreConfig();
        config.server.name = server;
        return config;
    }

    private static EventData event() {
        return EventData.builder().id(new ObjectId()).map(new ObjectId()).name("Arena").build();
    }

    @Test
    void coldReadCannotOverwriteAVoteThatSucceededBeforeDispatch() {
        EventData previous = event();
        when(events.findActive()).thenReturn(Optional.of(previous));
        rotation.refresh();
        assertThat(rotation.loaded()).isFalse();
        assertThat(rotation.activeForRotation()).isNull();
        verifyNoInteractions(events);
        storage.runAll();
        assertThat(rotation.loaded()).isFalse();

        EventData winner = event();
        rotation.activate(winner);
        verify(maps).record(winner.map);
        verify(events, never()).activateEvent(any(), anyLong());
        main.remove().run();
        assertThat(rotation.activeForRotation().id).isEqualTo(winner.id);
        assertThat(rotation.activeForStorage().id).isEqualTo(winner.id);
        storage.runAll();
        verify(events).activateEvent(winner.id, winner.startTime);
    }

    @Test
    void aFailedWriteDoesNotDropOrReorderLaterChanges() {
        var first = event();
        var second = event();
        doThrow(new IllegalStateException("offline")).when(events).activateEvent(eq(first.id), anyLong());
        rotation.activate(first);
        var stopped = rotation.finish();
        rotation.activate(second);
        assertThat(stopped.toCompletableFuture()).isNotDone();
        assertThat(rotation.active().id).isEqualTo(second.id);
        verifyNoInteractions(events);

        storage.runAll();
        assertThat(stopped.toCompletableFuture()).isCompleted();
        var order = inOrder(events);
        order.verify(events).activateEvent(first.id, first.startTime);
        order.verify(events).finishActiveEvent(anyLong());
        order.verify(events).activateEvent(second.id, second.startTime);
    }

    @Test
    void editingDuringARefreshReadsTheNewScheduleBeforePublishing() {
        var old = event();
        var edited = event();
        when(events.findScheduled()).thenReturn(List.of(old), List.of(edited));
        rotation.refresh();
        rotation.scheduleChanged();
        storage.runAll();
        main.remove().run();
        main.remove().run();
        assertThat(rotation.loaded()).isFalse();
        storage.runAll();
        main.remove().run();
        assertThat(rotation.due()).containsExactly(edited);
        verify(maps, never()).record(old.map);
    }

    @Test
    void expirationIsImmediateAndPrefetchIncludesTheFutureSchedule() {
        var expired = event();
        expired.isTemporary = true;
        expired.plannedEndTime = 1;
        var future = event();
        future.plannedStartTime = Long.MAX_VALUE;
        when(events.findActive()).thenReturn(Optional.of(expired));
        when(events.findScheduled()).thenReturn(List.of(future));
        rotation.refresh();
        storage.runAll();
        verifyNoInteractions(maps);
        main.remove().run();
        verify(maps).record(expired.map);
        verify(maps).record(future.map);
        assertThat(rotation.activeForRotation()).isNull();
        assertThat(rotation.activeForRotation()).isNull();
        assertThat(rotation.due()).isEmpty();
        verify(events, never()).finishActiveEvent(anyLong());
        storage.runAll();
        verify(events).finishActiveEvent(anyLong());
    }

    @Test
    void otherServersKeepReadingTheStoreAfterAnEdit() {
        var survival = new EventRotation(events, maps, new Async(storage.executor(), main::add), sessions, config("survival"));
        survival.scheduleChanged();
        main.remove().run();
        storage.runAll();

        var started = event();
        when(events.findActive()).thenReturn(Optional.of(started));
        assertThat(survival.activeForStorage()).isSameAs(started);

        var launched = event();
        survival.activate(launched);
        assertThat(survival.activeForStorage().id).isEqualTo(launched.id);
        storage.runAll();
        while (!main.isEmpty()) main.remove().run();
        assertThat(survival.activeForStorage()).isSameAs(started);
    }
}
