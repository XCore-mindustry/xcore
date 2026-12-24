# Technical Design Specification: Warns

## 1. Goal

The rules mention warns, but the network has none: a moderator either mutes or lets it go. This adds
the step in between. Staff want to:

- tell a player formally that they broke a rule, and be sure that the player saw it;
- see how many warns a player has, on any server and in Discord;
- have repeated warns lead to a mute or ban by the same scale for everyone.

Rules the design keeps to:

- **A warn restricts nobody by itself.** It is a counted remark. What restricts is the mute or ban
  that may follow, and that is an ordinary mute or ban.
- **One implementation.** The game plugin gives and takes back every warn. The bot asks it, so a warn
  from Discord leaves the same record, event, punishment and notice as one from the game.
- **The policy is configuration.** How many warns lead to what is for the staff to decide. Until they
  do, the ladder is empty and warns punish nobody.
- **A repeat is not a second warn.** A mute given twice is still one mute; a warn given twice counts
  twice. So every request that can be repeated carries an id.

## 2. Terms

| Term | Meaning |
|---|---|
| Warn | One remark with a number (`W-12`), a reason, an author and a date it stops counting |
| Active warn | A warn that has not expired and was not taken back. Only these count |
| Warn ladder | The configured steps "this many active warns give this punishment" |
| Escalation | What the ladder did after one warn: `applied`, `kept` or `failed` |

## 3. Architecture

```
   In game /warn        Console warn        Discord /warn, Warn button on a report
        |                    |                          |
        |                    |            moderation.warn.request (RPC, any live server)
        v                    v                          v
  WarnController   ServerWarnController        WarnsTransportHandler
        \____________________|__________________________/
                             v
                        WarnService  -----> WarnDataRepository   warns, counters.warn_id
                             |      \-----> ModerationAudit      moderation_audit (WARN)
                             v
                       WarnEscalator -----> WarnLadder           [moderation.warns]
                             |      \-----> ModerationService    the ordinary mute or ban
                             v
              moderation.warn.created (event, every server and the bot)
                 |                                   |
                 v                                   v
           WarnNotifier                        Discord bot
     shows it to the player         log channel, closes the open report
```

| Class | Its one job |
|---|---|
| `WarnService` | Gives and takes back warns; the only class that does |
| `WarnLadder` | The policy: how long a warn counts, which step a count reaches |
| `WarnEscalator` | Turns a step into a mute or ban through `ModerationService` |
| `WarnNotifier` | Shows a player the warns they have not seen |
| `WarnDataRepository` | The `warns` collection |
| `WarnProtocolMapper`, `WarnsTransportHandler` | Messages in and out |
| `WarnController`, `ServerWarnController` | Commands |

### 3.1 Giving a warn

1. Find the player (storage thread).
2. Store the warn under the next `warn_id`. If the request id is known, return the stored warn and
   stop: no audit entry, punishment, event or notice is repeated.
3. Write the `WARN` audit entry with the warn number, the number of active warns and, for a report,
   the case.
4. Ask the ladder for a step. If there is one, mute or ban.
5. Publish `moderation.warn.created` and show the warn to the player if they are on this server.

### 3.2 Showing it to the player

The player gets a chat line and a dialog with the number, the reason, the author and how long the warn
counts. `seen_at` in the store marks a warn as shown. A player on another server is reached by the
event, a player who is offline at their next join on any server. The claim is atomic, so two servers
cannot both show it, and it is given back if the player left before the dialog opened.

### 3.3 Taking a warn back

`/unwarn W-12` deletes the active warn and writes a `NOTE` audit entry with
`extra.kind = warn_revoked`. The `WARN` entry stays, so the history shows both. It is a `NOTE` because
a server on an older version cannot read an audit entry with an unknown action.

A mute or ban the warn led to stays. Lifting it is a separate decision with its own permission.

## 4. The warn ladder

In `secrets.toml`, shared by every server:

```toml
[moderation.warns]
active_days = 30          # how long a warn counts

# An example, not a recommendation: the numbers are for the staff to set.
[[moderation.warns.steps]]
warns = 3
action = "mute"
duration = "1d"

[[moderation.warns.steps]]
warns = 5
action = "ban"
duration = "7d"
```

- The highest step reached applies. With steps at 3 and 5, the fourth warn gives the step at 3 again.
- A step never shortens a punishment. If the player already has one that lasts at least as long, it
  stays and the outcome is `kept`.
- The punishment is in the name of whoever gave the last warn, even if that person may not mute or
  ban. The decision belongs to the policy, not to the moderator.
- A ban takes along the player's last address on any server. If somebody else is banned on that
  address, their ban is left as it is and only the account is banned.
- If the punishment cannot be given, the warn stays and the outcome is `failed`. Staff see that in the
  reply and in the log, and punish by hand.
- `duration` is `s`, `m`, `h`, `d`, `w` or `y` with a whole number, such as `12h` or `1d12h`, up to ten
  years. There is no unit for months. A step that cannot be read is skipped with a warning in the
  server log.
- Changing `active_days` affects new warns only.

## 5. Storage

`warns` is a new collection; the contract is `protocol/storage/schemas/warns.v1.json`. One document per
warn. The plugin is the only writer, except that a merge of accounts in Discord moves them.

| Field | Meaning |
|---|---|
| `warn_id` | The number, from `counters.warn_id` |
| `uuid`, `pid`, `name` | The player |
| `admin_name`, `admin_discord_id` | The author |
| `reason` | Why |
| `expire_date` | When it stops counting. A TTL index then deletes it |
| `case_number` | The report it answers, if any |
| `request_id` | The request it came from; unique, so a repeat finds it |
| `seen_at` | When the player was shown it |

Expired and taken back warns leave the collection. The full history is in `moderation_audit`, which
`/audit` and the history buttons read already.

When two accounts are merged, all warns move to the account that stays. The merge itself punishes
nobody, even if the sum reaches a step; the next warn counts them all.

## 6. Protocol (0.24.0)

| Message | Direction | Purpose |
|---|---|---|
| `moderation.warn.created` | plugin to all | A warn was given: log it, show it, close the report |
| `moderation.warn.request` / `.response` | bot to a server | Give a warn |
| `moderation.warn.revoke.request` / `.response` | bot to a server | Take one back |

`requestId` of `moderation.warn.request` names the warn, not the attempt. If a server stays silent, the
bot asks the next one with the same id, and at most one warn results.

Servers answer only the bot (`requested_by = discord-bot`, reply to `xcore:rpc:resp:discord`). The bot
checks the member's permission before it asks.

## 7. What each service does

| Service | Change |
|---|---|
| Game plugin | Everything above: commands, storage, ladder, notices, RPC, texts in 11 languages |
| Protocol | Five messages, the type `WarnEscalationV1`, the storage contract and merge cases |
| Discord bot | `/warn`, `/unwarn`, `/warns`; a **Warn** button on reports; the log of every warn in the mute log channel; active warns in the staff notes of `/stats`; warns in `/staff activity`; warns move in `/merge_player` |
| AdminTools | None. It shows `WARN` entries in a player's history already. A form to warn from it is a follow-up |
| Website | None. It publishes bans and mutes; warns are between the player and the staff |
| Hexed, Sentinel, metrics gateway | None. They run beside the plugin or do not deal with moderation |

### 7.1 Reports

The **Warn** button works like **Ban** and **Mute**, without a duration. The case is resolved as
`warned` and the reporters are told that action was taken. The request id is built from the case
number and how often it was reopened, so pressing the button again after a timeout does not give a
second warn. If the bot restarts or a server answers too late, the repair pass finds the audit entry
by the token of any press and closes the case.

A warn given outside the case closes the player's open report as handled, as a ban or mute does.

## 8. Permissions

| Permission | Gives |
|---|---|
| `xcore.moderation.warn` | `/warn`, `/warns <player>` in game |
| `xcore.moderation.unwarn` | `/unwarn` in game |
| `discord.moderation.warn` | `/warn`, `/warns` in Discord |
| `discord.moderation.unwarn` | `/unwarn` in Discord |
| `discord.cases.review` | The **Warn** button, as for **Ban** and **Mute** |

Everybody can read their own warns with `/warns`. In game the usual hierarchy holds: nobody can warn
staff of equal or higher rank.

## 9. When something fails

| Situation | Result |
|---|---|
| The database is read-only | The warn is refused; nothing is stored |
| A server dies after storing the warn, before the ladder | The warn stands, the punishment is missing. A repeated request returns the stored warn and does not punish; the next warn does |
| The event is lost | The player sees the warn at their next join; the report is closed by the repair pass. The line in the log channel is missing, the audit entry is not |
| No server is online | Discord commands say so. Nothing is queued |
| A server is silent after taking back a warn | The next server may answer "not found". `/warns` shows the truth |

## 10. Alternatives not taken

- **The bot writes warns itself**, as it does bans and mutes. That needs a second ladder, a second
  audit entry and a second notice, which drift apart. See
  [`ADR-single-writer-shared-collections`](../adr/ADR-single-writer-shared-collections.md). The price
  is that `/warn` in Discord needs one live server.
- **A counter on the player.** One number cannot expire warn by warn, be taken back by number or say
  why it was given.
- **Counting `WARN` audit entries.** The audit is history; deriving state from it means every reader
  has to repeat the rules on expiry and revocation.

## 11. Rollout

1. Deploy the game servers. Warns work in game at once for roles with the permission.
2. Deploy the bot.
3. Only then add `discord.moderation.warn` and `discord.moderation.unwarn` to `permissions.toml`. An
   older bot does not start with a `discord.*` permission it does not know.
4. When the staff agree on the numbers, add the steps to `secrets.toml` and restart the servers.

## 12. Open questions for the staff

1. How long does a warn count? The default is 30 days.
2. Which steps does the ladder have?
3. Who may take back a warn: every moderator, or admins only?
4. Should one moderator be able to give several warns in a row? Today nothing stops it, and with a
   ladder three quick warns are a mute.

## 13. Follow-ups

- Appeals against a warn. Today a player asks staff, who use `/unwarn`.
- A warn form in AdminTools.
- Active warns as a check on staff applications.
