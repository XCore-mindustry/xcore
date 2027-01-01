# Changelog

All notable changes to this project will be documented in this file.

## [Unreleased]

## [5.23.1] - 2027-01-01

### Fixed
- Players with a zero or negative PID can link Discord, with `/link` and on the website. The server used to refuse them with `invalid-request`.

## [5.23.0] - 2026-12-31

### Changed
- **The first staff password is typed into a window, without a code.** `perm user <player> enroll` opens it on the player's screen, which is easier on a phone than copying a 10-character code into chat. The invitation still works only on the player's current connection, for 10 minutes and once. `/staff-setup` no longer takes a code and a password: it opens the window again if it was closed. A password with a space is refused, because `/login` could not take it.

## [5.22.0] - 2026-12-31

### Added
- New Year 2027, until January 8 (UTC): light snow on maps without weather of their own, a greeting on join, and fireworks after each round and each time midnight reaches another time zone. The snow does not dim solar panels, and each player sees fireworks only around their own camera. `disable-feature new-year` turns it off on one server.

## [5.21.0] - 2026-12-30

### Changed
- Linked accounts have one vote between them in a votekick. Two players on one address always count as linked; with the linked-accounts ledger on (`[moderation.alts]`, any mode) so do accounts it links by address, device, household, Discord or a staff mark, even when they now play from different addresses. The first vote counts, the others are refused, and staff with `xcore.moderation.alts` are told. A pair marked `dismiss` votes separately.
- With the ledger on, an account linked to a banned one by device, recent address, Discord or a staff mark cannot start a votekick or vote to kick. It can still vote against.
- With the linked-accounts ledger on (`[moderation.alts]`), an account's Discord link can be changed only from a device or network the account is known to play from. A new one is accepted 7 days after it was first used. In `notify` and `enforce` mode staff with `xcore.moderation.alts` are told when a known account joins from a new device and network.
- Buttons of the player list, `/top` and `/friends` name players by PID, in-game id or place.
- The Season Champion badge shows crossed swords instead of a square.

### Fixed
- A mute lifted or shortened from Discord ends for a player who is online within about 25 seconds. The server used to keep the mute it had read until the player rejoined or the first term ran out.
- The notice that a joining account looks like a banned one shows an `/alts` command that can be typed. The player's ID in it was split by a space or a comma.
- A muted player can no longer write to others through the Foo's Client messages that the server relays, or in the text of a map ping. Their pings still show, without the text, and building together in Foo's Client still works. Encrypted Foo's Client messages to a muted player do not arrive either, because their client has to answer first.

## [5.20.0] - 2026-12-27

### Added
- `perm` instead of a duration bans permanently: in `/ban`, the ban menu, AdminTools and the console `tempban`.

### Changed
- The map list that Discord asks a server for (`/maps`, map removal, map name suggestions) reads the installed maps' records together, in a few queries. It asked one to four queries per map, one after another, so a server with many maps could answer after the bot had given up.
- A ban with a term given by staff is at most 1000 days; a longer, zero or unreadable one is refused with a message that says so. The whole text has to be a duration without spaces: `1mo` used to ban for one minute and `1.5d` for five days. The warn ladder keeps its own limit of ten years, and bans already given are not changed.
- Players who use `/tr` see most longer lines that are already in their own language at once, instead of after the translation provider has answered for every language on the server. XCore does this for an author whose earlier lines in the same script were all in that language. When that is wrong, the original comes at once and the translation follows as `» Name: …`, as it does for a late translation. `trstats` counts both.
- With Google, a translated line no longer waits for the slowest of the other languages. The number of requests is the same.

### Fixed
- An expired ban no longer hides or removes a ban that still holds. When an expired ban is cleaned up at a join, only expired bans of that account or address are deleted.
- After a map change a player gets a unit as soon as the new map is loaded, instead of a second later. On Hexed the wait was the whole countdown of the next round and a second more.
- `/warns` and `/audit` without a target work again. They always answered with an internal error, and so did TileLogger's console command `tl file` without a mode.
- The server no longer stops at a game over, or once an hour, while it waits for MongoDB: a finished game's map statistics and the map popularity decay are written off the game thread. With MongoDB unreachable each of these froze the game for 30 seconds or more.
- A map vote, a skip or another server's game that is saved while a finished game is being recorded is no longer overwritten in the map's popularity, interest and play counts.
- `/friends` opens with more than about 50 friends. Friends, requests and players to add are shown 20 on a page.
- A Redis host that does not answer no longer holds up the start of a server for minutes, or freezes a running one for up to 10 seconds at a time. The server waits for Redis for at most 10 seconds at the start and then keeps trying to connect in the background.
- Chat, moderation, map and other listeners that could not start because Redis was down start by themselves when it is back, without `transport-reload`. `transport-reload` and `redis-reload` no longer stop the game while they connect, and what the game sends meanwhile still goes out over the old connection.
- After `transport-reload` or `redis-reload`, the reclaim loops of the old connection stop. They went on and logged about 20 warnings a second until the server restarted.
- The server no longer hangs now and then while starting with TileLogger installed.
- Opening `/maps` no longer holds up the server when it has many maps and stored map records, most of all when many of the maps have no record yet. The list is not sent a second time when its votes have not changed.

## [5.19.0] - 2026-12-24

### Added
- Warns: `/warn <target> <reason>`, `/unwarn <warn>` and `/warns [target]`, the same on the console, and `/warn`, `/unwarn`, `/warns` and a **Warn** button on reports in Discord. A warn has a number (`W-12`), counts for `moderation.warns.active_days` (30) on every server, and is shown to the player at once or when they next join. `/warns` without a target shows a player their own.
- `[[moderation.warns.steps]]` in `secrets.toml` can mute or ban a player who has enough active warns. It is empty by default: warns punish nobody until the steps are set.
- Permissions `xcore.moderation.warn` and `xcore.moderation.unwarn`. Give the bot's `discord.moderation.warn` and `discord.moderation.unwarn` only after the bot is updated: an older bot does not start with a `discord.*` permission it does not know.

### Changed
- `mutes.uuid`, `moderation_audit.audit_id`, `rating_matches.match_id` and `rating_matches.participants.uuid` are indexed, so the mute refresh of online players, opening an audit record, the website's match pages and an account merge no longer scan the whole collection. The first server to start on this version builds the indexes.
- `games_v2.started_at` and `rating_matches.started_at` are indexed, so the website's list of all matches no longer reads the whole history. Update the servers before the website.

## [5.18.1] - 2026-12-22

### Fixed
- A player who used `/observer` is no longer left on a regular team with no unit after the map changes. The console `set-team` command also ends observing first.

## [5.18.0] - 2026-12-22

### Changed
- `/main` leads to every menu of the server, with a line on what each is for and how many messages and friend requests are new. A place whose command is disabled on the server is not listed. A menu opened from it has a "Main menu" button above it.
- `/information` is a page of the main menu and says what each link is.
- `/inbox` is one dialog: the inbox, a message with its reply field, a new message and the blocked players. The players on the server can be picked as the recipient, and deleting asks once more.

### Fixed
- The reply and delete buttons of a private message had no text in any language.
- The events menu no longer shows a "Back" that leads to a main menu closed long before.

## [5.17.0] - 2026-12-21

### Added
- AdminTools and the server announce what they support right after the admin handshake (`adm_mod_features` / `adm_server_features`). Older clients and servers ignore the new packets.
- A ban from AdminTools can roll the player back: the server announces `ban-rollback`, and XCore asks TileLogger to undo everything the player did on the map, only after the ban went through and only for a native admin. Nothing is rolled back if the map changed in between.

### Changed
- `PlayerRollbackRegistry` lets the plugin that keeps the history roll a player back. Install the TileLogger release made with this one: an older TileLogger does not use it, and TileLogger 2.4.0 does not start on an older XCore.

## [5.16.0] - 2026-12-20

### Added
- The AdminTools ban form gets the player's five latest sanctions, for staff with `xcore.moderation.audit.others`.
- AdminTools gets the server list from the plugin (`adm_servers`) when a moderator signs in, so the client no longer needs a fixed address.
- Kicks given by staff are logged to Discord next to vote-kicks, and the vote-kick log says how many blocks were rolled back. Deploy the bot first.

### Changed
- `VoteKick.onKick` returns the number of restored blocks. Install the TileLogger release made with this one: an older TileLogger does not start on it.

### Fixed
- A pressed row of a menu list no longer keeps the border of a chosen one.
- The server list no longer shows an address that does not exist for servers that never reported theirs.

## [5.15.0] - 2026-12-20

### Added
- `/friends` has an Add tab: the players on this server who take requests, and a press sends one (refused while muted, as `/friend add` is). A player with no friends and no requests waiting opens the dialog on it.
- A friends announcement joins the default rotation (`announcement-friends`).

### Fixed
- Asking a player you blocked for friendship no longer accepts the request they sent you while blocked; it is refused until you unblock them.

## [5.14.0] - 2026-12-19

### Added
- **Connection ledger for alts and ban evasion.** Each join is recorded under keyed hashes of the device and address, and accounts are linked by device, address, subnet, Discord and staff marks. A link to a banned account is acted on after the player is in: watched, reported to holders of `xcore.moderation.alts`, or in `enforce` mode the new account is kicked and kept out while the root ban holds. Pardoning that ban or dismissing the pair frees the account. Off by default: `[moderation.alts]` in `secrets.toml` needs `enabled = true` and a key; `disable-feature alts` and `disable-feature alts-enforce` cap a server at run time.
- `/alts <target> [--all]` and the console commands `alts`, `alts-mark`, `alts-report` and `alts-status`. The bot asks a live server for linked accounts (`moderation.alts`); only the bot gets the answer, and only a lookup that finds an account is logged.
- **MiniPvP balances teams by rating.** When a map starts, players are split into teams of the usual sizes so that the win chances come as close as possible; line-ups already within 10 points (45% against 55%) stay as the game makes them. Players with fewer than five rated matches this season are spread by count. A late joiner takes one of the smallest teams, the one that evens the chances most; a reconnecting player returns to their team. Configured under `[pvp.balance]`, with a shadow mode that only logs and a list of excluded maps.
- The MiniPvP HUD shows each team's chance to win, and a win by a team that had less than 35% at the start is announced as an upset.
- `minipvp-calibration [matches]` checks the win chances against the match history: chance bands, Brier score against even chances, how often the favourite won, and how the bigger team fared.
- The `/pvp` guide explains how teams are made.
- **Friends across the network.** `/friend add` sends a request; the other player accepts it from chat or from `/friends`, and two players who ask each other are friends at once. Requests lapse after 14 days; a player has at most 100 friends and 20 requests waiting. Blocking a player in `/inbox` ends a friendship with them and any request between you.
- `/friends` shows friends online first, with their server, mode, map and players, and when the others were last seen. A friend opens to Join, Invite and Remove (pressed twice). Requests have their own tab; the Privacy tab sets what friends see (the server, only that you are online, or nothing), whether you accept requests, and which notices you get (all, requests and invites, none).
- `/join <player>` moves you to the server a friend plays on, and `/invite <player>` asks a friend elsewhere to come to yours. Friends hear in chat when a friend comes online, moves away from their server, sends or accepts a request, or invites them; a player joining hears of requests waiting.
- Presence lives in Redis (`xcore:presence:<uuid>`, refreshed every 30 s, gone 90 s after a server stops), so friends see each other on every server at once. Leaving and rejoining within a minute is not announced again.

### Changed
- A server clears at startup only the online flags it set itself, instead of every server's.
- Bans are indexed by uuid and ip, so the ban check at join no longer scans the whole collection.
- A server with no player limit reports 0 in its heartbeat; connected admins made it read as full.

### Fixed
- `/votekick` started during an rtv, vnw or event vote no longer ends that vote when it times out. It is refused while any vote runs.
- Season and prize requests are marked completed in the rating ledger, so a repeat of the same request id after five minutes is not applied twice.
- The game-over menu no longer fails on a map without a file, which also skipped loading the next map.

## [5.13.2] - 2026-12-15

### Changed
- `gg-restart` restarts an empty server at once, and a busy one after its round or as soon as its last player leaves. Before, an empty server with autoPause never reached game over and kept running the old jar, so `gcmd gg-restart` now covers every server in a rollout.

### Removed
- Plugin documents no longer carry `deleted_at` (it held the creation time, so every record looked deleted), `is_visible`, `visible` or `version` (always true and 1). Nothing read them. Migration v14 removes them and their two indexes from the nine collections the plugin models write.

## [5.13.1] - 2026-12-15

### Changed
- `permissions.toml` can also say who may use which Discord bot command: a role lists `discord.*` rules next to its game nodes. The game skips those rules and the bot checks them, so `perm roles` does not show them and a typo in one stops the bot, not the server.

## [5.13.0] - 2026-12-13

### Changed
- **Less MongoDB on the game thread.** Moderation and console commands, votekick, the ban menu, admin requests, device token revokes, private messages, the username check in settings, the audit record view and map and event votes now read and write off the game thread. Map ratings used by the rotation are read at round start, so votes from the current round count from the next one.
- **Mutes are checked against an in-memory cache.** While a player's mute is still unknown (a cold cache or MongoDB down), their chat is refused with "error processing request". `reply` and messaging by name check the mute before looking up the target.
- Profile settings (language, `/lb`, `/badge`, `/tr`, PM blocks) are saved in the background. An empty language becomes `auto` and an empty translator language `off`, for offline targets too.
- Private message menus close and reopen while their data loads.
- A second vote on the same map is refused while the first one is still being saved.
- VoteKick only targets online players.
- On the event server the rotation is kept in memory. The event map counts as not allowed until the rotation has loaded; a scheduled event starts only if its map is found, otherwise the next due event is tried; an active event whose map is missing no longer falls through to the next scheduled one.
- `channel_id = 0123` (a leading zero, invalid TOML) now fails at startup.
- The old map and audit menus that the new UI replaced are removed, with their localization keys.

### Fixed
- The console `tempbans` search filters the list; it printed every ban.
- The console badge commands report an error and change nothing when the change cannot be saved.
- The server browser no longer shows fake servers when the server name is `server` or contains `dev`.

## [5.12.1] - 2026-12-12

### Fixed
- The admin menu's change-team action now moves the target the way `/set-team` does, clearing spectator state and the carried unit, instead of answering "access denied". It asks for the same `xcore.admin.set-team` node as the command.
- The game-over menu names the map that is about to load. It took the name and author from the statistics record of that file, which could still carry another map's name from an RTV before 5.12.0.

## [5.12.0] - 2026-12-07

### Changed
- **The first staff password needs a one-time code.** `/login` no longer sets the password of an account that has staff grants and none yet: a uuid proves nothing, so whoever presented that account's uuid first could make it theirs. The console runs `perm user <player> enroll` for an online player it has identified. The player then gets a private 10-character code, which works only on their current connection (same USID, no reconnect), for 10 minutes and once, and sets the password with `/staff-setup <code> <password>`. Five wrong codes withdraw it, and the code is never logged.
  - **Staff who have a role but have never set a password**, and everyone whose password was reset (from the console or with the bot's `/admin reset-password`), need a code before their next login. Existing passwords and remembered devices work as before.
  - `/login` without a password answers with how to get a code; the admin mod gets the new status `SETUP_REQUIRED`.

### Fixed
- **MiniPvP: `/sync` no longer puts a player out of the match.** `/sync` sends the world again, and the game then confirms the same connection a second time; MiniPvP took that for a rejoin and sent anyone on its list of defeated players to spectate, so a player who was still fighting lost their side for good, and their team could lose the round with them. A `/sync` now leaves the player where they are; a defeated player who reconnects still spectates.
  - A player went on that list whenever the team they were first rated for was eliminated, even if they had since moved to another team (by `/set-team`, or back from spectating onto another side). A player who is online and plays on for another team is no longer counted out with their old one.
- An RTV vote for a chosen map adds its popularity to that map. It looked the map record up by the current map's file, so the +2 went to the map being skipped.
- The game-over menu and the start of the next match no longer wait for MongoDB on the game thread. The next match starts at once and gets its map record (and on the event server its event) when the lookup answers, retried while the match runs; the menu opens once that record and the current map's are in, using the same record rather than looking it up again. A successful RTV records the skip and the popularity behind the game, and the match on the new map starts the same way. Picking the next map still reads the active event on the game thread on the event server.

## [5.11.0] - 2026-11-20

### Fixed
- An account merge, from the console or from Discord, empties the closed account's staff grants. They stayed in `permission_grants` under its old uuid, which no account holds after the merge: whoever connected with that uuid next got them, and since the new account had no password, the first `/login` set one and logged in as staff. The surviving account keeps its own grants and gets none from the closed one; a Discord role grant comes back through the role sync when the Discord link moved with the merge. The MERGE audit entry records `grants_revoked`.
- Migration V13 empties the grants earlier merges left for closed accounts, on their old uuid or on the `merged:` uuid itself, and logs each uuid with the grants it held and any account that now uses it.
- Migration V12 clears what Discord merges before 5.10.0 left on closed accounts (uuid `merged:…`): username, password hash, device tokens, the admin flag and its source, the right to change the username, and any Discord id and name left on them. Their usernames stop being taken and stop resolving to the dead account in name lookups (`@name` in commands, the bot's `/stats` and autocomplete). A freed username goes to the account it was merged into when that account has none and both the closed account's "Merged into PID #…" description and its MERGE audit entry or statistics redirect name it; otherwise it stays unassigned. The server log lists what was cleared, where each name went, and the live accounts that still hold device tokens copied by such a merge. A server on 5.10.0 or older does not start against a database at V12.

## [5.10.0] - 2026-11-19

### Changed
- `merge-player` and `merge-account` follow the account merge defined in `protocol/storage/merges`, which the Discord bot's merge follows too and which both test against the same cases:
  - A ban copied to the surviving account keeps the source ban's IP, case number and timestamps, and the original gives up its IP. Before, the copy took the target's last IP, lost its case, and both bans kept an IP, so lifting the copy left the original's IP ban in place.
  - A copied mute keeps every field of the original, its timestamps included. Before, it was written as a new document.
  - Where both accounts voted on the same map or event, the surviving account's vote stands. Before, the closed account's vote replaced it.
- The Hexed rank thresholds are read from `protocol/storage/hexed-ranks.v1.json`, bundled into the jar. The Discord bot reads the same file; the values are unchanged.

### Fixed
- A mute issued in the game records the player's `pid`, and a mute moved by an account merge keeps its `case_number` and takes the surviving account's `pid`. Mutes written by the plugin had neither field, so unmuting or shortening one from Discord recorded an audit entry with no target PID.
- A merge no longer resets the `created_at` and `deleted_at` of both accounts to the time of the merge, nor their name display mode and online state.

## [5.9.0] - 2026-11-15

### Added
- A kick from the game's admin menu writes a `KICK` audit row with the admin as actor.
- Staff with a linked Discord account get their active minutes on the servers counted per UTC day in `staff_activity`, with the minutes spent logged in as staff counted separately. The bot's `/staff activity` reads it.

### Fixed
- Audit rows written by the plugin store the actor id as `actor.id`, the field the bot writes and both sides query. It was stored as `actor._id`, so looking up an admin's actions found none of their in-game ones. Migration V11 renames the field in existing rows, and renames the bot's `integrity.dedupeKey` to `integrity.dedupe_key`.
- A ban or mute whose audit row cannot be saved is logged; an exception from the audit store no longer escapes after the sanction was stored.
- Bans from the admin menu and the Admin mod record the admin's plain name, not the coloured one.
- Pressing confirm twice in the ban menu while the target's rank was still being read no longer issues two bans.

## [5.8.0] - 2026-11-14

### Added
- Tower defence and Red vs Blue have their own statistics categories, `TOWER_DEFENSE` and `RVSB`, picked by server name (`tower-defence`, `rvsb`). The profile's stats tab shows a card for each: best and average wave for tower defence, wins for Red vs Blue.

### Changed
- Migration V10 moves the recorded games of both servers out of survival (and the few tower defence games filed as `OTHER`) and queues their players for a rebuild. Event and Hexed games keep their category, and `counted_in_stats` stays as recorded.
- `ParticipantOutcomes.RULES_VERSION` is 2. A server still on 5.7 does not rebuild totals published under the new rules.
- The vote-kick message sent to Discord has no colour tags.

### Fixed
- The map reader keeps a tile's overlay data, so letter and rune overlays are read correctly.

## [5.7.0] - 2026-11-12

### Added
- Conditional map writes (protocol 0.19). An upload can install a file only over the one with a given SHA-256, or only if no file has its name, and a removal can require the hash too. When the condition fails nothing changes and the reply says `conflict`.
- Removed and replaced map files are kept aside in the server's map trash instead of being deleted. `maps.trash.list` lists them and `maps.restore` puts one back.
- The Discord attribution of an uploaded map records its forum post, case number and revision, and who fixed it when that was not its creator.

### Changed
- A map is its forum post: every file a review of one post installed, on any server and under any name, belongs to one map. Migration V9 rebuilds `map_entities` from `maps` by map and drops the slug-grouped documents of V3; the projection is rebuilt again at every startup and after each upload or removal. `maps.list` sums likes, dislikes and reputation over the whole map, while popularity and interest stay per file and mode. Votes, menus and next-map selection still use the per-file record.
- Auto-start runs one frame after `ServerLoadEvent` and does what the vanilla `host` command does. Maps that a mod registers while loading (Patchsthosus) now start, and startup commands such as `port` apply before the server opens.

### Fixed
- Two installed map files with the same title no longer share one statistics record.

## [5.6.1] - 2026-11-09

### Fixed
- Maps that embed custom content (a `content` asset, such as a unit or weather defined in the map) are read again by the map inspection, the vote-menu thumbnail and the map renderer. The detached reader missed the content type written before such an asset and rejected the file as invalid.

## [5.6.0] - 2026-11-09

### Added
- Map images for Discord. The server answers `maps.preview` with the vote-menu thumbnail scaled so its long side is 512 px (at most 4096), and `maps.file` with the map file itself. Both are put into Redis as `xcore:blob:{sha256}` for 15 minutes and the reply only carries the key, size and hash. At most four requests run at a time; the rest are refused as busy.
- `maps.list` entries carry the map's `contentHash`, so the bot can cache pictures by map content (protocol 0.18).

### Changed
- The detached `.msav` reader moved to the `libs/msav` library, which the map renderer uses too. Map inspection works as before.

## [5.5.1] - 2026-11-08

### Changed
- The profile's recent matches take one row each: the mode's icon, the map with a short date under it ("today 14:05", "06.11"), and the result in its colour. The mode comes from the stats category, so raw mode names no longer show. Leaves and the win streak sit at the bottom of the same card.
- The Statistics tab starts with tiles for games, wins, leaves and hours in matches, then gives PvP, survival and Hexed one card each with all of their figures (games, wins, leaves, best streak, hours, waves for survival, places for Hexed), events a card with games, wins and hours, followed by a Building card. Play time is shown in hours, and the cards are balanced between the two columns.

## [5.5.0] - 2026-11-08

### Added
- Materialized player statistics, off by default (`[statistics] enabled`, `read_enabled`, `history_owner`). Each match is saved together with every participant's result in one transaction, and profiles read the stored totals instead of summing all games on every open. A reconnect no longer counts as another game, and a player who left before the end (`LEFT`) or joined for the last part of the match no longer gets the win. Policy and rollout: `docs/player-statistics.md`.
- Console commands `stats-rebuild <uuid>|all` and the read-only `stats-audit`; metrics `xcore_stats_writes_total`, `xcore_stats_rebuilds_total`, `xcore_stats_rebuild_duration_seconds`, `xcore_stats_dirty_players` and `xcore_stats_oldest_dirty_seconds`.
- `MatchHistoryRecord.MatchParticipantRecord` takes optional `joinedAt` and `leftAt`, so a plugin-owned match (HexedCore) credits each player with their own time instead of the whole round. The five-argument constructor stays and means the whole round.
- With materialized reading on, the profile shows win streaks, early leaves, minutes played, completed survival runs and the last five matches with their maps. While a player's totals are rebuilt it says so, and a player without counted games sees a note instead of a 0% win rate.

### Changed
- Match writes are idempotent by `match_id` and retried after 5 s and 30 s on transient MongoDB errors; a graceful shutdown waits for a write still waiting for its retry. A match starts recording as soon as its map loads, even while the map record cannot be looked up yet. Account merges also move statistics recorded later, and a merge that would loop back to its source, or into a closed account, is refused before anything is written. An unknown `history_owner` stops the boot.
- The retired Hexed rank has its own profile card with its points and leaderboard place.

## [5.4.0] - 2026-11-06

### Added
- `/unbanip <ban>` and the console command `unbanip <ban>` lift only the IP of one ban (`B-123`): the banned account stays banned by UUID, while other players on that address (a shared or mobile IP) can join again. Only active bans qualify; if other active bans still hold that IP, the reply names them. Needs `xcore.moderation.unban`, leaves a `NOTE` audit of kind `ban_ip_released` and sends no pardon. `tempbans` lists the ban number and IP of each ban.
- Case notice `appeal_ip_released`, for an appeal accepted by releasing the IP of the ban.

### Changed
- Play time stops counting after 5 minutes in which a player has not moved, aimed, started or stopped shooting, chatted or built, so idling no longer unlocks votekick, global chat or commands gated by play time.
- The map rotation remembers the last 5 maps played, however they were chosen, across restarts and map reloads (server setting `xcore-recent-maps`), and is installed through `Maps.setMapProvider` instead of reflection.

### Fixed
- `/killunits` and `/heal` act on the right units: `@s` is your own unit, and `@a`, `@p`, `@r` and player names select the units of those players. They used to pick arbitrary units, for example `/killunits @s` killed whichever unit the server listed first. `@e[sort=...]` now sorts all matching units before `limit` applies and no longer stops after the first 500 (cloud-mindustry).
- Command errors no longer show exception text: a parser that fails with a plain exception gives "Invalid argument", and the console gets the same localized error, syntax and access messages as players instead of `System Error: ...` and raw keys. The details are logged.
- Player lookups by record (`argument-parse-failure-player-info*`) and player-only commands have localized messages; a parser error XCore does not translate shows cloud-mindustry's English text instead of the raw key.
- A menu update that brings a part of the menu in or takes one away now sends the whole menu: the client ignored a patch of a part it did not have and kept showing the old content (xcore-ui).
- An image asked for a player who was not online yet, such as a map preview, is sent the next time it is shown once they are; it used to be counted as delivered and never sent (xcore-ui).

## [5.3.0] - 2026-11-01

### Changed
- The profile writes wins next to the games they came from ("Wins: 777 of 1,736 | 45%") and says that the all-modes rate includes survival and Hexed, where a win is much rarer, so it can sit below the PvP rate. The Stats tab lists all-time games, wins and rate per mode (PvP, survival, Hexed, events and other), adding up to the total.
- A ladder whose standings count `top3` (HexedCore) shows its wins as first places, with top-3 finishes beside them, on the profile and in `/season`.
- The mute messages tell the player where to appeal (`#tickets` in Discord).
- Admin marks and admin-only menu parts follow the player's current staff rights instead of the legacy `PlayerData.admin` flag, which stopped being updated when the legacy permissions mode was removed (#46). An offline player shows no admin mark, and leaderboard cards no longer carry the `admin` attribute. Joining a full server checks the same live rights.
- A vote kick that passes because the target left says so: "Kick counted automatically: the player disconnected during the vote."

### Added
- Case notices `appeal_unmuted` and `appeal_mute_shortened` for accepted mute appeals.

### Fixed
- Updated FluBundle to 2.1.2. Numbers, dates and durations are formatted in each player's own language: 2.1.0 shared one function cache across languages, so a player could get a number formatted for another language. Formatted text now uses plain spaces where CLDR puts no-break spaces (French `1 234`), since the client's font cannot draw those.
- `cloud-mindustry` is the released 0.4.0 instead of 0.4.0-SNAPSHOT.
- The audit list showed every timed ban and mute as permanent: the expiry, read from a raw document as `java.util.Date`, was dropped. The detail view was already right.

## [5.2.0] - 2026-10-28

### Breaking changes
- The legacy permissions mode is removed: staff rights come from roles only. `permissions.toml` is required, a server without a usable one does not start, and `[permissions] mode` is ignored. `PlayerData.admin` and the native admin list give nothing by themselves (`trust_native_admins` still lets the native list stand in on dev servers). Grant roles to existing admins with `perm migrate --apply`; see `docs/migrations/permission-roles.md`.
- `DiscordAdminAccessService` is removed and the plugin no longer sends or handles `discord.admin-access.changed.command.v1` and `player.password-reset.command.v1`. Discord roles reach the plugin as grants; password resets travel with the grants.

### Changed
- Updated `xcore-protocol` to 0.17.0: staff rights only through grants (0.16.0) and the `discord.account.operation` RPC (0.17.0).

### Added
- Discord accounts can be linked and unlinked from the website or the bot through the `discord.account.operation` RPC. Each operation is acknowledged once by its `operationId`: a retry gets the stored answer, a reused id with a different request is rejected, and receipts (`account_operation_receipts`) expire after an hour. An unlink must name the link time it expects, so a stale request cannot remove a newer link. `discord.link.confirm.command` and `discord.unlink.command` still work.
- Optional `discord.website_link_url`: the Discord link menu and command point players to the account website.

### Fixed
- Account merges read the current Discord binding from the database first, so a player whose session missed a link event can merge again.
- In match history, a free-for-all place's "of N" counts every participant (a Hexed round no longer shows "#19 of 15").
- Unlinking a Discord account publishes the `unlinked` link status again; with roles on it used to stop before that, so the bot never removed the Discord-bound roles.

## [5.1.0] - 2026-10-23

### Breaking changes
- Updated the shaded FluBundle to 2.0.0. Dependent plugins compile and run against it: `Bundle.send/announce/infoMessage/setHud/toast/label/popup/kick`, `Bundle.context(...)`, `BundleContext`, `DefaultValueFactory` and `Bundle.numArgs` are removed. Deliver messages with `Messenger` (`messenger.to(player).send(...)`, `messenger.all().announce(...)`), which XCore now provides as a DI bean; see FluBundle's `docs/migrating-to-2.0.md`.
- `Localization.context()` and `contextOrNull()` are removed; use `Localization.send(...)` or `Messenger`.
- Updated the shaded `xcore-ui` to 0.2.0, which removes `DialogScaffold` and `UiController.initialModel`. Dependent plugins that compile against xcore-ui move to 0.2.0 with it.
- Configuration is read with Jackson 3 (`tools.jackson`): `PluginConfigLoader.lenientTomlMapper()` now returns its `TomlMapper`. Rewritten config files keep the section and key order of the config classes.

### Changed
- Updated `xcore-protocol` to 0.15.0: per-file upload confirmations and Discord handle snapshots (0.14.0), cases and map inspection messages (0.15.0).
- Menus run on xcore-ui 0.2.0: layout variants per screen, keyed effects for loads (a newer load replaces an older one, a closed dialog gets nothing) and action routers. An unknown action in `/top` no longer closes the dialog.
- `/servers` stays open when a transfer is refused (unknown, current, offline or full server) and shows why; it closes only once the transfer is sent. The list has an Attack category.
- Optional `server.display_name` replaces `server.name` where players see the server: the information menu title, the server list and the server tag on cross-server chat messages.
- MiniPvP rating: players exempt from rating no longer count towards team strength or the minimum numbers of rated teams and players (`team-elo-v2`).
- Store map submission provenance separately from statistics, scoped to server, exact filename and content hash, with an audit history and asynchronous UI cache.
- Show declared creators in both map menus and at game over/world load; show Discord handles to players and IDs to administrators.
- Missing bundle keys go through `MissingKeyPolicy.logOnce()`.
- Updated FluBundle to 2.1.0. Connection checks (ban, recent kick, pirated client) explain a denied connection in the language the player selected earlier, not only the client language. `SessionLocaleResolver` looks it up by uuid: a live session, the language last seen for that uuid, or the database (only off the game thread, so the fast checks never block on it).
- Vanilla blocks, units, items and teams passed as message arguments render with their localized names (FluBundle `ContentNames`).
- The MiniPvP HUD is localized (`pvp-hud-status` was defined but unused) and shows team names in each player's language instead of internal names like `sharded`.
- The language a player selects in settings now applies to every message sent through the shared bundle, including messages from dependent plugins such as HexedCore (`SessionLocaleResolver`).
- Cloud captions read message placeholders from the loaded bundle instead of re-parsing FTL files; `BundlePlaceholderRegistry` is removed.
- MiniPvP rating: a player on the losing side is not rated if they left or turned spectator within their first 15 seconds of play (new reason `left_at_once`), or joined after the start and played less than a quarter of the match. Leaving or spectating later still counts as a loss. Time spent spectating or disconnected no longer counts as play, also after the player returns, and a spectator who joins a side mid-match is rated from then on.
- MiniPvP: a player who reconnects during a match returns to the team they are rated for while it still has a core, instead of the team with the fewest players.
- Map inspection no longer rejects maps with data patches or embedded content as `invalid_map`. It skips them, runs the usual checks and adds a `data-patches` warning with their count.
- Complete translations for Belarusian, Czech, German, Spanish, French and Polish (previously 9–174 of 905 keys), and the remaining Ukrainian permission names. Belarusian, Czech, German, Spanish, French and Polish bundles now follow the English file's order and section headers.

- Chat translation is split into `ChatTranslationService` (text → translations) and `ChatDeliveryService` (who sees what, and when); `TranslatorService` is removed. See `docs/architecture/chat-translation-design-spec.md`.
- Translated players no longer wait for the slowest provider. By default (`translation.delivery.mode = "deadline"`) they get the translated line if it is ready within 1.5 s; otherwise the original, followed by the translation as `» Name: …` if it arrives within 10 s. Lines in one language are delivered in message order. Modes `original-first` and `wait` are available.
- A failed translation always delivers the original. `translation.preserve_original_message_on_failure` is removed and ignored if present.
- One request per message instead of one per language for OpenAI-compatible providers (JSON with every target and the detected language). Google requests run in parallel per language.
- Messages that need no translation (no letters, links, `gg`, `ok`, …) are not sent to providers, nor are languages the message is already in. Colour tags and icons are removed before translation.
- Translation load is bounded: at most 16 provider calls in flight and a per-author budget (5 messages, +30 per minute); beyond that messages are delivered untranslated. Identical messages translated at the same time share one request.
- An in-memory cache sits in front of Redis, and the Redis cache is shared by all servers. Changing a provider's model or the prompt no longer reuses old cached translations.
- Translation metrics are kept in memory and flushed to Redis every 15 s instead of ~20 Redis commands per translated message. `trstats` shows the new counters.
- New `[translation.delivery]`, `[translation.limits]`, `[translation.prefilter]` and `[translation.channels]` settings; `translation.cache.memory_entries` and `memory_ttl_seconds`.

### Added
- In-game reports: `/report` with a phone-friendly menu, case notices delivered in each player's language, evidence replies (chat and block history through a provider TileLogger can register), stable ban ids with a migration, and detached `.msav` map inspection with configurable severities and per-mode size profiles. The default announcements remind players about `/report`. See `docs/architecture/cases-design-spec.md`.
- `/event` and `/events` are one dialog: upcoming, major, past and own events on tabs, an event page with map preview, schedule, likes and the start vote, and an editor with a searchable map picker and day/hour/minute steppers.
- `/help` searches commands by name, alias and description.
- Italian and Portuguese (Brazil) translations.
- A link to the website in the information menu (`external_links.site_url`); the default Weblate link (`external_links.weblate_url`) is now `https://weblate.x-core.org/`.
- `ConfigValidationCli`: validates `xcore`, secrets and sentinel configuration offline, with the plugin's own parser, without starting a server.
- Discord map attribution in `/map`: uploader and optional declared creator with stored Discord IDs, names and upload date, separate from the map file author. Submission metadata follows the file across game modes while statistics remain partitioned.
- Match history: `/matches` and a "Matches" button on the player's own `/stats` profile list their rated matches per ladder (result, rating before and after, map, time) and open a match with every participant, their rating change and why it did or did not count. Players see only their own history for now.
- `rating_matches` collection: `Ladder.settle` records a match once when the settlement carries a `MatchReport` (`MatchSettlement.withReport`), rated or not, with the ratings the standings were left at. A failure to record is logged and does not affect the settlement. Account merges move the matches along.
- `MatchPresenter` / `MatchPresenters`: a mode words its own outcomes, reasons and figures in the history; `StandardMatchPresenter` covers team and free-for-all ladders.
- MiniPvP records its matches, including unrated ones (too few players) with the reason; matches shorter than the minimum play time are still not recorded. The end-of-match chat message points to `/matches`.
- Match history texts in every bundle (en, ru, uk, be, cs, de, es, fr, pl).
- Test that every translated message renders without errors the English message does not have.
- Test that every translation uses the same `$variables` as the English bundle.
- MiniPvP guide: `/pvp info` (also `/pvp`, `/pvp guide`) and a "How to play MiniPvP" button in the main menu open a guide on three tabs. "Round" shows the map, the teams with their players, how long the round has run, how to win and what happens when a team is out. "Rules" shows only what the current map changes from vanilla PvP: the no-build zone around enemy cores, the unit cap, rule multipliers, banned blocks and units, fog, core capture and reactors. "Rating" explains the ELO rating, the starting rating and when a round does or does not change it. The numbers are read from the live rules and the rating code, so the guide follows the map and any change to the rating thresholds. Players with fewer than 3 rated MiniPvP rounds see it when they join; others get a chat line naming the command. The command exists on the MiniPvP server only. Texts in every bundle.
- Optional translation of global chat from other servers (`translation.channels.remote_global`) and of Discord chat (`translation.channels.discord`), both off by default.
- Badge colour mode "Whole badge in player colour" (`player-color-full`): the brackets take the nickname colour along with the symbol. The setting is now called "Badge colour", and "Player colour" is renamed "Symbol in player colour". Texts in every bundle.

### Fixed
- Map previews: textures are streamed again after the client drops them (disconnect, world load) instead of showing placeholders until a restart; a preview evicted from the cache is drawn again; preview decoding no longer touches the live content state.
- A UI session that was replaced no longer shows or patches over the dialog that replaced it.
- Menu layouts are checked in every language; the settings menu no longer overflows on phones in 8 of 11 languages.
- Numbers group with a space the client's font can draw (French used U+202F).
- System badges keep their own colour in every badge colour mode.
- Plugin-owned timers and map-vote callbacks are cancelled with their round; shutdown closes child scopes and stops producers before storage resources.
- Cases: message subscriptions no longer depend on the feature flag at startup, so enabling reports at runtime works and disabled servers answer evidence requests with `REJECTED`.
- Badge symbol colour "Player colour": the closing `>` no longer takes the nickname colour while `<` keeps the badge colour. Only the symbol is coloured now, and the badge no longer leaves extra colours on the stack for the text after it.
- Chat translation: concurrent Google translations no longer share one JSON parser, which could hand a player a translation into another language. An exception inside the translation chain is now handled like a failed translation (the original is delivered) instead of silently dropping the message for that language group, and `translation.metrics.minuteBucketsEnabled = false` is honoured.

## [5.0.0] - 2026-10-07

### Breaking changes
- Replaced the old player-field-based PvP rating API with the shared ladder and seasonal standings API. Removed `PlayerData.pvpRating`, `PlayerDataRepository.updatePvpRating*`, `TopCategory.MINI_PVP`, and `TopMenuService.loadPage()` / `resolveDefaultCategory()`. Dependent plugins must use the ladder API and registered top category providers; `legacyPvpRating` only stores the pre-Elo historical value.
- Database migrations V4–V6 preserve the pre-Elo rating, initialize the new MiniPvP Elo baseline, migrate standings to `rating_standings`, remove the `players.pvp_rating/pvp_matches/pvp_wins` mirror, and archive the old HexedCore rating collection. Restoring an older JAR alone does not restore the previous rating storage; back up the database before upgrading and coordinate all servers sharing it.
- Player PIDs are signed: zero and negative values, including `-1`, can identify players. Use `PlayerPids.NONE` (`Integer.MIN_VALUE`) and `PlayerPids.isAssigned()` instead of negative-value or `-1` checks in integrations.

### Added
- Shared Elo ladder engine, seasonal leaderboards for MiniPvP and Hexed, season lifecycle commands and menus, profile sections, rating RPCs, and season events.
- Season prizes with per-player delivery and retry-safe grant processing.
- Usernames, username-based player lookup, and configurable PID/username identity display.
- Declared permission nodes across commands, menus, and AdminTools integration.
- Optional permission roles with inheritance, explicit denials, server-scoped and expiring grants, staff hierarchy, console management, Discord bindings, password reset, and a legacy-admin migration command. Roles are opt-in through `permissions.mode = "roles"`; the default remains `legacy`.
- Shared menu layout kit and responsive menus for phones, with reactive profile, settings, help, leaderboard, and audit views.

### Changed
- Updated `xcore-protocol` to 0.12.0 and `cloud-mindustry` to 0.4.0-SNAPSHOT.
- Let clients resolve dialog widths and improved profile, leaderboard, and help text layout.
- Centralized localized command failure handling and reused cloud-mindustry selectors.

### Fixed
- Prevented spectator unit spawning and world actions, corrected observer appearance, and closed the MiniPvP disconnect-dodging loophole.
- Hardened admin authentication against stale password verification and prevented account merges from transferring admin rights or credentials.
- Revoked staff access on grant expiry and password reset without waiting for network availability, and excluded merged accounts from legacy-admin migration.
- Moved offline permission lookups off the game thread.
- Fixed stale UI loads and dialog/session close tracking.
- Checked RPC type compatibility before claiming an idempotency key.
- Kept legacy `-1` podium placeholders separate from real signed player PIDs.

### Fixed
- Supported negative and zero player PIDs that technical admins assign to special players (for example event participants): such players keep their PID instead of being given a new one on save, can be found by `#-12` or `-12` in commands and menus, and are sent with their PID in moderation, Discord, private message and rating events.

## [4.2.0] - 2026-06-06

### Added
- Added telemetry snapshot publishing with a local metric registry, counters, gauges, histograms, and a contract fixture for downstream telemetry consumers.
- Added runtime gauge sampling for server health metrics, including TPS, FPS, memory, player count, and network state.
- Added command execution, blocked command, and ingress validation telemetry instrumentation.

### Changed
- Redesigned the server-local and global configuration system around TOML-backed loading, rendering, and editing flows.
- Added blocked-command classification so command telemetry distinguishes disabled commands, mute checks, and other guard outcomes.

### Fixed
- Fixed blocked command telemetry recording so rejected command attempts are counted consistently.
- Fixed TPS sampling to use the Mindustry graphics FPS source.
- Rejected blank plain player names during ingress validation.

## [4.1.0] - 2026-05-24

### Changed
- Updated Mindustry to version 158.

## [4.0.0] - 2026-05-17

### Added
- Added actor moderation history views with actor identity capture on unban and unmute flows.
- Added a paginated `/top` leaderboard menu with top-rank highlighting, viewer position context, and Redis-backed cursor caching.
- Added a player-color badge symbol mode so badge displays can follow the player's active color styling.
- Added mobile-friendly reset actions for event names and player nicknames.

### Changed
- **BREAKING** Migrated plugin transport to the canonical `xcore-protocol` model and switched Redis routing to the shared protocol route catalog.
- **BREAKING** Replaced the deprecated socket event layer and removed the legacy compatibility surface for older transport integrations.
- Refactored startup coordination, logging, and menu runtime architecture, including declarative menu flows, namespaced flow actions, and refreshed UI flow contracts.
- Aligned CI and release validation with packaged artifacts and refreshed README and architecture documentation to reflect the current implementation.

### Fixed
- Fixed map-vote diagnostics and legacy map identity collisions, including an audit path for affected persisted records and votes.
- Fixed `/top` first-page navigation null handling and improved muted-player feedback when chat or private messages are blocked.
- Fixed null-safety and resource-leak issues across ingress, vote, RPC, and session runtime paths.
- Fixed MiniHexed reset flow, Hexed rank progress display and ordinal safety, player profile stat accuracy, stats tracking, badge menu text layout, localization parity, and startup host resolution/bootstrap hardening.

## [3.2.1] - 2026-04-12

### Added
- Added wave-vote flow for map progression and surfaced map ratings through the `maps.list` RPC.
- Added moderation audit history plus chat-visibility settings for player UX and admin parity.

### Changed
- Updated Mindustry to version 157.
- Refactored transport and translation services to further decompose runtime infrastructure.

### Fixed
- Fixed veteran badge icon rendering to use the overdrive icon.
- Fixed no-op chat translation delivery, cached-session iteration safety, and translation provider footprint.

## [3.2] - 2026-03-28

### Added
- Added a configurable translation pipeline with ordered fallback providers and an OpenAI-compatible provider path.
- Added translation cache, metrics, safety checks, debug logging, and a translation stats command for runtime visibility.
- Added translation delivery for team chat (`/t`) plus a compatibility-aware delivery path for likely Foo's Client users.
- Added reusable cached team-session helpers so team-aware features can stop duplicating online-player traversal.
- Added successful vote-kick event publishing for downstream consumers.
- Added a Discord link-code copy action for Mindustry 156.1 clients.
- Added a bug finder badge and localized badge copy updates.
- Added localization placeholder consistency coverage and user language preference tests.

### Changed
- Reworked localization internals around FluBundle locale resolvers, direct bundle injection, and unified language update flow.
- Improved translation pipeline behavior to better support NVIDIA Integrate / chat-completions-compatible providers.
- Automated release publishing to XCore Maven / Reposilite and aligned dependency resolution for `cloud-mindustry` and `flubundle` with XCore Maven.
- Redesigned moderation ban and mute notices with clearer localized presentation.

### Fixed
- Fixed vote choice parser aliases so only explicit yes/no inputs are accepted during voting.
- Fixed standard Cloud caption localization coverage and added missing placeholder support for bundled captions.
- Fixed player-menu PID lookup so online players are shown correctly.
- Fixed persisted map resolution to use exact persisted identity when opening details.
- Fixed Redis RPC response metric timing so observers do not see stale values after successful replies.
- Fixed cached session lookup edge cases across gameplay, menu, and voting flows.
- Fixed translation provider ordering so configured providers are used in the intended sequence.
- Fixed help command/controller lifecycle regressions affecting server and client help flows.

## [3.1.8] - 2026-03-13

No changelog entries were recorded in the Unreleased section.

## [3.1.7] - 2026-03-11

### Added
- Added a fallback temporary-ban moderation menu to keep admin workflows available when the primary path is unavailable.
- Added aggregated per-mode match statistics and expanded tests for game data, map rotation, moderation, and admin integration flows.

### Changed
- Renamed the MongoDB match-history collection from `games` to `games_v2` in code for future writes and queries.
- Reworked dependency injection wiring around Avaje factories and cleaned up duplicated service logic.

### Fixed
- Fixed ban persistence handling and several moderation edge cases.
- Fixed active event-map reload behavior and support for hyphenated restart event names.
- Fixed English compact stats menu text and aligned newer match-tracking behavior.

## [3.1.6] - 2026-03-10

### Added
- Redesigned the player statistics menu with a richer profile view, including account creation date, formatted playtime, PvP rating, and aggregated lifetime match stats.
- Added Hexed progression details to the player profile, including current rank, points, progress to the next rank, and max-rank state.
- Added a full badge browser so players can view all badges with their descriptions and current unlock or active state.
- Added admin and console `set-team` command support for moving online players between teams.
- Added a console `set-gamemode` command for runtime server administration.
- Added localized strings for the expanded player menu, playtime formatting, badge states, and translator or language selection in English, Russian, Ukrainian, and Belarusian.

### Changed
- Improved badge rendering by switching badge icons to Mindustry `Iconc` glyphs for more consistent display.
- Expanded badge browsing from owned badges only to a discoverable list with locked, unlocked, and active state visibility.
- Improved observer flow so the command clears the current unit before moving the player into spectator state.
- Reworked player and map persistence to use targeted partial database updates instead of frequent full-document saves.

### Fixed
- Fixed the `observer` command behavior.
- Fixed server-side `set-gamemode` command handling.
- Fixed reliability issues when persisting partial player data updates.
- Fixed player IP and nickname connection updates so both values are stored together when needed.
- Fixed badge grant or revoke persistence so active badge and unlocked badge state remain synchronized.
- Fixed admin confirmation and removal synchronization so in-game admin state and display refresh correctly after moderation socket events.
- Fixed private-message block and unblock persistence flow to match the new session update behavior.

### Tests
- Added coverage for connection handling, moderation socket admin flows, session partial-update helpers, aggregated player stats, and localized menu formatting.
- Updated existing tests for private messages, Redis stream routing, player display behavior, and maintain-controller command behavior.

## [3.1.5] - 2026-03-07

### Added
- Added persistent private messages with inbox/reply/block flows and cross-server delivery.
- Added unlockable player badges with player selection, server/admin management commands, and localized badge metadata.
- Added dedicated translator and map-maker badges alongside the initial badge set.

### Changed
- Redesigned chat badge rendering so official badges are shown separately from player-controlled nicknames.

### Fixed
- Reduced badge spoofing by blocking reserved badge glyphs in custom nicknames.
- Fixed admin badge refresh/state synchronization across login, logout, socket approval, and sync flows.

## [3.1.4] - 2026-03-06

### Added
- Routed moderation mute events into a dedicated Redis stream so downstream services can consume mute actions directly.

### Fixed
- Restored Discord mute log delivery by publishing `MuteData` as `moderation.mute` instead of falling back to raw events.
- Fixed release packaging to include root module classes and runtime dependencies in the release jar.
- Aligned votekick localization target arguments with the current vote flow.
- Corrected mute/help localization placeholders and added consistency coverage for localization bundles.

## [3.1.3] - 2026-03-05

### Added
- Added heartbeat public address propagation (`host:port`) for cross-service visibility.

### Fixed
- Fixed `gcmd` broadcast delivery so `ExecuteCommand` is consumed by every server, not only the first consumer.
- Blocked votekick targets from voting on their own kick via chat shortcuts (`y`/`n`).

## [3.1.2] - 2026-03-03

### Added
- Added a `disabledFeatures` configuration/control flow to block RTV from both menu and command paths.

### Changed
- Removed legacy transport cutover commands/config and additional unused global config fields.
- Updated Ukrainian translations from Weblate.

### Fixed
- Delivered Discord channel messages to the correct target server.
- Enforced vanilla nickname length limit for custom nicknames.
- Fixed mute bypass in `/t` and `/g` commands.

### Tests
- Added an integration test for `@RequiresMuteCheck` post-processor handling.

## [3.1.1] - 2026-03-01

### Fixed
- Eliminated an RPC response-listener startup race in `RedisNetworkBackend` that could cause intermittent request/response timeouts in CI.

## [3.1.0] - 2026-03-01

### Changed
- Migrated networking internals to Redis and removed legacy Sock/Discord pathways.
- Migrated root module dependency declarations to the Gradle version catalog.

### Fixed
- Added additional null-safety checks in runtime paths.

### Tests
- Added and expanded Avaje-powered and unit test coverage for voting, moderation, ingress, and repository/security logic.

## [3.0.5] - 2026-02-22

### Fixed
- Fixed version checks in `getCachedAdminTools` by using string-based comparison.
- Added a null-check for missing sessions in the `MiniHexedService` update loop.

## [3.0.4] - 2026-02-22

### Added
- Added custom nickname and description support for players.
- Added a reset-nickname command.

### Changed
- Updated Gradle to 9.3.1.

### Fixed
- Changed the default `pid` to `-1` so `0` remains a valid player ID.

## [3.0.3] - 2026-02-22

### Changed
- Removed the legacy `init()` method path.
- Improved the translation system behavior.

### Fixed
- Fixed a null-related runtime bug.

## [3.0.2] - 2026-02-22

### Fixed
- Fixed additional stability bugs.

## [3.0.1] - 2026-02-21

### Changed
- Updated `README.md`.
- Updated Weblate branch configuration to `main`.
- Synced Russian translations from Weblate.

### Fixed
- Fixed a database issue with `local_language`.

## [3.0.0] - 2026-02-21

### Added
- Migrated to dependency injection with avaje-inject and exposed `BeanScope` for dependent plugins.
- Introduced database migration infrastructure, including atomic migrations and initial schema/data migrations.
- Added command-system upgrades: Cloud framework integration, JLine suggestions, and disabled-command controls.
- Expanded game and admin UI with settings, main/help menus, player list, map GUI, and additional menu flow improvements.
- Added event and gameplay features, including event system enhancements and statistics collection.
- Added explicit MongoDB configuration requirements and server mapping support via `BiMap`.
- Added Weblate integration (`weblate.yaml`) and large translation updates (Russian, Ukrainian, Belarusian, Polish).
- Added release-oriented build optimization task (`shadowJarRelease`).

### Changed
- Major architecture refactor across the plugin: package restructuring and decomposition into smaller services/handlers.
- Replaced the old `DatabaseService` model with repositories and session-oriented data access.
- Reworked localization flow to session-based locale resolution and broader bundle-driven messaging.
- Reworked Discord, socket, and plugin-event handling into modular components.
- Updated runtime/tooling baseline to Java 25, Mindustry 155.4, and avaje-inject 12.3.
- Improved moderation and time handling semantics (`Instant` to `Duration`, seconds support, optional negative durations).
- Improved command/controller lifecycle management and automated command controller discovery.

### Fixed
- Fixed localization consistency and formatting issues across multiple bundles, including fallback-to-English behavior.
- Fixed startup/help regressions, including `HelpMenu` initialization timing issues.
- Fixed voting and moderation bugs (RTV/event vote flow, `VoteKick` time conversion, temporary-state checks).
- Fixed multiple repository/data handling edge cases, null-safety issues, and parse-time handling bugs.
- Improved shutdown reliability by closing the MongoDB client on plugin shutdown.

### Security
- Added ingress-based connection verification to harden request entry points.

[Unreleased]: https://github.com/XCore-mindustry/XCore-plugin/compare/v5.3.0...HEAD
[5.3.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/v5.2.0...v5.3.0
[5.2.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/v5.1.0...v5.2.0
[5.1.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/v5.0.0...v5.1.0
[5.0.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/v4.7.0...v5.0.0
[4.2.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/v4.1.0...v4.2.0
[4.1.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/4.0.0...4.1.0
[4.0.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.2.1...4.0.0
[3.2.1]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.2...3.2.1
[3.2]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.8...3.2
[3.1.8]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.7...3.1.8
[3.1.7]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.6...3.1.7
[3.1.6]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.5...3.1.6
[3.1.5]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.4...3.1.5
[3.1.4]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.3...3.1.4
[3.1.3]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.2...3.1.3
[3.1.2]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.1...3.1.2
[3.1.1]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.1.0...3.1.1
[3.1.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.7...3.1.0
[3.0.5]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.4...3.0.5
[3.0.4]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.3...3.0.4
[3.0.3]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.2...3.0.3
[3.0.2]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.1...3.0.2
[3.0.1]: https://github.com/XCore-mindustry/XCore-plugin/compare/3.0.0...3.0.1
[3.0.0]: https://github.com/XCore-mindustry/XCore-plugin/compare/2.9.0...3.0.0
