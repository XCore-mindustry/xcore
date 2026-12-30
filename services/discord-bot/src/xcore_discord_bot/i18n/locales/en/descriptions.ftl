## Descriptions of the slash commands and their options, as in the code. Ids: see i18n/translator.py.
## An option gets its description from here only in ru and uk: English is what the code says.

cmd-audit-description = Inspect player audit history
cmd-audit-target-description = Show audit history for a player
cmd-audit-target-param-player_id-description = Numeric player ID
cmd-audit-actor-description = Show actions performed by a player
cmd-audit-actor-param-player_id-description = Numeric player ID

cmd-stats-description = Show a player's profile: your linked account when nobody is named
cmd-stats-param-player_id-description = Player ID, nickname or @username
cmd-stats-param-user-description = A Discord user with a linked game account

cmd-servers-description = Show all live Mindustry servers

cmd-online-description = Show who plays on the servers now
cmd-online-param-server-description = Only this server

cmd-admin-description = Give and take staff roles
cmd-admin-add-description = Give a player a staff role (staff.manage)
cmd-admin-add-param-player_id-description = Numeric player ID
cmd-admin-add-param-role-description = A role bound in permissions.toml, below your own
cmd-admin-remove-description = Take a staff role from a player (staff.manage)
cmd-admin-remove-param-player_id-description = Numeric player ID
cmd-admin-remove-param-role-description = A role bound in permissions.toml, below your own
cmd-admin-sync-description = Send every linked member's staff roles to the game (staff.manage)

cmd-badge-description = Manage player badges
cmd-badge-grant-description = Grant a badge to a player (badges.manage)
cmd-badge-grant-param-player_id-description = Numeric player ID
cmd-badge-grant-param-badge_id-description = Badge ID
cmd-badge-revoke-description = Revoke a badge from a player (badges.manage)
cmd-badge-revoke-param-player_id-description = Numeric player ID
cmd-badge-revoke-param-badge_id-description = Badge ID

cmd-search-description = Search players by name (staff)
cmd-search-param-name-description = Player name to search for

cmd-player-description = A player's punishments, warns, cases and actions (staff)
cmd-player-param-player_id-description = Numeric player ID

cmd-bans-description = List bans, optionally filtered by name (staff)
cmd-bans-param-name-description = Optional name filter

cmd-ban-description = Ban a player (staff)
cmd-ban-param-player_id-description = Numeric player ID
cmd-ban-param-period-description = Duration up to 1000 days e.g. 1d, 2w, 1y, or perm
cmd-ban-param-reason-description = Ban reason

cmd-unban-description = Unban a player (staff)
cmd-unban-param-player_id-description = Numeric player ID
cmd-unban-ip-description = Lift only the IP of a ban, the UUID stays banned (staff)
cmd-unban-ip-param-ban-description = Ban number, e.g. B-123

cmd-pardon-description = Pardon a player (staff)
cmd-pardon-param-player_id-description = Numeric player ID

cmd-mute-description = Mute a player (staff)
cmd-mute-param-player_id-description = Numeric player ID
cmd-mute-param-period-description = Duration e.g. 10m, 1h
cmd-mute-param-reason-description = Mute reason

cmd-unmute-description = Unmute a player (staff)
cmd-unmute-param-player_id-description = Numeric player ID

cmd-warn-description = Warn a player (staff)
cmd-warn-param-player_id-description = Numeric player ID
cmd-warn-param-reason-description = Warn reason

cmd-unwarn-description = Take back a warn (staff)
cmd-unwarn-param-warn-description = Warn number, e.g. W-12

cmd-warns-description = A player's active warns; only you see them (staff)
cmd-warns-param-player_id-description = Numeric player ID

cmd-alts-description = Accounts linked to a player; every lookup is logged (staff)
cmd-alts-param-player_id-description = Numeric player ID
cmd-alts-param-include_weak-description = Also show same-subnet links, which are often strangers

cmd-merge_player-description = Merge a player account into another account (staff)
cmd-merge_player-param-source_pid-description = Source player ID (account to close and merge FROM)
cmd-merge_player-param-target_pid-description = Target player ID (account to keep active and merge INTO)
cmd-merge_player-param-keep_pid-description = Which PID the surviving account keeps (UUID always comes from the target)
choice-target = Target PID (default)
choice-source = Source PID
cmd-merge_player-param-reason-description = Reason for account merge

cmd-reset-password-description = Reset a staff member's game password (staff.manage)
cmd-reset-password-param-player_id-description = Numeric player ID

cmd-test-error-description = Trigger an internal error for logging test (staff)

cmd-link-description = Link your Discord account with a Mindustry account
cmd-link-param-code-description = One-time link code generated in-game
cmd-link-status-description = Show linked Mindustry accounts for your Discord account

cmd-unlink-description = Unlink one of your linked Mindustry accounts
cmd-unlink-param-player_id-description = Numeric player ID

cmd-maps-description = Browse and manage server maps
cmd-maps-review-param-server-description = Server where this post's map is already installed (optional)
cmd-maps-review-param-replaces-description = The installed map this post updates (optional, with server)
cmd-maps-list-description = List maps on a server
cmd-maps-list-param-server-description = Server name
cmd-maps-list-param-creator-description = Only maps by this declared creator
cmd-maps-remove-description = Remove a map from a server (map reviewer)
cmd-maps-remove-param-server-description = Server name
cmd-maps-remove-param-file_name-description = Map file name (.msav) to remove
cmd-maps-duplicates-param-server-description = Server name
cmd-maps-trash-param-server-description = Server name
cmd-maps-upload-description = Upload .msav map files to a server (up to 3 per command)
cmd-maps-upload-param-server-description = Server name
cmd-maps-upload-param-file1-description = Map file (.msav)
cmd-maps-upload-param-file2-description = Second .msav file (optional)
cmd-maps-upload-param-file3-description = Third .msav file (optional)
cmd-maps-upload-param-creator-description = Default creator for all files (optional)
cmd-maps-upload-param-creator1-description = Creator of file1 (overrides the default)
cmd-maps-upload-param-creator2-description = Creator of file2 (overrides the default)
cmd-maps-upload-param-creator3-description = Creator of file3 (overrides the default)

cmd-subnet-description = Manage subnet rules
cmd-subnet-list-description = List subnet rules
cmd-subnet-check-description = Check an IP against subnet rules
cmd-subnet-check-param-server-description = Target server
cmd-subnet-check-param-ip-description = IP address
cmd-subnet-allow-description = Allow a CIDR network
cmd-subnet-allow-param-cidr-description = CIDR network
cmd-subnet-allow-param-reason-description = Optional reason
cmd-subnet-allow-param-expires-description = Optional duration (30m, 2h, 7d, never)
cmd-subnet-deny-description = Deny a CIDR network
cmd-subnet-deny-param-cidr-description = CIDR network
cmd-subnet-deny-param-reason-description = Optional reason
cmd-subnet-deny-param-expires-description = Optional duration (30m, 2h, 7d, never)
cmd-subnet-remove-description = Remove a CIDR network
cmd-subnet-remove-param-cidr-description = CIDR network
cmd-subnet-reload-description = Reload subnet rules
cmd-subnet-reload-param-server-description = Target server
cmd-subnet-import-description = Import CIDR networks
cmd-subnet-import-param-text-description = CIDR networks separated by commas or lines
cmd-subnet-import-param-expires-description = Optional duration (30m, 2h, 7d, never)
cmd-subnet-sweep-description = Sweep subnet rules
cmd-subnet-sweep-param-server-description = Target server
cmd-subnet-sweep-param-cluster-description = Sweep the cluster

cmd-season-description = Rating seasons
cmd-season-prize-description = Season prizes (head admin)
cmd-season-info-description = Show the current rating season
cmd-season-info-param-ladder-description = Ladder (all of them when omitted)
cmd-season-top-description = Show a season's leaderboard
cmd-season-top-param-ladder-description = Ladder
cmd-season-top-param-season-description = Season number (the current one when omitted)
cmd-season-extend-description = Move the season end later (head admin)
cmd-season-extend-param-ladder-description = Ladder
cmd-season-extend-param-duration-description = How much later, e.g. 3d, 2w, 12h
cmd-season-extend-param-reason-description = Why (shown in the announcement)
cmd-season-end-at-description = Set the exact season end (head admin)
cmd-season-end-at-param-ladder-description = Ladder
cmd-season-end-at-param-when-description = UTC date and time, e.g. 2026-07-01 or 2026-07-01 18:00
cmd-season-end-at-param-reason-description = Why (shown in the announcement)
cmd-season-end-now-description = End the season right now (head admin)
cmd-season-end-now-param-ladder-description = Ladder
cmd-season-end-now-param-reason-description = Why (shown in the announcement)
cmd-season-prize-set-description = Add a prize to the running season
cmd-season-prize-set-param-ladder-description = Ladder
cmd-season-prize-set-param-places-description = A place or a range, e.g. 1 or 1-3
cmd-season-prize-set-param-kind-description = badge unlocks a badge by itself; custom is handed over by an admin
cmd-season-prize-set-param-value-description = Badge id, or the prize itself (e.g. Discord Nitro, 1 month)
cmd-season-prize-set-param-description-description = Text shown to players instead of the value
cmd-season-prize-clear-description = Remove prizes from the running season
cmd-season-prize-clear-param-ladder-description = Ladder
cmd-season-prize-clear-param-places-description = A place or a range, e.g. 1 or 1-3
cmd-season-prize-list-description = Show a season's prizes and who got them
cmd-season-prize-list-param-ladder-description = Ladder
cmd-season-prize-list-param-season-description = Season number (the current one when omitted)
cmd-season-prize-delivered-description = Record that a place's prizes were handed over
cmd-season-prize-delivered-param-ladder-description = Ladder
cmd-season-prize-delivered-param-season-description = Season number
cmd-season-prize-delivered-param-place-description = Place on the podium
cmd-season-prize-delivered-param-note-description = For example, how it was sent
cmd-season-prize-delivered-param-player-description = PID of the winner, to settle only their prize (default: the whole place)

cmd-staff-description = Staff tools
cmd-staff-access-description = What a member may do in the bot, and which role gives it
cmd-staff-access-param-member-description = Someone else (needs discord.staff.manage)
cmd-staff-activity-description = What each staff member did in the last days
cmd-staff-activity-param-days-description = Days to look back, today included (1-90)
cmd-staff-activity-param-member-description = Show one staff member day by day

cmd-applications-description = Staff applications from the website
cmd-applications-open-description = Accept applications for a staff position
cmd-applications-open-param-position-description = Position key from the applications config
cmd-applications-close-description = Stop accepting applications for a staff position
cmd-applications-close-param-position-description = Position key from the applications config
cmd-maps-search-description = Find maps on all servers
cmd-maps-search-param-query-description = Name, author or file; every map without it
cmd-maps-search-param-mode-description = Only maps of this mode
cmd-maps-search-param-size-description = Only maps of this size, by the longer side
cmd-maps-search-param-server-description = Only on this server
cmd-maps-random-description = Pick a map to play
cmd-maps-random-param-mode-description = Only maps of this mode
cmd-maps-random-param-size-description = Only maps of this size, by the longer side
cmd-maps-random-param-server-description = Only on this server
cmd-maps-top-description = The best, most popular or most disliked maps
cmd-maps-top-param-order-description = Which maps; the best ones without it
cmd-maps-top-param-mode-description = Only maps of this mode
cmd-maps-top-param-server-description = Only on this server
cmd-maps-mine-description = Your maps on all servers and their votes
choice-pvp = PvP
choice-attack = Attack
choice-survival = Survival
choice-sandbox = Sandbox
choice-small = Small (up to 150)
choice-medium = Medium (151-300)
choice-large = Large (over 300)
choice-best = Best rated
choice-popular = Most popular
choice-worst = Most disliked
choice-badge = badge
choice-custom = custom
