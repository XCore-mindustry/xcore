# Technical Design Specification: Connection Ledger (alts and ban evasion)

## 1. Goal

Staff want two answers: "which accounts belong to this player?" and "is this new account a banned
player coming back?". `BanCheck` already refuses a connection whose uuid **or** ip is banned, so
the ledger only helps with signals that survive a change of both: the USID, a linked Discord
account, the banned account's earlier addresses, and timing.

Rules the design keeps to:

- **Nothing slow in the handshake.** The ingress budget is 2000 ms and an overrun denies everyone
  in `closed` mode. The handshake does at most one indexed read (`evasion_flags` by uuid) and one
  fire-and-forget write. Linking runs after the player is in.
- **No raw identifiers stored.** IPs and USIDs are kept only as keyed hashes. The ledger is
  useless without the key, which lives in `secrets.toml`.
- **An address alone never keeps anyone out.** Only a device, a Discord link or a staff
  confirmation can deny, and only for a new account.
- **Off by default, then watch, notify, enforce.** Every server can be capped at run time.

## 2. Storage

All four collections are written by the plugin alone (`protocol/storage/collections.json`,
`single_component`).

### 2.1 `player_connections`

One document per account, server, device and address. `_id` is `uuid|server|device|ip`, where a
missing part is `-`.

| Field | Meaning |
|---|---|
| `uuid`, `server`, `name` | The account, the server and the last plain name seen |
| `device` | `HMAC(key, "device" 0x00 usid)` |
| `ip` | `HMAC(key, "ip" 0x00 address)`. IPv4 as is; IPv6 cut to its /64; IPv4-mapped IPv6 folded to IPv4 |
| `net` | `HMAC(key, "net" 0x00 network)`: the /24 or /48. Absent for private, CGNAT (100.64/10), loopback, link-local and fc00::/7 |
| `first_seen`, `last_seen`, `count` | `$min`, `$max` and `$inc` on every sighting |
| `via` | `join`, or `ban-denied` for a connection a ban refused |
| `copresent` | Other accounts online on the same server from the same address at the time |
| `origin` | Set when the account had no other document as this one was opened (see section 5) |
| `noticed` | Staff were told of this place (see section 5) |
| `expires_at` | `last_seen + 365 days`: a hard TTL, ban or not |

Each hash is `kid:base64url(first 16 bytes)`. `kid` is the first two bytes of SHA-256 of the key,
so records from an old key never match a new one. Changing the key starts connection matching over;
existing flags and staff marks are kept, and a deny flag still keeps its account out while the
root ban holds.

An account keeps at most 50 documents. An evader who rotates addresses evicts their own oldest
records. A sweep every 6 hours deletes documents not seen for `retention_days` (90). Documents of
accounts with an active ban or a flag are kept.

Indexes: `{uuid, last_seen}`, `{server, device}`, `{ip, last_seen}`, `{net, last_seen}`, and a TTL
on `expires_at`.

### 2.2 `alt_marks`

Staff's word on a pair. `_id` is the sorted pair `low|high`, and `kind` is `confirmed` or
`dismissed`. A dismissed pair is hidden from lookups, and its join flags are deleted.

### 2.3 `evasion_flags`

`_id` is `uuid|banId`. Fields: `banned_uuid`, `rule`, `action`, `signals`, `server`, `first_at`,
`last_at`, `hits`, `audited`, and `expires_at = last_at + 180 days`. A flag's action only goes up.
Only a new flag, or a flag whose action went up, is announced. A notify or deny flag is written
with `audited: false`, set to true once its audit note is stored. A deny flag acts, at the
handshake or after a join, only once `audited` is true. Until then the flag lets the account in,
so a note lost to a failure is written on its next join.

### 2.4 `alt_lookups`

Every staff lookup that finds an account is written here before its result is shown; a target
that matches no account is not logged. Fields: actor, channel (`console`,
`game`, `discord`), server, target, case number and result count. `expires_at` is 400 days later.

### 2.5 `bans`

New indexes: `uuid` and `ip` (sparse). `BanCheck` reads by `$or` on both for every connection,
and the ledger reads active bans by uuid. Without these indexes both scanned the collection.

## 3. Linking (`AltLinks`, pure, one hop)

A link is always one hop. A shared café address therefore never chains strangers together.

| Signal | Condition | Strength |
|---|---|---|
| Discord | Both accounts carry one `discord_id` (that index is not unique) | definitive |
| Device + ip | Same device and same address | definitive |
| Device | Same USID **on the same server**. USIDs differ per server address, so they are never compared across servers | strong |
| ip | Same address, used within 7 days of each other, by ≤ `shared_ip_accounts` (8) accounts in 30 days | medium |
| household | One was online from that address when the other joined | household (shown, never acts) |
| net | Same /24 or /48 within 1 day, not crowded | weak (shown with `--all` only) |
| staff | `confirmed` mark | confirmed |

An address with too many accounts is skipped and counted (`sharedIpsSkipped`). Candidate reads
are bounded: up to 125 device matches, 250 address matches and 125 network matches.

## 4. Join policy (`EvasionPolicy`, pure)

| Link to an account under an active ban | New account (< `new_account_minutes`, 60) | Older account |
|---|---|---|
| device, Discord or confirmed | deny | notify |
| ip the banned account used within 14 days | notify | watch |
| ip used longer ago | watch | watch |
| household, net | nothing | nothing |

The mode caps the action:

- `watch` caps everything at watch;
- `notify` caps deny at notify;
- `enforce` allows deny unless `disable-feature alts-enforce` is set on that server.

**Flow:**

1. Game thread: a snapshot of uuid, usid, ip, plain name and copresent accounts.
2. Storage executor (`EvasionEvaluator`):
   - record the sighting;
   - link the account;
   - read active bans of the linked accounts and run the policy;
   - store each finding as a flag;
   - for news at notify or deny, and for a flag of the same action still owing its note, append
     an audit `NOTE` from `SYSTEM`/`alts` with `details.extra.kind = evasion_flag`, publish
     `moderation.audit.appended`, and set the flag's `audited`;
   - kick for a deny flag only if it is still stored, audited and not dismissed, and its ban
     still holds.
3. Game thread (`ConnectionRecorder`):
   - broadcast `alts-flag` to holders of `xcore.moderation.alts`;
   - on deny, kick with the root ban's `tempban-content`. The text shows the account's own name,
     no PID, and the root ban's number.

**Handshake (`BanCheck` → `AltsGuard`):**

- A connection refused by a ban is written as a `ban-denied` sighting, fire-and-forget. That
  sighting is what the player's next account will share.
- In `enforce` mode, an account with a deny flag whose root ban still holds is refused with that
  ban's text.
- If the ledger is down, the player gets in: the flag is a second line behind the ban.
- Pardoning the root ban, or dismissing the pair, frees the account.

## 5. Known places (`AccountPlaces`, pure)

The ledger also shows where an account is usually played from. A place is **known** when it shares
a device (on the same server), an address or a network with

- a record first seen at least 7 days ago;
- the account's `origin` record;
- or a record already known by these rules.

Joining alone does not make a place known. An account with no records, and a server with the
ledger off, know every place.

- **Discord link.** `/discord link`, `/discord unlink`, the menu and AdminTools refuse to make a
  code or remove a link from an unknown place. The mode does not matter. Unlinking from Discord
  itself is not affected.
- **Staff notice.** `alts-new-device` goes to holders of `xcore.moderation.alts` in `notify` and
  `enforce` mode, once per place (`noticed`), when this server knows the account by another device. `watch`
  only logs it.

## 6. Votekick (`OnlineLinks`, `LinkedVoters`)

One person must not carry a votekick with several accounts. The links found at a join stay in memory
until the player leaves, so a vote reads no database.

- **One vote.** Two voters are linked when either one's join found a device, address, household,
  Discord or staff link to the other, or when both are on one address now. A subnet does not link
  them. The first vote counts, for or against; a later linked one is refused and announced to
  holders of `xcore.moderation.alts` (`alts-votekick`), once per account and vote.
- **The live address** also covers a ledger that is off or failed, and an address over
  `shared_ip_accounts`, which the ledger skips: making more accounts must not buy votes.
- **A join still being checked** has no votekick vote yet: the player is told to try again. After 5
  seconds, or if the check fails, the live address alone decides.
- **Dismissed pairs** vote separately, also on one address. That is the way out for siblings.
- **Banned players.** An account linked to an active ban by the device or recent-ip rule of
  section 4 can neither start a votekick nor vote for one. It may vote against.
- The ledger's mode does not matter: nobody is kept out. A mark, a ban or a pardon made while the
  player is online counts from their next join.

## 7. Surfaces

| Where | What |
|---|---|
| Console | `alts <target> [--all]`, `alts-mark <a> <b> confirm\|dismiss\|clear [reason]`, `alts-report [days]`, `alts-status` |
| Game | `/alts <target> [--all]`, needing `xcore.moderation.alts` and the target hierarchy |
| Discord | `/alts player_id [include_weak]` (ephemeral, `discord.moderation.alts`), and a **Linked accounts** button on reports and appeals, which passes the case number |
| Protocol | `moderation.alts.request` / `.response` (0.22.0) on `xcore:rpc:req:{server}`, answered by any live server. No uuid or IP leaves the plugin; accounts carry PID and name |
| Metrics | `xcore_alts_sightings_total{via,result}`, `xcore_alts_flags_total{rule,action}`, `xcore_alts_lookups_total{channel,status}` |
| Kill switches | `disable-feature alts`, `disable-feature alts-enforce` |

`alts-report` re-links up to 200 recently seen accounts. It shows the links by strength and what
`enforce` would do with them, next to the flags raised and the marks made, so a mode can be
chosen from data. Each dismissed pair is a false link.

## 8. Configuration (`secrets.toml`, shared)

```toml
[moderation.alts]
enabled = false
mode = "watch"            # watch | notify | enforce
key = ""                  # ≥ 16 characters; the ledger stays off without one
retention_days = 90       # 1–365
shared_ip_accounts = 8
new_account_minutes = 60
```

Rollout:

1. Set a key and `enabled = true` in `watch` mode.
2. After a week, read `alts-report`.
3. Move to `notify`.
4. Move to `enforce` once the dismissed pairs are rare.

## 9. Known limits

- A USID is per server address, so the same device on two servers is two devices. Discord and
  address links still cross servers.
- A player who changes device, address and Discord at once is not caught. The ledger narrows ban
  evasion; it does not end it.
- Weak and household links are hints for staff, never evidence.
- Known places go back as far as the records do. Documents from before `origin` was added have
  none, so an account seen for the first time in the week before that update waits out its 7 days.
