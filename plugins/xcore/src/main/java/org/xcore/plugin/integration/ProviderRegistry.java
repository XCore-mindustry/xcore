package org.xcore.plugin.integration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.IntSupplier;

/** Publishes an immutable, priority-ordered snapshot whenever providers change. */
public final class ProviderRegistry<T> {
    private final BiPredicate<String, String> idsMatch;
    private final String duplicateMessage;
    private volatile List<Entry<T>> entries = List.of();

    public ProviderRegistry(BiPredicate<String, String> idsMatch, String duplicateMessage) {
        this.idsMatch = idsMatch;
        this.duplicateMessage = duplicateMessage;
    }

    public Registration register(T provider, String id, IntSupplier priority) {
        return registerIfAbsent(provider, id, priority)
                .orElseThrow(() -> new IllegalArgumentException(duplicateMessage + id));
    }

    public synchronized Optional<Registration> registerIfAbsent(T provider, String id, IntSupplier priority) {
        Objects.requireNonNull(id, "provider.id()");
        if (id.isBlank()) {
            throw new IllegalArgumentException("provider.id() must not be blank");
        }
        if (find(id).isPresent()) {
            return Optional.empty();
        }

        var entry = new Entry<>(provider, id, priority.getAsInt());
        var updated = new ArrayList<>(entries);
        updated.add(entry);
        // The stable sort keeps registration order for equal priorities.
        updated.sort(Comparator.comparingInt(Entry<T>::priority).reversed());
        entries = List.copyOf(updated);
        return Optional.of(new Registration(entry));
    }

    public List<Entry<T>> entries() {
        return entries;
    }

    public Optional<T> find(String id) {
        return entries.stream().filter(entry -> idsMatch.test(entry.id(), id)).findFirst().map(Entry::provider);
    }

    public record Entry<T>(T provider, String id, int priority) {}

    public final class Registration {
        private final Entry<T> entry;
        private boolean registered = true;

        private Registration(Entry<T> entry) {
            this.entry = entry;
        }

        public void unregister() {
            synchronized (ProviderRegistry.this) {
                if (registered) {
                    entries = entries.stream().filter(existing -> existing != entry).toList();
                    registered = false;
                }
            }
        }

        public boolean isRegistered() {
            synchronized (ProviderRegistry.this) {
                return registered;
            }
        }
    }
}
