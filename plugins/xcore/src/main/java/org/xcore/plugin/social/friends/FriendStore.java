package org.xcore.plugin.social.friends;

import com.mongodb.client.ClientSession;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The {@code friendships} collection, one document per pair. Every call blocks: run it on the
 * storage executor. Lapsed requests are never returned.
 */
public interface FriendStore {

    Optional<Friendship> find(FriendPair pair, long now);

    /** Every friendship and live request {@code uuid} is part of. */
    List<Friendship> listFor(String uuid, long now);

    /** Stores a new request; {@code false} when the pair already has a document. */
    boolean insert(Friendship request);

    /** Turns the pair's request from {@code requestedBy} into a friendship. */
    boolean accept(FriendPair pair, String requestedBy, long now);

    /** Deletes the pair's request from {@code requestedBy}, if it is still pending. */
    boolean deleteRequest(FriendPair pair, String requestedBy);

    /** Deletes whatever the pair has, request or friendship. */
    boolean delete(FriendPair pair);

    /**
     * Moves the source account's friendships to the target, as
     * {@code protocol/storage/merges/README.md} defines it. Returns how many documents changed.
     */
    int mergeAccounts(@Nullable ClientSession session, String sourceUuid, String targetUuid);
}
