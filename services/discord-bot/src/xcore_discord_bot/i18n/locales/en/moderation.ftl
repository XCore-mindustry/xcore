## Bans, mutes and warns: replies of the staff commands, the buttons under the logs,
## /audit, /bans, /search, /player and /online. "stats-" and "reports-" ids are reused here.

moderation-pid = PID
moderation-reason = Reason
moderation-reason-details = Details, or your own reason
moderation-no-reason = Not Specified
moderation-duration = Duration
moderation-duration-example-ban = 1d, 2w, 1y, perm
moderation-duration-example-mute = 10m, 1h, 7d
moderation-expires = Expires
moderation-was-to-expire = Was set to expire
moderation-permanent = Permanent
moderation-in-force = In force now
moderation-history = Before
moderation-no-history = No punishments on record.

moderation-ban-title = Ban { $player }
moderation-mute-title = Mute { $player }
moderation-warn-title = Warn { $player }

moderation-banned = Banned `{ $player }` until { $until }
moderation-banned-permanently = Banned `{ $player }` permanently
moderation-muted = Muted `{ $player }` until { $until }
moderation-pardoned = Pardoned `{ $player }`

moderation-undo = Undo
moderation-mute-undone = Mute undone for { $player }.
moderation-mute-not-undone = That mute of { $player } is no longer in force: it ended, was lifted or was replaced.
moderation-not-your-action = Only the moderator who started this action can use these buttons.

moderation-ban-lifted-title = Unbanned { $player }
moderation-mute-lifted-title = Unmuted { $player }
moderation-ban-given-by = Admin who banned
moderation-mute-given-by = Admin who muted
moderation-lifted-by = Lifted by

moderation-ip-released-title = IP released from ban { $ban }
moderation-ip-released = The IP of `{ $player }` is no longer banned by this ban; the UUID stays banned.
moderation-ip-free = Players on that address can join again.
moderation-ip-still-banned = IP still banned
moderation-ip-held-by = Other bans hold the same IP: { $bans }

# Refusals

moderation-no-active-ban = No active ban found
moderation-no-active-mute = No active mute found
moderation-bad-ban-number = Give a ban number such as `B-123` or `123`.
moderation-bad-duration = Invalid duration. Use 10m, 1h, 1d, 1w or 1y.
moderation-no-uuid = This player has no UUID on record, so this cannot be done.
moderation-no-identifiers = This player has neither a UUID nor an IP on record, so this cannot be done.
moderation-already-processed = This was already done a moment ago.
moderation-maybe-done = Something went wrong, but this may have been done already. Check the player in `/player` before you repeat it.
moderation-ban-has-no-ip = This ban has no IP.
moderation-ban-has-no-uuid = This ban has no UUID: without the IP nothing would be banned. Lift the whole ban instead.

# Ready durations of /ban and /mute

moderation-period-10m = 10 minutes
moderation-period-30m = 30 minutes
moderation-period-1h = 1 hour
moderation-period-6h = 6 hours
moderation-period-1d = 1 day
moderation-period-3d = 3 days
moderation-period-1w = 1 week
moderation-period-2w = 2 weeks
moderation-period-30d = 1 month
moderation-period-90d = 3 months
moderation-period-1y = 1 year
moderation-period-perm = permanent

# Buttons under the ban and mute logs

sanction-button-history = History
sanction-button-lift-ban = Lift ban
sanction-button-lift-mute = Lift mute
sanction-button-term = Change duration
sanction-confirm-lift-ban = Lift the ban of `{ $player }`? It ends: { $until }. Reason: `{ $reason }`
sanction-confirm-lift-mute = Lift the mute of `{ $player }`? It ends: { $until }. Reason: `{ $reason }`
sanction-lifted-ban = The ban of `{ $player }` is lifted.
sanction-lifted-mute = The mute of `{ $player }` is lifted.
sanction-term-title = Change the duration
sanction-term-label = New duration, counted from now
sanction-log-lifted = Lifted by
sanction-log-changed = Duration changed by

# /audit

audit-title-target = History • { $player }
audit-title-actor = Actions • { $player }
audit-none-target = No audit entries found.
audit-none-actor = No audit actions found.
audit-entry-target =
    Actor: `{ $name }`
    Reason: `{ $reason }`
    Audit ID: `{ $id }`
audit-entry-actor =
    Target: `{ $name }`
    Reason: `{ $reason }`
    Audit ID: `{ $id }`
audit-unknown-time = Unknown time

# /bans

bans-title = Bans
bans-none = No bans found.
bans-pid = PID: `{ $pid }`
bans-admin = Admin: { $admin }
bans-reason = Reason: { $reason }
bans-expires = Unban: { $until }
bans-filter = filter: { $name }

# /search

search-title = Search: '{ $name }'
search-none = Players not found.
search-played = played `{ $time }`
search-online = 🟢 online
search-open = Open a profile…

# /player and the right-click menu

player-cases = Cases
player-case = { $case } · { $kind } · { $status }
player-no-cases = None.
player-other-accounts = Other linked accounts
player-button-warn = Warn
player-button-warns = Warns
player-button-alts = Linked accounts
player-button-profile = Profile
menu-profile = XCore profile
menu-punishments = Punishments
menu-report = Report

# /online

online-title = Who plays now
online-nobody = Nobody is on the servers right now.
online-unknown-server = No such server is online.
online-no-names = No names to show.
online-elsewhere = Online, server not shown
online-more = …and { $count } more
