package org.xcore.protocol.generated.shared;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;

public record AltsLinkV1(
        AltsAccountV1 account,
        AltsLinkV1Strength strength,
        List<String> kinds,
        List<String> deviceServers,
        Integer sharedIps,
        Boolean banned,
        Integer banId,
        Long banExpiresAt,
        Boolean flagged
) implements ProtocolPayload {
    public AltsLinkV1 {
        Objects.requireNonNull(account, "account must not be null");
        Objects.requireNonNull(strength, "strength must not be null");
        kinds = Objects.requireNonNull(kinds, "kinds must not be null");
        kinds = List.copyOf(kinds);
        for (String item : kinds) {
            Objects.requireNonNull(item, "kinds[] must not be null");
        }
        if (deviceServers != null) {
            deviceServers = Objects.requireNonNull(deviceServers, "deviceServers must not be null");
            deviceServers = List.copyOf(deviceServers);
            for (String item : deviceServers) {
                Objects.requireNonNull(item, "deviceServers[] must not be null");
            }
        }
        if (sharedIps != null) {
            if (sharedIps < 0) {
                throw new IllegalArgumentException("sharedIps must be >= 0");
            }
        }
        if (banId != null) {
            if (banId < 1) {
                throw new IllegalArgumentException("banId must be >= 1");
            }
        }
        if (banExpiresAt != null) {
            if (banExpiresAt < 0) {
                throw new IllegalArgumentException("banExpiresAt must be >= 0");
            }
        }
    }

    @Override
    public Map<String, Object> toPayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("account", account.toPayload());
        if (strength != null) {
            payload.put("strength", strength.toString());
        }
        payload.put("kinds", List.copyOf(kinds));
        if (deviceServers != null) {
            payload.put("deviceServers", List.copyOf(deviceServers));
        }
        if (sharedIps != null) {
            payload.put("sharedIps", sharedIps);
        }
        if (banned != null) {
            payload.put("banned", banned);
        }
        if (banId != null) {
            payload.put("banId", banId);
        }
        if (banExpiresAt != null) {
            payload.put("banExpiresAt", banExpiresAt);
        }
        if (flagged != null) {
            payload.put("flagged", flagged);
        }
        return payload;
    }
}
