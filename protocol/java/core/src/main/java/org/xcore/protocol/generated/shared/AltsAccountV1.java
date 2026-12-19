package org.xcore.protocol.generated.shared;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;

public record AltsAccountV1(
        Integer playerPid,
        String playerName,
        Integer mergedIntoPid,
        Integer playTimeMinutes,
        List<String> servers,
        long firstSeenAt,
        long lastSeenAt
) implements ProtocolPayload {
    public AltsAccountV1 {
        Objects.requireNonNull(playerName, "playerName must not be null");
        if (playTimeMinutes != null) {
            if (playTimeMinutes < 0) {
                throw new IllegalArgumentException("playTimeMinutes must be >= 0");
            }
        }
        servers = Objects.requireNonNull(servers, "servers must not be null");
        servers = List.copyOf(servers);
        for (String item : servers) {
            Objects.requireNonNull(item, "servers[] must not be null");
        }
        if (firstSeenAt < 0) {
            throw new IllegalArgumentException("firstSeenAt must be >= 0");
        }
        if (lastSeenAt < 0) {
            throw new IllegalArgumentException("lastSeenAt must be >= 0");
        }
    }

    @Override
    public Map<String, Object> toPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (playerPid != null) {
            payload.put("playerPid", playerPid);
        }
        payload.put("playerName", playerName);
        if (mergedIntoPid != null) {
            payload.put("mergedIntoPid", mergedIntoPid);
        }
        if (playTimeMinutes != null) {
            payload.put("playTimeMinutes", playTimeMinutes);
        }
        payload.put("servers", List.copyOf(servers));
        payload.put("firstSeenAt", firstSeenAt);
        payload.put("lastSeenAt", lastSeenAt);
        return payload;
    }
}
