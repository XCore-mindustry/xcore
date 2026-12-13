# xcore-discord-bot

Standalone Discord bot for XCore transport migration.

## Stack

- Python (managed with `uv`)
- `discord.py`
- `redis` (asyncio) with Redis Streams

## Features (current scaffold)

- Discord → game bridge:
  - publishes to `xcore:cmd:discord-message:<server>`
- Game chat → Discord bridge:
  - consumes `xcore:evt:chat:message` via consumer group
- Slash commands over streams:
  - `/maps list <server> [creator]` → `maps.list`; a menu under each page opens a map's card,
    visible only to the person who opened it
  - `/map <server> <map>` → the card of one map: author, size, mode, rating, Discord attribution,
    and its thumbnail (`maps.preview`: the server draws it and leaves the PNG in Redis as a blob).
    The **Detailed render** button asks the server for the map file (`maps.file`) and the
    map renderer for a render (`maps.render`, [services/map-renderer](../map-renderer)). Anyone
    can press it, once every 30 s per person for a new render; one already drawn is shown again
    at once (see [docs/map-images.md](docs/map-images.md))
  - `/maps remove <server> <map>` → `maps.remove`. The private confirmation shows the map's card
    and other installed files with the same map. Before removing, the bot asks the server for the
    file (`maps.file`) and posts it in the channel; it removes only the file the reviewer saw
    (`expectedContentHash`), and a server at protocol 0.19.0 also sets the file aside in its
    trash. The **Restore** button (map reviewers) asks the server to put its own copy back with
    its attribution (`maps.restore`), else uploads the posted copy under the same name, unless
    another file took the name since
  - `/maps trash <server>` (map reviewer) → `maps.trash.list`: files the server set aside when
    they were removed or replaced by an upload; picking one puts it back (`maps.restore`)
  - `/maps review [server] [replaces]` → starts the review of a post in the maps forum, or of
    its newest file when the last review is closed. `server` and `replaces` name the installed
    map the post updates, for maps put on a server before their post was reviewed
  - `/maps rollback` (in a map post, map reviewer) → puts an earlier accepted revision of the
    post's map back under the installed name
  - `/maps install <server> [replace]` (in a map post, map reviewer) → installs the post's
    newest accepted revision on one more server, or updates that server's file from the post.
    The file from the post (`thread_id` in its attribution) is updated in place; a server
    without it gets the accepted file name, unless it has a map like it, then `replace` names
    the map it replaces. Accepting an update offers to update every other server with the post's
    map too, each written and reported separately
  - `/maps freeze [server] [reason]`, `/maps unfreeze <server>` (map reviewer) → a frozen
    server still takes changes, but accepting a review, `/maps upload`, `install`, `rollback`
    and `remove` show the freeze and its reason first and wait for a confirmation; other servers
    updated after an accepted update skip it. Without a server, `freeze` lists the frozen ones
  - `/maps upload <server> <file1> [file2] [file3] [creator] [creator1] [creator2] [creator3] [replace]`
    → per-file confirmed upload results; individual creators override the shared default.
    The uploader is recorded automatically; `creator` selects a Discord user for every attached map.
    File authors stay separate, and `/maps list` shows attribution with profile links and upload dates.
    Each file is first compared with the server's map list. A new map, or a new version under
    the installed file name, goes up at once. A file that looks like an installed map under
    another name (the same name and author, or the same bytes), or that would overwrite a
    different map, waits for the reviewer: **Replace `<file>`**, **Upload as is** or **Cancel**.
    `replace:<installed file>` (one file only) installs the file under that name, so its rating,
    statistics and attribution stay with the map and no second copy appears. Every write
    carries what the server must still hold under that name (the hash the reviewer saw, or
    nothing); a file that changed meanwhile is reported as not written (`conflict`)
  - `/maps duplicates <server>` → installed files that hold the same bytes, or the same map name
    and author (map reviewer)
  - Inside a map post, `/maps upload` of the file that post has under review uploads nothing
    and points at the review's card instead
  - `/subnet list|check|allow|deny|remove|reload|import|sweep <server>` (general admin; protocol 0.6.0)
- Rating seasons (Mini-PvP and HexedCore ladders; protocol 0.9.0):
  - consumes `xcore:evt:rating:season-started|season-ending-soon|season-ended|season-rescheduled`
    and posts each announcement once to `DISCORD_SEASONS_CHANNEL_ID` (podium winners are mentioned)
  - `/season info [ladder]`, `/season top <ladder> [season]`
  - `/season extend|end-at|end-now <ladder>` (head admins, i.e. `DISCORD_GENERAL_ADMIN_ROLE_ID`) → `rating.season.reschedule.request`
  - `/season prize set|clear|list|delivered` (head admins): a `badge` prize is unlocked by the game server when
    the season ends; a `custom` prize (e.g. Nitro) waits for an admin to hand it over and record it with `delivered`.
    `set`/`clear`/`delivered` go over `rating.season.prizes.set.request` and `rating.prize.grant.update.request`;
    `list` reads `rating_seasons` and `rating_prize_grants`; `delivered` takes an optional `player` (PID) to settle one winner. Prizes are listed in the ending-soon and results posts; the ending-soon post also shows the current top 5, without mentions
  - `/stats [player_id] [user]` is the player's profile: league, rating, place and the way to the next
    league on every ladder of the current season (`rating_standings`), the games played mode by mode
    (`games_v2`), playtime, badges and presence. Without arguments it opens the caller's linked account.
    `player_id` accepts a signed PID (also with `#`) or an in-game `@username` directly; type a nickname
    and click an autocomplete suggestion to open that player without running `/search` first.
    The Discord link, the lookup by `user` and the ban/mute notes are shown to the player and the admins only
  - account merges move rating standings through `rating.accounts.merge.request`; if no server
    answers, the merge is queued in `rating_merge_pending` and retried every minute
- Moderation/admin slash commands (Mongo-backed):
  - `/stats`, `/search`, `/bans`
  - `/ban`, `/unban`, `/mute`, `/unmute`
  - `/unban-ip <ban>`: lifts only the IP of one ban (`B-123`), the UUID stays banned; appeals have the same
    action as the **Release IP** button (resolution `ip_released`)
  - `/admin add|remove|sync`, `/reset-password`
  - `/badge grant|revoke`

## Environment variables

Required:

- `DISCORD_BOT_TOKEN`
- `DISCORD_GUILD_ID` (must match `discord.guildId` in `permissions.toml`; slash commands sync to this guild)
- `DISCORD_ADMIN_ROLE_ID`
- `DISCORD_PRIVATE_CHANNEL_ID`
- `PERMISSIONS_CONFIG_PATH` (path to the shared `permissions.toml`)
- `PERMISSIONS_RPC_SERVER` (exact name of the server answering security RPCs; it also unlinks
  accounts of offline players)

Optional:

- `DISCORD_CLEAR_STALE_COMMANDS` (default: `false`; one-shot cleanup of stale global/guild slash commands before sync)
- `DISCORD_GENERAL_ADMIN_ROLE_ID` (default: `DISCORD_ADMIN_ROLE_ID`)
- `DISCORD_MAP_REVIEWER_ROLE_ID` (default: `DISCORD_ADMIN_ROLE_ID`)
- `DISCORD_SEASONS_CHANNEL_ID` (default: `0`; season announcements are disabled while it is `0`)
- `REDIS_URL` (default: `redis://127.0.0.1:6379`)
- `REDIS_GROUP_PREFIX` (default: `xcore:cg`)
- `REDIS_CONSUMER_NAME` (default: `discord-bot`)
- `RPC_TIMEOUT_MS` (default: `5000`)
- `MONGO_URI` (default: `mongodb://127.0.0.1:27017`). Account merges write in one transaction, so
  they need a replica set (`...?replicaSet=rs0`); against a standalone server a merge is refused
  and nothing is changed
- `MONGO_DB_NAME` (default: `xcore`)

## Account links

`/link` and a code sent to the bot in a DM ask the server that issued the code, and only it, to
link the account (`discord.account.operation.request` RPC). If that server is offline, the code
is not redeemed anywhere else. `/unlink` goes to the server the player is on, or to
`PERMISSIONS_RPC_SERVER` when they are offline. If the player's server refuses with `read-only`,
which it does before changing anything, the unlink goes to `PERMISSIONS_RPC_SERVER` as a new
operation; no other answer is sent anywhere else. The reply is what the server answered: linked,
refused or failed. With no answer within 10 seconds the result is unknown; the bot says so and
does not send the request again. Roles follow the `discord.link.status-changed` events as before.

## Permission roles

Game staff access comes from roles: the bot reports each linked member's Discord roles to the game
and the plugin turns them into grants. Set `PERMISSIONS_CONFIG_PATH=/path/to/permissions.toml`
and `PERMISSIONS_RPC_SERVER=mini-pvp` (use your server's exact name), and set `DISCORD_GUILD_ID`
to the file's `discord.guildId`; a mismatch or invalid/missing configuration fails startup. The
target server must have roles enabled: a server without them answers sync with `UNAVAILABLE`.
Both security RPCs target this server; it writes shared grants and notifies the other servers.

The bot sends only IDs listed in `discord.bindings`, with duplicates removed.
It syncs role changes, confirmed account links (including DM links), confirmed unlinks for the
old UUID, explicit guild departures, and all linked accounts every 10 minutes. Requests are
serialized and limited to four attempts per second; RPC retries reuse the same `operationId`,
while new sync attempts receive new IDs. Timeout/connection errors and `UNAVAILABLE` get one
retry; other RPC errors are logged or reported to the command caller.

Event syncs fetch the member and guild roles. Unknown Member (Discord code 10007) confirms
absence and sends an empty role list; other API failures or missing configured roles send nothing.
Each scheduled pass fetches guild roles once and exhausts the full member list before syncing.
If any member-list page fails, the entire pass is skipped. Accounts absent from the complete
snapshot receive an empty role list. Passes do not overlap, and event syncs can run between
scheduled requests. A newer event takes precedence over an older scheduled snapshot.
Expected RPC failures are summarized without per-account tracebacks; a target server with
roles switched off stops the pass early. Explicit departure/unlink events need no member fetch.
Enable the **Server Members Intent** for the bot in the Discord Developer Portal so role-change
and departure events arrive.

`/reset-password` uses `security.staff.reset-password.request`. The plugin clears staff credentials
and remembered devices. The bot does not write `is_admin`, `admin_source`, `password_hash`, or
`permission_grants`, including during account merges. `/admin add|remove` updates the configured
Discord admin role and then syncs the member's game roles; include that Discord role in the shared
bindings if it should grant game access. `/admin sync` fetches all linked accounts.

Slash-command access remains controlled by the existing `DISCORD_*_ROLE_ID` settings. Game roles
never grant bot command access or log a player into the game.

## Local setup

From the monorepo root, install the shared development environment and optional hooks:

```bash
uv sync --locked --all-packages --all-groups --all-extras
uv run --no-sync pre-commit install --install-hooks
```

## Local run

From this component directory:

```bash
uv run --locked --package xcore-discord-bot --env-file .env xcore-discord-bot
```

The protocol dependency is the local `protocol/` workspace member. The root
`uv.lock` covers protocol, the bot and metrics-gateway; no sibling protocol clone
or git-tag dependency is used. The bot loads environment variables from `.env`;
pass its path explicitly when launching from a different working directory.
Production runs it as a systemd user unit, deployed with `ops/deploy <ssh-host> bot`; see [ops/README.md](../../ops/README.md).

## Docker smoke run

Run the Docker commands from the monorepo root.

The bot does not start without the shared `permissions.toml`; mount it at
`PERMISSIONS_CONFIG_PATH` and set `DISCORD_GUILD_ID` in `.env` to its `discord.guildId`.

```bash
cp services/discord-bot/.env.example services/discord-bot/.env
docker build -f services/discord-bot/Dockerfile -t xcore-discord-bot .
docker run --rm --env-file services/discord-bot/.env \
  -v /path/to/permissions.toml:/config/permissions.toml:ro \
  xcore-discord-bot
```

## Tests

```bash
uv run pytest -q
```

## Canary rollout runbook

See `docs/canary-rollout.md`.

## Lint

```bash
uv run ruff check
uv run ruff format --check
```

## Type check

`mypy` runs in CI against `mypy-baseline.txt`, the errors that existed when it was added.
A new error fails the build, and so does a fixed one that is still in the baseline:

```bash
uv run mypy | uv run mypy-baseline filter
# after fixing errors, shrink the baseline and commit it
uv run mypy | uv run mypy-baseline sync
```

## Cases

Reports, appeals, badge requests, staff complaints and map review share one core
(`src/xcore_discord_bot/cases/`). Everything is off by default. The core ships without flow
modules and without the protocol 0.15 transport; those are separate packages. A switch that is
on without its flow module or with a wrong Discord setup logs the reason and leaves that flow
off; the rest of the bot, and the other flows, keep running.

Environment variables:

- `CASES_REPORTS_ENABLED`, `CASES_APPEALS_ENABLED`, `CASES_BADGES_ENABLED`,
  `CASES_COMPLAINTS_ENABLED`, `CASES_MAPS_ENABLED`, `CASES_APPLICATIONS_ENABLED`: `false`. One
  switch per flow. Turn applications on only after the Redis ACL lets nothing but the website
  write `xcore:evt:cases:application`: the bot trusts the Discord ID in that event.
- `CASES_PANEL_CHANNEL_ID`: `0`. The public panel and the parent of private user threads.
- `CASES_STAFF_FORUM_ID`: `0`. Private forum for reports, appeals and badge requests.
- `CASES_SENIOR_FORUM_ID`: `0`. Senior-only forum for complaints.
- `CASES_COMPLAINT_THREAD_CHANNEL_ID`: `0`. Parent of complaint user threads; `0` uses the
  panel channel. No non-senior role may have Manage Threads there.
- `CASES_BLACKLIST_ROLE_ID`: `0`. Members with this role cannot open cases from Discord.
- `CASES_STAFF_LOCALE`: `en` (`en`, `ru`, `uk`). Language of staff cards. Map cards are
  public and use the author's language.
- `CASES_OPEN_COOLDOWN_SECONDS`: `60`. Per Discord user and kind.
- `CASES_MAX_OPEN_PER_USER`: `3`. Open cases per Discord user and kind.
- `CASES_REPORT_BURST_LIMIT`: `20`, `CASES_REPORT_BURST_WINDOW_SECONDS`: `600`. Used by the
  report flow.
- `CASES_APPEAL_COOLDOWN_DAYS`: `14`. Used by the appeal flow.
- `CASES_BADGES_REQUESTABLE`:
  `translator,map-maker,contributor,bug-finder,event-winner,veteran,developer`. Used by the
  badge flow.
- `CASES_EVIDENCE_RETENTION_DAYS`: `180`. Chat evidence of a closed case is cleared after this.
- `CASES_REPORTER_COOLDOWN_SECONDS`: `60`. Cross-server reporter cooldown. Keep it at or below every
  server's `[cases.reports] cooldown_seconds`, or a report the server accepted is refused later.
- `CASES_NOTICE_TTL_DAYS`: `30`. Lifetime of an undelivered in-game notice.
- `CASES_APPLICATIONS_FORUM_ID`: `0`. Private forum for staff applications, visible only to
  the roles of the positions.
- `APPLICATIONS_CONFIG_PATH`: blank. TOML file with the positions people can apply for; the
  format is in [`cases/positions.py`](src/xcore_discord_bot/cases/positions.py) and an example
  in [`docs/applications.example.toml`](docs/applications.example.toml).
- `DISCORD_MAPS_FORUM_ID`: `0`. The existing public maps forum.
- `MAPS_TAG_WAITING`, `MAPS_TAG_ACCEPTED`, `MAPS_TAG_REJECTED`: `Waiting`, `Accepted`,
  `Rejected`. Tag names in the maps forum; they must already exist there.
- `MAPS_IGNORED_TAGS`: `Report a map,Balance a map`.
- `MAPS_TAG_PROFILES`: `Tower Defence=tower-defense,PvP=pvp,Survival=survival,Attack=attack`.
- `MAPS_MAX_FILE_BYTES`: `4194304`.
- `DISCORD_MAP_MAKER_ROLE_ID`: `0`. Discord role given with the Map Maker badge.
- `DISCORD_MAPS_LOG_CHANNEL_ID`: `0`. Staff channel that gets one line per map upload, accepted
  review, removal and restore, in `CASES_STAFF_LOCALE`. Removals keep their copy of the file in
  the channel the command was used in either way.

A channel or role id of `0` or blank means "not configured". Staff roles are the existing
admin, general-admin (head-admin) and map-reviewer settings.

At start-up each switched-on flow is checked: channel types and guild, that the staff forum is
hidden from `@everyone` and visible to the staff roles, that the complaint forum is visible to
senior roles only, and the bot's permissions (view, send, send in threads, read history, manage
threads; create private threads in the panel channel). The staff forums need the tags `Report`,
`Appeal`, `Badge`, `Complaint`, `Application`, `Open`, `Taken`, `Resolved`, `Rejected`; the bot
creates the missing ones if it has Manage Channels there, otherwise the log names them. The
applications forum needs no panel channel; it must be hidden from `@everyone` and visible to
every role named in the positions config.

Commands (registered only while at least one switch is on):

- `/cases panel publish` (head admin) publishes the panel, or edits the published message in
  place. After that the bot keeps it up to date by itself when switches change.
- `/cases find` (any staff role), `/cases reopen` and `/cases subject` (head admin). On an
  application these follow the roles of its position instead.
- `/applications open|close <position>` (the position's deciders) override `open` from the
  config. The bot writes the positions to `case_settings`, where the website reads them.
  At start-up it also creates the views the website reads instead of the collections:
  `web_application_cases` (an applicant's status, without votes, answers or staff names),
  `web_bans` and `web_mutes` (`uuid` and `expire_date` only), and `web_ban_audit` (when and
  whom `moderation_audit` banned). The bot's Mongo user needs the
  `createCollection` and `collMod` actions for that.
- `/language` and the panel's language button store a person's language choice. Without a
  choice the bot follows the language of their Discord client.

Case numbers start at 2001, above the numbers of the old ticket bot.

With every switch off no command, daemon, listener or database write of this feature runs. A
panel published earlier keeps its buttons; they answer that the feature is unavailable. Remove
that message by hand if the switch-off is permanent.

Flow modules are written against the [flow and transport contract](src/xcore_discord_bot/cases/README.md);
[`tests/cases_dummy_flow.py`](tests/cases_dummy_flow.py) is a complete minimal flow.

## License

[Apache-2.0](LICENSE), see also [NOTICE](NOTICE).
The original [MIT notice](LICENSE.MIT) is retained for code received under MIT.
