## Replies shared by the slash commands outside cases. Ids start with "command-".

command-player-not-found = Player not found
command-duplicate = Duplicate command ignored: this operation was already processed recently.
command-failed = Command failed (ref: { $ref }). Report this to an admin if the issue persists.
command-missing-permissions = Missing permissions
command-missing-permission = Missing permission { $permission }. Roles that have it: { $roles }
command-missing-permission-nobody = Missing permission { $permission }. No role has it yet: it is given to roles in permissions.toml
command-missing-any-permission = Missing permission: this needs one of { $permission }. Roles that have one: { $roles }
command-missing-any-permission-nobody = Missing permission: this needs one of { $permission }. No role has any yet: they are given to roles in permissions.toml
command-page-previous = ◀ Prev
command-page-next = Next ▶
command-page-footer = Page { $page }/{ $pages } • total: { $total }
command-sort = Sort: { $sort }

# A duration in minutes, the way playtime is shown

command-duration-minutes = { $minutes }m
command-duration-hours = { $hours }h { $minutes }m
command-duration-days = { $days }d { $hours }h { $minutes }m
