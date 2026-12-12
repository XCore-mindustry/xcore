package org.xcore.plugin.service;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.types.ObjectId;
import org.xcore.plugin.common.CustomGatherers;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.EventDataRepository.Listing;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.PlayerData;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

@Singleton
public class EventViewService {

    private final EventDataRepository eventDataRepository;
    private final MapDataRepository mapDataRepository;
    private final PlayerDataRepository playerDataRepository;
    private final EventRotation rotation;

    @Inject
    public EventViewService(EventDataRepository eventDataRepository,
                            MapDataRepository mapDataRepository,
                            PlayerDataRepository playerDataRepository, EventRotation rotation) {
        this.rotation = rotation;
        this.eventDataRepository = eventDataRepository;
        this.mapDataRepository = mapDataRepository;
        this.playerDataRepository = playerDataRepository;
    }

    /** Called with the catalog query on a storage thread. */
    public EventData activeEvent() {
        return rotation.activeForStorage();
    }

    /** The event with its map and its author; all three {@code null} when there is no such event. */
    public CompletionStage<EventDetails> details(ObjectId id) {
        try {
            return eventDataRepository.findByIdAsync(id).thenCompose(event -> event == null
                    ? CompletableFuture.completedFuture(new EventDetails(null, null, null))
                    : mapDataRepository.findByIdAsync(event.map).thenCombine(
                            playerDataRepository.findByIdAsync(event.author),
                            (map, author) -> new EventDetails(event, map, author)));
        } catch (RuntimeException error) {
            return CompletableFuture.failedFuture(error);
        }
    }

    /** @param author whose events {@link Listing#MINE} lists; ignored by the other listings */
    public EventPage page(int requestedPage, int perPage, Listing listing, ObjectId author) {
        int total = (int) eventDataRepository.count(listing, author);
        var pagination = CustomGatherers.calculatePagination(total, perPage);
        if (total == 0) {
            return new EventPage(List.of(), total, 1, pagination.totalPages());
        }
        int validPage = pagination.clampPage(requestedPage);
        int skip = (validPage - 1) * perPage;
        List<EventData> events = eventDataRepository.findPage(listing, author, skip, perPage);
        return new EventPage(events, total, validPage, pagination.totalPages());
    }

    public record EventDetails(EventData event, MapData map, PlayerData author) {}

    public record EventPage(List<EventData> events, int total, int page, int totalPages) {
        public boolean isEmpty() {
            return total == 0;
        }

        public boolean hasPrevious() {
            return page > 1;
        }

        public boolean hasNext() {
            return page < totalPages;
        }
    }
}
