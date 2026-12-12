package org.xcore.plugin.integration;

import jakarta.inject.Singleton;
import mindustry.gen.Player;
import org.xcore.plugin.model.PlayerData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Singleton
public class PlayerDisplayRegistry {
    private final ProviderRegistry<PlayerDisplayProvider> providers =
            new ProviderRegistry<>(String::equals, "A display provider is already registered for id: ");

    public Registration register(PlayerDisplayProvider provider) {
        Objects.requireNonNull(provider, "provider");
        return providers.register(provider, provider.id(), provider::priority)::unregister;
    }

    public List<String> resolve(PlayerData data, Player player) {
        List<String> tags = new ArrayList<>();
        for (var registered : providers.entries()) {
            try {
                String tag = registered.provider().resolve(data, player);
                if (tag != null && !tag.isBlank()) {
                    tags.add(tag);
                }
            } catch (Exception ignored) {
                // An external provider must not prevent the player's name from rendering.
            }
        }
        return List.copyOf(tags);
    }

    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
