# Permission roles

Staff rights come from roles only. `PlayerData.admin` and the native admin list no longer decide
who is staff, and the old `[permissions] mode` key is ignored. A server without a usable
`permissions.toml` does not start.

## 1. Describe the roles

`permissions.toml` lives next to `secrets.toml` and is shared by every server.

```toml
schemaVersion = 1

[roles.moderator]
weight = 10
permissions = ["xcore.moderation.mute", "xcore.moderation.unmute", "xcore.moderation.kick"]

[roles.admin]
weight = 50
parents = ["moderator"]
permissions = ["xcore.*", "-xcore.permissions.manage", "mindustry.admin"]

[discord]
guildId = "123456789012345678"

[[discord.bindings]]
roleId = "111111111111111111"
role = "moderator"

[[discord.bindings]]
roleId = "222222222222222222"
role = "admin"
```

- A rule starting with `-` denies; a denial always wins over an allowance.
- `mindustry.admin` makes the player a Mindustry admin (`Player.admin`). Nothing else does.
- `weight` is the hierarchy for moderation, teleports, the ban and player menus and the admin mod:
  there, staff cannot act on a player whose weight is equal or higher. `/set-team` does not check it.
- `perm nodes` lists every node, `perm roles` shows the file as the server read it.
- Rules starting with `discord.` are for the Discord bot, which reads the same file: they
  decide who may use which bot command. The game skips them. See the bot's README,
  [Bot permissions](../../../../services/discord-bot/README.md#bot-permissions).

A missing file or a file with an error stops the server at start. `perm reload` on a running
server refuses such a file and keeps the roles in use.

## 2. Move the existing admins

Admins of the old flag-based setup have no rights until they hold a role. Run once, on one
server, from its console:

```
perm migrate            # dry run: prints what would be granted, writes nothing
perm migrate --apply    # grants; safe to repeat
```

Players whose admin came from a Discord role get the role bound to it, with the Discord role as
the source. Native admin list entries are only reported: grant them by hand if they are still
needed.

## 3. How staff work

- staff rights work only after `/login` or right after choosing the first password, except for the
  `trust_native_admins` case below;
- the first password needs an invitation: the console of the server the player is
  connected to runs `perm user <player> enroll` (it refuses a player who is not online there), and a
  window for the password opens on the player's screen. `/staff-setup` opens it again if it was
  closed. The invitation works only on their current connection, for 10 minutes and once. `perm user <player> reset-password` (or the bot's `/reset-password`)
  forgets the password, and the player needs a new invitation;
- `Player.admin` is computed from the roles, `PlayerData.admin` is no longer written or read
  for rights;
- `[permissions] trust_native_admins = true` lets an entry of the native admin list stand in for
  a login on that server. Leave it `false` unless a server has no Mongo-backed staff yet.

## Console commands

```
perm user <player> info
perm user <player> role add <role> [--server <name>] [--for <period>] --reason "<text>"
perm user <player> role remove <role|grant id> --reason "<text>"
perm user <player> deny <node> [--for <period>] --reason "<text>"
perm user <player> undeny <grant id> --reason "<text>"
perm user <player> reset-password --reason "<text>"
perm user <player> enroll
perm check <player> <node> [--server <name>]
perm nodes [filter] | perm roles | perm reload | perm prune
```

Changing commands run from the local console only; the read-only ones and `perm reload` also work
through `gcmd`. Players see their own roles with `/perm me`.

Roles given by Discord are removed in Discord, not with `role remove`.

## When Mongo or Redis is down

A change reaches the other servers by a Redis event and, if the event is lost, by the reread every
60 seconds. If the reread fails, the last known set keeps working for 15 minutes; after that staff
rights are off until a read succeeds. Denials hold the whole time.

A temporary grant ends by the clock: its rights and the admin flag go within a second of the
expiry, whether or not the store answers.

## Password reset

`perm user <player> reset-password` (or the bot) forgets the password and the remembered devices;
the player then needs a new invitation from `perm user <player> enroll`, run on the server they are
connected to, and types the password into the window it opens. The reset is stored with the player's grants, so a
connection that was logged in with the old password is logged out on the server that made the
reset at once and on every other server by the next reread at the latest, even if Redis is down.
