package org.xcore.plugin.service;

import org.xcore.plugin.gamemode.hexed.HexedRanks;
import org.xcore.plugin.model.PlayerData;

import java.util.HashMap;
import java.util.HashSet;

/** Detached snapshots keep failed writes and transaction retries away from live session data. */
record AccountMergePlan(PlayerData sourceBefore, PlayerData targetBefore,
                        PlayerData sourceWorking, PlayerData targetWorking) {
    static AccountMergePlan prepare(PlayerData source, PlayerData target,
                                    PlayerData sourceBinding, PlayerData targetBinding) {
        PlayerData sourceBefore = clonePlayerData(source);
        PlayerData targetBefore = clonePlayerData(target);
        copyDiscordBinding(sourceBefore, sourceBinding);
        copyDiscordBinding(targetBefore, targetBinding);

        // Working copies for atomic persistence
        PlayerData sourceWorking = clonePlayerData(sourceBefore);
        PlayerData targetWorking = clonePlayerData(targetBefore);

        consolidateData(sourceWorking, targetWorking);

        String oldSourceUuid = sourceBefore.uuid;
        sourceWorking.uuid = "merged:" + oldSourceUuid;
        sourceWorking.username = "";
        sourceWorking.canChangeUsername = false;
        revokeCredentials(sourceWorking);
        sourceWorking.discordId = "";
        sourceWorking.discordUsername = "";
        sourceWorking.discordLinkedAt = 0L;
        sourceWorking.totalPlayTime = 0;
        sourceWorking.description = "Merged into PID #" + targetWorking.pid + " (" + targetWorking.nickname + ")";

        return new AccountMergePlan(sourceBefore, targetBefore, sourceWorking, targetWorking);
    }

    void applyTo(PlayerData source, PlayerData target) {
        applyMergedState(source, sourceWorking);
        applyMergedState(target, targetWorking);
    }

    PlayerData targetSnapshot() {
        return clonePlayerData(targetWorking);
    }

    private static void consolidateData(PlayerData source, PlayerData target) {
        if ((target.username == null || target.username.isBlank())
                && source.username != null && !source.username.isBlank()) {
            target.username = source.username;
        }

        target.canChangeUsername = target.canChangeUsername || source.canChangeUsername;

        target.totalPlayTime += source.totalPlayTime;
        target.legacyPvpRating = Math.max(target.legacyPvpRating, source.legacyPvpRating);
        target.hexedPoints += source.hexedPoints;
        target.hexedRank = HexedRanks.HexedRank.of(target.hexedPoints).ordinal();

        if (source.unlockedBadges != null) {
            if (target.unlockedBadges == null) target.unlockedBadges = new HashSet<>();
            target.unlockedBadges.addAll(source.unlockedBadges);
        }

        if ((target.activeBadge == null || target.activeBadge.isBlank())
                && source.activeBadge != null && !source.activeBadge.isBlank()) {
            target.activeBadge = source.activeBadge;
        }

        if ((target.customNickname == null || target.customNickname.isBlank())
                && source.customNickname != null && !source.customNickname.isBlank()) {
            target.customNickname = source.customNickname;
        }

        if ((target.description == null || target.description.isBlank())
                && source.description != null && !source.description.isBlank()) {
            target.description = source.description;
        }

        // Discord linkage transfer if target not linked
        if ((target.discordId == null || target.discordId.isBlank())
                && source.discordId != null && !source.discordId.isBlank()) {
            target.discordId = source.discordId;
            target.discordUsername = source.discordUsername;
            target.discordLinkedAt = source.discordLinkedAt;
        }

        // Credentials and grants are not merged. The target keeps its own password, device
        // tokens, admin status and grants; inheriting the source's would hand staff access to
        // an account that never earned it. The source's grants are emptied in the transaction.
        // Where both voted, the surviving account's vote stands, as its other fields do.
        if (source.mapVotes != null) {
            if (target.mapVotes == null) target.mapVotes = new HashMap<>();
            source.mapVotes.forEach(target.mapVotes::putIfAbsent);
        }
        if (source.eventVotes != null) {
            if (target.eventVotes == null) target.eventVotes = new HashMap<>();
            source.eventVotes.forEach(target.eventVotes::putIfAbsent);
        }
        if (source.blockedPrivateUuids != null) {
            if (target.blockedPrivateUuids == null) target.blockedPrivateUuids = new HashSet<>();
            target.blockedPrivateUuids.addAll(source.blockedPrivateUuids);
        }
    }

    /** The retired account can no longer prove anything: its password, device tokens and admin status go. */
    private static void revokeCredentials(PlayerData retired) {
        retired.password = null;
        retired.clearDeviceTokens();
        retired.admin = false;
        retired.adminSource = "NONE";
    }

    private static void copyDiscordBinding(PlayerData dest, PlayerData src) {
        dest.discordId = src.discordId;
        dest.discordUsername = src.discordUsername;
        dest.discordLinkedAt = src.discordLinkedAt;
    }

    private static void applyMergedState(PlayerData dest, PlayerData src) {
        dest.uuid = src.uuid;
        dest.pid = src.pid;
        dest.username = src.username;
        dest.canChangeUsername = src.canChangeUsername;
        dest.totalPlayTime = src.totalPlayTime;
        dest.legacyPvpRating = src.legacyPvpRating;
        dest.hexedPoints = src.hexedPoints;
        dest.hexedRank = src.hexedRank;
        dest.unlockedBadges = src.unlockedBadges != null ? new HashSet<>(src.unlockedBadges) : new HashSet<>();
        dest.activeBadge = src.activeBadge;
        dest.customNickname = src.customNickname;
        dest.description = src.description;
        dest.discordId = src.discordId;
        dest.discordUsername = src.discordUsername;
        dest.discordLinkedAt = src.discordLinkedAt;
        dest.deviceTokens = src.deviceTokens != null ? new HashMap<>(src.deviceTokens) : new HashMap<>();
        dest.deviceTokenHashes = src.deviceTokenHashes != null ? new HashSet<>(src.deviceTokenHashes) : new HashSet<>();
        dest.mapVotes = src.mapVotes != null ? new HashMap<>(src.mapVotes) : new HashMap<>();
        dest.eventVotes = src.eventVotes != null ? new HashMap<>(src.eventVotes) : new HashMap<>();
        dest.blockedPrivateUuids = src.blockedPrivateUuids != null ? new HashSet<>(src.blockedPrivateUuids) : new HashSet<>();
        dest.admin = src.admin;
        dest.adminSource = src.adminSource;
        dest.password = src.password;
    }

    private static PlayerData clonePlayerData(PlayerData original) {
        PlayerData copy = new PlayerData(original.uuid, original.exists);
        applyMergedState(copy, original);
        copy.id = original.id;
        // The merge saves the copy over the stored document, so these must not fall back to "now".
        copy.createdModelTime = original.createdModelTime;
        copy.editModelTime = original.editModelTime;
        copy.identityDisplayMode = original.identityDisplayMode;
        copy.ip = original.ip;
        copy.nickname = original.nickname;
        copy.language = original.language;
        copy.translatorLanguage = original.translatorLanguage;
        copy.globalChatVisible = original.globalChatVisible;
        copy.discordRelayVisible = original.discordRelayVisible;
        copy.leaderboard = original.leaderboard;
        copy.online = original.online;
        copy.onlineSince = original.onlineSince;
        copy.onlineServer = original.onlineServer;
        copy.badgeSymbolColorMode = original.badgeSymbolColorMode;
        copy.friendVisibility = original.friendVisibility;
        copy.friendRequests = original.friendRequests;
        copy.friendNotices = original.friendNotices;
        return copy;
    }
}
