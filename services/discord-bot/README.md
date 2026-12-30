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
  - `/maps search [query] [mode] [size] [server]` looks on every live server at once, by map name,
    author, Discord creator or file; without a query it lists every map that fits the filters. The
    same map on several servers is one row. Exact names come first, then beginnings of words, then
    the rest, equal ones by rating; a typo is forgiven when nothing else fits. The footer names the
    servers that were searched and the ones that did not answer; a server that is off is not
    searched. A list is reused for a minute
  - `/maps top [order] [mode] [server]`: best rated, most popular or most disliked maps;
    `/maps random [mode] [size] [server]`: any map the players do not dislike;
    `/maps mine`: the caller's maps and their votes, only for them. A map is theirs when they were
    named its creator at the upload, or else when its author is the nickname of an account linked
    to them
  - `/map <map> [server]` → the card of one map: author, size, mode, rating, Discord attribution,
    the other servers that have it, and its thumbnail (`maps.preview`: the server draws it and
    leaves the PNG in Redis as a blob).
    The **Detailed render** button asks the server for the map file (`maps.file`) and the
    map renderer for a render (`maps.render`, [services/map-renderer](../map-renderer)). Anyone
    can press it, once every 30 s per person for a new render; one already drawn is shown again
    at once (see [docs/map-images.md](docs/map-images.md))
  - `/maps remove <server> <map>` → `maps.remove`. The private confirmation shows the map's card
    and other installed files with the same map. Before removing, the bot asks the server for the
    file (`maps.file`) and posts it in the channel; it removes only the file the reviewer saw
    (`expectedContentHash`), and a server at protocol 0.19.0 also sets the file aside in its
    trash. The **Restore** button (`discord.maps.review`) asks the server to put its own copy back with
    its attribution (`maps.restore`), else uploads the posted copy under the same name, unless
    another file took the name since
  - `/maps trash <server>` (`discord.maps.review`) → `maps.trash.list`: files the server set aside when
    they were removed or replaced by an upload; picking one puts it back (`maps.restore`)
  - `/maps review [server] [replaces]` → starts the review of a post in the maps forum, or of
    its newest file when the last review is closed. `server` and `replaces` name the installed
    map the post updates, for maps put on a server before their post was reviewed
  - `/maps rollback` (in a map post, `discord.maps.review`) → puts an earlier accepted revision of the
    post's map back under the installed name
  - `/maps install <server> [replace]` (in a map post, `discord.maps.review`) → installs the post's
    newest accepted revision on one more server, or updates that server's file from the post.
    The file from the post (`thread_id` in its attribution) is updated in place; a server
    without it gets the accepted file name, unless it has a map like it, then `replace` names
    the map it replaces. Accepting an update offers to update every other server with the post's
    map too, each written and reported separately
  - `/maps freeze [server] [reason]`, `/maps unfreeze <server>` (`discord.maps.review`) → a frozen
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
    and author (`discord.maps.review`)
  - Inside a map post, `/maps upload` of the file that post has under review uploads nothing
    and points at the review's card instead
  - `/subnet list|check|allow|deny|remove|reload|import|sweep <server>` (`discord.subnets.manage`; protocol 0.6.0)
- Rating seasons (Mini-PvP and HexedCore ladders; protocol 0.9.0):
  - consumes `xcore:evt:rating:season-started|season-ending-soon|season-ended|season-rescheduled`
    and posts each announcement once to `DISCORD_SEASONS_CHANNEL_ID` (podium winners are mentioned)
  - `/season info [ladder]`, `/season top <ladder> [season]`
  - `/season extend|end-at|end-now <ladder>` (`discord.seasons.manage`) → `rating.season.reschedule.request`
  - `/season prize set|clear|list|delivered` (`discord.seasons.manage`): a `badge` prize is unlocked by the game server when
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
- `/servers`, `/online [server]`: who plays where, with a menu that opens the card of the map a
  server plays now. Both are public, so `/online` shows players only
  as far as their in-game visibility setting lets others see them, and leaves out those who hide
  their server when it could be told anyway. `DISCORD_SERVERS_BOARD_CHANNEL_ID`
  adds one message with the live servers that the bot updates every minute
- Command descriptions and the replies about players, servers, maps, links and moderation are in
  English, Russian and Ukrainian, by the choice made with `/language`, else by the Discord client.
  `/subnet`, `/admin`, `/reset-password`, `/badge`, `/staff` and the season management commands
  still answer in English
- Moderation/admin slash commands (Mongo-backed):
  - `/player <player>`: everything staff ask about one player on one private card: profile, what
    is in force, what came before (with `discord.moderation.audit`), other linked accounts and the
    cases the caller may open, with buttons to ban, mute, warn, lift and look further
  - `/stats`, `/search` (a menu under the list opens a profile), `/bans`
  - `/ban`, `/unban`, `/mute`, `/unmute`. `/ban` first shows the moderator, and nobody else, who
    gets banned, until when and what the player was punished for before; the channel sees the
    result. **Undo** under a mute lifts that mute only, not one given since. Game servers read the
    mutes of online players again every 20 seconds or so, so a mute lifted or shortened here ends
    there that soon
  - every message in the bans and mutes logs has **History**, **Lift** and **Change duration**;
    they keep working after a restart and ask for the same permissions as the commands
  - right click on a member → **XCore profile**, **Punishments**; on a message → **Report** (while
    reports are switched on): it is about the author's linked account, which only staff see, or
    about the player when the message is a line of the game's chat
  - an empty player field suggests who is online, `/unban` and `/unmute` suggest who is banned or
    muted, and `reason` offers ready-made reasons in the moderator's language
  - `/warn`, `/unwarn`, `/warns`: a game server gives and takes back the warn, so one has to be
    online. Design: [`warns-design-spec.md`](../../plugins/xcore/docs/architecture/warns-design-spec.md)
  - `/unban-ip <ban>`: lifts only the IP of one ban (`B-123`), the UUID stays banned; appeals have the same
    action as the **Release IP** button (resolution `ip_released`)
  - `/admin add|remove|sync`, `/reset-password`
  - `/badge grant|revoke`

## Environment variables

Required:

- `DISCORD_BOT_TOKEN`
- `DISCORD_GUILD_ID` (must match `discord.guildId` in `permissions.toml`; slash commands sync to this guild)
- `DISCORD_PRIVATE_CHANNEL_ID`
- `PERMISSIONS_CONFIG_PATH` (path to the shared `permissions.toml`)
- `PERMISSIONS_RPC_SERVER` (exact name of the server answering security RPCs; it also unlinks
  accounts of offline players)

Optional:

- `DISCORD_CLEAR_STALE_COMMANDS` (default: `false`; one-shot cleanup of stale global/guild slash commands before sync)
- `DISCORD_SEASONS_CHANNEL_ID` (default: `0`; season announcements are disabled while it is `0`)
- `DISCORD_BANS_CHANNEL_ID`, `DISCORD_MUTES_CHANNEL_ID`, `DISCORD_VOTEKICKS_CHANNEL_ID` (default: `0`;
  the matching log is disabled while it is `0`)
- `DISCORD_SERVERS_BOARD_CHANNEL_ID` (default: `0`; no board while it is `0`). Channel of the live
  server list; the bot needs View Channel, Send Messages, Embed Links and Read Message History there
- `DISCORD_SERVERS_BOARD_LOCALE` (`en`, `ru`, `uk`; default: `en`; language of that message)
- `DISCORD_ERROR_LOG_CHANNEL_ID` (unset by default; failed slash commands are reported there with their error id)
- `STATS_MATERIALIZED` (default: `false`; read profiles from `player_totals`, see the plugin's
  [player statistics rollout](../../plugins/xcore/docs/player-statistics.md))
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
and remembered devices, and the reply tells staff how the member gets a setup code: a game console
runs `perm user <player> enroll` while the member is online, and they set a new password with
`/staff-setup`. The bot does not write `is_admin`, `admin_source`, `password_hash`, or
`permission_grants`, including during account merges. `/admin add|remove <player> <role>` gives
or takes a Discord role bound in `discord.bindings` and then syncs the member's game roles.
`/admin sync` fetches all linked accounts.

## Bot permissions

Who may use which command comes from the same `permissions.toml`: a role lists the bot's
`discord.*` permissions next to its game nodes, and the Discord roles bound to it get both. One
place to give a staff position its rights, in the game and in Discord. The game skips the
`discord.*` rules and the bot reads nothing else, so `xcore.*` gives nothing in the bot and
`discord.*` nothing in the game. Only `*` covers both.

```toml
[roles.moderator]
weight = 10
permissions = [
  "xcore.moderation.mute", "xcore.moderation.unmute", "xcore.moderation.kick",
  "discord.moderation.mute", "discord.moderation.unmute", "discord.cases.review",
]

[roles.admin]
weight = 50
parents = ["moderator"]
permissions = ["xcore.*", "-xcore.permissions.manage", "mindustry.admin",
               "discord.players.*", "discord.moderation.*", "discord.badges.manage"]

[roles.head-admin]
weight = 90
parents = ["admin"]
permissions = ["discord.*"]

[roles.map-reviewer]
weight = 5
permissions = ["discord.maps.review"]   # Discord only: no game rights, no /login
```

| Permission | Gives |
|---|---|
| `discord.players.private-info` | `/player`, `/search`, other people's `/stats`, the private fields of a profile, **XCore profile** and **Punishments** in the member menu |
| `discord.players.merge` | `/merge_player` |
| `discord.moderation.audit` | `/bans`, `/audit`, the history buttons under profiles and logs, past punishments on the `/player` card and in the `/ban` question |
| `discord.moderation.ban` | `/ban`, the ban buttons and **Change duration** of a ban |
| `discord.moderation.unban` | `/unban`, `/unban-ip`, `/pardon`, **Lift ban** |
| `discord.moderation.mute` | `/mute`, the mute buttons and **Change duration** of a mute |
| `discord.moderation.unmute` | `/unmute`, **Lift mute** |
| `discord.moderation.warn` | `/warn`, `/warns`. A warn can mute or ban by the warn ladder, whatever else the member may do |
| `discord.moderation.unwarn` | `/unwarn` |
| `discord.moderation.alts` | `/alts` and the **Linked accounts** button of `/player`, reports and appeals; the game servers log every lookup |
| `discord.cases.review` | taking reports and appeals |
| `discord.cases.senior` | complaints, `/cases reopen`, `/cases subject`, `/cases panel publish`, releasing someone else's case |
| `discord.badges.manage` | `/badge`, badge requests |
| `discord.maps.review` | the changing `/maps` commands, map reviews, **Restore**, renders without the wait |
| `discord.subnets.manage` | `/subnet` |
| `discord.seasons.manage` | `/season extend`, `end-at`, `end-now`, `prize` |
| `discord.staff.manage` | `/admin add`, `remove`, `sync`, `/reset-password`, `/staff access` for someone else |
| `discord.staff.activity` | `/staff activity` |
| `discord.debug` | `/test-error` |

Discord shows the staff-only commands only to members with its **Timeout Members** permission.
That is about the command menu, not about access: the table above decides who may run them.
Staff whose Discord roles lack that permission get the commands back in Server Settings →
Integrations → the bot, by allowing their role there. `/maps`, `/season` and `/staff` have parts
for everyone and stay visible.

The rules work as in the game: the most specific rule wins (`discord.moderation.ban` over
`discord.moderation.*` over `*`), and of two equally specific rules from the member's roles the
denial. Two things differ, because the bot is not a game server:

- the `server` of a binding is not looked at. It limits where the role works in the game; its
  `discord.*` rules always work in Discord;
- a member with Discord's **Administrator** permission, and the guild owner, may use every
  command. They can change the guild's roles and channels anyway, so refusing them protects
  nothing. Conflicts of interest in cases still apply to them.

Staff hand out roles with `/admin add|remove` only below their own: the role's `weight` must be
lower than the highest weight among the roles they hold (Discord administrators excepted), as in
the game's hierarchy. Application positions keep their own `deciders` and `veto_roles`
(`APPLICATIONS_CONFIG_PATH`).

A refused command names the missing permission and the roles that have it. `/staff access
[member]` lists every permission, whether the member has it and which role and rule decided.
The bot reads the file at start: restart it after a change. A rule naming an unknown `discord.*`
permission, an unknown parent or a cycle stops it, as such a file stops the game.

Game roles held through `perm user ... role add` (grants in the database) do not count in the
bot; only Discord roles do. Neither gives a login to the game.

### Moving from `DISCORD_*_ROLE_ID`

`DISCORD_ADMIN_ROLE_ID`, `DISCORD_GENERAL_ADMIN_ROLE_ID` and `DISCORD_MAP_REVIEWER_ROLE_ID` are
gone, and the bot does not start while one is set. Before upgrading, bind each of those Discord
roles in `permissions.toml` (a binding per role; a role may be bound to a role with no game
nodes) and give it what it had:

| Old setting | Permissions it had |
|---|---|
| `DISCORD_ADMIN_ROLE_ID` | `discord.players.*`, `discord.moderation.*`, `discord.cases.review`, `discord.staff.manage`, `discord.badges.manage`, `discord.subnets.manage`, `discord.debug` |
| `DISCORD_GENERAL_ADMIN_ROLE_ID` | `discord.staff.manage`, `discord.badges.manage`, `discord.subnets.manage`, `discord.seasons.manage`, `discord.staff.activity`, `discord.cases.senior` |
| `DISCORD_MAP_REVIEWER_ROLE_ID` | `discord.maps.review` |

Apply each row to the role the setting stood for, unset ones included: an unset
`DISCORD_GENERAL_ADMIN_ROLE_ID` or `DISCORD_MAP_REVIEWER_ROLE_ID` meant the admin role. With only
`DISCORD_ADMIN_ROLE_ID` set, that one role gets all three rows. Where two settings held the same
id, that role gets both rows; distinct ids stay distinct roles.

Then remove the variables, deploy the file to the game servers too (`perm reload`) and restart
the bot. The cases start-up check now expects the staff forum to be visible to the roles with
`discord.cases.review`, `discord.cases.senior` or `discord.badges.manage`, and the complaint forum
to the roles with `discord.cases.senior` only.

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

A channel or role id of `0` or blank means "not configured". Staff roles are the roles that
have the case permissions in `permissions.toml` (see [Bot permissions](#bot-permissions)).

At start-up each switched-on flow is checked: channel types and guild, that the staff forum is
hidden from `@everyone` and visible to the staff roles, that the complaint forum is visible to
senior roles only, and the bot's permissions (view, send, send in threads, read history, manage
threads; create private threads in the panel channel). The staff forums need the tags `Report`,
`Appeal`, `Badge`, `Complaint`, `Application`, `Open`, `Taken`, `Resolved`, `Rejected`; the bot
creates the missing ones if it has Manage Channels there, otherwise the log names them. The
applications forum needs no panel channel; it must be hidden from `@everyone` and visible to
every role named in the positions config.

Commands (registered only while at least one switch is on):

- `/cases panel publish` (`discord.cases.senior`) publishes the panel, or edits the published message in
  place. After that the bot keeps it up to date by itself when switches change.
- `/cases find` (any case permission), `/cases reopen` and `/cases subject`
  (`discord.cases.senior`). On an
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
