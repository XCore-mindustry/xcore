#pragma once
#include <algorithm>
#include <filesystem>
#include <limits>
#include <optional>
#include <stdexcept>
#include <unordered_map>
#include <unordered_set>
#include <vector>
#include "RecordLog.h"

struct RollbackChange {
    TileState before, after;
    std::vector<std::pair<uint64_t, bool>> validity;
};

// Log is RecordLog, or a RecordLog that counts reads in the tests.
template <class Log>
class BasicHistoryStack {
public:
    enum RollbackFlags { kPreview = 1 };

    void Reset(const std::filesystem::path& path, bool) {
        if (!path.empty()) throw std::invalid_argument("Use TileLogger to open archives");
        records_.clear();
        tiles_.clear();
        players_.clear();
        rolled_back_.clear();
        ordered_ = true;
        newest_time_ = 0;
    }
    const Log& Records() const { return records_; }
    std::optional<TileState> Current(Pos pos) const {
        auto it = tiles_.find(pos);
        return it == tiles_.end() || !it->second.current ? std::nullopt
                                                         : std::optional(records_[it->second.current - 1]);
    }
    void Restore(const TileState& state) {
        if (state.sequence != records_.size() + 1) throw std::runtime_error("Invalid record sequence");
        if (state.sequence > std::numeric_limits<uint32_t>::max()) throw std::runtime_error("History is full");
        const auto sequence = static_cast<uint32_t>(state.sequence);
        const bool snapshot = state.isSnapshot();
        // Everything that can fail to allocate comes before the links change.
        auto& tile = tiles_[state.pos];
        if (state.player >= players_.size()) players_.resize(size_t{state.player} + 1);
        if (snapshot && !state.valid) rolled_back_.insert(state.pos);
        records_.push_back(state, tile.last, players_[state.player]);
        tile.last = players_[state.player] = sequence;
        if (snapshot && state.valid) {
            tile.current = sequence;
            rolled_back_.erase(state.pos);
        }
        ordered_ = ordered_ && state.time >= newest_time_;
        newest_time_ = state.time;
    }
    std::optional<TileState> PrepareRecord(TileState state) const {
        if (auto last = Current(state.pos)) {
            if (state.destroy && state.config_type != 9) {
                state.block = last->block;
                state.rotation = last->rotation;
                state.config_type = last->config_type;
                state.config = last->config;
            }
            if (state.action == ActionKind::Legacy && !state.RecordAction(*last)) return {};
        }
        state.sequence = records_.size() + 1;
        return state;
    }
    void Record(TileState state) {
        if (auto prepared = PrepareRecord(state)) Restore(*prepared);
    }
    std::vector<TileState> Last(const Rect& rect, std::optional<player_t_> player, int teams, time_t_ cutoff,
                                size_t size, uint64_t before = UINT64_MAX) const {
        std::vector<TileState> result;
        if (size == 0 || before == 0) return result;
        // Newest first, along the links of the tile or the player when one of them holds every match. The
        // search ends at the first record older than the cutoff. Only the whole log has that record when the
        // clock ran backwards, as the 16-bit clock of a long legacy archive does.
        const bool by_tile = ordered_ && rect.p1 == rect.p2;
        const bool by_player = ordered_ && !by_tile && player;
        uint64_t at = by_tile     ? LastOnTile(rect.p1)
                      : by_player ? LastByPlayer(*player)
                                  : std::min<uint64_t>(records_.size(), before - 1);
        while (at) {
            const auto& r = records_.at(at);
            if (at < before) {
                if (r.time < cutoff) break;
                if (rect.contains(r.pos) && (!player || *player == r.player) && SelectedTeam(r.team, teams)) {
                    result.push_back(records_[at - 1]);
                    if (result.size() == size) break;
                }
            }
            at = by_tile ? r.previous_on_tile : by_player ? r.previous_by_player : at - 1;
        }
        std::reverse(result.begin(), result.end());
        return result;
    }
    static bool SelectedTeam(unsigned team, int teams) {
        return teams == -1 || (team < 32 && (static_cast<uint32_t>(teams) & (uint32_t{1} << team)));
    }
    std::vector<RollbackChange> Plan(const Rect& rect, std::optional<player_t_> player, int teams,
                                     time_t_ cutoff) const {
        Planner planner{player, teams, cutoff};
        const uint64_t cells = (uint64_t{rect.p2.x} - rect.p1.x + 1) * (uint64_t{rect.p2.y} - rect.p1.y + 1);
        if (cells <= 4096) {
            for (unsigned x = rect.p1.x; x <= rect.p2.x; ++x)
                for (unsigned y = rect.p1.y; y <= rect.p2.y; ++y) PlanTile(planner, Pos(x, y));
        } else if (!player && cutoff == 0) {
            for (const auto& [pos, tile] : tiles_)
                if (rect.contains(pos)) PlanTile(planner, pos);
        } else {
            // A tile is unwound because of one selected record with no newer valid snapshot above it. Look for
            // such records among the player's, or among all of them, and plan each tile once.
            std::unordered_set<Pos> planned;
            for (uint64_t at = player ? LastByPlayer(*player) : records_.size(); at;) {
                const auto& r = records_.at(at);
                // From here back only a rolled back record can be selected.
                if (ordered_ && cutoff != 0 && r.time <= cutoff) break;
                if (r.isSnapshot() && rect.contains(r.pos) && planner.Unwinds(r) &&
                    tiles_.find(r.pos)->second.current <= at && planned.insert(r.pos).second)
                    PlanTile(planner, r.pos);
                at = player ? r.previous_by_player : at - 1;
            }
            if (cutoff != 0)
                for (Pos pos : rolled_back_)
                    if (rect.contains(pos) && planned.insert(pos).second) PlanTile(planner, pos);
        }
        auto& result = planner.changes;
        if (planner.payload) throw std::invalid_argument("Rollback crosses a payload move");
        if (result.size() > 2048)
            throw std::invalid_argument("Rollback exceeds 2048 buildings; select a smaller area");
        std::sort(result.begin(), result.end(), [](const auto& a, const auto& b) {
            if (a.after.destroy != b.after.destroy) return a.after.destroy;
            return a.after.pos.x == b.after.pos.x ? a.after.pos.y < b.after.pos.y
                                                  : a.after.pos.x < b.after.pos.x;
        });
        return std::move(result);
    }
    void Apply(const RollbackChange& change) {
        const Pos pos = change.after.pos;
        for (auto [sequence, valid] : change.validity) {
            if (!sequence || sequence > records_.size() || records_.at(sequence).pos != pos)
                throw std::runtime_error("Invalid rollback journal reference");
        }
        if (tiles_.contains(pos)) rolled_back_.insert(pos);  // Allocates before anything changes.
        for (auto [sequence, valid] : change.validity) records_.setValid(sequence, valid);
        Rebuild(pos);
    }
    std::vector<TileState> Rollback(const Rect& rect, std::optional<player_t_> player, int teams,
                                    time_t_ cutoff, RollbackFlags flags) {
        auto changes = Plan(rect, player, teams, cutoff);
        std::vector<TileState> result;
        for (const auto& change : changes) {
            result.push_back(change.after);
            if (!(flags & kPreview)) Apply(change);
        }
        return result;
    }
    size_t Size() const { return records_.size() * sizeof(LoggedRecord); }
    size_t Capacity() const { return records_.Capacity() * sizeof(LoggedRecord); }

private:
    // Sequences of the tile's newest record and of its newest valid snapshot, 0 when there is none.
    struct Tile {
        uint32_t last{}, current{};
    };
    struct Planner {
        std::optional<player_t_> player;
        int teams;
        time_t_ cutoff;
        size_t positions{}, visited{};
        bool payload{};
        std::vector<RollbackChange> changes{};

        bool Unwinds(const LoggedRecord& r) const {
            return (!player || *player == r.player) && SelectedTeam(r.team, teams) &&
                   (cutoff < r.time || (cutoff == 0 && r.action != ActionKind::Baseline) || !r.valid);
        }
    };
    uint64_t LastOnTile(Pos pos) const {
        auto it = tiles_.find(pos);
        return it == tiles_.end() ? 0 : it->second.last;
    }
    uint64_t LastByPlayer(player_t_ player) const { return player < players_.size() ? players_[player] : 0; }
    void PlanTile(Planner& planner, Pos pos) const {
        uint64_t at = LastOnTile(pos);
        // The newest snapshot that is valid or selected decides whether the tile is unwound at all.
        for (;; at = records_.at(at).previous_on_tile) {
            if (!at) return;
            const auto& r = records_.at(at);
            if (!r.isSnapshot()) continue;
            if (planner.Unwinds(r)) break;
            if (r.valid) return;
        }
        if (++planner.positions > 2048)
            throw std::invalid_argument("Rollback exceeds 2048 positions; select a smaller area");
        RollbackChange change;
        change.before = Current(pos).value_or(TileState(pos));
        change.after = TileState(pos);
        change.after.destroy = true;
        change.after.team = change.before.team;
        bool found = false, payload = false, done = false;
        for (; at && !done; at = records_.at(at).previous_on_tile) {
            const auto& r = records_.at(at);
            if (!r.isSnapshot()) continue;
            // Only the history of positions being rolled back counts: what others built elsewhere on the
            // map must not block a rollback of one player.
            if (++planner.visited > 100000)
                throw std::invalid_argument("Rollback scan exceeds 100000 snapshots; select a smaller area");
            // A tile-only plan cannot reclaim a building from a carrier or another position.
            payload |= r.action == ActionKind::Pickup || r.action == ActionKind::Drop;
            const bool legacyConstruction = r.action == ActionKind::Legacy && r.block >= 3 && r.block <= 11;
            const bool boundary = r.time < planner.cutoff ||
                                  (r.time == planner.cutoff &&
                                   (planner.cutoff != 0 || r.action == ActionKind::Baseline));
            if (((r.valid && planner.player && r.player != *planner.player) || boundary) && !legacyConstruction) {
                if (!found) {
                    change.after = records_[at - 1];
                    found = true;
                }
                done = r.valid;
            }
            if (r.valid != found) change.validity.emplace_back(at, found);
        }
        if (change.validity.empty()) return;
        planner.payload |= payload;
        planner.changes.push_back(std::move(change));
    }
    void Rebuild(Pos pos) {
        auto it = tiles_.find(pos);
        if (it == tiles_.end()) return;
        auto& tile = it->second;
        tile.current = 0;
        bool newest = true;
        for (uint32_t at = tile.last; at; at = records_.at(at).previous_on_tile) {
            const auto& r = records_.at(at);
            if (!r.isSnapshot()) continue;
            if (r.valid) {
                tile.current = at;
                if (newest) rolled_back_.erase(pos);
                return;
            }
            newest = false;
        }
        if (newest) rolled_back_.erase(pos);
    }
    Log records_;
    std::unordered_map<Pos, Tile> tiles_;
    std::vector<uint32_t> players_;        // Sequence of the newest record by player ID.
    std::unordered_set<Pos> rolled_back_;  // Tiles whose newest snapshot is rolled back.
    // Whether the clock never ran backwards; only legacy archives can break this.
    bool ordered_{true};
    time_t_ newest_time_{};
};
using HistoryStack = BasicHistoryStack<RecordLog>;
