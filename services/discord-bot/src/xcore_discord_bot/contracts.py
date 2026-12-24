from __future__ import annotations

from xcore_protocol.generated import (
    ChatGlobalV1,
    ChatMessageV1,
    DiscordLinkStatusChangedV1,
    ModerationAuditAppendedV1,
    ModerationBanCreatedV1,
    ModerationMuteCreatedV1,
    ModerationVoteKickCreatedV1,
    ModerationWarnCreatedV1,
    PlayerJoinLeaveV1,
    RatingSeasonEndedV1,
    RatingSeasonEndingSoonV1,
    RatingSeasonRescheduledV1,
    RatingSeasonStartedV1,
    ServerActionV1,
    ServerHeartbeatV1,
)

parse_chat_message_payload = ChatMessageV1.from_payload
parse_player_join_leave_payload = PlayerJoinLeaveV1.from_payload
parse_server_action_payload = ServerActionV1.from_payload
parse_ban_payload = ModerationBanCreatedV1.from_payload
parse_mute_payload = ModerationMuteCreatedV1.from_payload
parse_warn_payload = ModerationWarnCreatedV1.from_payload
parse_vote_kick_payload = ModerationVoteKickCreatedV1.from_payload
parse_audit_payload = ModerationAuditAppendedV1.from_payload
parse_global_chat_payload = ChatGlobalV1.from_payload
parse_discord_link_status_payload = DiscordLinkStatusChangedV1.from_payload
parse_season_started_payload = RatingSeasonStartedV1.from_payload
parse_season_ending_soon_payload = RatingSeasonEndingSoonV1.from_payload
parse_season_ended_payload = RatingSeasonEndedV1.from_payload
parse_season_rescheduled_payload = RatingSeasonRescheduledV1.from_payload
parse_server_heartbeat_payload = ServerHeartbeatV1.from_payload

__all__ = [
    "ChatGlobalV1",
    "ChatMessageV1",
    "DiscordLinkStatusChangedV1",
    "ModerationAuditAppendedV1",
    "ModerationBanCreatedV1",
    "ModerationMuteCreatedV1",
    "ModerationVoteKickCreatedV1",
    "ModerationWarnCreatedV1",
    "PlayerJoinLeaveV1",
    "RatingSeasonEndedV1",
    "RatingSeasonEndingSoonV1",
    "RatingSeasonRescheduledV1",
    "RatingSeasonStartedV1",
    "ServerActionV1",
    "ServerHeartbeatV1",
    "parse_audit_payload",
    "parse_ban_payload",
    "parse_chat_message_payload",
    "parse_discord_link_status_payload",
    "parse_global_chat_payload",
    "parse_mute_payload",
    "parse_player_join_leave_payload",
    "parse_season_ended_payload",
    "parse_season_ending_soon_payload",
    "parse_season_rescheduled_payload",
    "parse_season_started_payload",
    "parse_server_action_payload",
    "parse_server_heartbeat_payload",
    "parse_vote_kick_payload",
    "parse_warn_payload",
]
