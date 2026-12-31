## XCore-plugin
#### Description
Multifunctional plugin for XCore Mindustry servers. Provides player profiles, cross-server chat, moderation, map voting, Discord linking, badges, private messaging, real-time translation, and a full menu-driven UI.

## Features

### Player Profile & Statistics
- Persistent player profiles with total playtime, PvP rating, and Hexed progression. Play time stops counting after 5 minutes without moving, aiming, shooting, chatting or building.
- Rich profile menu (`/player`, `/stats`) showing account creation date, formatted playtime, per-mode statistics cards (PvP, survival, Hexed, tower defence, Red vs Blue, events, building), recent matches and rank details.
- Materialized player statistics (`[statistics]`, off by default): each match is saved with every participant's result in one transaction, and profiles read stored totals. Policy and rollout: [docs/player-statistics.md](docs/player-statistics.md).
- Match history menu (`/matches`).
- Rating seasons with podiums, prizes and ending-soon notices (`/season`, console `season …`).
- Player settings menu (`/settings`) with chat visibility toggles and language preferences, saved in the background.
- Paginated `/top` leaderboard menu with cached rankings and a season switcher.
- In-game leaderboard toggle (`/lb`).

### Badges
- Unlockable player badges: Developer, Translator, Map Maker, Contributor, Bug Finder, Event Winner, and Veteran.
- Badge browser showing locked, unlocked, and active states.
- Player-selectable active badge (`/badge set <id>`) with Mindustry `Iconc` glyph rendering.
- Admin grant/revoke commands for badge management.

### Chat & Social
- Team chat (`/t <message>`) and global cross-server chat (`/g <message>`).
- Configurable real-time translation pipeline with ordered fallback providers, caching, and metrics.
- Per-player translator language selection (`/tr <language>`) with `auto` detection.
- Translation stats command (`trstats`) for server console.
- Discord linking with one-time codes (`/discord link`, `/discord status`, `/discord unlink`).
- Private messaging with inbox, reply, and block/unblock flows (`/msg`, `/reply`, `/inbox`).
- Server network browser (`/servers`, `/hub`).
- Friends across the network: requests, who is online and where, joining a friend's server and inviting friends to yours, with per-player privacy (`/friends`, `/friend`, `/join`, `/invite`).

### Maps & Voting
- Map reputation system (`/like`, `/dislike`).
- Rock The Vote (`/rtv [map]`) for map changes, with admin-forced variant (`/artv`).
- Vote new wave (`/vnw`) for progression, with admin variant (`/avnw`).
- Map browser (`/maps`) and map statistics (`/map`). The game-over menu names the map that is about to load.
- The rotation remembers the last 5 maps played across restarts; map ratings it uses are read at round start.
- A map is its Discord forum post: every file a review of one post installed, on any server and under any name, belongs to one map.
- Map uploads, removals and restores over the `maps.*` RPC, with conditional writes by SHA-256. Removed and replaced files go to the server's map trash (`[maps.trash]`).
- Map inspection on upload (`[maps.checks]`), and map previews and files for Discord, served through Redis blobs.
- Map identity audit tooling for legacy vote collision detection.

### Moderation
- Ban, mute, unban, and unmute by player `#ID` or identifier.
- Temporary bans with duration support (e.g., `1d`, `30m`). Bans have numbers (`B-123`); `/unbanip` lifts only the IP of one ban.
- Warns (`/warn`, `/unwarn`, `/warns`): numbered (`W-12`), counted for `moderation.warns.active_days`, shown to the player at once or at their next join on any server. The warn ladder (`[[moderation.warns.steps]]`, empty by default) can mute or ban after enough of them. Also from Discord. Design: [`docs/architecture/warns-design-spec.md`](docs/architecture/warns-design-spec.md).
- Mutes are checked against an in-memory cache. While a player's mute is still unknown (cold cache or MongoDB down), their chat is refused.
- Moderation audit history tracking actor, reason, and timestamps (`/audit`).
- Player reports (`/report`, `[cases.reports]`, off by default) and case notices that tell a player how their report or appeal ended.
- Votekick (`/votekick <target> <reason>`) with playtime requirements; only online players can be targeted. Accounts of one person have one vote between them.
- Account merges from the console (`merge-player`), following the shared merge definition in [`protocol/storage/merges`](../../protocol/storage/merges/README.md).
- Ingress connection validation pipeline for join-time security checks.
- Linked-accounts ledger (`[moderation.alts]`, off by default): records each join under keyed hashes of the device and address, links accounts by device, address, subnet or Discord, and tells staff (or, in `enforce` mode, keeps out) a new account of a banned player. It also refuses to change an account's Discord link from a device and network the account is not known by, and gives linked accounts one vote in a votekick. `/alts`, `alts`, `alts-mark`, `alts-report`; the bot's `/alts` and the "Linked accounts" button on cases. Design: [`docs/architecture/connection-ledger-design-spec.md`](docs/architecture/connection-ledger-design-spec.md).

### Events & Gamemodes
- Event system with voting and dedicated event menus. On the event server the rotation is kept in memory, and a scheduled event starts only if its map is found.
- Hexed mini-game support with rank progression and points. The rank thresholds come from `protocol/storage/hexed-ranks.v1.json`, which the Discord bot reads too.
- MiniPvP with an in-game guide (`/pvp`). Teams are balanced by rating when a map starts, a late joiner takes the smaller team that evens the chances, and the HUD shows each team's chance to win (`[pvp.balance]`).

### Cross-Server Transport
- Redis-based transport backend using the canonical `xcore-protocol` message model.
- Generated Java protocol DTOs for moderation, Discord linking, chat, heartbeat, and maps RPC.
- Remote command execution (`gcmd`) targeting specific servers or all servers.
- Player state synchronization across the network (badges, nicknames, staff grants).
- Telemetry snapshots in Redis for the [metrics gateway](../../services/metrics-gateway) (`[telemetry]`).

### Staff & Permissions
- Staff rights come from roles in `permissions.toml` and the grants of each player; see [Permissions](#permissions-permissionstoml). Console `perm …` commands inspect and change grants.
- Staff login with a password (`/login`). The first password is set with a one-time code from the console (`perm user <player> enroll`, then `/staff-setup`).
- Staff with a linked Discord account get their active minutes on the servers counted per UTC day in `staff_activity`, which the bot's `/staff activity` reads.

### Administration
- Teleport, broadcast and unit commands for staff (`/tp`, `/bring`, `/alert`, `/toast`, `/heal`, `/kill`).
- Runtime command disabling/enabling (`disable-cmd`, `enable-cmd`).
- Runtime feature toggles (`disable-feature`, `enable-feature`) for RTV and vote-new-wave.
- Console configuration editing (`xconfig`, `edit-data`).
- Database info queries (`dbinfo`, `players`, `info`).
- Restart for a rollout (`gg-restart`): an empty server restarts at once, a busy one after its round or as soon as its last player leaves.

## Dependencies
- Java 25+
- MongoDB 6.0+, running as a replica set (match results and merges use transactions)
- Redis (for cross-server transport, caches and map blobs)
- Mindustry v160 (or compatible forks)
- `permissions.toml` next to `secrets.toml`; the server does not start without a usable one

The libraries it uses (`cloud-mindustry`, `FluBundle`, `xcore-ui`, `msav`, `xcore-protocol`) are built from the same commit of this repository.

## Architecture
- **Java 25** with **Gradle Kotlin DSL** build.
- **Avaje Inject** compile-time dependency injection; `XcorePlugin.container` is the shared `BeanScope`.
- **Incendo Cloud** command framework via `cloud-mindustry` for annotation-driven player and console commands.
- **MongoDB** sync and reactive drivers for persistence; repositories handle all database access, and reads and writes run off the game thread. The collections the plugin shares with the bot and the website follow the storage contract in [`protocol/storage`](../../protocol/storage/README.md).
- **Lettuce** Redis client for transport backend.
- **xcore-protocol** generated DTOs for cross-service messaging.
- **xcore-ui** for the reactive server-driven menus.
- Localization via **FluBundle** with locale resolvers and fallback chains.

## Installation
1. Install **Java SDK 25** (or newer).
2. From the root of this repository, build the plugin:
   ```bash
   ./gradlew :plugins:xcore:shadowJar
   ```
   Or take a released jar from [Releases](https://github.com/XCore-mindustry/xcore/releases).
3. Copy `plugins/xcore/build/libs/XCore-plugin-*.jar` to your Mindustry server's `config/mods` folder.
4. Configure your MongoDB and Redis connections in `<server>/config/xcore.toml` (server-local) and `secrets.toml` (global/shared, in your home directory by default). Default templates are automatically generated on first startup.
5. Put `permissions.toml` next to `secrets.toml` and describe the staff roles; see [Permissions](#permissions-permissionstoml).

For local development, `./dev up xcore` at the repository root builds the plugin and starts it with MongoDB and Redis; see the [development guide](../../devtools/README.md).

## Commands

### Player Commands
| Command | Description |
|---------|-------------|
| `/player [target]` `/stats` `/me` `/player-statistics` | Open player profile menu. |
| `/settings [target]` | Open player settings menu. |
| `/players` | Open the list of online players. |
| `/matches` | Open your match history. |
| `/observer` `/spectate` | Enter spectator mode. |
| `/suicide` | Destroy your current unit if you are stuck. |
| `/lb` | Toggle in-game leaderboard. |
| `/top` | Open paginated rankings menu; rating categories have a season switcher. |
| `/season` `/seasons` | Show the current rating season, time left, your standing and the previous season's winners. |
| `/t <message>` | Send a team chat message. |
| `/g <message>` | Send a global cross-server chat message. |
| `/discord` | Open Discord linking menu. |
| `/discord link` | Generate a Discord link code. |
| `/discord status` | Check Discord link status. |
| `/discord unlink` | Unlink Discord account. |
| `/tr <language>` | Set translator language (`off`, `auto`, or language code). |
| `/badge` | Open badge browser. |
| `/badge clear` | Clear active badge. |
| `/badge set <id>` | Set active badge. |
| `/event` | Open event menu. |
| `/events [page]` | Browse events. |
| `/servers [category]` `/hub` `/play` `/lobby` | Open the XCore server network browser. |
| `/pvp` `/pvp info` `/pvp guide` | Open the MiniPvP guide. |
| `/report [target]` | Report a player to the staff (when `cases.reports.enabled`). |
| `/help [page]` `/commands [page]` | Open help menu. |
| `/main` `/xcore` `/m` | Open main XCore menu. |
| `/information` `/info` | Open information menu. |
| `/map` `/map-stats` `/map-statistics` | Show current map statistics. |
| `/map <map>` | Show statistics for a specific map. |
| `/maps [page]` `/map-ui [page]` | Browse available maps. |
| `/rtv [map]` | Vote to change the map. |
| `/vnw` | Vote for a new wave. |
| `/like` `/+` | Like the current map. |
| `/dislike` `/-` | Dislike the current map. |
| `/votekick <target> <reason>` | Start a votekick. |
| `/alts <target> [--all]` | Accounts linked to a player (`xcore.moderation.alts`); `--all` adds same-subnet links. Every lookup is logged. |
| `/vote <choice>` | Vote `yes`/`no` (or `c` to cancel as admin). |
| `/msg <id> <message>` | Send a private message. |
| `/reply <message>` | Reply to the last private message. |
| `/inbox` | Open message inbox. |
| `/inbox unread` | Show unread message count. |
| `/inbox blocked` | Show blocked players. |
| `/inbox block <id>` | Block a player. |
| `/inbox unblock <id>` | Unblock a player. |
| `/friends` `/f` | Open your friends: who is online and where, players here to add, requests, and what friends see of you. |
| `/friend add\|remove\|accept\|deny\|cancel <player>` | Send, answer or take back a friend request, or remove a friend. `<player>` is a name, `#id` or `@username`. |
| `/join <player>` `/follow` | Move to the server a friend is playing on, if they show it. |
| `/invite <player>` | Ask a friend on another server to come to yours (once a minute per friend). |
| `/perm me` | Show the roles you hold on this server. |
| `/login <password>` | Log in as staff. Without a password set, it answers with how to get a setup code. |
| `/staff-setup <code> <password>` | Set your first staff password with the code the console sent you. |
| `/logout` | Log out from admin. |

### Admin Commands (in-game)
Each command needs the permission node shown; staff get nodes from their roles after `/login`.

| Command | Node | Description |
|---------|------|-------------|
| `/ban <target> <period> [reason]` | `xcore.moderation.ban` | Ban a player by `#ID`. The period defaults to days and is at most 1000 days; `perm` bans permanently. |
| `/unban <target>` | `xcore.moderation.unban` | Unban a player by `#ID`. |
| `/unbanip <ban>` | `xcore.moderation.unban` | Lift only the IP of ban `B-123`; the banned account stays banned by UUID. |
| `/mute <target> <period> [reason]` | `xcore.moderation.mute` | Mute a player by `#ID`. The period defaults to hours. |
| `/unmute <target>` | `xcore.moderation.unmute` | Unmute a player by `#ID`. |
| `/warn <target> <reason>` | `xcore.moderation.warn` | Warn a player by `#ID`. A warn can mute or ban by the warn ladder. |
| `/unwarn <warn>` | `xcore.moderation.unwarn` | Take back an active warn by its number (`W-12`). |
| `/warns <target>` | `xcore.moderation.warn` | A player's active warns. Without a target, anyone sees their own. |
| `/audit [target]` | `xcore.moderation.audit.others` | Open the moderation audit of a player, or your own. |
| `/set-team [id] [pid]` | `xcore.admin.set-team` | Move a player to a different team. The admin menu's change-team action does the same. |
| `/tp <destination>` `/teleport` `/goto` | `xcore.admin.tp` | Teleport yourself to a player. |
| `/bring <targets>` | `xcore.admin.tp` | Teleport players to your position. |
| `/tpto <targets> <destination>` | `xcore.admin.tp` | Teleport players to another player. |
| `/tppos <targets> <x> <y>` | `xcore.admin.tp` | Teleport players to tile coordinates. |
| `/alert <targets> <message>` | `xcore.admin.broadcast` | Show an announcement banner to players. |
| `/toast <targets> <message>` | `xcore.admin.broadcast` | Show a warning toast to players. |
| `/announcement [key]` | `xcore.admin.broadcast` | Broadcast a periodic announcement by key, or the next one in rotation. |
| `/heal [targets]` | `xcore.admin.heal` | Heal units, or your own. |
| `/killunits <targets>` | `xcore.admin.kill` | Kill units (`@s`, `@a`, `@p`, `@r`, `@e[...]`, player names). |
| `/kill <targets>` | `xcore.admin.kill` | Kill players. |
| `/artv [map]` | `xcore.maps.force-rtv` | Force an RTV vote. |
| `/avnw` | `xcore.maps.force-vnw` | Force a vote-new-wave session. |

### Console Commands
| Command | Description |
|---------|-------------|
| `exit` | Terminate the server. |
| `set-team <id> <pid>` | Move a player to a team. |
| `set-gamemode <name>` | Change server gamemode (`survival`, `sandbox`, `attack`, `pvp`). |
| `redis-reload` | Reload Redis transport connection. Not needed after an outage: the server reconnects by itself. |
| `transport-reload` | Reload transport backend. |
| `gg-restart [state]` | Restart the server now if it is empty, otherwise after its round or as soon as its last player leaves. `gg-restart false` disarms it before the countdown starts. `gcmd gg-restart` covers every server in a rollout. |
| `db-delete-bots` | Delete players with <2 minutes playtime. |
| `audit-map-votes` | Audit legacy map identity collisions. |
| `minipvp-calibration [matches]` | Set the MiniPvP win chances against the latest rated matches (default 1000, up to 5000): chance bands, Brier score, favourite and team-size checks. Read-only. |
| `gcmd <command>` | Execute a command on remote servers (`gcmd --targets mini-pvp,mini-hexed -- say hello`). |
| `disable-cmd <command>` | Disable a command at runtime. |
| `enable-cmd <command>` | Re-enable a disabled command. |
| `disabled-cmds` | List disabled commands. |
| `alts <target> [--all]` | Accounts linked to a player by device, address or Discord. Logged. |
| `alts-mark <first> <second> confirm\|dismiss\|clear [reason]` | Mark two accounts as one person, as unrelated (also drops the join flags between them), or remove the mark. |
| `alts-report [days]` | What the ledger links and what `enforce` would do, over the last days (default 30). Read-only; use it to pick a mode. |
| `alts-status` | Whether the ledger runs here, its mode, key id and size. |
| `disable-feature <feature>` | Disable a feature (`rtv`, `vnw`, `alts`, `alts-enforce`, `new-year`). |
| `enable-feature <feature>` | Re-enable a disabled feature. |
| `disabled-features` | List disabled features. |
| `xconfig` | Show current server-local XCore configuration. |
| `xconfig <field> <value>` | Edit a server-local config value by TOML path. |
| `edit-data <player> <field> <value>` | Edit a player's database entry. |
| `dbinfo <player>` | Show raw player database JSON. |
| `players` | List online players with IDs and IPs. |
| `info <query>` | Find player info by name/IP/UUID/`#ID`. |
| `help [query]` | Show command help. |
| `trstats` | Show translation pipeline metrics. |
| `tempban <target> <period> [reason]` | Ban by name/UUID/IP/`#ID` for up to 1000 days, or permanently with `perm`. |
| `tempunban <type> <value>` | Unban by `uuid`, `ip`, or `id`. |
| `unbanip <ban>` | Lift only the IP of ban `B-123`; the UUID stays banned. |
| `tempbans [search]` | List active temporary bans with their ban number and IP; the search filters the list. |
| `mute <target> <period> [reason]` | Mute by `#ID`/UUID. |
| `unmute <target>` | Unmute by `#ID`/UUID. |
| `warn <target> <reason>` | Warn by `@username`/`#ID`/UUID. |
| `unwarn <warn>` | Take back warn `W-12`. A mute or ban it led to stays. |
| `warns <target>` | List a player's active warns. |
| `badge grant <player> <id>` | Grant a badge to a player. |
| `badge revoke <player> <id>` | Revoke a badge from a player. |
| `badge list` | List grantable badges. |
| `merge-player <source> <target> [reason]` `merge-account` | Merge the source account into the target (playtime, ratings, points, badges, matches, statistics). The closed account's staff grants are emptied. |
| `stats-rebuild <uuid>` | Queue a rebuild of one player's statistics, or of everyone's with `all`. |
| `stats-audit` | Count match outcomes under the current statistics rules. Read-only. |
| `season list [ladder]` | List rating seasons of every ladder, or of one. |
| `season info <ladder>` | Show the running season: dates, sent notices, reschedules. |
| `season extend <ladder> <duration> [reason]` | Move the season end later (`7d`, `2w`, `1mo`). |
| `season end-at <ladder> <datetime> [reason]` | Set the season end (`2027-01-01` or `2027-01-01T18:00`, season time zone). |
| `season end-now <ladder> confirm [reason]` | End the running season immediately. |
| `season prize list <ladder> [season]` | Show the prizes of a season and who they were granted to. |
| `season prize set <ladder> <places> <kind> <value>` | Add a prize to the running season: `badge <badge-id>` or `custom <text>`. |
| `season prize clear <ladder> <places>` | Remove the running season's prizes within the given places. |
| `season prize delivered <ladder> <season> <place> [note]` | Record that a finished season's place got its prizes. |
| `season prize delivered-to <ladder> <season> <place> <player> [note]` | Record that one player of that place got their prizes. |

#### Permission commands (console)
`<player>` is a `#ID`, UUID, `@username` or nickname. Changes take `--reason "<text>"`. `role add` also takes `--for <period>` and `--server <name>`; `deny` takes `--for <period>` and applies on every server.

| Command | Description |
|---------|-------------|
| `perm user <player> info` | Show a player's roles and denials, where they come from and when they end. |
| `perm user <player> role add <role>` | Give a role from `permissions.toml`. |
| `perm user <player> role remove <role>` | Take away a role given by hand, by name or grant id. |
| `perm user <player> deny <node>` | Take a node (or a wildcard such as `xcore.moderation.*`) away on every server, whatever the roles say. |
| `perm user <player> undeny <grant>` | Lift a denial by its grant id. |
| `perm user <player> reset-password` | Forget a staff password and every remembered device; enroll the player again to set a new one. |
| `perm user <player> enroll` | Send a staff member without a password, connected to this server, a one-time code for `/staff-setup`. |
| `perm check <player> <node>` | Say whether a logged-in player would be allowed a node, and which rule decides. |
| `perm nodes [filter]` | List the permission nodes. |
| `perm roles` | List the roles of `permissions.toml` with their weight and game rules. |
| `perm reload` | Read `permissions.toml` again. A file with an error is refused and the roles in use stay. |
| `perm prune` | Remove expired grants from the database. |
| `perm migrate [--apply]` | Give the role `admin` to everybody whose admin flag came from Discord; only reports without `--apply`. |

## Configuration

Configuration is split into two TOML files:

- **Server-local**: `<server>/config/xcore.toml` — created automatically on first start if missing.
- **Global/shared**: `secrets.toml` — created automatically in the user's home directory if missing, or in the directory configured by `paths.global_config_directory`.

### `xcore.toml` (server-local)

`xconfig` reads and writes this file using TOML-style dotted paths such as `transport.redis.url` or `translation.pipeline`. Runtime toggle paths under `runtime.disabled_commands` and `runtime.disabled_features` are intentionally managed by `disable-cmd` / `enable-cmd` and `disable-feature` / `enable-feature` instead of `xconfig`.

| Field | Default | Description |
|-------|---------|-------------|
| `version` | `1` | Config schema version for future migrations. |
| `statistics.enabled` | `false` | Write materialized player statistics. See [docs/player-statistics.md](docs/player-statistics.md). |
| `statistics.read_enabled` | `false` | Read profiles from the stored totals. Turn on after the initial backfill. |
| `statistics.history_owner` | `map` | Who records match history: `map` for ordinary servers and MiniPvP, `external` for HexedCore-owned rounds. Any other value stops the boot. |
| `server.name` | `server` | Server identity name used for transport routing and cross-server recognition. Also picks the statistics category of some modes (`tower-defence`, `rvsb`). |
| `server.display_name` | `""` | Name the information menu shows in place of `server.name`. |
| `server.public_host_override` | `""` | Public host/IP override. Leave blank for auto-detect. |
| `server.player_limit` | `30` | Base player slot limit. Staff do not count toward this limit. |
| `server.game_started_timer` | `true` | Whether the game-start timer is active. |
| `server.auto_start` | `false` | Host a random map one frame after the server finishes loading, as the vanilla `host` command does. |
| `server.auto_start_gamemode` | `survival` | Gamemode for auto-start (`survival`, `attack`, `pvp`, `sandbox`). |
| `server.ingress_handshake_budget_millis` | `2000` | Most time one connection handshake may hold the game thread while join checks run. |
| `server.ingress_failure_mode` | `closed` | `closed`: each join check fails the way it declares. `open`: a failed check admits the connection. |
| `pvp.balance.enabled` | `true` | MiniPvP: place players by rating when a map starts and when someone joins a running round. A reconnecting player returns to their team. |
| `pvp.balance.shadow` | `false` | Work the line-ups out and log them, but leave the teams as the game makes them. |
| `pvp.balance.max_spread_percent` | `10` | Line-ups whose win chances are at most this many points apart stay as the game makes them (10 keeps 45% against 55%). |
| `pvp.balance.provisional_matches` | `5` | Players with fewer rated matches this season are spread by count, not by rating. |
| `pvp.balance.show_odds` | `true` | Show each team's chance to win in the HUD. |
| `pvp.balance.upset_percent` | `35` | Announce a win by a team whose chance at the start was below this; `0` turns it off. |
| `pvp.balance.excluded_maps` | `[]` | Map names whose teams stay as the game makes them (case and colours ignored). |
| `paths.global_config_directory` | `""` | Override directory for `secrets.toml` and `permissions.toml`. Leave blank to use the user's home directory. |
| `permissions.trust_native_admins` | `false` | Let an entry of the game's own admin list hold the `admin` role on this server. For local and dev servers only. |
| `discord.channel_id` | `0` | Discord channel ID for server relay output. Decimal digits only; a leading zero (invalid TOML) fails at startup. |
| `discord.website_link_url` | `""` | Account website the Discord link menu and command point players to. |
| `transport.redis.url` | `redis://127.0.0.1:6379` | Redis connection URI for the transport backend. |
| `transport.redis.group_prefix` | `xcore:cg` | Consumer group prefix for Redis streams. |
| `transport.redis.consumer_name` | `xcore-node` | Unique consumer name within the Redis consumer group. |
| `transport.redis.reclaim.enabled` | `true` | Whether to reclaim pending stream messages on start. |
| `transport.redis.reclaim.min_idle_ms` | `15000` | Minimum idle time (ms) before a message is considered orphaned and reclaimed. |
| `transport.redis.reclaim.batch` | `50` | Maximum number of messages to reclaim per batch. |
| `transport.redis.dlq.enabled` | `true` | Whether failed deliveries are sent to a dead-letter queue. |
| `transport.redis.dlq.max_delivery_attempts` | `3` | Maximum delivery attempts before a message is moved to the DLQ. |
| `transport.redis.dlq.prefix` | `xcore:dlq` | Redis key prefix for the dead-letter queue. |
| `runtime.disabled_commands` | `[]` | Command paths disabled at runtime (for example `["rtv"]`). Prefer dedicated toggle commands for editing this list at runtime. |
| `runtime.disabled_features` | `[]` | Disabled feature keys (`rtv`, `vnw`). Prefer dedicated toggle commands for editing this list at runtime. |
| `event_hub.enabled` | `false` | Whether the current map is the event hub. |
| `event_hub.map_id` | `""` | Internal map identifier for the event hub. |
| `telemetry.enabled` | `false` | Publish telemetry snapshots to Redis for the metrics gateway. |
| `telemetry.node_id` | `""` | Node id of the snapshots. Blank uses `transport.redis.consumer_name`, then the server name. |
| `telemetry.publish_interval_ms` | `15000` | How often a snapshot is published. |
| `telemetry.sample_interval_ms` | `5000` | How often game-thread metrics are sampled. |
| `telemetry.ttl_seconds` | `60` | Lifetime of a snapshot key in Redis. |
| `telemetry.max_compressed_snapshot_bytes` | `131072` | Largest compressed snapshot published. |
| `telemetry.max_uncompressed_snapshot_bytes` | `524288` | Largest uncompressed snapshot published. |
| `announcements.enabled` | `true` | Broadcast periodic announcements. |
| `announcements.interval_seconds` | `360` | Time between announcements. |
| `announcements.first_delay_seconds` | `120` | Delay before the first announcement. |
| `announcements.use_custom_list` | `false` | Use `announcements.messages` instead of the built-in rotation. |
| `announcements.messages` | `["announcement-hub", "announcement-discord", "announcement-help", "announcement-report", "announcement-friends"]` | Localization keys of the announcements. |

#### Translation settings (`[translation]`, `[translation.delivery]`, `[translation.limits]`, `[translation.prefilter]`, `[translation.channels]`, `[translation.cache]`, `[translation.metrics]`, `[translation.llm]`)

| Field | Default | Description |
|-------|---------|-------------|
| `translation.enabled` | `true` | Master switch for the translation pipeline. |
| `translation.pipeline` | `["google"]` | Ordered list of provider IDs to try (for example `["google", "openai"]`). |
| `translation.delivery.mode` | `deadline` | When translated players see a message. `deadline`: the translated line if it is ready within `deadline_millis`, otherwise the original and the translation as a follow-up line `» Name: …` if it arrives within `late_translation_millis`. A line that is probably in the reader's own language already is sent at once; if it was not, the translation follows the same way. `original-first`: always the original at once, the translation as a follow-up. `wait`: the translated line, or the original after `late_translation_millis`. A failed translation always delivers the original. |
| `translation.delivery.deadline_millis` | `1500` | How long `deadline` mode waits before sending the original. |
| `translation.delivery.late_translation_millis` | `10000` | Follow-up lines for translations later than this are dropped. |
| `translation.limits.max_concurrent_requests` | `16` | Provider calls in flight at once; messages beyond that are delivered untranslated. Applied at startup. |
| `translation.limits.author_burst` | `5` | Messages one author can have translated in a burst. |
| `translation.limits.author_refill_per_minute` | `30` | Translated messages an author regains per minute. |
| `translation.limits.request_timeout_seconds` | `45` | Upper bound for one pipeline run across all providers and retries. |
| `translation.prefilter.enabled` | `true` | Skip messages that need no translation. |
| `translation.prefilter.min_letters` | `2` | Messages with fewer letters (after colour tags and icons) are not translated. |
| `translation.prefilter.skip_words` | `["gg", "wp", "ok", "lol", …]` | Whole messages that read the same in every language. |
| `translation.channels.remote_global` | `false` | Also translate global chat relayed from other servers. |
| `translation.channels.discord` | `false` | Also translate chat relayed from Discord. |
| `translation.cache.enabled` | `true` | Whether translation results are cached (in memory and in Redis). |
| `translation.cache.ttl_seconds` | `1800` | Redis cache entry lifetime in seconds. The Redis cache is shared by all servers. |
| `translation.cache.max_text_length` | `500` | Maximum text length eligible for the Redis cache. |
| `translation.cache.memory_entries` | `2000` | Size of the in-process cache in front of Redis; `0` disables it. |
| `translation.cache.memory_ttl_seconds` | `600` | In-process cache entry lifetime in seconds. |
| `translation.metrics.enabled` | `true` | Whether translation metrics are collected. They are kept in memory and flushed to Redis every 15 seconds. |
| `translation.metrics.minute_buckets_enabled` | `true` | Whether per-minute metric buckets are maintained. |
| `translation.metrics.minute_bucket_ttl_seconds` | `21600` | TTL for per-minute metric buckets. |
| `translation.llm.preserve_formatting_tokens` | `true` | Whether Mindustry formatting tokens are preserved when sending text to LLM-based providers. |
| `translation.llm.structured_output_required` | `true` | Whether structured JSON output is requested from LLM providers. |
| `translation.llm.max_input_chars` | `500` | Maximum input characters for LLM translation requests. |
| `translation.llm.max_output_chars` | `1200` | Maximum output characters for LLM translation responses. |
| `translation.llm.strip_control_characters` | `true` | Whether control characters are stripped before translation. |

### `secrets.toml` (global/shared)

This file contains sensitive and shared settings. **It is created automatically** with defaults. The required database settings are `database.mongo_connection_string` and `database.name` under the `[database]` section.

| Field | Default | Description |
|-------|---------|-------------|
| `version` | `1` | Config schema version for future migrations. |
| `database.mongo_connection_string` | `""` | **Required.** MongoDB connection URI (for example `mongodb://localhost:27017`). |
| `database.name` | `""` | **Required.** MongoDB database name (for example `xcore`). |
| `database.read_only` | `false` | When `true`, database writes are suppressed. |
| `database.migration_enabled` | `false` | When `true`, pending migrations run on startup. When `false` and the database is behind, the server runs read-only. See [Database migrations](#database-migrations). |
| `external_links.site_url` | `https://x-core.org/` | Project website URL. |
| `external_links.discord_url` | `https://discord.gg/RUMCCa9QAC` | Public Discord invite URL. |
| `external_links.github_url` | `https://github.com/XCore-mindustry/` | Project GitHub URL. |
| `external_links.donatello_url` | `https://donatello.to/xcore` | Donation page URL. |
| `external_links.weblate_url` | `https://weblate.x-core.org/` | Weblate translation platform URL. |
| `external_links.discord_red_vs_blue_url` | `https://discord.gg/UdnuFetcNt` | Red vs Blue Discord URL. |
| `moderation.votekick.min_play_time_minutes` | `60` | Minimum playtime (minutes) required to start a votekick. |
| `moderation.votekick.ban_duration_minutes` | `30` | Duration of a votekick ban in minutes. |
| `moderation.votekick.vote_duration_seconds` | `60.0` | How long a vote session remains open. |
| `moderation.warns.active_days` | `30` | Days a warn counts after it was given (1 to 3650). A change applies to new warns. |
| `moderation.warns.steps` | `[]` | The warn ladder, for example `[[moderation.warns.steps]]` with `warns = 3`, `action = "mute"` (or `"ban"`) and `duration = "1d"` (whole numbers with `s`, `m`, `h`, `d`, `w`, `y`, up to ten years; a ban can be `"permanent"`). Empty: warns never punish by themselves. A step that cannot be read is skipped with a warning. |
| `moderation.alts.enabled` | `false` | Run the linked-accounts ledger. |
| `moderation.alts.mode` | `watch` | `watch` records only, `notify` tells staff, `enforce` also keeps a new account of a banned player out. `disable-feature alts-enforce` caps one server at `notify`. |
| `moderation.alts.key` | `""` | Secret of at least 16 characters the ledger's hashes are keyed with; the ledger stays off without one. Changing it stops old connection records from matching; existing flags and staff marks stay, and a deny flag holds while its ban does. |
| `moderation.alts.retention_days` | `90` | Records not seen for this long are dropped, except those of banned and flagged accounts (never kept past 365 days). |
| `moderation.alts.shared_ip_accounts` | `8` | An address used by more accounts within 30 days links nobody. |
| `moderation.alts.new_account_minutes` | `60` | Accounts with less play time count as new: only new accounts are kept out. |
| `chat.global.min_play_time_minutes` | `240` | Minimum playtime (minutes) required to use global chat (`/g`). |
| `maps.voting.switch_delay_seconds` | `10` | Delay before switching maps after a successful vote. |
| `maps.trash.retention_days` | `30` | How long removed and replaced map files are kept in the map trash. |
| `maps.trash.max_entries` | `200` | Most files the map trash keeps. |
| `maps.checks.max_file_bytes` | `4194304` | Largest map file the inspection accepts. |
| `maps.checks.max_tiles` | `360000` | Most tiles a map may have. |
| `maps.checks.severities` | `{}` | Severity override (`error`, `warning`, `info`) per finding code, such as `no-core` or `td-road-disconnected`. Unknown codes are ignored with a warning. |
| `maps.checks.profiles.<id>.*` | `tower-defense` profile | Per-mode checks: `road_floor` (`metal-tiles-2`), `border_wall` (`metal-wall-2`), `border_tolerance` (`0.05`), `require_drop_zone_radius_zero` (`true`), and `min_width`, `max_width`, `min_height`, `max_height` (`0` = no bound). |
| `pagination.events_per_page` | `10` | Events shown per page in the event menu. |
| `pagination.maps_per_page` | `10` | Maps shown per page in the map browser. |
| `pagination.commands_per_page` | `6` | Commands shown per page in the help menu. |
| `pagination.private_messages_per_page` | `10` | Messages shown per page in the inbox. |
| `messages.history.max_history` | `16` | Maximum tracked message history per player. |
| `messages.private.max_length` | `300` | Maximum length of a private message. |
| `messages.private.cooldown_seconds` | `10` | Cooldown between private messages from the same player. |
| `messages.private.unread_limit` | `30` | Maximum unread messages retained. |
| `messages.private.blocked_limit` | `100` | Maximum blocked-player entries retained. |
| `rating.seasons.length` | `3mo` | Length of a rating season (`6w`, `90d`, `3mo`, `1y`). |
| `rating.seasons.timezone` | `UTC` | Time zone seasons end in; the end is aligned to midnight there. |
| `rating.seasons.notice_thresholds` | `["7d", "3d", "24h", "1h"]` | When to announce that the season is ending. |
| `rating.seasons.settlement_grace` | `5m` | How long after the end late match settlements are still accepted before the season is archived. |
| `rating.seasons.podium_size` | `10` | Number of places stored in a season's podium. |
| `rating.seasons.podium_min_matches` | `10` | Matches in the season required to appear on the podium. |
| `rating.seasons.reset` | `soft` | Rating reset between seasons: `soft`, `hard` or `none`. |
| `rating.seasons.reset_carry` | `0.5` | Share of the distance from the default rating kept by a soft reset. |
| `cases.reports.enabled` | `false` | Let players report others with `/report`. |
| `cases.reports.cooldown_seconds` | `60` | Time a reporter waits between two reports. |
| `cases.reports.same_target_cooldown_minutes` | `30` | Time before a reporter can report the same player again. |
| `cases.reports.daily_limit` | `10` | Reports one player can file a day; `0` = no limit. |
| `cases.reports.network_burst_limit` | `6` | Reports accepted from one IP address in a short burst; `0` = no limit. |
| `cases.reports.min_play_time_minutes` | `0` | Play time needed to report. |
| `cases.reports.chat_lines` | `30` | Chat lines attached to a report as evidence. |
| `cases.reports.chat_window_minutes` | `10` | How far back those chat lines go (at most 15). |
| `cases.reports.block_window_seconds` | `600` | How far back block history is attached. |
| `cases.reports.recent_leaver_minutes` | `10` | How long a player who left can still be reported. |
| `cases.notices.max_per_join` | `5` | Case notices (report and appeal outcomes) shown to a player when they join. |

#### Translation provider config (`[translation.providers.<id>]`)

| Field | Default | Description |
|-------|---------|-------------|
| `translation.providers.<id>.type` | `google` | Provider type (`google`, `openai`, `nvidia`, etc.). |
| `translation.providers.<id>.enabled` | `true` | Whether this provider is active. |
| `translation.providers.<id>.api_key` | `""` | API key for the provider. |
| `translation.providers.<id>.base_url` | `""` | Base URL for the provider API. For `type = "openai"` a blank value means `https://api.openai.com/v1`. |
| `translation.providers.<id>.model` | `""` | Model identifier for provider integrations that need one. For `type = "openai"` a blank value means `gpt-5.4`. |
| `translation.providers.<id>.api_mode` | `""` | Provider-specific API mode. |
| `translation.providers.<id>.organization` | `""` | Optional organization header/value for provider APIs. |
| `translation.providers.<id>.project` | `""` | Optional project header/value for provider APIs. |
| `translation.providers.<id>.timeout_seconds` | `15` | Request timeout. |
| `translation.providers.<id>.max_retries` | `1` | Number of retries on transient failure. |
| `translation.providers.<id>.temperature` | `0.0` | Temperature passed to LLM-style providers when applicable. |
| `translation.providers.<id>.supported_languages` | `[]` | Set/list of language codes this provider supports. |

### Permissions (`permissions.toml`)

`permissions.toml` lives next to `secrets.toml` and is shared by every server. It describes the staff roles, their weight and rules, and which Discord roles bind to them:

```toml
schemaVersion = 1

[roles.moderator]
weight = 10
permissions = ["xcore.moderation.mute", "xcore.moderation.unmute", "discord.moderation.mute"]

[roles.admin]
weight = 50
parents = ["moderator"]
permissions = ["xcore.*", "-xcore.permissions.manage", "mindustry.admin"]

[discord]
guildId = "123456789012345678"

[[discord.bindings]]
roleId = "111111111111111111"
role = "moderator"
```

- A rule starting with `-` denies, and a denial always wins. `mindustry.admin` makes the player a Mindustry admin.
- `weight` is the hierarchy for moderation, teleports, the ban and player menus and the admin mod:
  there, staff cannot act on a player whose weight is equal or higher. `/set-team` does not check it.
- Rules starting with `discord.` say who may use which Discord bot command. The game skips them, so `perm roles` does not show them; the bot reads the same file and checks them. See the bot's [Bot permissions](../../services/discord-bot/README.md#bot-permissions).
- A missing file or a file with an error stops the server at start; `perm reload` refuses such a file and keeps the roles in use.

Setting up roles and moving existing admins: [docs/migrations/permission-roles.md](docs/migrations/permission-roles.md).

## Database migrations

Migrations `V1` to `V14` live in `src/main/java/org/xcore/plugin/database/migration`. With `database.migration_enabled = true`, the server that starts first runs the pending ones under a lock: in Redis, or in MongoDB when Redis is not reachable at startup. A server that finds the lock taken waits for the migrations; if they do not finish in time, it runs read-only until restarted. A server whose code is older than the database refuses to start. The plugin's migrations are part of the storage contract and are tested against the before/after fixtures in `protocol/storage/migrations`.

## Localization
Bundles are stored in `src/main/resources/bundles/` and distributed via FluBundle: English, Belarusian, Czech, German, Spanish, French, Italian, Polish, Brazilian Portuguese, Russian and Ukrainian. Translations are done on [Weblate](https://weblate.x-core.org/). Locale resolution follows player preference with automatic fallback.

## Testing
- Real-client menu screenshots and geometry checks: [tools/ui-render](tools/ui-render/README.md).
- Unit and integration tests use JUnit 5 with AssertJ.
- Avaje service tests use `BeanScope.builder().forTesting().mock(...)` setups. Classes with collaborators that are awkward to mock get a `<Class>Fixture` in the test sources (see `MapServiceFixture`); production code has no test-only constructors or hooks.
- `ArchitectureRulesTest` enforces the code rules in the repository's [CLAUDE.md](../../CLAUDE.md): one constructor per `@Singleton`, and source files under 500 lines.
- Tests run game-thread checks strictly, so storage work on the game thread fails the build. `-PxcoreStrictThreads=false` turns that off.
- Models and repositories are tested against the shared storage contract in [`protocol/storage`](../../protocol/storage/README.md).
- Run the full suite from the repository root:
  ```bash
  ./gradlew :plugins:xcore:test
  ```
- Build and package:
  ```bash
  ./gradlew :plugins:xcore:test :plugins:xcore:shadowJar
  ```

## Releasing
The version lives in `build.gradle.kts`. A tag `xcore/vX.Y.Z` publishes the plugin to `https://maven.x-core.org/releases` and creates a GitHub Release with the jar; see [Releasing](../../README.md#releasing). Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## License
XCore-plugin is licensed under the [Apache License 2.0](LICENSE). Keep the [NOTICE](NOTICE) file when you redistribute it. Code contributed while the plugin was under MIT keeps that notice in [LICENSE.MIT](LICENSE.MIT).
