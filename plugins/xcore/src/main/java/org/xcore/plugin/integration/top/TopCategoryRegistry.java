package org.xcore.plugin.integration.top;

import jakarta.inject.Singleton;
import org.xcore.plugin.integration.ProviderRegistry;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Singleton
public class TopCategoryRegistry {

    private final ProviderRegistry<TopCategoryProvider> providers =
            new ProviderRegistry<>(String::equalsIgnoreCase, "A top category provider is already registered for id: ");
    private volatile String defaultCategoryId;

    public Registration register(TopCategoryProvider provider) {
        Objects.requireNonNull(provider, "provider");
        return new ProviderRegistration(providers.register(provider, provider.id(), provider::priority));
    }

    public Optional<Registration> registerIfAbsent(TopCategoryProvider provider) {
        Objects.requireNonNull(provider, "provider");
        return providers.registerIfAbsent(provider, provider.id(), provider::priority).map(ProviderRegistration::new);
    }

    public Optional<TopCategoryProvider> resolve(String id) {
        return id == null || id.isBlank() ? Optional.empty() : providers.find(id);
    }

    public List<TopCategoryProvider> all() {
        return providers.entries().stream().map(ProviderRegistry.Entry::provider).toList();
    }

    public void setDefaultCategory(String id) {
        this.defaultCategoryId = (id == null || id.isBlank()) ? null : id.trim();
    }

    public void clearDefaultCategory() {
        this.defaultCategoryId = null;
    }

    public Optional<String> defaultCategoryId() {
        return Optional.ofNullable(defaultCategoryId);
    }

    public Optional<TopCategoryProvider> resolveDefault(String fallbackId) {
        String configuredDefault = defaultCategoryId;
        if (configuredDefault != null) {
            Optional<TopCategoryProvider> provider = resolve(configuredDefault);
            if (provider.isPresent()) {
                return provider;
            }
        }
        if (fallbackId != null && !fallbackId.isBlank()) {
            Optional<TopCategoryProvider> provider = resolve(fallbackId);
            if (provider.isPresent()) {
                return provider;
            }
        }
        var entries = providers.entries();
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries.getFirst().provider());
    }

    public interface Registration extends AutoCloseable {
        void unregister();
        boolean isRegistered();

        @Override
        default void close() {
            unregister();
        }
    }

    private record ProviderRegistration(ProviderRegistry<TopCategoryProvider>.Registration entry) implements Registration {
        @Override
        public void unregister() {
            entry.unregister();
        }

        @Override
        public boolean isRegistered() {
            return entry.isRegistered();
        }
    }
}
