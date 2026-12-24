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
- moderation.warn.created
- moderation.warn.request / moderation.warn.response
- moderation.warn.revoke.request / moderation.warn.revoke.response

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

## moderation.warn
A warn is a counted remark on a player's record: it restricts nobody by itself and stops counting
when it expires. The game servers are the only writers of the `warns` collection. The bot reads it,
and gives or takes back a warn by asking any live server (`moderation.warn.request`,
`moderation.warn.revoke.request`), so the audit entry, the warn ladder and the note to the player
come from one implementation. The design is in `plugins/xcore/docs/architecture/warns-design-spec.md`.

- `warnId` comes from `counters.warn_id` and is shown as `W-<warnId>`.
- `requestId` of `moderation.warn.request` names the warn, not the attempt. The bot keeps it when it
  turns to the next server after a timeout, and a repeat returns the warn already given.
- `escalation` says what the warn ladder (`[moderation.warns]` in `secrets.toml`) did for this many
  active warns. The mute or ban itself is an ordinary one, with its own audit entry and its own
  `moderation.mute.created` or `moderation.ban.created`.
- `moderation.warn.created` goes to every server and the bot: the server the player is on shows
  them the warn, the bot logs it and closes the open report it answers.
- Taking back a warn sends no event of its own; `moderation.audit.appended` carries it as `other`.
- The servers answer only a request from the bot (`requested_by = discord-bot`) whose reply goes to
  `xcore:rpc:resp:discord`, as for `moderation.alts`. The bot checks the member's permission first.

Errors use the RPC response envelope with `status = "error"`: `UNAVAILABLE` when the server cannot
reach its store, `INVALID_REQUEST` when the actor has no `actorDiscordId`.
