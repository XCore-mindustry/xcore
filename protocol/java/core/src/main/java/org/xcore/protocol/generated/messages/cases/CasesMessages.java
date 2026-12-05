package org.xcore.protocol.generated.messages.cases;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.xcore.protocol.generated.runtime.ProtocolPayload;
import org.xcore.protocol.generated.shared.CaseBlockSummaryV1;
import org.xcore.protocol.generated.shared.CaseChatLineV1;
import org.xcore.protocol.generated.shared.PlayerRefV1;

public final class CasesMessages {
    private CasesMessages() {
        throw new AssertionError("No org.xcore.protocol.generated.messages.cases.CasesMessages instances");
    }

    public record CasesApplicationSubmittedV1(
            String submissionId,
            String discordId,
            String discordName,
            CasesApplicationSubmittedV1Locale locale,
            String position,
            String birthMonth,
            List<String> languages,
            String languagesOther,
            String timezone,
            int hoursPerWeek,
            String motivation,
            String experience,
            String mindustry,
            Map<String, Object> scenarios,
            Boolean playsOverMonth,
            String submittedAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "cases.application.submitted";
    public static final int MESSAGE_VERSION = 1;
    public static final boolean RULES_ACCEPTED = true;

        public CasesApplicationSubmittedV1 {
            Objects.requireNonNull(submissionId, "submissionId must not be null");
            if (submissionId.length() < 1) {
                throw new IllegalArgumentException("submissionId must be at least 1 characters");
            }
            Objects.requireNonNull(discordId, "discordId must not be null");
            Objects.requireNonNull(discordName, "discordName must not be null");
            if (discordName.length() < 1) {
                throw new IllegalArgumentException("discordName must be at least 1 characters");
            }
            Objects.requireNonNull(locale, "locale must not be null");
            Objects.requireNonNull(position, "position must not be null");
            Objects.requireNonNull(birthMonth, "birthMonth must not be null");
            languages = Objects.requireNonNull(languages, "languages must not be null");
            languages = List.copyOf(languages);
            for (String item : languages) {
                Objects.requireNonNull(item, "languages[] must not be null");
            }
            if (languages.stream().distinct().count() != languages.size()) {
                throw new IllegalArgumentException("languages must not contain duplicate items");
            }
            if (languagesOther != null) {
                Objects.requireNonNull(languagesOther, "languagesOther must not be null");
                if (languagesOther.length() < 1) {
                    throw new IllegalArgumentException("languagesOther must be at least 1 characters");
                }
            }
            Objects.requireNonNull(timezone, "timezone must not be null");
            if (timezone.length() < 1) {
                throw new IllegalArgumentException("timezone must be at least 1 characters");
            }
            if (hoursPerWeek < 1) {
                throw new IllegalArgumentException("hoursPerWeek must be >= 1");
            }
            Objects.requireNonNull(motivation, "motivation must not be null");
            if (motivation.length() < 1) {
                throw new IllegalArgumentException("motivation must be at least 1 characters");
            }
            if (experience != null) {
                Objects.requireNonNull(experience, "experience must not be null");
                if (experience.length() < 1) {
                    throw new IllegalArgumentException("experience must be at least 1 characters");
                }
            }
            if (mindustry != null) {
                Objects.requireNonNull(mindustry, "mindustry must not be null");
                if (mindustry.length() < 1) {
                    throw new IllegalArgumentException("mindustry must be at least 1 characters");
                }
            }
            scenarios = Objects.requireNonNull(scenarios, "scenarios must not be null");
            for (Map.Entry<String, Object> entry : scenarios.entrySet()) {
                Objects.requireNonNull(entry.getKey(), "scenarios keys must not be null");
                Objects.requireNonNull(entry.getValue(), "scenarios values must not be null");
                if (!(entry.getValue() instanceof String)) {
                    throw new IllegalArgumentException("scenarios values must be one of: string");
                }
            }
            scenarios = Map.copyOf(scenarios);
            Objects.requireNonNull(submittedAt, "submittedAt must not be null");
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("rulesAccepted", RULES_ACCEPTED);
            payload.put("submissionId", submissionId);
            payload.put("discordId", discordId);
            payload.put("discordName", discordName);
            if (locale != null) {
                payload.put("locale", locale.toString());
            }
            payload.put("position", position);
            payload.put("birthMonth", birthMonth);
            payload.put("languages", List.copyOf(languages));
            if (languagesOther != null) {
                payload.put("languagesOther", languagesOther);
            }
            payload.put("timezone", timezone);
            payload.put("hoursPerWeek", hoursPerWeek);
            payload.put("motivation", motivation);
            if (experience != null) {
                payload.put("experience", experience);
            }
            if (mindustry != null) {
                payload.put("mindustry", mindustry);
            }
            payload.put("scenarios", java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(scenarios)));
            if (playsOverMonth != null) {
                payload.put("playsOverMonth", playsOverMonth);
            }
            payload.put("submittedAt", submittedAt);
            return payload;
        }
    }

    public record CasesEvidenceRequestV1(
            String server,
            String playerUuid,
            Integer chatLines,
            Integer windowSeconds
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "cases.evidence.request";
    public static final int MESSAGE_VERSION = 1;

        public CasesEvidenceRequestV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            if (chatLines != null) {
                if (chatLines < 1) {
                    throw new IllegalArgumentException("chatLines must be >= 1");
                }
            }
            if (windowSeconds != null) {
                if (windowSeconds < 60) {
                    throw new IllegalArgumentException("windowSeconds must be >= 60");
                }
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("playerUuid", playerUuid);
            if (chatLines != null) {
                payload.put("chatLines", chatLines);
            }
            if (windowSeconds != null) {
                payload.put("windowSeconds", windowSeconds);
            }
            return payload;
        }
    }

    public record CasesEvidenceResponseV1(
            String server,
            boolean targetOnline,
            String mapName,
            String gameMode,
            List<CaseChatLineV1> chat,
            CaseBlockSummaryV1 blockSummary,
            String capturedAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "cases.evidence.response";
    public static final int MESSAGE_VERSION = 1;

        public CasesEvidenceResponseV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            if (mapName != null) {
                Objects.requireNonNull(mapName, "mapName must not be null");
            }
            if (gameMode != null) {
                Objects.requireNonNull(gameMode, "gameMode must not be null");
            }
            chat = Objects.requireNonNull(chat, "chat must not be null");
            chat = List.copyOf(chat);
            for (CaseChatLineV1 item : chat) {
                Objects.requireNonNull(item, "chat[] must not be null");
            }
            if (blockSummary != null) {
                Objects.requireNonNull(blockSummary, "blockSummary must not be null");
            }
            Objects.requireNonNull(capturedAt, "capturedAt must not be null");
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("targetOnline", targetOnline);
            if (mapName != null) {
                payload.put("mapName", mapName);
            }
            if (gameMode != null) {
                payload.put("gameMode", gameMode);
            }
            if (chat != null) {
                payload.put(
        "chat",
        chat.stream()
            .map(item -> item.toPayload())
            .toList()
    );
            }
            if (blockSummary != null) {
                payload.put("blockSummary", blockSummary.toPayload());
            }
            payload.put("capturedAt", capturedAt);
            return payload;
        }
    }

    public record CasesNoticeCommandV1(
            String server,
            String noticeId,
            String playerUuid,
            String requestedAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "cases.notice.command";
    public static final int MESSAGE_VERSION = 1;

        public CasesNoticeCommandV1 {
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(noticeId, "noticeId must not be null");
            if (noticeId.length() < 1) {
                throw new IllegalArgumentException("noticeId must be at least 1 characters");
            }
            Objects.requireNonNull(playerUuid, "playerUuid must not be null");
            if (playerUuid.length() < 1) {
                throw new IllegalArgumentException("playerUuid must be at least 1 characters");
            }
            if (requestedAt != null) {
                Objects.requireNonNull(requestedAt, "requestedAt must not be null");
            }
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("server", server);
            payload.put("noticeId", noticeId);
            payload.put("playerUuid", playerUuid);
            if (requestedAt != null) {
                payload.put("requestedAt", requestedAt);
            }
            return payload;
        }
    }

    public record CasesReportSubmittedV1(
            String submissionId,
            String server,
            PlayerRefV1 reporter,
            PlayerRefV1 target,
            boolean targetOnline,
            String reason,
            String comment,
            String reporterLocale,
            String mapName,
            String mapFileName,
            String gameMode,
            Boolean sameNetwork,
            List<CaseChatLineV1> chat,
            CaseBlockSummaryV1 blockSummary,
            String occurredAt
    ) implements ProtocolPayload {
    public static final String MESSAGE_TYPE = "cases.report.submitted";
    public static final int MESSAGE_VERSION = 1;

        public CasesReportSubmittedV1 {
            Objects.requireNonNull(submissionId, "submissionId must not be null");
            if (submissionId.length() < 1) {
                throw new IllegalArgumentException("submissionId must be at least 1 characters");
            }
            Objects.requireNonNull(server, "server must not be null");
            if (server.length() < 1) {
                throw new IllegalArgumentException("server must be at least 1 characters");
            }
            Objects.requireNonNull(reporter, "reporter must not be null");
            Objects.requireNonNull(target, "target must not be null");
            Objects.requireNonNull(reason, "reason must not be null");
            if (comment != null) {
                Objects.requireNonNull(comment, "comment must not be null");
            }
            if (reporterLocale != null) {
                Objects.requireNonNull(reporterLocale, "reporterLocale must not be null");
            }
            if (mapName != null) {
                Objects.requireNonNull(mapName, "mapName must not be null");
            }
            if (mapFileName != null) {
                Objects.requireNonNull(mapFileName, "mapFileName must not be null");
            }
            if (gameMode != null) {
                Objects.requireNonNull(gameMode, "gameMode must not be null");
            }
            chat = Objects.requireNonNull(chat, "chat must not be null");
            chat = List.copyOf(chat);
            for (CaseChatLineV1 item : chat) {
                Objects.requireNonNull(item, "chat[] must not be null");
            }
            if (blockSummary != null) {
                Objects.requireNonNull(blockSummary, "blockSummary must not be null");
            }
            Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        }

        @Override
        public Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("messageType", MESSAGE_TYPE);
            payload.put("messageVersion", MESSAGE_VERSION);
            payload.put("submissionId", submissionId);
            payload.put("server", server);
            payload.put("reporter", reporter.toPayload());
            payload.put("target", target.toPayload());
            payload.put("targetOnline", targetOnline);
            payload.put("reason", reason);
            if (comment != null) {
                payload.put("comment", comment);
            }
            if (reporterLocale != null) {
                payload.put("reporterLocale", reporterLocale);
            }
            if (mapName != null) {
                payload.put("mapName", mapName);
            }
            if (mapFileName != null) {
                payload.put("mapFileName", mapFileName);
            }
            if (gameMode != null) {
                payload.put("gameMode", gameMode);
            }
            if (sameNetwork != null) {
                payload.put("sameNetwork", sameNetwork);
            }
            if (chat != null) {
                payload.put(
        "chat",
        chat.stream()
            .map(item -> item.toPayload())
            .toList()
    );
            }
            if (blockSummary != null) {
                payload.put("blockSummary", blockSummary.toPayload());
            }
            payload.put("occurredAt", occurredAt);
            return payload;
        }
    }
}
