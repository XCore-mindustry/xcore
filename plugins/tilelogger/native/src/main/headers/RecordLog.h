#pragma once
#include <cstddef>
#include <utility>
#include <vector>
#include "TileState.h"

// One journal record as kept in memory. Its sequence is its place in the log, and the links are the sequences
// of the previous record of the same tile and of the same player (0 when there is none).
struct LoggedRecord {
    time_t_ time;
    Pos pos;
    player_t_ player;
    config_t_ config;
    uint32_t previous_on_tile, previous_by_player;
    uint16_t team, block;
    uint8_t rotation, config_type;
    ActionKind action;
    bool valid, destroy;

    bool isSnapshot() const {
        return action != ActionKind::BuildStarted && action != ActionKind::DestroyStarted;
    }
};
static_assert(sizeof(LoggedRecord) == 40);

// Append-only, in fixed chunks: growing never copies the records of a long game on the game thread.
// Sequences start at 1. Nothing here checks them; HistoryStack only follows links and checked references.
class RecordLog {
public:
    size_t size() const { return size_; }
    bool empty() const { return size_ == 0; }
    void clear() {
        chunks_.clear();
        size_ = 0;
    }
    const LoggedRecord& at(uint64_t sequence) const {
        return chunks_[(sequence - 1) / chunk_records_][(sequence - 1) % chunk_records_];
    }
    void setValid(uint64_t sequence, bool valid) {
        chunks_[(sequence - 1) / chunk_records_][(sequence - 1) % chunk_records_].valid = valid;
    }
    void push_back(const TileState& s, uint32_t previous_on_tile, uint32_t previous_by_player) {
        if (size_ == chunks_.size() * chunk_records_) {
            std::vector<LoggedRecord> chunk;
            chunk.reserve(chunk_records_);
            chunks_.push_back(std::move(chunk));
        }
        chunks_.back().push_back({s.time, s.pos, s.player, s.config, previous_on_tile, previous_by_player, s.team,
                                  s.block, s.rotation, s.config_type, s.action, s.valid, s.destroy});
        ++size_;
    }
    TileState operator[](size_t index) const {
        const auto& r = at(index + 1);
        TileState s(r.pos, r.player, r.team, r.valid, r.time, r.block, r.destroy, r.rotation, r.config_type, r.config);
        s.action = r.action;
        s.sequence = index + 1;
        return s;
    }
    TileState back() const { return (*this)[size_ - 1]; }
    size_t Capacity() const { return chunks_.size() * chunk_records_; }

private:
    static constexpr size_t chunk_records_ = 4096;
    std::vector<std::vector<LoggedRecord>> chunks_;
    size_t size_{};
};
