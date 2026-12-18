package org.xcore.plugin.social.friends;

import com.mongodb.client.ClientSession;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A {@link FriendStore} in a map, with the Mongo store's rules. */
public final class InMemoryFriendStore implements FriendStore {

    private final Map<String, Friendship> byId = new LinkedHashMap<>();

    @Override
    public synchronized Optional<Friendship> find(FriendPair pair, long now) {
        return Optional.ofNullable(byId.get(pair.id())).filter(f -> !f.expired(now));
    }

    @Override
    public synchronized List<Friendship> listFor(String uuid, long now) {
        return byId.values().stream().filter(f -> f.pair().contains(uuid) && !f.expired(now)).toList();
    }

    @Override
    public synchronized boolean insert(Friendship request) {
        Friendship existing = byId.get(request.pair().id());
        if (existing != null && !existing.expired(request.createdAt())) return false;
        byId.put(request.pair().id(), request);
        return true;
    }

    @Override
    public synchronized boolean accept(FriendPair pair, String requestedBy, long now) {
        Friendship existing = byId.get(pair.id());
        if (existing == null || existing.accepted() || existing.expired(now) || !existing.requestedBy().equals(requestedBy)) {
            return false;
        }
        byId.put(pair.id(), new Friendship(pair, Friendship.Status.ACCEPTED, requestedBy, existing.createdAt(), now, 0L));
        return true;
    }

    @Override
    public synchronized boolean deleteRequest(FriendPair pair, String requestedBy) {
        Friendship existing = byId.get(pair.id());
        if (existing == null || existing.accepted() || !existing.requestedBy().equals(requestedBy)) return false;
        byId.remove(pair.id());
        return true;
    }

    @Override
    public synchronized boolean delete(FriendPair pair) {
        return byId.remove(pair.id()) != null;
    }

    @Override
    public synchronized int mergeAccounts(@Nullable ClientSession session, String sourceUuid, String targetUuid) {
        List<Friendship> source = new ArrayList<>(byId.values().stream().filter(f -> f.pair().contains(sourceUuid)).toList());
        List<Friendship> target = byId.values().stream().filter(f -> f.pair().contains(targetUuid)).toList();
        var plan = FriendshipMerge.plan(source, target, sourceUuid, targetUuid, System.currentTimeMillis());
        plan.deletes().forEach(pair -> byId.remove(pair.id()));
        plan.writes().forEach(friendship -> byId.put(friendship.pair().id(), friendship));
        return plan.changes();
    }

    /** Every stored document, for assertions. */
    public synchronized List<Friendship> all() {
        return List.copyOf(byId.values());
    }

    /** Stores a document as it is, for arranging a test. */
    public synchronized void put(Friendship friendship) {
        byId.put(friendship.pair().id(), friendship);
    }
}
