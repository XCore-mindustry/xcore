package org.xcore.plugin.integration.profile;

import arc.util.Log;
import jakarta.inject.Singleton;
import org.xcore.plugin.integration.ProviderRegistry;
import org.xcore.plugin.model.PlayerData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The profile sections registered by this server's modes. */
@Singleton
public class ProfileSectionRegistry {

    private final ProviderRegistry<ProfileSectionProvider> providers =
            new ProviderRegistry<>(String::equals, "A profile section is already registered for id: ");

    public Registration register(ProfileSectionProvider provider) {
        Objects.requireNonNull(provider, "provider");
        return providers.register(provider, provider.id(), provider::priority)::unregister;
    }

    /**
     * Loads every section that has something to show about {@code target}, in display
     * order. Blocking. A section that fails is left out and logged.
     */
    public List<ProfileSectionView> load(PlayerData target) {
        List<ProfileSectionView> views = new ArrayList<>();
        if (target == null) {
            return views;
        }
        for (var registered : providers.entries()) {
            try {
                registered.provider().load(target).ifPresent(views::add);
            } catch (Exception e) {
                // One mode's section must not take the whole profile down.
                Log.warn("Profile section @ failed to load for @: @", registered.id(), target.uuid, e.getMessage());
            }
        }
        return List.copyOf(views);
    }

    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }
}
