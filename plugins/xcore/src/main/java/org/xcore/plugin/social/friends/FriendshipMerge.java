package org.xcore.plugin.social.friends;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What an account merge does to the {@code friendships} collection, decided once for every
 * store. The source's documents all go; each one that is not with the target moves to the target
 * unless the target already has a document with that player. A friendship then wins over a
 * request, and otherwise the target's own document stays.
 */
public final class FriendshipMerge {

    public record Plan(List<FriendPair> deletes, List<Friendship> writes) {
        public int changes() {
            return deletes.size() + writes.size();
        }
    }

    private FriendshipMerge() {
    }

    public static Plan plan(List<Friendship> sourceDocuments, List<Friendship> targetDocuments,
                            String sourceUuid, String targetUuid, long now) {
        Map<String, Friendship> targetByOther = new HashMap<>();
        for (Friendship friendship : targetDocuments) {
            if (!friendship.expired(now)) targetByOther.put(friendship.other(targetUuid), friendship);
        }

        List<FriendPair> deletes = new ArrayList<>();
        List<Friendship> writes = new ArrayList<>();
        for (Friendship friendship : sourceDocuments) {
            deletes.add(friendship.pair());
            String other = friendship.other(sourceUuid);
            if (other.equals(targetUuid) || friendship.expired(now)) continue;

            Friendship moved = new Friendship(FriendPair.of(targetUuid, other), friendship.status(),
                    friendship.requestedBy().equals(sourceUuid) ? targetUuid : friendship.requestedBy(),
                    friendship.createdAt(), friendship.acceptedAt(), friendship.expiresAt());
            Friendship existing = targetByOther.get(other);
            if (existing == null || !existing.accepted() && moved.accepted()) {
                writes.add(moved);
                targetByOther.put(other, moved);
            }
        }
        return new Plan(deletes, writes);
    }
}
