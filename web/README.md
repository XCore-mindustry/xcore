# xcore-web

The XCore website: landing page, Discord sign-in, player profiles, leaderboards and match history in English, Ukrainian and Russian, styled after the plugin's in-game menu kit.

Next.js 16, React 19, Tailwind v4, bun.

## Run

```bash
bun install
bun run dev          # http://localhost:3000, redirects to /ru or /en by Accept-Language
```

## Build

The build uses `output: "standalone"`, so `next start` does not serve it. Run the standalone server instead:

```bash
bun run build
cp -r public .next/standalone/web/
cp -r .next/static .next/standalone/web/.next/
PORT=3000 node .next/standalone/web/server.js
```

## Player accounts and statistics

- `/{lang}/me`: sign in with Discord, choose linked profiles, and sign out.
- `/{lang}/link`: enter a game code and explicitly confirm the nickname/PID; also handles guarded unlink.
- `/{lang}/players`: search by nickname or PID as you type (the address follows the search), and the players with the most playtime before one is typed; `/{lang}/players/{pid}` shows statistics mode by mode (PvP, survival, Hexed, tower defence with its best and average wave, Red vs Blue, and one row for events and everything else) and individual history.
- `/{lang}/top`: playtime, Hexed points, Mini-PvP and HexedCore Elo; seasonal ladders have a season picker that lists every stored season. The first page opens with a podium.
- `/{lang}/season?ladder=minipvp|hexed&season=N`: the season race. The top 10 of a season as rating lines over time, the time left, and a ranked legend that lights the line it names. Each standing card on a player page draws that player's line for the season.
- `/{lang}/servers`: the live server list (players, map, mode, wave, TPS), refreshed every 15 seconds while the tab is visible, with a countdown and an "Update now" button. The page comes with its first list and then reads `GET /api/servers`, which returns the same public fields. When the site does not answer, the last list stays with a notice; when Redis cannot be read, the page says the data is unavailable. Either way it keeps trying.
- `/{lang}/matches`: all recorded games, grouped by UTC day, with mode and player filters; `/{lang}/matches/{matchId}` shows the complete match.
- Every page above has a quick search in its bar (`/` or Ctrl/⌘+K) for players and pages. It reads `GET /api/players?q=`, which returns the first six matches with public fields only (PID, nickname, username, in game or not) and may be cached for 30 seconds. The last five profiles viewed are kept in the browser's localStorage and never sent to the server; the search window can clear them.
- `/{lang}/apply`: staff applications. Without sign-in it shows the open positions and their requirements; signed in, the form, a review screen with the automatic check, and the status of the applicant's latest application. The draft stays in the browser's localStorage until it is sent.

The applications page reads the positions the bot publishes in `case_settings` and checks the requirements against the game database the same way the bot will; only the bot checks how long the applicant has been on the Discord server. The bot is the one that opens the case or refuses it: the site stores the application in `xcore_web.web_applications` (kept 30 days, one in flight per Discord account) and appends `cases.application.submitted` to `xcore:evt:cases:application`. The game-database user reads `players`, `case_settings`, `case_refusals` and the bot's views `web_application_cases`, `web_bans`, `web_mutes` and `web_ban_audit`; it needs no access to `cases`, `bans`, `mutes` or `moderation_audit`. The bot's views are created when the bot starts.

Copy `.env.example` to `.env.local` and configure the two Mongo connections. Game credentials need **read only** access to the game database; website credentials need read/write and index creation only in `xcore_web` (sessions, one-time OAuth attempts, rate limits, confirmation intents and applications). Public queries return explicit DTOs without UUIDs, IPs, credentials or Discord IDs. A Discord identity can have multiple game profiles; linking never merges statistics.

Register `${WEB_ORIGIN}/api/auth/discord/callback` in the Discord Developer Portal and provide `DISCORD_CLIENT_ID` and `DISCORD_CLIENT_SECRET` through the runtime environment. Only `identify` is requested. The server uses Authorization Code + PKCE/state, consumes the browser-bound attempt once, and stores a hashed opaque session token. Discord access tokens are used for identity lookup and are not persisted. Logout revokes the stored session. The public origin must be HTTPS outside loopback development. Set optional `TRUSTED_PROXY_IP_HEADER` only when a trusted proxy overwrites or removes caller-supplied values for that header before forwarding (for example, `X-Real-IP`). Leaving it unconfigured, or a request missing that header, skips the optional sign-in IP limit without a shared anonymous bucket.

Link/unlink additionally require `REDIS_URL`. Use an ACL-restricted web credential: read `xcore:discord-link:code:*`, append only to the allowed `xcore:rpc:req:{server}` streams, and read `xcore:rpc:resp:web` plus `xcore:evt:server:heartbeat`, and append to `xcore:evt:cases:application`. No other component may append to that stream: the bot trusts its Discord IDs because only the website can write there. `requested_by=web` is a routing label, not authentication. Set `XCORE_ACCOUNT_SERVERS` to the comma-separated **writable** fallback server names; read-only lobby servers should be absent. The code's issuing server executes link. Unlink chooses the profile's current server when allowed, then a configured writable fallback with a heartbeat in the last 90 seconds. If none is live, it reports unavailability before creating an intent. Confirmed intents keep their original executor for receipt lookup. Without a configured fallback, offline unlink is unavailable; no server name is guessed. The website never writes game link fields.

Set the plugin's `[discord] website_link_url` to `${WEB_ORIGIN}/discord/link`. The unlocalized URL redirects to the player's browser language; the manual Discord `/link` flow remains available. Run the plugin with the new account operation RPC contract before enabling this URL. Requests use a random business operation ID distinct from the transport correlation ID. Success requires a typed persisted result; timeout is unknown, and no mutation is automatically retried. The result page lets the user explicitly check the same operation again, including after its execution deadline; a fresh transport envelope retrieves the stored receipt without extending the mutation deadline. A missing receipt leaves the old outcome unknown. A consumed code can require reissuing after a storage failure.

Sessions last `WEB_SESSION_DAYS` days (default 30). Set `XCORE_STATS_MATERIALIZED=true` once the plugin's materialized statistics are backfilled, so player pages read `player_totals` instead of summing games; see the plugin's [player statistics rollout](../plugins/xcore/docs/player-statistics.md).

Rating lines need no new data: every counted participant row in `rating_matches` already stores its rating before and after the match (`src/lib/server/ratings.ts`). A line is the rating before the player's first match of the season, then the rating after each counted, rated match, and it ends at the standing's current rating, which also covers changes made outside matches. A line reads the newest 1,000 matches and draws at most 160 points, always keeping the first, the last and the peak.

The live server list reads the same `xcore:evt:server:heartbeat` stream as unlinking and needs no extra Redis permission (`src/lib/server/servers.ts`). A server is live while its latest heartbeat is under 90 seconds old. The heartbeat's host, port and Discord channel never leave the server: the page shows no addresses. Without `REDIS_URL` the page says the data is unavailable; the rest of the site is unaffected.

Login, stored sessions and statistics use Mongo and remain independent of Redis, the bot and game-server uptime. Changing a binding requires Redis and a writable game executor. Discord roles synchronize asynchronously through the bot and its reconciliation loop.

The TypeScript account contract is generated in `../protocol/typescript` in this monorepo. Do not hand-edit generated payload types; update the canonical spec and regenerate them.

## Visits and metrics

Visits are counted by [Umami](https://umami.is) on the same server ([../ops/umami](../ops/umami)), without cookies. The root layout loads its script, which only reports from `x-core.org`. `src/lib/visits.ts` replaces account link codes, operation IDs and search words with `***` before a visit is sent. Caddy serves the script and its endpoint under `/u/`.

The state of the site itself goes to Grafana. With `METRICS_PORT` set, the website serves Prometheus metrics on that port, on the interface named by `HOSTNAME`. It is a separate port because Caddy publishes every path of the main one. The Grafana dashboard is `../services/metrics-gateway/ops/grafana/dashboards/xcore-website.json`.

- Every request is timed by route and status class, and errors thrown while rendering are counted by route (`src/lib/server/metrics.ts`). A new page or route handler needs its name in the lists there; `tests/metrics.test.ts` fails without it.

## Checks

```bash
bun run test
bun run lint
bunx tsc --noEmit
bun run build
```

Real Mongo/Redis checks **require disposable Mongo databases** with names beginning `xcore_web_test_` **and a dedicated disposable Redis instance**. Setup deletes the canonical `xcore:rpc:req:qa-game`, `xcore:rpc:resp:web`, `xcore:evt:server:heartbeat` and `xcore:evt:cases:application` streams. The Mongo database-name guard does not protect Redis; never use a shared Redis instance.

Start dedicated containers on unused loopback ports (27028 and 6388 here), without persistent volumes:

```bash
docker run --rm -d --name xcore-web-test-mongo -p 127.0.0.1:27028:27017 mongo:8
docker run --rm -d --name xcore-web-test-redis -p 127.0.0.1:6388:6379 redis:8-alpine
```

Once both services accept connections, run the tests. Set all three Mongo URI variables explicitly to override any existing environment configuration:

```bash
XCORE_WEB_INTEGRATION=1 \
MONGO_URI=mongodb://127.0.0.1:27028 \
GAME_MONGO_URI=mongodb://127.0.0.1:27028 \
WEB_MONGO_URI=mongodb://127.0.0.1:27028 \
MONGO_DB_NAME=xcore_web_test_game \
WEB_MONGO_DB_NAME=xcore_web_test_auth \
REDIS_URL=redis://127.0.0.1:6388 \
WEB_ORIGIN=http://localhost:3000 XCORE_ACCOUNT_SERVERS=qa-game \
bun test tests/integration.test.ts tests/applications.integration.test.ts
```

These tests seed their own `players`/games/rating fixtures and simulate the executor's canonical Redis response. They do not use production data or perform real Discord authorization.

After testing, stop the disposable containers; `--rm` removes them and their data:

```bash
docker stop xcore-web-test-mongo xcore-web-test-redis
```

## Docker

From the monorepo root, `./dev up web` starts the website, shared dev Mongo/Redis
and an idempotent demo seed. OAuth credentials are optional for browsing public
pages; configure them in `devtools/local.toml` for real Discord login. Register
`http://localhost:3100/api/auth/discord/callback` for the default local origin.

For a standalone image build from the monorepo root:

```bash
docker build -f web/Dockerfile -t xcore-web .
```

Runtime secrets are supplied through the container environment; the build context
excludes `devtools/local.toml`, `.run` and environment files. The runtime entrypoint
is `/app/web/server.js` because standalone tracing includes the repository root.

## Deploy

x-core.org runs the standalone build on the game server as the systemd user unit `xcore-web`, on 127.0.0.1:3100 behind Caddy. Deploy it with `ops/deploy <ssh-host> web`, which builds the site locally and copies it; see [ops/README.md](../ops/README.md).

When it is asked to stop, the site finishes the requests under way and closes the connections nobody needs (`src/lib/server/shutdown.ts`); after 15 seconds systemd ends it.

## Where things live

- `src/content.ts`: facts shared by both languages: links, accents, badges, leagues, modes, the sample player.
- `src/i18n/en.ts`, `src/i18n/uk.ts`, `src/i18n/ru.ts`: all copy. `uk.ts` and `ru.ts` must match the shape of `en.ts`.
- `src/app/[lang]/globals.css`: the whole visual system. `DESIGN.md` describes it.
- `PRODUCT.md`: what the site is for and the facts it may state.

The modes follow the server list in the Discord #information channel. Port 7009 is an experimental slot whose mode changes about once a month (now Quadset); it has the id `lab`, so a new mode there only needs new copy and a sprite.

## Sprites

Sprites come from Mindustry's own packer, not from the raw layers in `core/assets-raw`, which lack outlines, weapons and team colours:

```bash
cd Mindustry && ./gradlew tools:pack
# icons: core/assets-raw/sprites_out/generated/unit-<name>-full.png, block-<name>-full.png
```

Icons inside player and map names (the private-use characters the game maps in `icons/icons.properties`) come from one sheet, `public/sprites/glyphs.webp`. Rebuild it and `src/lib/glyph-cells.ts` from the game jar after a Mindustry update:

```bash
python3 -I scripts/glyph-atlas.py ~/.gradle/caches/toxopid/github-assets/Anuken/Mindustry/v160/Mindustry.jar
```

Team colours are swapped the way the game tints a unit's cell: `#ffa664` becomes the team colour, `#d06b53` the team colour times `#dcc6c6`. Every raster carries its origin in PNG metadata.

Mindustry and its art are by Anuken, GPL-3.0.

## License

[Apache-2.0](LICENSE), see also [NOTICE](NOTICE). The original
[MIT notice](LICENSE.MIT) is retained; Mindustry assets keep their own notices.
