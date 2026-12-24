# Changelog

## 0.24.0

- Add warns. The game servers write them; the bot asks a server to.
  - `moderation.warn.created` v1 event on `xcore:evt:moderation:warn`: who was warned, by whom, why and until when it counts, how many active warns the player has now (`activeWarns`), and what the warn ladder did (`escalation`).
  - `moderation.warn.request` / `moderation.warn.response` v1 RPC on `xcore:rpc:req:{server}`: warn a player for a staff member on Discord. `requestId` makes it safe to repeat, on another server too.
  - `moderation.warn.revoke.request` / `moderation.warn.revoke.response` v1 RPC: take back an active warn by its number.
  - Only a request from the bot whose reply goes to `xcore:rpc:resp:discord` is answered, as for `moderation.alts`.
- Add the shared type `WarnEscalationV1`: the punishment (`mute`/`ban`), its `outcome` (`applied`/`kept`/`failed`) and when it ends.
- Storage: add the shared `warns` collection and the counter `warn_id`. Account merges move warns to the target account (`merges/warns`).
- Upgrade the game servers before the bot starts sending the requests.

## 0.23.0

- `moderation.audit.appended`: `entryType` gains `kick`. The plugin now posts the audit event for kicks staff give from the player list, and the bot logs them next to vote-kicks.
- `moderation.vote-kick.created`: add the optional `rolledBack` (integer, at least 0), how many blocks TileLogger restored after the kick. Absent when no rollback ran.
- Both messages forbid unknown fields, so deploy the bot before the game servers.

## 0.22.0

- Add the `moderation.alts.request` / `moderation.alts.response` v1 RPC on `xcore:rpc:req:{server}`: the accounts linked to one player in the plugin's connection ledger, strongest first. Any server with the ledger enabled can answer, as the ledger is shared; the server records each lookup that finds an account with its `actor` (`ActorRefV1`) and optional `caseNumber` before answering (`not_found` and `disabled` are not logged). Only a request from the bot whose reply goes to `xcore:rpc:resp:discord` is answered.
- `target` is the player as staff name them (`#PID`, UUID or `@username`; a bare number is tried as a PID first and `@1234` forces a username; any other bare name is read as a username). `status` is `found`, `not_found` or `disabled` (the responding server has the ledger off; the caller should ask another server).
- Add the shared types `AltsAccountV1` (PID, name, merge target, play time, servers, first and last seen in epoch milliseconds) and `AltsLinkV1` (`strength` `definitive`/`strong`/`medium`/`weak`/`household`/`confirmed`, the signal `kinds`, the servers with a shared device, how many IPs are shared, whether the linked account is `banned` and the number of that ban, and whether the subject was flagged at join as evading it). Neither carries a UUID, an IP or a USID.
- Upgrade the game servers before the bot starts sending the request.

## 0.21.0

- Add three broadcast v1 events for friends, all owned by the player session, not replayable:
  - `player.presence.changed` on `xcore:evt:player:presence` (30 s TTL): a player came online (`state` `online`) or moved between servers (`moved`, with `previousServer`). `showServer` says whether friends may see and join the server; players who hide from friends publish nothing. Going offline is not announced.
  - `player.friendship.changed` on `xcore:evt:player:friendship` (60 s TTL): `change` `requested`, `accepted` or `removed`, from `actorUuid` to `targetUuid`, so the server hosting the target can tell them.
  - `player.friend-invite` on `xcore:evt:player:friend-invite` (60 s TTL): `fromUuid` asks `toUuid` to come to `server`.
- Storage: add the shared `friendships` collection (one document per pair, `_id` `low|high`, pending requests expire through `expires_at`) and the `players` fields `friend_visibility`, `friend_requests` and `friend_notices`. Account merges move friendships to the target account (`merges/friendships`).
- `players.online`, `online_since` and `online_server` are now cleared per server: a server only clears the flags it set itself.
- Upgrade the game servers together; the bot only takes part in account merges, which now move friendships.

## 0.20.0

- Add the `cases.application.submitted` v1 event on `xcore:evt:cases:application` (broadcast, seven-day TTL, replayable): a staff application sent from the website. Deduplicate on `submissionId`.
- The applicant's Discord identity, `locale` (`en`/`ru`/`uk`), `position`, `birthMonth` (`YYYY-MM`, no day), languages, time zone, hours per week, answers and `submittedAt` travel as flat fields. `position` and the `scenarios` keys are open strings matching `^[a-z][a-z0-9_-]{0,31}(?![\s\S])`, so new positions and questions need no protocol release. No player UUIDs or IPs.
- `languages` may be empty only when `languagesOther` is set; `rulesAccepted` is always `true`; `playsOverMonth` is optional.
- Generate TypeScript types for this event into `typescript/cases-applications.ts`. The TypeScript generator now emits event routes, arrays and string maps.
- `submissionId` is a lowercase UUID and `timezone` an IANA name such as `Europe/Kyiv`. Patterns end in `(?![\s\S])` rather than `$`, so a trailing newline does not pass in Python.
- Generated Python models do not enforce `maxLength`, `maxItems`, `maxProperties`, `maximum`, the `date-time` format, array item patterns, map key patterns, map value `minLength` or the `languages`/`languagesOther` rule; generated Java models also skip every string pattern. Readers and writers check these themselves; every such rule has an invalid fixture under `fixtures/invalid/cases/`, and a test pins which of them the Python model accepts.
- Generated Python models now require a real boolean for boolean constants: `1` no longer passes as `true`.
- Deploy the bot reader before the website starts sending the event.

## 0.19.0

- Conditional map writes. `MapFileSourceV1` gains optional `expectedContentHash` (install only over the file with that SHA-256) and `expectAbsent` (install only if no file has the name); `maps.remove.request` gains optional `expectedContentHash`. A write whose condition fails changes nothing and reports `conflict`.
- `MapUploadResultV1` gains the status `conflict` and optional `contentHash` (the installed file), `replacedContentHash` and `trashId` (the file it replaced, kept aside). `maps.remove.response` gains optional `status` (`removed`/`not_found`/`conflict`/`failed`), `contentHash` and `trashId`; `result` stays for older readers.
- Servers keep removed and replaced map files aside instead of deleting them. Add `MapTrashEntryV1` and the `maps.trash.list` and `maps.restore` v1 RPCs on `xcore:rpc:req:{server}`: list the files kept aside, and put one back under its own name or `fileName` (`restored`/`not_found`/`conflict`/`failed`).
- `MapDiscordUploadV1` gains optional `caseNumber`, `threadId` (Discord snowflake), `revision`, `fixedBy` and `fixedByHandle`: the map review a file came from, and who fixed someone else's map while `creator` stays its creator.
- Java constructors of `MapFileSourceV1`, `MapUploadResultV1`, `MapDiscordUploadV1`, `MapsRemoveRequestV1` and `MapsRemoveResponseV1` gain final nullable arguments.
- Upgrade the game servers and the bot together. Strict 0.18 servers reject requests with the new fields, and strict 0.18 bots reject responses with them; a bot only sends them, and a server only answers with them, at 0.19.

## 0.18.0

- Add `MapBlobRefV1`: bytes stored beside a message instead of inside it, as a Redis string `xcore:blob:{sha256}` with `sha256`, `sizeBytes` (at most 16 MiB), `contentType` (`image/png` or `application/octet-stream`), optional `width`/`height` and `expiresAt` in epoch milliseconds. Readers check size and hash before using the bytes. RPC response streams keep thousands of entries, so images and map files never go into them.
- Add the `maps.preview.request` / `maps.preview.response` v1 RPC on `xcore:rpc:req:{server}`: the thumbnail of one installed map (one pixel per tile, scaled up to at most `maxSide`, default 512), with `status` `ok`/`not_found`/`failed`, the map's `contentHash` and the image blob.
- Add the `maps.file.request` / `maps.file.response` v1 RPC on `xcore:rpc:req:{server}`: a server publishes one installed map file as a blob, with `status` `ok`/`not_found`/`too_large`/`failed`.
- Add the `maps.render.request` / `maps.render.response` v1 RPC on `xcore:rpc:req:map-renderer` (target scope `service`, owner `map-renderer`): a detailed render of the map in a file blob, bounded by `maxSide` (default 4096) and `maxBytes` (default 8 MiB), by default the map with its buildings and without the game's darkness; `buildings` (default true) can leave out the buildings, and `darkness`, `ores`, `grid` and `spawns` (default false) add the darkness over static walls, dim everything but ores, add a tile grid with coordinates, or mark enemy spawns with their drop zones. The response carries `status` `ok`/`busy`/`too_large`/`invalid_map`/`download_failed`/`failed`, the image blob, `scale` (pixels per tile), `renderMs` and an optional `reason`.
- Add optional `contentHash` (SHA-256 of the map file) to `MapEntryV1`. Java's `MapEntryV1` constructor gains a final nullable `String` argument.
- Deploy the bot before servers send `contentHash` or answer the new RPCs: strict 0.17 readers reject the new field.

## 0.17.0

- Add the `discord.account.operation.request` / `discord.account.operation.response` v1 RPC: one targeted link or unlink on `xcore:rpc:req:{server}` with a UUID business `operationId`, epoch-millisecond `issuedAt`/`expiresAt`, `code` (required for link) and `expectedLinkedAt` (required for unlink). The response carries `status` `success`/`rejected`/`failed`/`unknown`, an optional `reason` and the stored `linkedAt`.
- Generate TypeScript types for these messages into `typescript/discord-accounts.ts`; `generate`/`check` cover them (`--language typescript`).
- `discord.link.confirm.command` and `discord.unlink.command` stay for servers that have not moved to the RPC yet.

## 0.16.0

- Remove `discord.admin-access.changed.command` v1 and `player.password-reset.command` v1, with their routes, generated Java/Python models and fixtures. Staff rights come only from grants: Discord roles reach the servers through `security.staff.sync`, password resets through `security.staff.reset-password`.
- Breaking for consumers that still reference `DiscordAdminAccessChangedCommandV1`, `PlayerPasswordResetCommandV1` or their route constants; upgrade the bot and the game servers to releases without them first.

## 0.15.0

- Add the cases family: durable report events, notice wake-up commands and live evidence RPC, with generated Java/Python models and routes.
- Add detached map inspection RPC with typed metadata, status and findings; reason and finding codes remain open strings.
- Add shared case chat, block summary and map inspection types. Nested block entries and areas use named shared types; chat PIDs retain the repository's signed PID policy.
- Map inspection counts and dimensions, and per-block action counts, are nonnegative. Inspected map `name`/`author` are capped at 256 characters, `description` at 1024 and `mods` at 32 entries; servers truncate metadata before sending. Evidence responses carry at most 30 chat lines.
- Add optional positive `banId` to `moderation.ban.created` v1. Existing payloads without it remain valid; the Java constructor gains a final nullable `Integer` argument.
- Deploy 0.15.0 bot readers before servers emit `banId`; older strict readers reject it. Roll servers back before reverting the bot.
- Schema validation remains authoritative for upper bounds, formats and the report-specific omission of player IPs. Generated models enforce the established supported subset.

## 0.14.0

- Add maps upload RPC with typed per-file results; retain the existing load command.
- Add optional uploader and declared-creator Discord handle snapshots.
- Enforce scalar minima, minimum string lengths, patterns and minimum array sizes in generated Python model constructors and decoders, matching schema constraints.
- New readers accept 0.13 payloads; strict 0.13 readers do not accept new handle fields or upload RPC. Coordinate server/bot upgrades. Java constructors for MapDiscordUploadV1 gain two nullable fields.

## 0.13.0

- Added optional `discordUpload` to `MapFileSourceV1` and `MapEntryV1`, carrying the uploader's Discord identity, submission time in epoch milliseconds and an optional declared creator.
- Generated Java and Python `MapDiscordUploadV1` models and added valid, invalid and roundtrip fixtures.
- Existing v1 payloads without attribution remain valid. Older strict decoders reject the new field: deploy the updated bot and map servers together.
- Java record constructors for `MapEntryV1` and `MapFileSourceV1` gain an optional attribution argument. Pass `null` when no attribution is available.
