cases-kind-application = Staff application
applications-position-game_moderator = Game moderator
applications-position-discord_moderator = Discord moderator
applications-question-grief = A player takes apart other people's buildings and breaks their own team's core. You are in the game. What do you do, step by step, and what punishment do you give?
applications-question-chat-abuse = A player insults others in global chat and keeps going after a warning. What do you do, and for how long?
applications-question-friend = Your friend broke the rules. Players ask you to punish them, and your friend asks you to leave it. What do you do?
applications-question-discord-spam = A new member posts ads in several channels. What do you do?
applications-question-discord-conflict = An argument in a public channel turns into insults. What do you do?
applications-reject-requirements = Requirements not met
applications-reject-answers = The answers did not convince us
applications-reject-activity = Not enough time for moderation
applications-reject-closed = Recruitment closed or no places
applications-reject-other = Other reason
applications-position = Position
applications-age = Age
applications-languages = Languages
applications-availability = Availability
applications-availability-text = { $timezone } · { $hours } h a week
applications-profiles = Game profiles
applications-profile = { $name } · PID { $pid } · { $hours } h
applications-no-profiles = No linked game profiles
applications-checks = Requirements
applications-check-age = Age: at least { $need }
applications-check-account = A linked game account
applications-check-hours = Played on XCore: { $hours } of { $need } h
applications-check-days = On XCore for { $days } of { $need } days
applications-check-month = Plays Mindustry for over a month (own word)
applications-check-punishments = Punishments in force: { $count }
applications-check-recent-ban = Bans in the last 30 days: { $count }
applications-check-guild = On the XCore Discord server
applications-check-guild-days = On the Discord server for { $days } of { $need } days
applications-votes = Votes
applications-votes-count = For: { $yes } · Against: { $no } · Abstained: { $abstain }
applications-veto-by = Veto: { $names }
applications-veto = veto
applications-vote-yes = For
applications-vote-no = Against
applications-vote-abstain = Abstained
applications-no-votes = Nobody has voted yet.
applications-voted-yes = Your vote "for" is counted.
applications-voted-no = Your vote "against" is counted.
applications-voted-abstain = Your abstention is counted.
applications-interview = Interview
applications-interview-take-first = Take the application first: the applicant is told who will contact them.
applications-interview-sent = The applicant has been told about the interview.
applications-interview-dm = Your staff application #{ $number } has moved on to an interview. { $name } will contact you; check your direct messages.
applications-vetoed = Vetoed by { $names }. With a veto, approval needs { $need } votes for out of { $total }; there are { $yes }.
applications-resolution-accepted = Approved
applications-message = Message to the applicant
applications-approve-message = Message to the applicant (optional)
applications-approve-trial = Give the trial role now?
applications-trial-no = No, I will do it myself
applications-trial-yes = Yes
applications-answer-motivation = Why they want to join
applications-answer-experience = Staff experience
applications-answer-mindustry = Mindustry experience
applications-button-yes = For
applications-button-no = Against
applications-button-abstain = Abstain
applications-button-votes = Votes
applications-button-interview = Interview
applications-button-approve = Approve
applications-received = Your staff application #{ $number } has been received. We will reply here and on the website.
applications-outcome-accepted = Your staff application #{ $number } has been approved!{ $details }
    Welcome to the team! A staff member will contact you about the next steps.
applications-outcome-rejected = Your staff application #{ $number } has been declined: { $reason ->
        [requirements] the requirements are not met
        [answers] the answers did not convince us
        [activity] not enough time for moderation
        [closed] recruitment is closed or there are no places
       *[other] see the message below
    }.{ $details }
    You can apply again from { $date }.
applications-refused = Your staff application was not accepted: { $reason ->
        [closed] applications for this position are closed
        [blocked] you cannot open cases on this server
        [duplicate] you already have an application under review
        [cooldown] the pause after your last declined application has not ended
        [outdated] the questions changed while you were filling in the form; please send it again
       *[requirements] the requirements are not met
    }.
applications-retry-after = You can apply again from { $date }.
applications-unknown-position = There is no such position in the applications config.
applications-now-open = Applications for { $position } are open.
applications-now-closed = Applications for { $position } are closed.
applications-veto-unknown = A veto is on record, but the bot cannot read the veto role now. Try again later.
applications-flow-off = Staff applications are switched off (CASES_APPLICATIONS_ENABLED) or failed their start-up check.
