#include <array>
#include <chrono>
#include <filesystem>
#include <functional>
#include <optional>
#include <random>
#include <stdexcept>
#include <string>
#include <vector>
#include "ReferenceHistory.h"
#include "TileLogger.h"

namespace {
struct CountingLog : RecordLog {
    inline static size_t reads = 0;
    const LoggedRecord& at(uint64_t sequence) const {
        ++reads;
        return RecordLog::at(sequence);
    }
    TileState operator[](size_t index) const {
        ++reads;
        return RecordLog::operator[](index);
    }
};
using CountedHistory = BasicHistoryStack<CountingLog>;

const Rect all(0, 0, 65535, 65535);

void check(bool value, const std::string& message) {
    if (!value) throw std::runtime_error(message);
}
bool same(const TileState& a, const TileState& b) {
    return a.pos == b.pos && a.player == b.player && a.team == b.team && a.valid == b.valid && a.time == b.time &&
           a.block == b.block && a.destroy == b.destroy && a.rotation == b.rotation &&
           a.config_type == b.config_type && a.config == b.config && a.action == b.action &&
           a.sequence == b.sequence && a.plan == b.plan && a.expected == b.expected;
}
bool same(const std::optional<TileState>& a, const std::optional<TileState>& b) {
    return a.has_value() == b.has_value() && (!a || same(*a, *b));
}
bool same(const std::vector<TileState>& a, const std::vector<TileState>& b) {
    return std::equal(a.begin(), a.end(), b.begin(), b.end(), [](const auto& x, const auto& y) { return same(x, y); });
}
bool same(const RollbackChange& a, const RollbackChange& b) {
    return same(a.before, b.before) && same(a.after, b.after) && a.validity == b.validity;
}
TileState built(uint64_t time, Pos pos, int player, int block = 20) {
    TileState s(pos, player, 1, true, time, block, false, 0, 0, 0);
    s.action = ActionKind::BuildCompleted;
    return s;
}
struct Planned {
    std::vector<RollbackChange> changes;
    std::string error;
};
template <class History>
Planned plan(const History& history, const Rect& rect, std::optional<player_t_> player, int teams, time_t_ cutoff) {
    try {
        return {history.Plan(rect, player, teams, cutoff), {}};
    } catch (const std::invalid_argument& e) {
        return {{}, e.what()};
    }
}

// Random games with rollbacks, compared after every query. The clock runs backwards in some of them, as in a
// legacy archive longer than its 16-bit clock.
void matchesReference(unsigned seed, size_t& plans, size_t& rejected) {
    std::mt19937 random(seed);
    auto below = [&](unsigned bound) { return static_cast<unsigned>(random() % bound); };
    HistoryStack history;
    ReferenceHistory reference;
    const unsigned side = 1 + below(24), players = 1 + below(6), records = 200 + below(1500);
    const bool payloads = seed % 4 == 0, wrapping = seed % 5 == 0, archived = seed % 7 == 0;
    const std::string at = " (seed " + std::to_string(seed) + ")";
    uint64_t time = 0;
    for (unsigned i = 0; i < records; ++i) {
        time += below(3);
        TileState s(Pos(below(side), below(side)), below(players), below(35), !archived || below(5), time, below(20),
                    below(3) == 0, below(4), below(10), below(9));
        if (wrapping) s.time %= 300;
        auto action = below(12);
        if (!payloads && (action == 7 || action == 8)) action = 2;
        s.action = i < side      ? ActionKind::Baseline
                   : action > 9 ? ActionKind::Legacy
                                : static_cast<ActionKind>(action);
        if (auto prepared = history.PrepareRecord(s)) {
            history.Restore(*prepared);
            reference.Restore(*prepared);
        }
        if (below(25)) continue;
        const unsigned x = below(side), y = below(side);
        const Rect area = std::array{all, Rect(x, y, 200, 200), Rect(x, y, x, y),
                                     Rect(x, y, x + below(6), y + below(6))}[below(4)];
        std::optional<player_t_> player;
        if (below(3)) player = below(players + 1);
        const int teams = below(3) ? -1 : static_cast<int>(random());
        const time_t_ cutoff = below(3) ? below(static_cast<unsigned>(time) + 2) : 0;
        const size_t limit = 1 + below(50);
        const uint64_t before = below(2) ? UINT64_MAX : below(records + 5);
        check(same(history.Last(area, player, teams, cutoff, limit, before),
                   reference.Last(area, player, teams, cutoff, limit, before)), "history differs" + at);
        auto actual = plan(history, area, player, teams, cutoff);
        auto expected = plan(reference, area, player, teams, cutoff);
        ++plans;
        rejected += !expected.error.empty();
        check(actual.error == expected.error, "rollback error differs: " + actual.error + at);
        check(std::equal(actual.changes.begin(), actual.changes.end(), expected.changes.begin(),
                         expected.changes.end(), [](const auto& a, const auto& b) { return same(a, b); }),
              "rollback plan differs" + at);
        if (below(2)) continue;
        for (const auto& change : actual.changes) {
            if (!below(4)) continue;  // A tile the world refused to restore is not committed.
            history.Apply(change);
            reference.Apply(change);
        }
        for (unsigned tile = 0; tile < side * side; ++tile) {
            Pos pos(tile / side, tile % side);
            check(same(history.Current(pos), reference.Current(pos)), "current state differs" + at);
        }
    }
    check(same(history.Last(all, {}, -1, 0, records), reference.Last(all, {}, -1, 0, records)),
          "records differ" + at);
}

template <class Query>
size_t reads(Query query) {
    CountingLog::reads = 0;
    query();
    return CountingLog::reads;
}
}  // namespace

void historyIndexTests(const std::function<void(const char*, const std::function<void()>&)>& test) {
    test("indexed history and rollbacks match a scan of all records", [] {
        size_t plans = 0, rejected = 0;
        for (unsigned seed = 0; seed < 300; ++seed) matchesReference(seed, plans, rejected);
        check(plans > 5000 && rejected > 100, "random games no longer cover plans and rejections");
    });
    test("rollback limits match a scan of all records", [] {
        for (int tiles : {2048, 2049}) {
            HistoryStack history;
            ReferenceHistory reference;
            for (int i = 0; i < tiles; ++i) {
                history.Record(built(i + 1, Pos(i % 100, i / 100), 3));
                reference.Restore(history.Records().back());
            }
            for (time_t_ cutoff : {0, 1})
                for (auto player : {std::optional<player_t_>{}, std::optional<player_t_>{3}}) {
                    auto actual = plan(history, all, player, -1, cutoff);
                    auto expected = plan(reference, all, player, -1, cutoff);
                    check(actual.error == expected.error && actual.changes.size() == expected.changes.size(),
                          "position limit differs");
                }
            check(plan(history, all, {}, -1, 0).error.empty() == (tiles == 2048), "wrong position limit");
        }
    });
    test("queries and rollbacks read only the records they need", [] {
        CountedHistory history;
        const Pos busy(1, 1), quiet(2, 1), griefed(3, 1);
        history.Record(built(1, quiet, 1));
        history.Record(built(1, busy, 4));
        // 100000 records of other players on other tiles, then three griefed tiles, one of them built on empty ground.
        for (uint64_t i = 0; i < 100000; ++i)
            history.Record(built(i + 2, Pos(static_cast<int>(i % 300) + 10, static_cast<int>(i / 300)), 2));
        history.Record(built(200000, busy, 3, 21));
        history.Record(built(200000, quiet, 3, 21));
        history.Record(built(200000, griefed, 3, 21));

        check(reads([&] { history.Last(Rect(2, 1, 2, 1), {}, -1, 0, 32); }) <= 8, "tapping a tile scans the map");
        check(reads([&] { history.Last(all, player_t_{1}, -1, 0, 32); }) <= 8, "a player's history scans the map");
        check(reads([&] { history.Last(Rect(9, 9, 9, 9), {}, -1, 0, 32); }) == 0, "an empty tile scans the map");
        for (time_t_ cutoff : {0, 199999}) {
            check(reads([&] { history.Plan(all, player_t_{3}, -1, cutoff); }) <= 40, "a player's plan scans the map");
            check(reads([&] { history.Plan(Rect(1, 1, 3, 1), {}, -1, cutoff); }) <= 40, "a small area scans the map");
        }
        check(reads([&] { history.Plan(all, {}, -1, 199999); }) <= 40, "a short window scans the map");
        // Player 2 owns 100000 records, but the window holds the last ten.
        check(reads([&] { history.Plan(all, player_t_{2}, -1, 99991); }) <= 100, "a short window reads a player's game");

        auto changes = history.Plan(all, player_t_{3}, -1, 0);
        check(changes.size() == 3, "wrong plan");
        check(reads([&] { for (const auto& change : changes) history.Apply(change); }) <= 30,
              "a commit scans the map");
        check(!history.Current(griefed) && history.Current(quiet)->block == 20, "wrong state after the rollback");
        // Rolled back tiles are still found by a short window that starts after them.
        check(reads([&] { history.Plan(all, player_t_{3}, -1, 200001); }) <= 40, "rolled back tiles scan the map");
    });
    test("journal reload keeps rollbacks and what can be rolled back next", [] {
        const auto path = std::filesystem::temp_directory_path() /
                          ("tilelogger-index-" +
                           std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()) + ".history");
        {
            JournalWriter writer;
            TileLogger live(writer), loaded(writer);
            live.Start(path, "index", "content");
            std::mt19937 random(7);
            for (int round = 0; round < 20; ++round) {
                for (int i = 0; i < 300; ++i)
                    live.Record(Pos(random() % 20, random() % 20), DataVec{static_cast<uint8_t>(random() % 4)}, 1,
                                20 + random() % 9, 0, 0, 0, {}, ActionKind::BuildCompleted);
                for (const auto& row : live.PlanRollback(all, DataVec{static_cast<uint8_t>(round % 4)}, -1, 0))
                    if (random() % 2) live.Commit(row.plan, row.pos);
            }
            writer.Flush();
            loaded.Load(path);
            check(same(live.GetHistory(all, {}, -1, 0, 4097), loaded.GetHistory(all, {}, -1, 0, 4097)),
                  "reload changed records");
            for (int tile = 0; tile < 400; ++tile) {
                Pos pos(tile / 20, tile % 20);
                check(same(live.Current(pos), loaded.Current(pos)), "reload changed the current state");
            }
        }
        std::filesystem::remove(path);
    });
}
