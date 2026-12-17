package org.xcore.plugin.social.friends;

/**
 * One document of the {@code friendships} collection: a request, or a friendship once the
 * other player accepted it.
 *
 * @param requestedBy who sent the request
 * @param createdAt   when the request was sent, epoch milliseconds
 * @param acceptedAt  when it was accepted; 0 while pending
 * @param expiresAt   when a pending request lapses; 0 once accepted
 */
public record Friendship(FriendPair pair, Status status, String requestedBy, long createdAt, long acceptedAt,
                         long expiresAt) {

    public enum Status {
        PENDING("pending"),
        ACCEPTED("accepted");

        private final String id;

        Status(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static Status parse(String id) {
            return "accepted".equals(id) ? ACCEPTED : PENDING;
        }
    }

    public static Friendship request(String from, String to, long now, long expiresAt) {
        return new Friendship(FriendPair.of(from, to), Status.PENDING, from, now, 0L, expiresAt);
    }

    public boolean accepted() {
        return status == Status.ACCEPTED;
    }

    /** A request {@code uuid} received and has not answered. */
    public boolean incomingFor(String uuid) {
        return status == Status.PENDING && !requestedBy.equals(uuid);
    }

    /** A request {@code uuid} sent and the other player has not answered. */
    public boolean outgoingFor(String uuid) {
        return status == Status.PENDING && requestedBy.equals(uuid);
    }

    /** Whether a pending request has lapsed. The collection's TTL index removes it within a minute. */
    public boolean expired(long now) {
        return status == Status.PENDING && expiresAt > 0 && expiresAt <= now;
    }

    public String other(String uuid) {
        return pair.other(uuid);
    }
}
