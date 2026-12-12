package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import org.bson.conversions.Bson;
import org.xcore.plugin.model.LeaderboardCursor;
import org.xcore.plugin.model.LeaderboardSlice;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.enums.TopCategory;

import java.util.ArrayList;
import java.util.List;

import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gt;
import static com.mongodb.client.model.Filters.lt;
import static com.mongodb.client.model.Sorts.ascending;
import static com.mongodb.client.model.Sorts.descending;
import static com.mongodb.client.model.Sorts.orderBy;

/** Rank and pagination must use the same ordering, including pid as the final tie-breaker. */
record PlayerLeaderboard(MongoCollection<PlayerData> collection) {
    LeaderboardSlice<PlayerData> findTopSlice(TopCategory category, LeaderboardCursor cursor, int limit) {
        int normalizedLimit = normalizeLeaderboardLimit(limit);
        Bson effectiveFilter = leaderboardCursorFilter(category, cursor);

        var iterable = effectiveFilter == null ? collection.find() : collection.find(effectiveFilter);
        var data = iterable
                .sort(leaderboardSort(category))
                .limit(normalizedLimit + 1)
                .into(new ArrayList<>());

        boolean hasNext = data.size() > normalizedLimit;
        if (hasNext) {
            data.removeLast();
        }

        LeaderboardCursor nextCursor = null;
        if (hasNext && !data.isEmpty()) {
            nextCursor = leaderboardCursor(category, data.getLast());
        }

        return new LeaderboardSlice<>(List.copyOf(data), hasNext, nextCursor);
    }

    Integer findTopRank(TopCategory category, PlayerData playerData) {
        if (playerData == null || playerData.uuid == null || playerData.uuid.isBlank()) {
            return null;
        }

        if (collection.find(eq("uuid", playerData.uuid)).first() == null) {
            return null;
        }

        long aheadCount = collection.countDocuments(higherRankFilter(category, playerData));
        return Math.toIntExact(aheadCount + 1);
    }

    private Bson leaderboardSort(TopCategory category) {
        return switch (category) {
            case HEXED -> orderBy(descending("hexed_rank"), descending("hexed_points"), ascending("pid"));
            case PLAYTIME -> orderBy(descending("total_play_time"), ascending("pid"));
        };
    }

    private Bson higherRankFilter(TopCategory category, PlayerData playerData) {
        return switch (category) {
            case HEXED -> Filters.or(
                    gt("hexed_rank", playerData.hexedRank),
                    Filters.and(
                            eq("hexed_rank", playerData.hexedRank),
                            gt("hexed_points", playerData.hexedPoints)
                    ),
                    Filters.and(
                            eq("hexed_rank", playerData.hexedRank),
                            eq("hexed_points", playerData.hexedPoints),
                            lt("pid", playerData.pid)
                    )
            );
            case PLAYTIME -> Filters.or(
                    gt("total_play_time", playerData.totalPlayTime),
                    Filters.and(
                            eq("total_play_time", playerData.totalPlayTime),
                            lt("pid", playerData.pid)
                    )
            );
        };
    }

    private static int normalizeLeaderboardLimit(int limit) {
        if (limit <= 0) {
            return 10;
        }
        return Math.min(limit, 100);
    }

    private Bson leaderboardCursorFilter(TopCategory category, LeaderboardCursor cursor) {
        if (cursor == null || !cursor.isValid()) {
            return null;
        }

        return switch (category) {
            case PLAYTIME -> Filters.or(
                    lt("total_play_time", cursor.primaryValue()),
                    Filters.and(
                            eq("total_play_time", cursor.primaryValue()),
                            gt("pid", cursor.pid())
                    )
            );
            case HEXED -> Filters.or(
                    lt("hexed_rank", cursor.primaryValue()),
                    Filters.and(
                            eq("hexed_rank", cursor.primaryValue()),
                            lt("hexed_points", cursor.secondaryValue())
                    ),
                    Filters.and(
                            eq("hexed_rank", cursor.primaryValue()),
                            eq("hexed_points", cursor.secondaryValue()),
                            gt("pid", cursor.pid())
                    )
            );
        };
    }

    private LeaderboardCursor leaderboardCursor(TopCategory category, PlayerData playerData) {
        return switch (category) {
            case PLAYTIME -> new LeaderboardCursor(playerData.totalPlayTime, 0, playerData.pid);
            case HEXED -> new LeaderboardCursor(playerData.hexedRank, playerData.hexedPoints, playerData.pid);
        };
    }
}
