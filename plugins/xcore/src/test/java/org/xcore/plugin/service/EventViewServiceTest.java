package org.xcore.plugin.service;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.EventDataRepository.Listing;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.PlayerData;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EventViewServiceTest {

    private final EventRotation rotation = mock(EventRotation.class);
    private EventDataRepository eventDataRepository;
    private MapDataRepository mapDataRepository;
    private PlayerDataRepository playerDataRepository;
    private EventViewService eventViewService;

    @BeforeEach
    void setUp() {
        eventDataRepository = mock(EventDataRepository.class);
        mapDataRepository = mock(MapDataRepository.class);
        playerDataRepository = mock(PlayerDataRepository.class);
        eventViewService = new EventViewService(eventDataRepository, mapDataRepository, playerDataRepository, rotation);
    }

    @Test
    @DisplayName("activeEvent returns active event or null")
    void activeEvent_returnsActiveOrNull() {
        EventData active = new EventData();
        when(rotation.activeForStorage()).thenReturn(active, (EventData) null);

        assertThat(eventViewService.activeEvent()).isEqualTo(active);
        assertThat(eventViewService.activeEvent()).isNull();
    }

    @Test
    @DisplayName("details resolves map and author")
    void details_resolvesMapAndAuthor() {
        ObjectId mapId = new ObjectId();
        ObjectId authorId = new ObjectId();
        EventData event = new EventData();
        event.id = new ObjectId();
        event.map = mapId;
        event.author = authorId;
        MapData map = new MapData();
        PlayerData author = new PlayerData("author-uuid", true);
        when(eventDataRepository.findByIdAsync(event.id)).thenReturn(completedFuture(event));
        when(mapDataRepository.findByIdAsync(mapId)).thenReturn(completedFuture(map));
        when(playerDataRepository.findByIdAsync(authorId)).thenReturn(completedFuture(author));

        EventViewService.EventDetails details = eventViewService.details(event.id).toCompletableFuture().join();

        assertThat(details.event()).isEqualTo(event);
        assertThat(details.map()).isEqualTo(map);
        assertThat(details.author()).isEqualTo(author);
    }

    @Test
    @DisplayName("details composes pending event, map and author reads without blocking")
    void details_waitsForAllReads() {
        EventData event = new EventData();
        event.id = new ObjectId();
        event.map = new ObjectId();
        event.author = new ObjectId();
        MapData map = new MapData();
        PlayerData author = new PlayerData("author", true);
        CompletableFuture<EventData> eventRead = new CompletableFuture<>();
        CompletableFuture<MapData> mapRead = new CompletableFuture<>();
        CompletableFuture<PlayerData> authorRead = new CompletableFuture<>();
        when(eventDataRepository.findByIdAsync(event.id)).thenReturn(eventRead);
        when(mapDataRepository.findByIdAsync(event.map)).thenReturn(mapRead);
        when(playerDataRepository.findByIdAsync(event.author)).thenReturn(authorRead);

        var details = eventViewService.details(event.id).toCompletableFuture();
        assertThat(details).isNotDone();
        verifyNoInteractions(mapDataRepository, playerDataRepository);
        eventRead.complete(event);
        verify(mapDataRepository).findByIdAsync(event.map);
        verify(playerDataRepository).findByIdAsync(event.author);
        mapRead.complete(map);
        assertThat(details).isNotDone();
        authorRead.complete(author);

        assertThat(details.join()).isEqualTo(new EventViewService.EventDetails(event, map, author));
        verify(eventDataRepository, never()).findById(any(ObjectId.class));
        verify(mapDataRepository, never()).findById(any(ObjectId.class));
        verify(playerDataRepository, never()).findById(any(ObjectId.class));
    }

    @Test
    @DisplayName("an absent event skips references and a failed reference fails the detail read")
    void details_missingEventAndFailedReference() {
        ObjectId id = new ObjectId();
        when(eventDataRepository.findByIdAsync(id)).thenReturn(completedFuture(null));
        assertThat(eventViewService.details(id).toCompletableFuture().join())
                .isEqualTo(new EventViewService.EventDetails(null, null, null));
        verifyNoInteractions(mapDataRepository, playerDataRepository);

        EventData event = new EventData();
        event.id = id;
        event.map = new ObjectId();
        event.author = new ObjectId();
        IllegalStateException failure = new IllegalStateException("map read failed");
        when(eventDataRepository.findByIdAsync(id)).thenReturn(completedFuture(event));
        when(mapDataRepository.findByIdAsync(event.map)).thenReturn(CompletableFuture.failedFuture(failure));
        when(playerDataRepository.findByIdAsync(event.author)).thenReturn(completedFuture(null));

        assertThat(eventViewService.details(id).toCompletableFuture())
                .hasFailedWithThrowableThat().isSameAs(failure);
    }

    @Test
    @DisplayName("failure to start an event read reaches the asynchronous error handler")
    void details_startupFailureIsAsync() {
        ObjectId id = new ObjectId();
        IllegalStateException failure = new IllegalStateException("client is closed");
        when(eventDataRepository.findByIdAsync(id)).thenThrow(failure);

        assertThat(eventViewService.details(id).toCompletableFuture())
                .hasFailedWithThrowableThat().isSameAs(failure);
        verifyNoInteractions(mapDataRepository, playerDataRepository);
    }

    @Test
    @DisplayName("details tolerates a missing event and missing references")
    void details_toleratesNulls() {
        EventData event = new EventData();
        event.id = new ObjectId();
        ObjectId gone = new ObjectId();
        when(eventDataRepository.findByIdAsync(gone)).thenReturn(completedFuture(null));
        when(eventDataRepository.findByIdAsync(event.id)).thenReturn(completedFuture(event));
        when(mapDataRepository.findByIdAsync(null)).thenReturn(completedFuture(null));
        when(playerDataRepository.findByIdAsync(null)).thenReturn(completedFuture(null));

        assertThat(eventViewService.details(gone).toCompletableFuture().join().event()).isNull();
        EventViewService.EventDetails details = eventViewService.details(event.id).toCompletableFuture().join();
        assertThat(details.event()).isEqualTo(event);
        assertThat(details.map()).isNull();
        assertThat(details.author()).isNull();
    }

    @Test
    @DisplayName("page clamps requested page and loads repository slice")
    void page_clampsAndLoadsSlice() {
        ObjectId author = new ObjectId();
        EventData event = new EventData();
        when(eventDataRepository.count(Listing.MINE, author)).thenReturn(25L);
        when(eventDataRepository.findPage(Listing.MINE, author, 20, 10)).thenReturn(List.of(event));

        EventViewService.EventPage page = eventViewService.page(5, 10, Listing.MINE, author);

        assertThat(page.events()).containsExactly(event);
        assertThat(page.total()).isEqualTo(25);
        assertThat(page.page()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasPrevious()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    @DisplayName("empty page returns page one and skips slice query")
    void page_emptySkipsFindPage() {
        when(eventDataRepository.count(Listing.UPCOMING, null)).thenReturn(0L);

        EventViewService.EventPage page = eventViewService.page(1, 10, Listing.UPCOMING, null);

        assertThat(page.events()).isEmpty();
        assertThat(page.total()).isZero();
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.totalPages()).isZero();
        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasPrevious()).isFalse();
        assertThat(page.hasNext()).isFalse();
        verify(eventDataRepository, never()).findPage(any(), any(), anyInt(), anyInt());
    }
}
