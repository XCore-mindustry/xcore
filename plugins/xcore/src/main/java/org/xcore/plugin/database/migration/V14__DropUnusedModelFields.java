package org.xcore.plugin.database.migration;

import arc.util.Log;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import jakarta.inject.Singleton;
import org.bson.Document;

import java.util.List;

/**
 * Migration v14: removes the fields every plugin model used to carry without anyone reading them.
 * {@code deleted_at} was the creation time (every document looked deleted), {@code is_visible} and
 * its getter copy {@code visible} were always true, {@code version} was always 1. Their two indexes go too.
 */
@Singleton
public class V14__DropUnusedModelFields implements Migration {
    static final List<String> COLLECTIONS = List.of("players", "games_v2", "maps", "map_entities", "bans", "mutes",
            "moderation_audit", "events", "private_messages");
    static final List<String> FIELDS = List.of("deleted_at", "is_visible", "visible", "version");
    static final List<String> INDEXES = List.of("version_-1", "is_visible_-1");

    @Override
    public int getVersion() {
        return 14;
    }

    @Override
    public String getDescription() {
        return "Drop deleted_at, is_visible, visible and version from plugin models";
    }

    @Override
    public void up(MongoDatabase database) {
        var existing = database.listCollectionNames().into(new java.util.HashSet<>());
        for (String name : COLLECTIONS) {
            if (!existing.contains(name)) continue;
            var collection = database.getCollection(name);
            var unset = Updates.combine(FIELDS.stream().map(Updates::unset).toList());
            var any = Filters.or(FIELDS.stream().map(field -> Filters.exists(field)).toList());
            long changed = collection.updateMany(any, unset).getModifiedCount();
            int dropped = 0;
            for (Document index : collection.listIndexes()) {
                if (INDEXES.contains(index.getString("name"))) {
                    collection.dropIndex(index.getString("name"));
                    dropped++;
                }
            }
            Log.info("[Migrations v14] @: @ documents cleaned, @ indexes dropped.", name, changed, dropped);
        }
    }
}
