# Moderation Messages

This is the first planned migration family.

Expected initial contracts:
- moderation.ban.created
- moderation.mute.created
- moderation.vote-kick.created
- moderation.kick-banned.command
- moderation.pardon.command
- moderation.audit.appended
- moderation.alts.request / moderation.alts.response

## Field Policy
- Payload fields use camelCase.
- Target player identity belongs under `target` using the appropriate shared target/player ref.
- Acting moderator or initiator identity belongs under `actor` using `ActorRefV1`.
- Vote-kick participant entries use player-oriented names: `playerName`, `playerPid`, and optional `discordId`.
- Canonical moderation enum-like fields such as `entryType` should remain closed sets in schema and generated outputs.
- Legacy aliases such as `starter*`, `adminName`, `admin_name`, `pid`, and similar migration-era fields are consumer concerns, not canonical protocol fields.

## moderation.alts
Asks a server for the accounts linked to one player in the connection ledger (the plugin's
`player_connections` collection). Any server with the ledger enabled can answer, because the
ledger is shared; the bot picks a live one. A server that has the ledger off (`disable-feature
alts`) answers `disabled`, and the bot asks the next one. The server logs every lookup that finds
an account, with `actor` and `caseNumber`, before answering; a server that cannot write the log
refuses the lookup. `not_found` and `disabled` reveal nothing from the ledger and are not logged.
The server answers only a request from the bot (`requested_by = discord-bot`) whose reply goes to
`xcore:rpc:resp:discord`; any other request is dropped unanswered.

- The answer names accounts by PID and name only. UUIDs, IPs and USIDs never leave the server.
- `links` holds depth-one links, strongest first. `household` links (both accounts were online at
  once from one IP) and `weak` links (same subnet) are shown for context and never act on anyone;
  `weak` links are left out unless `includeWeak` is true.
- `sharedIpsSkipped` counts IPs that link nobody because too many accounts use them.
- `banned` marks a linked account under an active ban; `banId` is its number when it has one.
- `target` is `#PID`, a UUID or `@username`; a bare number is tried as a PID first and `@1234` forces a username; any other bare name is read as a username.

Errors use the RPC response envelope with `status = "error"`: `UNAVAILABLE` when the server
cannot reach its store.
