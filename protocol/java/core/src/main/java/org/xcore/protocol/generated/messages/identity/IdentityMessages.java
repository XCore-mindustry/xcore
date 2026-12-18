package org.xcore.protocol.generated.messages.identity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;

public final class IdentityMessages {
    private IdentityMessages() {
        throw new AssertionError("No org.xcore.protocol.generated.messages.identity.IdentityMessages instances");
    }

    public record PlayerActiveBadgeChangedCommandV1(
            String playerUuid,
            String activeBadge,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.active-badge.changed.command";
    public static final int MESSAGE_VERSION = 1;

        public PlayerActiveBadgeChangedCommandV1 {
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            Objects.requireNonNull(activeBadge, "activeBadge must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerUuid", playerUuid);
            payload.put("activeBadge", activeBadge);
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerBadgeInventoryChangedCommandV1(
            String playerUuid,
            String activeBadge,
            List<String> unlockedBadges,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.badge-inventory.changed.command";
    public static final int MESSAGE_VERSION = 1;

        public PlayerBadgeInventoryChangedCommandV1 {
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            Objects.requireNonNull(activeBadge, "activeBadge must not be null");
            unlockedBadges = Objects.requireNonNull(unlockedBadges, "unlockedBadges must not be null");
            unlockedBadges = List.copyOf(unlockedBadges);
            for (String item : unlockedBadges) {
                Objects.requireNonNull(item, "unlockedBadges[] must not be null");
            }
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerUuid", playerUuid);
            payload.put("activeBadge", activeBadge);
            payload.put("unlockedBadges", List.copyOf(unlockedBadges));
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerBadgeSymbolColorModeChangedCommandV1(
            String playerUuid,
            String badgeSymbolColorMode,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.badge-symbol-color-mode.changed.command";
    public static final int MESSAGE_VERSION = 1;

        public PlayerBadgeSymbolColorModeChangedCommandV1 {
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            Objects.requireNonNull(badgeSymbolColorMode, "badgeSymbolColorMode must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerUuid", playerUuid);
            payload.put("badgeSymbolColorMode", badgeSymbolColorMode);
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerCustomNicknameChangedCommandV1(
            String playerUuid,
            String customNickname,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.custom-nickname.changed.command";
    public static final int MESSAGE_VERSION = 1;

        public PlayerCustomNicknameChangedCommandV1 {
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            Objects.requireNonNull(customNickname, "customNickname must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerUuid", playerUuid);
            payload.put("customNickname", customNickname);
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerFriendInviteV1(
            String fromUuid,
            int fromPid,
            String fromName,
            String toUuid,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.friend-invite";
    public static final int MESSAGE_VERSION = 1;

        public PlayerFriendInviteV1 {
            Objects.requireNonNull(fromUuid, "fromUuid must not be null");
            if (fromUuid.length() < 1) {
                throw new IllegalArgumentException("fromUuid must be at least 1 characters");
            }
            if (fromPid < 1) {
                throw new IllegalArgumentException("fromPid must be >= 1");
            }
            Objects.requireNonNull(fromName, "fromName must not be null");
            if (fromName.length() < 1) {
                throw new IllegalArgumentException("fromName must be at least 1 characters");
            }
            Objects.requireNonNull(toUuid, "toUuid must not be null");
            if (toUuid.length() < 1) {
                throw new IllegalArgumentException("toUuid must be at least 1 characters");
            }
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("fromUuid", fromUuid);
            payload.put("fromPid", fromPid);
            payload.put("fromName", fromName);
            payload.put("toUuid", toUuid);
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerFriendshipChangedV1(
            String actorUuid,
            int actorPid,
            String actorName,
            String targetUuid,
            PlayerFriendshipChangedV1Change change,
            String server
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.friendship.changed";
    public static final int MESSAGE_VERSION = 1;

        public PlayerFriendshipChangedV1 {
            Objects.requireNonNull(actorUuid, "actorUuid must not be null");
            if (actorUuid.length() < 1) {
                throw new IllegalArgumentException("actorUuid must be at least 1 characters");
            }
            if (actorPid < 1) {
                throw new IllegalArgumentException("actorPid must be >= 1");
            }
            Objects.requireNonNull(actorName, "actorName must not be null");
            if (actorName.length() < 1) {
                throw new IllegalArgumentException("actorName must be at least 1 characters");
            }
            Objects.requireNonNull(targetUuid, "targetUuid must not be null");
            if (targetUuid.length() < 1) {
                throw new IllegalArgumentException("targetUuid must be at least 1 characters");
            }
            Objects.requireNonNull(change, "change must not be null");
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("actorUuid", actorUuid);
            payload.put("actorPid", actorPid);
            payload.put("actorName", actorName);
            payload.put("targetUuid", targetUuid);
            if (change != null) {
                payload.put("change", change.toString());
            }
            payload.put("server", server);
            return payload;
        }
    }

    public record PlayerJoinLeaveV1(
            String playerName,
            String server,
            boolean joined
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.join-leave";
    public static final int MESSAGE_VERSION = 1;

        public PlayerJoinLeaveV1 {
            Objects.requireNonNull(playerName, "playerName must not be null");
            if (playerName.length() < 1) {
                throw new IllegalArgumentException("playerName must be at least 1 characters");
            }
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerName", playerName);
            payload.put("server", server);
            payload.put("joined", joined);
            return payload;
        }
    }

    public record PlayerPresenceChangedV1(
            String playerUuid,
            int playerPid,
            String playerName,
            String server,
            PlayerPresenceChangedV1State state,
            String previousServer,
            boolean showServer
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "player.presence.changed";
    public static final int MESSAGE_VERSION = 1;

        public PlayerPresenceChangedV1 {
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            if (playerPid < 1) {
                throw new IllegalArgumentException("playerPid must be >= 1");
            }
            Objects.requireNonNull(playerName, "playerName must not be null");
            if (playerName.length() < 1) {
                throw new IllegalArgumentException("playerName must be at least 1 characters");
            }
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(state, "state must not be null");
            if (previousServer != null) {
                Objects.requireNonNull(previousServer, "previousServer must not be null");
                if (previousServer.length() < 1) {
                    throw new IllegalArgumentException("previousServer must be at least 1 characters");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("playerUuid", playerUuid);
            payload.put("playerPid", playerPid);
            payload.put("playerName", playerName);
            payload.put("server", server);
            if (state != null) {
                payload.put("state", state.toString());
            }
            if (previousServer != null) {
                payload.put("previousServer", previousServer);
            }
            payload.put("showServer", showServer);
            return payload;
        }
    }
}
