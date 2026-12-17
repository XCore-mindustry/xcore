package org.xcore.plugin.social.friends;

import java.util.Objects;

/**
 * Two players in a fixed order, so a pair has one identity whoever asks first. The order is
 * the strings' natural order; {@link #id()} is the {@code _id} of the pair's document.
 */
public record FriendPair(String low, String high) {

    public FriendPair {
        Objects.requireNonNull(low, "low");
        Objects.requireNonNull(high, "high");
        if (low.compareTo(high) >= 0) {
            throw new IllegalArgumentException("A pair needs two different players in order: " + low + ", " + high);
        }
    }

    public static FriendPair of(String one, String other) {
        return one.compareTo(other) < 0 ? new FriendPair(one, other) : new FriendPair(other, one);
    }

    public String id() {
        return low + "|" + high;
    }

    public boolean contains(String uuid) {
        return low.equals(uuid) || high.equals(uuid);
    }

    /** The player of the pair who is not {@code uuid}. */
    public String other(String uuid) {
        if (low.equals(uuid)) return high;
        if (high.equals(uuid)) return low;
        throw new IllegalArgumentException(uuid + " is not in " + id());
    }
}
