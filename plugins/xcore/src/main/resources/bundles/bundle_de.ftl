# ==============================================================================
# Terms
# ==============================================================================
-xcore = XCore-Server
# ==============================================================================
# General & Help
# ==============================================================================
commands-main-description = Öffnet das interaktive Hauptmenü.
main-menu-title = Hauptmenü
main-menu-online = { $online } online
main-menu-new = { $count } neu
main-menu-section-play = Spielen
main-menu-section-rating = Wertung
main-menu-section-you = Du
main-menu-section-help = Hilfe
main-menu-servers = Server
main-menu-servers-hint = Auf einem anderen spielen
main-menu-maps-hint = Ansehen, bewerten, wählen
main-menu-players-hint = Wer gerade hier ist
main-menu-events-hint = Laufende und kommende
main-menu-pvp-guide-hint = Regeln, Teams und Ligen
main-menu-top = Bestenliste
main-menu-top-hint = Die Besten und dein Platz
main-menu-season-hint = Deine Liga und Preise
main-menu-profile = Profil
main-menu-profile-hint = Statistik und Matches
main-menu-friends = Freunde
main-menu-friends-hint = Wo sie gerade spielen
main-menu-messages = Nachrichten
main-menu-messages-hint = Lesen und antworten
main-menu-settings-hint = Name, Chat und Sprache
main-menu-commands = Befehle
main-menu-commands-hint = Was du eingeben kannst
main-menu-discord-hint = Konto verknüpfen
main-menu-about = Über den Server
main-menu-about-hint = Version und Links
main-menu-community = Community
main-menu-project = Projekt
main-menu-site-link = Spieler und Matches
main-menu-discord-link = Mit Spielern reden
main-menu-discord-red-vs-blue-link = Der Discord-Server
main-menu-github-link = Quellcode
main-menu-weblate-link = Hilf beim Übersetzen von XCore
main-menu-donatello-link = Die Server unterstützen
commands-help-description = Öffnet das interaktive Hilfemenü.
help-no-arg-description = Keine Beschreibung.
help-no-description = Für diesen Befehl gibt es keine Beschreibung.

# ==============================================================================
# Modern Reactive Help & Commands Guide (xcore-ui)
# ==============================================================================
help-ui-title = BEFEHLSÜBERSICHT
help-ui-summary = [gray]{ $count } Befehle verfügbar
help-ui-empty-category = [lightgray]In dieser Kategorie gibt es keine Befehle.[]
help-ui-overloads = ({ $count } Varianten)
help-ui-aliases = [lightgray]Aliase:[] { $aliases }
help-ui-syntax-title = Syntax
help-ui-args-title = Parameter
help-ui-arg-required = [scarlet]Erforderlich
help-ui-arg-optional = [sky]Optional
help-ui-btn-run = Ausführen
help-ui-btn-copy = In den Chat
help-ui-btn-back = Zurück
help-ui-copied = [accent]Befehl: [white]/{ $syntax }
help-ui-executed = [accent]Befehl wird ausgeführt: [white]/{ $syntax }

# Categories
help-cat-all = Alle
help-cat-general = Allgemein
help-cat-game = Spiel
help-cat-social = Chat
help-cat-votes = Abstimmungen
help-cat-admin = Admin
# ==============================================================================
# Command Argument Descriptions
# ==============================================================================
# help
commands-help-page-description = Anzuzeigende Seitenzahl.
# login
commands-login-password-description = Dein Admin-Passwort.
# ban
commands-ban-id-description = ID des zu sperrenden Spielers.
commands-ban-period-description = Dauer der Sperre (z. B. 1d, 2h, 30m, perm).
commands-ban-reason-description = Grund für die Sperre.
# unban
commands-unban-id-description = ID des zu entsperrenden Spielers.
# mute
commands-mute-id-description = ID des stummzuschaltenden Spielers.
commands-mute-period-description = Dauer der Stummschaltung (z. B. 1h, 30m).
commands-mute-reason-description = Grund für die Stummschaltung.
# unmute
commands-unmute-id-description = ID des Spielers, dessen Stummschaltung aufgehoben wird.
# warn
commands-warn-target-description = Zu verwarnender Spieler (ID oder Name).
commands-warn-reason-description = Grund für die Verwarnung.
# unwarn
commands-unwarn-warn-description = Nummer der Verwarnung, z. B. W-12.
# warns
commands-warns-target-description = Spieler, dessen Verwarnungen gezeigt werden; ohne Angabe deine eigenen.
# votekick
commands-votekick-target-description = Zu kickender Spieler (ID oder Name).
commands-votekick-reason-description = Grund für den Kick.
# vote
commands-vote-choice-description = Deine Stimme: y (ja), n (nein) oder c (abbrechen, nur Admins).
# t (team chat)
commands-t-message-description = Nachricht an deine Teammitglieder.
# g (global chat)
commands-g-message-description = Nachricht an alle Server.
# tr (translator)
commands-tr-language-description = Sprachcode, 'auto' oder 'off'.
# stats
commands-stats-id-description = ID des Spielers, dessen Statistik angezeigt wird
# rank
commands-rank-player-description = Spieler, dessen Rang angezeigt wird
# map
commands-map-map-description = Kartenname oder -index.
# maps / maps-text
commands-maps-page-description = Seitenzahl.
commands-maps-text-page-description = Seitenzahl.
# rtv / artv
commands-rtv-map-description = Karte, für die abgestimmt wird (optional).
commands-artv-map-description = Karte, zu der sofort gewechselt wird.
# ai
commands-ai-state-description = KI-Zustand: attack (a) oder idle (i).
# event / events
commands-events-page-description = Seitenzahl.
# ==============================================================================
# General & Help (continued)
# ==============================================================================
commands-information-description = Zeigt Informationen über den Server.
main-menu-about-text =
    [accent]XCore[white] ist ein [cyan]kostenloser[white] Server zum Spielen von [accent]Mindustry[white].
    { "" }
    XCore-Version — [accent]{ $version }[white]
commands-sync-description = Synchronisiert dein Spiel mit dem Server. Hilft bei Fehlern wie Geistereinheiten.
commands-discord-description = Leitet dich zum Discord-Server weiter.
discord-menu-title = [orange]{ -xcore } — Discord
discord-menu-content =
    [white]Hier verwaltest du deine Discord-Verknüpfung.
    { "" }
    [white]Status: { $status }
    [white]Server: [accent]{ $discordUrl }[]
discord-menu-open = Discord öffnen
discord-menu-link = Konto verknüpfen
discord-menu-status = Status aktualisieren
discord-menu-unlink = Verknüpfung aufheben
discord-menu-status-not-linked = [lightgray]nicht verknüpft[]
discord-menu-status-linked = [green]{ $discordUsername }[] [gray]({ $discordId })[]
discord-link-menu-title = [orange]{ -xcore } — Discord-Konto verknüpfen
discord-link-menu-content =
    [white]Führe auf unserem Discord-Server diesen Slash-Befehl des Bots aus:
    { "" }
    [accent]/link { $code }[]
    { "" }
    [white]Läuft ab in: [accent]{ $expireMinutes }[] Min.
    [white]Discord: [accent]{ $discordUrl }[]
discord-link-menu-refresh = Code aktualisieren
discord-link-menu-copy = Code kopieren
discord-link-menu-regenerate = Neuen Code erzeugen
discord-link-menu-status = Zurück zum Discord-Menü
welcome =
    [accent]Willkommen auf { $serverName }!
    [lightgray]Gib [accent]/help[lightgray] ein, um eine Liste der Befehle zu sehen
    [lightgray]Gib [accent]/vote [gray]<y/n>[lightgray] ein, um über einen Kick abzustimmen
    [lightgray]Gib [accent]/votekick [gray]<ID/Name> <Grund…>[lightgray] ein, um eine Kick-Abstimmung zu starten
    [lightgray]Gib [accent]/t [gray]<Nachricht…>[lightgray] ein, um deinem Team zu schreiben
    [lightgray]Gib [accent]/g [gray]<Nachricht…>[lightgray] ein, um allen Servern zu schreiben
    [lightgray]Gib [accent]/tr [gray]<Sprache/auto>[lightgray] ein, um den Übersetzer einzuschalten
    [lightgray]Gib [accent]/discord[lightgray] ein, um das Discord-Menü zu öffnen und dein Konto zu verknüpfen
# ==============================================================================
# Chat & Social
# ==============================================================================
commands-t-description = Sendet eine Nachricht nur an dein Team.
commands-t-chat = [{ "#" }{ $color }][Team] [coral]> { $badge }[accent]{ $name }[lightgray]: [white]{ $message }
commands-g-description = Sendet eine Nachricht an alle Server.
commands-a-description = Sendet eine Nachricht nur an Admins.
commands-msg-description = Sendet einem Spieler eine private Nachricht.
commands-msg-id-description = Spieler-ID.
commands-msg-message-description = Text der privaten Nachricht.
commands-reply-description = Antwortet dem letzten Spieler in den privaten Nachrichten.
commands-reply-message-description = Text der Antwort.
commands-inbox-description = Öffnet das Menü der privaten Nachrichten.
commands-inbox-id-description = Spieler-ID.
commands-tr-description = Legt die Sprache des Übersetzers fest.
commands-badge-description = Öffnet das Abzeichenmenü und verwaltet dein aktives Abzeichen.
commands-tr-success = [accent]Die Sprache des Übersetzers wurde auf [grey]{ $translatorLanguage }[] geändert!
commands-tr-off = [accent]Der Übersetzer ist [scarlet]aus[]!
commands-tr-not-found = [scarlet]⚠ Diese Sprache gibt es nicht.
discord-chat-format = [#5865F2][DISCORD][] [lightgray]| [accent]{ ESCAPE($author) }[lightgray] >> [white]{ ESCAPE($message) }
global-chat-format = [royal][[[orange]GLOBAL [lightgray](von [accent]{ $server }[])[] { $author }[]]: [white]{ $message }
private-message-received = [sky][PN][] [lightgray]von [accent]{ $author } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-sent = [sky][PN][] [lightgray]an [accent]{ $target } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-unread-count =
    [accent]Du hast [white]{ $count }[accent] { $count ->
        [one] ungelesene private Nachricht
       *[other] ungelesene private Nachrichten
    }.
private-message-join-notification =
    [accent]Du hast [white]{ $count }[accent] { $count ->
        [one] ungelesene private Nachricht
       *[other] ungelesene private Nachrichten
    }. Öffne sie mit [white]/inbox[accent].
private-message-block-success = [accent]Private Nachrichten von [white]{ $target } [gray]#{ $pid }[accent] sind jetzt blockiert.
private-message-block-already = [lightgray]Private Nachrichten von [white]{ $target } [gray]#{ $pid }[lightgray] sind bereits blockiert.
private-message-unblock-success = [accent]Private Nachrichten von [white]{ $target } [gray]#{ $pid }[accent] sind nicht mehr blockiert.
private-message-unblock-missing = [lightgray][white]{ $target } [gray]#{ $pid }[lightgray] ist nicht blockiert.
private-message-menu-title = [orange]{ -xcore } — Private Nachrichten
private-message-menu-empty = [lightgray]Dein Posteingang ist leer.
private-message-blocked-empty = [lightgray]Du hast keine blockierten Spieler.
private-message-inbox = Eingang
private-message-write = Schreiben
private-message-unread = Ungelesen: { $count }
private-message-no-unread = Nichts Ungelesenes
private-message-to = An
private-message-to-hint = #123 oder @username
private-message-text-hint = Deine Nachricht
private-message-send = Senden
private-message-here = Spieler auf diesem Server
private-message-delete = Löschen
private-message-delete-confirm = Nochmal drücken
private-message-deleted = Nachricht gelöscht
private-message-sent-short = Nachricht gesendet
private-message-refused = Das hat nicht geklappt. Der Grund steht im Chat.
private-message-unblock-short = Entblocken
private-message-blocked-hint = Diese Spieler können dir nicht schreiben. Drücke auf einen, um ihn zu entblocken.
private-message-blocked = Blockiert
private-message-block = Absender blockieren
private-message-unblock = Absender entblocken
private-message-reply-title = Antworten
private-message-compose-body-title = Nachrichtentext
# ==============================================================================
# Authentication & Admin Access
# ==============================================================================
commands-login-description = Aktiviert Admin-Rechte, wenn eine deiner Rollen auf diesem Server eine Staff-Anmeldung erlaubt.
commands-login-success = [green]Admin-Rechte erteilt.
commands-login-admin-password-created =
    [green]Admin-Passwort erstellt.
    [red]Vergiss dein Passwort nicht! Sonst musst du einen Hauptadministrator bitten, es zurückzusetzen.
commands-login-request-approval-discord = [accent]Keine deiner Rollen auf diesem Server erlaubt eine Staff-Anmeldung. Bitte das Team um eine Rolle und versuche es erneut.
commands-login-setup-required =
    [accent]Your account has a staff role but no password yet.
    [lightgray]Ask an administrator to invite you while you are online here. A window for the password will open.
commands-staff-setup-description = Open the window for your first staff password after an administrator invited you.
commands-staff-setup-invite =
    [green]An administrator asks you to choose a staff password.
    [lightgray]Type it into the window. If you closed it, run [accent]/staff-setup[] within [accent]{ $minutes }[] min, without reconnecting.
commands-staff-setup-title = Staff password
commands-staff-setup-content = Choose a password: at least { $min } characters, no spaces. You will need it for /login.
commands-staff-setup-password-spaces = [scarlet]⚠ The password cannot contain spaces.
commands-staff-setup-no-invite = [scarlet]⚠ You have no invitation to set a password, or it expired. Ask an administrator for one while you are online here.
commands-staff-setup-has-password = [lightgray]Your account already has a staff password. Use [accent]/login[].
commands-login-verifying = [lightgray]Admin-Passwort wird überprüft...
commands-login-already-processing = [scarlet]⚠ Eine Anmeldeanforderung wird bereits verarbeitet. Bitte warten.
commands-login-rate-limited = [scarlet]⚠ Zu viele fehlgeschlagene Anmeldeversuche. Bitte warten Sie, bevor Sie es erneut versuchen.
commands-discord-link-created =
    [green]Discord-Verknüpfungscode erstellt: [accent]{ $code }[]
    [lightgray]Führe auf unserem Discord-Server innerhalb von [accent]{ $expireMinutes }[] Min. den Bot-Befehl [accent]/link { $code }[] aus.
    [cyan]{ $discordUrl }
commands-discord-link-confirmed = [green]Discord-Konto verknüpft: [accent]{ $discordUsername }[]
commands-discord-link-already-linked = [lightgray]Dieses Mindustry-Konto ist bereits verknüpft. Nutze [accent]/discord status[] oder [accent]/discord unlink[].
commands-discord-link-error = [scarlet]Discord-Verknüpfungscode konnte nicht erstellt werden. Versuche es später erneut.
commands-discord-status-not-linked = [lightgray]Dein Konto ist nicht mit Discord verknüpft.
commands-discord-status-linked = [green]Verknüpftes Discord: [accent]{ $discordUsername }[] [gray]({ $discordId })[]
commands-discord-unlink-not-linked = [lightgray]Dein Konto ist nicht mit Discord verknüpft.
commands-discord-unlink-success = [green]Discord-Verknüpfung entfernt.
commands-discord-unknown-place = [scarlet]Dieses Konto hat bisher nicht von diesem Gerät und Netzwerk aus gespielt, daher lässt sich die Discord-Verknüpfung hier nicht ändern. [lightgray]Nutze das Gerät oder Netzwerk, von dem du sonst spielst. Neue werden { $days } Tage nach der ersten Nutzung akzeptiert.
commands-logout-description = Abmelden. Dadurch werden deine [scarlet]Admin-Rechte entzogen.
commands-logout-successful = [green]Admin-Rechte entzogen.
# ==============================================================================
# Moderation (Ban, Mute, Kick)
# ==============================================================================
commands-ban-description = Sperrt einen Spieler.
commands-ban-success = { $nickname } [scarlet]gesperrt
commands-unban-description = Hebt die Sperre eines Spielers auf.
commands-unban-success = { $nickname }[accent] #{ $pid } [green]wurde entsperrt.
commands-mute-description = Schaltet einen Spieler stumm.
commands-mute-success = [accent]{ $nickname } wurde stummgeschaltet
commands-unmute-description = Hebt die Stummschaltung eines Spielers auf.
commands-unmute-success = [green]Stummschaltung aufgehoben für []{ $nickname }
commands-warn-description = Verwarnt einen Spieler.
commands-warn-success = [accent]{ $nickname }[accent] hat Verwarnung [white]{ $warn }[accent] erhalten. Aktive Verwarnungen: [white]{ $active }
commands-warn-escalation = [orange]{ $punishment ->
        [ban] Automatischer Bann
       *[mute] Automatische Stummschaltung
    }: { $outcome ->
        [applied] erteilt.
        [kept] nicht nötig, der Spieler hat bereits eine mindestens so lange Strafe.
       *[failed] fehlgeschlagen. Bitte von Hand erteilen.
    }
commands-unwarn-description = Nimmt eine Verwarnung zurück.
commands-unwarn-success = [green]Verwarnung [accent]{ $warn }[green] von []{ $nickname }[green] zurückgenommen. Aktive Verwarnungen: [white]{ $active }
commands-unwarn-invalid = [scarlet]Gib die Nummer einer Verwarnung an, z. B. [accent]W-12[scarlet].
commands-unwarn-not-found = [scarlet]Keine aktive Verwarnung [accent]{ $warn }[scarlet].
commands-warns-description = Zeigt aktive Verwarnungen: eigene oder die eines Spielers.
commands-warns-own-only = [scarlet]Du kannst nur deine eigenen Verwarnungen ansehen: [accent]/warns[].
commands-warns-header = [accent]Aktive Verwarnungen von []{ $nickname }[accent]: [white]{ $count }
commands-warns-line = [orange]» [accent]{ $warn }[] [white]{ $adminName }[]: [gold]{ $reason }[] [lightgray]({ DURATION($duration, style: "full", colored: "true", maxUnits: 2) }[lightgray])
commands-alert-description = Zeigt ausgewählten oder allen Spielern ein auffälliges Ankündigungsbanner.
commands-toast-description = Zeigt ausgewählten Spielern eine Warnmeldung als Toast.
commands-announcement-description = Sendet eine regelmäßige Ankündigung nach Schlüssel oder die nächste in der Reihenfolge.
commands-audit-description = Zeigt den Verlauf und die Aktionen von Team und Moderation.
ban-content = [scarlet]⚠ Gesperrt[]
    [accent]{ $nickname }[white] — du bist dauerhaft von diesem Server gesperrt.
    [orange]» [accent]Spieler-ID: [white]{ $pid }
    [lightgray]Für einen Einspruch besuche den Discord-Kanal [gray]{ support-channel }[]:
    [cyan]{ $discordUrl }
ban-cancelled = [accent]Die Sperre von [scarlet]{ $nickname }[accent] wurde aufgehoben
tempban-content = [scarlet]⚠ Gesperrt[]
    { $permanent ->
        [true] [accent]{ $nickname }[white] — du bist dauerhaft von diesem Server gesperrt.
       *[false] [accent]{ $nickname }[white] — du bist vorübergehend von diesem Server gesperrt.
    }
    [orange]» [accent]Sperre: [white]{ $banId }
    [orange]» [accent]Spieler-ID: [white]{ $pid }
    { "" }
    [orange]» [accent]Admin: [white]{ $adminName }
    [orange]» [accent]Grund: [gold]{ $reason }
    { $permanent ->
        [true] [orange]» [accent]{ audit-menu-duration-permanent }[]
       *[false] [orange]» [accent]Verbleibend: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
            { "" }[orange]» [accent]Endet: [white]{ DATETIME($expireDate, dateStyle: "medium", timeStyle: "short") }
    }
    { "" }
    [lightgray]Für einen Einspruch besuche den Discord-Kanal [gray]{ support-channel }[]:
    [lightgray]Nenne { $banId } im Einspruch.
    [cyan]{ $discordUrl }
tempban-player-banned = [scarlet] Admin { $adminName }[scarlet] hat den Spieler [gray]'[]{ $playerName }[gray]' gesperrt
you-are-muted-by =
    [orange]⚠ Chat eingeschränkt[]
    [lightgray]Du wurdest von Administrator [accent]{ $adminName }[lightgray] stummgeschaltet.
    [orange]» [accent]Grund: [gold]{ $reason }
    [orange]» [accent]Verbleibend: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Für einen Einspruch besuche den Discord-Kanal [gray]{ support-channel }[].
you-are-muted =
    [orange]⚠ Chat eingeschränkt[]
    [lightgray]Solange die Stummschaltung aktiv ist, kannst du keine Nachrichten senden.
    [orange]» [accent]Admin: [white]{ $adminName }
    [orange]» [accent]Grund: [gold]{ $reason }
    [orange]» [accent]Verbleibend: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Für einen Einspruch besuche den Discord-Kanal [gray]{ support-channel }[].
warn-notice =
    [orange]⚠ Verwarnung[]
    [lightgray]Administrator [accent]{ $adminName }[lightgray] hat dir Verwarnung [accent]{ $warn }[lightgray] erteilt.
    [orange]» [accent]Grund: [gold]{ $reason }
    [orange]» [accent]Noch aktiv: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Mehrere aktive Verwarnungen können zu einer Stummschaltung oder einem Bann führen. Deine: [accent]/warns[lightgray].
    [lightgray]Einspruch im Discord-Kanal [gray]{ support-channel }[].
kick-pirated-game = [accent]Nicht autorisierter Client erkannt. [scarlet]Zugriff verweigert[]. Bitte spiele die [lime]offizielle[] Version von [blue]Steam[], [blue]Google Play[] oder [blue]itch.io[].
kick-recently-kicked =
    [accent]Du wurdest kürzlich von diesem Server gekickt.
    Warte [cyan]{ DURATION($remaining, style: "timer") }[accent], bevor du wieder beitrittst.
kick-admintools-outdated =
    [green]Benötigte AdminTools-Version: [grey]{ $requiredVersion }[]
    [scarlet]Deine AdminTools-Version: [grey]{ $version }[]
    { "" }
    [cyan]Bitte aktualisiere AdminTools, um diesem Server beizutreten.
support-channel = #tickets

# ==============================================================================
# Cases: player reports, in-game notices and the /report menu
# ==============================================================================
report-menu-title = [orange]{ -xcore } — Spieler melden
report-menu-pick-player = Spieler auswählen
report-menu-left-recently = Kürzlich verlassen
report-menu-left-ago = vor { $minutes } Min.
report-menu-empty = Niemand zum Melden da
report-menu-staff-hint = [lightgray]Beschwerden über Teammitglieder bitte über Discord.
report-menu-pick-reason = Grund auswählen
report-menu-comment = Kommentar (optional)
report-menu-comment-required = Für „Sonstiges“ ist ein Kommentar erforderlich.
report-menu-confirm-title = Meldung bestätigen
report-menu-confirm-note = [lightgray]Letzter Chat und Bauverlauf werden angehängt. Falschmeldungen werden bestraft.
report-menu-next = Weiter
report-menu-back = Zurück
report-menu-send = Senden
report-menu-close = Schließen
report-result-sent = [green]Meldung gesendet. Danke!
report-result-cooldown = [scarlet]Warte [accent]{ $seconds } s[scarlet] bis zur nächsten Meldung.
report-result-same-target = [scarlet]Du hast diesen Spieler kürzlich bereits gemeldet.
report-result-daily-limit = [scarlet]Tägliches Meldelimit erreicht. Versuche es morgen wieder.
report-result-invalid-target = [scarlet]Dieser Spieler kann nicht gemeldet werden.
report-result-playtime = [scarlet]Spiele noch [accent]{ $minutes } Min.[scarlet], bevor du Meldungen senden kannst.
report-result-disabled = [scarlet]Meldungen sind auf diesem Server deaktiviert.
report-result-failed = [scarlet]Meldung konnte nicht gesendet werden. Versuche es erneut.
report-reason-griefing = Griefing
report-reason-toxicity = Toxizität
report-reason-cheating = Cheaten
report-reason-nsfw = NSFW
report-reason-evasion = Sperrumgehung
report-reason-other = Sonstiges
case-notice-report-received = [lightgray]Meldung unter [accent]#{ $number }[lightgray] registriert. Danke!
case-notice-report-resolved = [lightgray]Meldung [accent]#{ $number }[lightgray] geprüft: [green]Maßnahmen wurden ergriffen[lightgray]. Danke.
case-notice-report-rejected =
    { $reason ->
        [no_violation] [lightgray]Meldung [accent]#{ $number }[lightgray] geprüft: Kein Regelverstoß festgestellt. Danke.
        [no_evidence] [lightgray]Meldung [accent]#{ $number }[lightgray] geprüft: Nicht genügend Beweise vorhanden. Danke.
        [already_handled] [lightgray]Meldung [accent]#{ $number }[lightgray] geschlossen: Wurde bereits bearbeitet. Danke.
        [duplicate] [lightgray]Meldung [accent]#{ $number }[lightgray] geschlossen: Wurde bereits gemeldet. Danke.
        [abuse] [lightgray]Meldung [accent]#{ $number }[lightgray] abgelehnt: [scarlet]Die Meldung selbst verstößt gegen die Serverregeln.
       *[other] [lightgray]Meldung [accent]#{ $number }[lightgray] geprüft: Keine Maßnahmen ergriffen. Danke.
    }
case-notice-report-not-accepted = [scarlet]Deine Meldung wurde nicht angenommen.
case-notice-appeal-accepted = [lightgray]Einspruch [accent]#{ $number }[lightgray] angenommen: Die Sperre wurde aufgehoben.
case-notice-appeal-shortened = [lightgray]Einspruch [accent]#{ $number }[lightgray] angenommen: Die Sperrdauer wurde verkürzt.
case-notice-appeal-unmuted = [lightgray]Einspruch [accent]#{ $number }[lightgray] angenommen: Die Stummschaltung wurde aufgehoben.
case-notice-appeal-mute-shortened = [lightgray]Einspruch [accent]#{ $number }[lightgray] angenommen: Die Stummschaltung wurde verkürzt.
case-notice-badge-granted = [lightgray]Abzeichen-Anfrage [accent]#{ $number }[lightgray] genehmigt: [green]{ $badge }[lightgray] erhalten.
case-notice-badge-rejected = [lightgray]Abzeichen-Anfrage [accent]#{ $number }[lightgray] wurde abgelehnt.
case-notice-map-accepted = [lightgray]Kartenprüfung [accent]#{ $number }[lightgray]: [green]{ $map }[lightgray] wurde angenommen.
case-notice-map-rejected = [lightgray]Kartenprüfung [accent]#{ $number }[lightgray]: [scarlet]{ $map }[lightgray] wurde abgelehnt.
case-notice-complaint-closed = [lightgray]Beschwerde [accent]#{ $number }[lightgray] ist geschlossen. Danke.

# ==============================================================================
# Voting (VoteKick)
# ==============================================================================
commands-votekick-description = Abstimmung, um einen Spieler vom Server zu kicken.
commands-vote-description = Stimme in der aktuellen Abstimmung ab.
commands-vote-vote-with = [scarlet]⚠ Stimme mit [orange]/vote <y/n/c>[scarlet] ab
votekick-vote =
    { $starter } [grey]#[white]{ $starterId }[lightgray] hat dafür gestimmt, { $target } [grey]#[white]{ $targetId }[lightgray] wegen [orange]{ ESCAPE($reason) }[lightgray] zu kicken. ([accent]{ $votes }[]/[accent]{ $required }[])
    [lightgray]Gib [orange]/vote <y/n>[] ein, um abzustimmen.
votekick-left = { $player }[lightgray] ist gegangen. Die Stimme wurde zurückgezogen. ([accent]{ $votes }[]/[accent]{ $required }[])
votekick-fail = [lightgray]Abstimmung gescheitert. Nicht genug Stimmen, um { $target }[lightgray] zu kicken.
votekick-cancelled = [scarlet]Die Abstimmung zum Kick von { $target }[scarlet] wurde von { $admin } abgebrochen.
votekick-success-disconnected = { votekick-success } [lightgray]Der Rauswurf wurde automatisch bestätigt: Der Spieler hat während der Abstimmung die Verbindung getrennt.
votekick-success =
    [orange]Abstimmung erfolgreich. { $target }[orange] wurde für [scarlet]{ $minutes }[] { $minutes ->
        [one] Minute
       *[other] Minuten
    } gekickt.
# ==============================================================================
# Maps & RTV
# ==============================================================================
commands-map-description = Statistik einer bestimmten Karte.
commands-maps-description = Liste aller Karten auf diesem Server.
commands-maps-text-description = Liste aller Karten auf diesem Server.
commands-artv-description = Wechselt die Karte sofort.
commands-artv-map-skipped = { $nickname }[accent] hat die Karte übersprungen. Nächste Karte: { $name }.
commands-artv-event-skipped = { $nickname }[accent] hat das Event übersprungen. Nächstes Event: { $name }.
commands-rtv-description = Abstimmung über einen Kartenwechsel.
commands-vnw-description = Abstimmung, um die nächste Welle früher zu starten.
commands-avnw-description = Startet die nächste Welle sofort.
commands-like-description = Stimme für die aktuelle Karte (erhöht ihr Ansehen).
commands-dislike-description = Stimme gegen die aktuelle Karte.
map-vote-title = [orange]{ -xcore } — [scarlet]SPIEL VORBEI!
map-vote-content =
    { "" }
    Nächste Karte: [accent]{ $mapName }[] von [accent]{ $author }[white].
    Das neue Spiel beginnt in [accent]{ $seconds }[white] { $seconds ->
        [one] Sekunde
       *[other] Sekunden
    }.
    { "" }
    [cyan]Hat dir diese Karte gefallen?
map-vote-like = [green]👍 Gefällt mir
map-vote-dislike = [red]👎 Gefällt mir nicht
map-vote-like-selected = [gray]Dir hat sie gefallen
map-vote-dislike-selected = [gray]Dir hat sie nicht gefallen
map-maps = Karten
map-maps-back = Zurück zur Kartenliste
current-map = Aktuelle Karte
next-map = Nächste Karte

# Map UI Modernized
map-ui-search-hint = Karte oder Autor suchen...
map-ui-total = [lightgray]Karten: [white]{ $count }[]
map-ui-about-title = Über die Karte
map-ui-rtv-title = Kartenwechsel
map-ui-no-maps-found = [lightgray]Keine passenden Karten gefunden.[]
map-ui-by = von [lightgray]{ $author }[]
map-ui-mode = Modus: [white]{ $mode }[]
map-ui-loading = [gray]Wird geladen...[]
map-ui-no-preview = [gray]Keine Vorschau[]
map-ui-dimensions = [gray]Größe: [white]{ $width } x { $height }[]
map-ui-total-plays = [gray]Gespielt: [white]{ $played } [lightgray]({ $playedYear } dieses Jahr)[]
map-ui-last-played = [gray]Zuletzt gespielt: [white]{ $lastPlayed }[]
map-ui-description = [gray]Beschreibung: [lightgray]{ $description }[]
map-ui-no-description = [gray]Beschreibung: [lightgray]Keine Beschreibung vorhanden.[]

map-ui-col-duration = Dauer
map-ui-duration-min = [gray]Min.: [white]{ $value }[]
map-ui-duration-avg = [gray]Schnitt: [white]{ $value }[]
map-ui-duration-max = [gray]Max.: [white]{ $value }[]

map-ui-col-popularity = Beliebtheit
map-ui-popularity-score = [gray]Wertung: [white]{ $value }[]
map-ui-popularity-pop = [gray]Beliebtheit: [white]{ $value }[]
map-ui-popularity-interest = [gray]Interesse: [white]{ $value }[]

map-ui-col-community = Community
map-ui-community-approval = [gray]Zustimmung: [green]{ $rate }%[]

map-ui-btn-like = Gefällt mir ({ $count })
map-ui-btn-dislike = Gefällt mir nicht ({ $count })

map-ui-rtv-active-status = [accent]● Abstimmung läuft: [white]{ $votes }/{ $required }[] [gray](endet in [white]{ $seconds } s[gray])[]
map-ui-rtv-vote-yes = Für diese Karte stimmen
map-ui-rtv-start = Abstimmung für diese Karte starten
map-ui-admin-rtv = Karte jetzt wechseln
map-ui-admin-rtv-confirm = Zum Bestätigen erneut drücken

gamemode-survival = Überleben
gamemode-attack = Angriff
gamemode-pvp = PvP
gamemode-sandbox = Sandbox
gamemode-editor = Editor
rtv-vote =
    { $nickname }[lightgray] hat dafür gestimmt, die aktuelle Karte zu [orange]{ $mapName }[lightgray] zu wechseln. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Gib [orange]y[] oder [orange]n[] ein, um abzustimmen.
rtv-left = { $nickname }[lightgray] ist gegangen. Die Stimme für den Kartenwechsel wurde zurückgezogen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
rtv-fail = [lightgray]Abstimmung gescheitert. Nicht genug Stimmen für den Wechsel zu [orange]{ $mapName }[].
rtv-success = [orange]Abstimmung erfolgreich. Die Karte [accent]{ $mapName }[] wird in [accent]{ $mapLoadDelay }[] { $mapLoadDelay ->
    [one] Sekunde
   *[other] Sekunden
} geladen…
rtv-cancelled = [lightgray]Die Abstimmung für den Wechsel zu [orange]{ $mapName }[lightgray] wurde von { $admin } abgebrochen.
vnw-vote =
    { $nickname }[lightgray] hat dafür gestimmt, Welle [orange]{ $wave }[lightgray] früher zu starten. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Gib [orange]y[] oder [orange]n[] ein, um abzustimmen.
vnw-left = { $nickname }[lightgray] ist gegangen. Die Stimme für den früheren Start von Welle [orange]{ $wave }[lightgray] wurde zurückgezogen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vnw-fail = [lightgray]Abstimmung gescheitert. Nicht genug Stimmen, um Welle [orange]{ $wave }[] früher zu starten.
vnw-success = [orange]Abstimmung erfolgreich. Welle [accent]{ $wave }[] startet jetzt.
vnw-cancelled = [lightgray]Die Abstimmung über den früheren Start von Welle [orange]{ $wave }[lightgray] wurde von { $admin } abgebrochen.
vnw-obsolete = [lightgray]Welle [orange]{ $wave }[lightgray] hat bereits begonnen, das Abstimmungsergebnis wird nicht mehr gebraucht.
# ==============================================================================
# Statistics & Ranks & Players
# ==============================================================================
commands-player-description = Zeigt die Statistik eines Spielers.
commands-settings-description = Öffnet deine Spielereinstellungen.
player-menu-player = Spieler

# Modern Player Stats UI
player-stats-title = [orange]{ -xcore } — Spielerprofil
player-stats-tab-overview = Übersicht
player-stats-tab-stats = Statistik
player-stats-tab-players = Online ({ $count })

player-stats-status-online = [lime]● Online[]
player-stats-status-offline = [gray]○ Offline[]
player-stats-no-bio = [gray]Noch keine Beschreibung.[]
player-stats-loading = [lightgray]Daten werden geladen...[]
player-stats-no-stats = [gray]Noch keine Spieldaten erfasst.[]
player-stats-filter-all = Filter: Alle
player-stats-filter-admins = Filter: Nur Admins
player-stats-filter-non-admins = Filter: Keine Admins
player-stats-max-rank = [gold]★ HÖCHSTER RANG ERREICHT ★[]
player-stats-max-league = [gold]★ HÖCHSTE LIGA ERREICHT ★[]
player-stats-hexed-wins-left = [lightgray]Noch { $wins } Siege bis [white]{ $rank }[]
player-stats-league-elo-left = [lightgray]Noch { $elo } ELO bis [white]{ $league }[]
player-stats-ratio-legend = [lightgray]Blockverhältnis[]

player-stats-account-created = [gray]Dabei seit:[]
player-stats-play-time = [gray]Spielzeit:[]
player-stats-legacy-pvp-rating = [gray]Altes PvP:[]
player-stats-hexed-rank = [gray]Altes Hexed:[]
player-stats-hexed-leaderboard = [gray]Hexed-Top:[]

player-stats-all-modes-hint = [gray]Alle Modi zusammen; je Modus im Reiter „Statistik“[]

player-stats-blocks-built = [gray]Gebaute Blöcke:[]
player-stats-row-destroyed = Zerstört
player-stats-row-units-produced = Gebaute Einheiten
player-stats-row-units-lost = Verlorene Einheiten

player-stats-victories-value = [gray]Siege:[] [lime]{ $wins }[] [gray]von[] [white]{ $games }[]  [darkgray]|[]  [sky]{ $winRate }%[] [gray]Siegquote[]
player-stats-hexed-points = [gray]({ $points } Pkt.)[]

player-stats-btn-settings = Einstellungen
player-stats-btn-matches = Matches
player-stats-btn-audit = Verlauf
player-menu-players = Spieler online
player-menu-players-title = [orange]{ -xcore } — Spieler online
player-menu-players-empty = Keine Spieler online
player-menu-settings-title = [orange]{ -xcore } — Spielereinstellungen
player-menu-settings-chat = Chat-Einstellungen

# Modern Player Settings Form
player-settings-tab-profile = Profil
player-settings-tab-chat = Chat
player-settings-tab-badges = Abzeichen
player-settings-chat-preview = Chat-Vorschau
player-settings-chat-preview-sample = Beispiel
player-settings-chat-preview-message = Hallo Welt!
player-settings-symbol-color-mode = Abzeichenfarbe
player-settings-badges-my = Meine Abzeichen
player-settings-badges-all = Alle Abzeichen
player-settings-badge-equip = Anlegen
player-settings-badge-unequip = Ablegen
player-settings-badge-preview = Vorschau
player-settings-badge-previewing = In der Vorschau
player-settings-translator-lang = Chat-Übersetzer
player-settings-translator-off = Aus
player-settings-badges-empty = Du hast noch keine Abzeichen freigeschaltet.
player-settings-manage-badges = Abzeichen verwalten
player-settings-global-chat = Globaler Chat
player-settings-discord-relay = Discord-Weiterleitung
player-settings-leaderboard = Bestenliste anzeigen
player-settings-language = Sprache
player-settings-saved = [lime]Einstellungen gespeichert![]
player-settings-reset-feedback = [lightgray]Eigener Name zurückgesetzt.[]
player-settings-tab-language = Sprache
player-settings-identity = Name und Beschreibung
player-settings-interface = Bildschirm
player-settings-leaderboard-hint = Die Liste der besten Spieler über dem Spiel. Funktioniert in Mini-PvP.
player-settings-global-chat-hint = Nachrichten von Spielern auf den anderen XCore-Servern.
player-settings-discord-relay-hint = Nachrichten aus dem Discord-Kanal des Servers im Spielchat.
player-settings-translator-hint = Nachrichten anderer Spieler werden in die gewählte Sprache übersetzt.
player-settings-language-hint = Die Sprache der Menüs und Servernachrichten. Auto folgt der Sprache deines Spiels.
player-menu-settings-customNickname = Name bearbeiten
player-menu-settings-customNickname-message = [lightgray]Leer lassen zum Zurücksetzen
player-menu-settings-customNickname-reset = [scarlet]Name zurücksetzen
player-menu-settings-description = Beschreibung bearbeiten
audit-menu-actions-open = Aktionen
audit-menu-tab-sanctions = Erhaltene Strafen
audit-menu-tab-actions = Durchgeführte Aktionen
audit-menu-filter-all = Alle
audit-menu-filter-bans = Sperren
audit-menu-filter-mutes = Stummschaltungen
audit-menu-filter-warns = Verwarnungen
audit-menu-filter-other = Sonstiges
audit-menu-btn-back = Zurück zum Verlauf
audit-menu-btn-copy-id = ID kopieren
audit-menu-copy-id-success = Die ID des Eintrags wurde in den Chat gesendet
audit-menu-field-id = Eintrags-ID
audit-menu-page = Seite { $page }
audit-menu-details-unavailable = Der Eintrag ist nicht verfügbar.
audit-menu-field-target = Spieler
audit-menu-field-actor = Durchgeführt von
audit-menu-field-server = Server
audit-menu-field-reason = Grund
audit-menu-section-time = Zeit
audit-menu-field-occurred = Wann
audit-menu-field-duration = Dauer
audit-menu-field-expires = Endet
audit-menu-status-active = AKTIV
audit-menu-status-expired = ABGELAUFEN
audit-menu-status-permanent = DAUERHAFT
audit-menu-history-empty = Für diesen Spieler gibt es noch keine Einträge.
audit-menu-history-hint = Wähle unten einen Eintrag, um Details zu sehen.
audit-menu-actions-empty = Für diesen Spieler gibt es noch keine Aktionen.
audit-menu-actions-hint = Wähle unten einen Eintrag, um zu sehen, was dieser Spieler getan hat.
audit-menu-unknown-actor = Unbekannt
audit-menu-unknown-target = Unbekannt
audit-menu-reason-unspecified = Nicht angegeben
audit-menu-duration-permanent = Dauerhaft
audit-menu-action-ban = Sperre
audit-menu-action-unban = Entsperrung
audit-menu-action-mute = Stummschaltung
audit-menu-action-unmute = Aufhebung der Stummschaltung
audit-menu-action-warn = Verwarnung
audit-menu-action-kick = Kick
audit-menu-action-note = Notiz
audit-menu-action-quarantine = Quarantäne
audit-menu-action-unquarantine = Aufhebung der Quarantäne
player-menu-time-days = { $value } T.
player-menu-time-hours = { $value } Std.
player-menu-time-minutes = { $value } Min.
badge-menu-symbol-color-default = Standardfarbe des Abzeichens
badge-menu-symbol-color-player-color = Symbol in Spielerfarbe
badge-menu-symbol-color-player-color-full = Ganzes Abzeichen in Spielerfarbe
badge-state-system = System
badge-state-system-active = System, aktiv
badge-state-active = Aktiv
badge-state-unlocked = Freigeschaltet
badge-state-locked = Gesperrt
badge-set-success = [accent]Aktives Abzeichen: [green]{ $badge }[].
badge-clear-success = [accent]Aktives Abzeichen entfernt.
error-badge-not-found = [scarlet]⚠ Das Abzeichen [accent]{ $badge }[scarlet] wurde nicht gefunden.
error-badge-not-unlocked = [scarlet]⚠ Das Abzeichen [accent]{ $badge }[scarlet] ist nicht freigeschaltet.
error-badge-not-selectable = [scarlet]⚠ Das Abzeichen [accent]{ $badge }[scarlet] kann nicht manuell gewählt werden.
badge-admin-name = Admin
badge-admin-description = Automatisches Abzeichen für Administratoren.
badge-developer-name = Entwickler
badge-developer-description = Für die Entwickler von XCore.
badge-translator-name = Übersetzer
badge-translator-description = Für alle, die XCore übersetzen.
badge-map-maker-name = Kartenbauer
badge-map-maker-description = Für die Ersteller von Karten, die auf dem Server laufen.
badge-contributor-name = Unterstützer
badge-contributor-description = Für Beiträge zu XCore oder seiner Community.
badge-bug-finder-name = Fehlerfinder
badge-bug-finder-description = Für regelmäßige, hochwertige Fehlerberichte.
badge-event-winner-name = Event-Sieger
badge-event-winner-description = Für die Gewinner besonderer Server-Events.
badge-veteran-name = Veteran
badge-veteran-description = Für langjährige, geschätzte Spieler.
badge-season-champion-name = Saisonmeister
badge-season-champion-description = Für eine Platzierung auf dem Podest einer Wertungssaison.
commands-lb-description = Bestenliste ein-/ausschalten.
commands-lb-success =
    { $leaderboardEnabled ->
        [true] [accent]Bestenliste [green]eingeschaltet.
       *[other] [accent]Bestenliste [scarlet]ausgeschaltet.
    }
leaderboard = [blue]Bestenliste
commands-observer-description = Wechselt in den Zuschauermodus. Deine aktuelle Einheit wird entfernt und du kommst ins Zuschauerteam.
commands-rank-description = Zeigt deinen Rang oder den eines anderen Spielers.
commands-ranks-description = Zeigt Informationen über die Ränge.
commands-top-description = Die besten Spieler.
commands-season-description = Wertungssaison: verbleibende Zeit, deine Platzierung und die Sieger der letzten Saison.
commands-matches-description = Deine Wertungsmatches: Ergebnisse, Wertungsänderungen und mit wem du gespielt hast.
commands-pvp-description = MiniPvP-Anleitung: die Runde, die Serverregeln und wie die Wertung funktioniert.
top-menu-title = [orange]{ -xcore } — Beste Spieler: [accent]{ $category }
top-menu-empty =
    [accent]Kategorie: [green]{ $category }[]
    [gray]Noch keine Spieler.
top-menu-category-mini-pvp = MiniPvP
top-menu-category-playtime = Spielzeit
top-menu-category-hexed = Hexed
top-menu-entry-playtime = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [green]{ $value }[]
top-menu-entry-hexed = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [violet]{ $rankName }[] [gold]•[] [cyan]{ $value }[]
top-menu-total-count = { $count } Spieler
top-menu-on-this-page = auf dieser Seite
top-menu-unranked = Du bist in dieser Kategorie noch nicht platziert
top-menu-self-rank-line = Dein Platz: { $rank }
top-menu-score-points = { $points } Pkt.
# ==============================================================================
# Game Modes (Hexed, PvP, Surrender, AI)
# ==============================================================================
commands-surrender-description = Aufgeben in Hexed. Dein aktuelles Team wird zerstört, deine Einheit entfernt und du kommst ins Zuschauerteam.
commands-observer-success = [green]Du schaust jetzt zu
commands-observer-exit-success = [green]Du schaust nicht mehr zu
commands-ai-description = KI steuern.
hexed-ranks-newbie = Neuling
hexed-ranks-regular = Stammspieler
hexed-ranks-advanced = Fortgeschritten
hexed-ranks-veteran = Veteran
hexed-ranks-davastator = Verwüster
hexed-ranks-the_legend = Die Legende
rating_league_scrap = Schrott
rating_league_copper = Kupfer
rating_league_lead = Blei
rating_league_graphite = Graphit
rating_league_silicon = Silizium
rating_league_titanium = Titan
rating_league_thorium = Thorium
rating_league_plastanium = Plastanium
rating_league_phase_fabric = Phasengewebe
rating_league_surge_alloy = Spannungslegierung
pvp-match-settlement-win = [accent]■ Ergebnis: [green]Sieg![] Deine Wertung: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [green](+{ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-loss = [accent]■ Ergebnis: [scarlet]Niederlage![] Deine Wertung: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [scarlet]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-draw = [accent]■ Ergebnis: [yellow]Unentschieden![] Deine Wertung: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [yellow]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-exempt = [accent]■ Ergebnis: [lightgray]Keine Wertungsänderung (zu wenig aktive Spielzeit).[]
pvp-match-settlement-details = [lightgray]Matchdetails: [white]/matches[][]
season-ending-soon = [accent]■ [white]{ $ladder }[]: Saison { $number } endet in [stat]{ $remaining }[]. Nutze deine letzten Partien!
season-started = [accent]■ [white]{ $ladder }[]: Saison { $previous } ist vorbei. Saison { $number } hat begonnen!
season-reset-soft = [lightgray]Die Wertungen wurden Richtung Startwert gezogen, die Partienzähler beginnen bei null.[]
season-reset-hard = [lightgray]Alle beginnen wieder mit der Startwertung.[]
season-reset-none = [lightgray]Die Wertungen bleiben, die Partienzähler beginnen bei null.[]
season-title = Saison { $number }
top-menu-scope-current = { $season } [lightgray]· endet in { $remaining }[]
top-menu-scope-past = { $season } [gray]· { $from } – { $to }[]
ladder-profile-standing = { $leagueIcon } [white]{ $league }[] [accent]{ $rating } ELO[]
ladder-profile-headline = [accent]{ $icon }[] [lightgray]{ $ladder }:[] { $standing }
ladder-profile-unplaced = [gray]in dieser Saison keine gewerteten Partien[]
ladder-profile-matches = [lightgray]Partien:[] [white]{ $matches }[]
ladder-profile-wins = [lightgray]Siege:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-firsts = [lightgray]1. Plätze:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-top3 = [lightgray]Top 3:[] [white]{ $top3 }[] [gray]({ $rate }%)[]
ladder-profile-rank = [lightgray]Platz:[] [accent]#{ $rank }[]
ladder-profile-peak = [lightgray]Höchstwert:[] [white]{ $rating }[]
ladder-profile-season = [lightgray]{ $season } · endet in [white]{ $remaining }[][]
ladder-profile-season-closing = [lightgray]{ $season } · Ergebnisse werden ausgewertet[]
ladder-profile-history = [gray]{ $season } — { $rank }, { $league }, { $rating } ELO[]
season-menu-title = Wertungssaisons
season-menu-card-title = { $ladder } — { $season }
season-menu-ends = [lightgray]Endet in [white]{ $remaining }[] ({ $date })[]
season-menu-closing = [lightgray]Die Saison ist vorbei, die Ergebnisse werden ausgewertet.[]
season-menu-participants = [lightgray]Spieler in dieser Saison: [white]{ $count }[][]
season-menu-you = [lightgray]Du:[] { $standing }
season-menu-previous = [lightgray]{ $season } — Sieger:[]
season-menu-podium-entry = [gold]{ $place }.[] [white]{ $name }[] [gray]—[] { $league } [accent]{ $rating }[]
season-menu-open-top = Bestenliste
season-menu-prizes = [lightgray]Preise dieser Saison:[]
season-menu-prize-entry = [gold]{ $places }.[] [white]{ $prize }[]
season-menu-podium-prizes = [gray] · [gold]{ $prizes }[]
prize-grant-line = [lightgray]{ $season } · Preis:[] [gold]{ $prize }[] [gray]({ $status })[]
prize-status-pending = wartet auf Übergabe
prize-status-granted = erhalten
prize-status-delivered = zugestellt
prize-status-failed = ein Admin kümmert sich darum
season-menu-empty = Es gibt noch keine Wertungssaisons.
pvp-hud-status = [accent]MiniPvP[] | [stat]Am Leben:[] { $teams } | [gray]{ $time }[]
pvp-you-spectator = [scarlet]Du wurdest ausgeschaltet. Bitte warte auf das nächste Spiel.

# MiniPvP guide (/pvp info)
pvp-guide-title = So wird hier gespielt
pvp-guide-subtitle = Normales Mindustry-PvP: Teams bauen Basen und zerstören die Kerne der anderen. Hier steht, was diesen Server unterscheidet und wie die Wertung funktioniert.
pvp-guide-hint = Erneut öffnen: [accent]/pvp info[]
pvp-guide-join-hint = [lightgray]MiniPvP-Regeln und Wertung:[] [accent]/pvp info[]
pvp-guide-menu-button = So spielst du MiniPvP
pvp-guide-tab-round = Runde
pvp-guide-tab-rules = Regeln
pvp-guide-tab-rating = Wertung
pvp-guide-stat-minutes = Minuten gespielt
pvp-guide-stat-teams = Teams im Spiel
pvp-guide-stat-players = Spieler in Teams
pvp-guide-stat-zone = Kacheln um einen Kern
pvp-guide-stat-unitcap = Einheitenlimit
pvp-guide-stat-banned = Blöcke verboten
pvp-guide-stat-start = Startwertung
pvp-guide-stat-top = beste Spieler
pvp-guide-stat-matches = Matchverlauf

pvp-guide-now-title = Gerade jetzt
pvp-guide-now-map = Karte: [accent]{ $map }[]
pvp-guide-now-players = { $count } { $count ->
        [one] Spieler
       *[other] Spieler
    }
pvp-guide-win-title = So gewinnst du
pvp-guide-win-text = Zerstöre jeden gegnerischen Kern. Das letzte Team mit Kernen und Spielern gewinnt. Ein Team, in dem niemand mehr ist, scheidet aus.
pvp-guide-out-title = Ausgeschieden: zuschauen bis zum Ende
pvp-guide-out-text =
    Dein Team hat seinen letzten Kern verloren: Du schaust bis zur nächsten Runde zu.
    Mitten in der Runde gegangen und zurückgekommen: Du kommst ins selbe Team.
pvp-guide-commands-title = Befehle
pvp-guide-cmd-info = dieses Fenster
pvp-guide-cmd-top = Bestenliste
pvp-guide-cmd-season = Saison und Preise
pvp-guide-cmd-matches = deine Matches und ihre Wertung
pvp-guide-cmd-rtv = für einen Kartenwechsel stimmen
pvp-guide-cmd-observer = von der Seite zuschauen

pvp-guide-zone-title = Kein Bauen an fremden Kernen
pvp-guide-zone-text = Näher als [accent]{ $tiles }[] Kacheln an einem gegnerischen Kern kannst du nicht bauen. Um vorzurücken, zerstöre zuerst diesen Kern.
pvp-guide-zone-polygon-title = Das Land ist zwischen den Kernen aufgeteilt
pvp-guide-zone-polygon-text = Du kannst nur dort bauen, wo der nächste Kern dir gehört. Um fremdes Land zu nehmen, zerstöre den Kern, zu dem es gehört.
pvp-guide-unitcap-title = Einheitenlimit
pvp-guide-unitcap-text = Ein Team beginnt mit einem Limit von [accent]{ $cap }[], und jeder Kern erhöht es.
pvp-guide-unitcap-fixed-title = Einheitenlimit
pvp-guide-unitcap-fixed-text = Ein Team hat höchstens [accent]{ $cap }[] Einheiten, egal wie viele Kerne es hält.
pvp-guide-multipliers-title = Anderes Gleichgewicht
pvp-guide-multipliers-text = Auf dieser Karte weichen diese Werte vom Üblichen ab:
pvp-guide-rule-unit-damage = Schaden von Einheiten
pvp-guide-rule-unit-health = Lebenspunkte von Einheiten
pvp-guide-rule-unit-cost = Kosten von Einheiten
pvp-guide-rule-unit-build-speed = Produktionstempo von Einheiten
pvp-guide-rule-block-damage = Schaden von Gebäuden
pvp-guide-rule-block-health = Lebenspunkte von Gebäuden
pvp-guide-rule-build-cost = Kosten von Gebäuden
pvp-guide-rule-build-speed = Bautempo
pvp-guide-banned-blocks-title = Verbotene Blöcke
pvp-guide-banned-units-title = Verbotene Einheiten
pvp-guide-other-title = Außerdem
pvp-guide-other-fog = Nebel des Krieges: Du siehst nur, was deine Gebäude und Einheiten sehen.
pvp-guide-other-capture = Ein zerstörter Kern geht an das Team, das ihn zerstört hat.
pvp-guide-other-reactors = Reaktoren explodieren nicht.
pvp-guide-vanilla-title = Normale Regeln
pvp-guide-vanilla-text = Auf dieser Karte gelten die Regeln von normalem Mindustry-PvP.

pvp-guide-elo-title = ELO-Wertung
pvp-guide-elo-text = Alle beginnen mit [accent]{ $start }[]. Ein Sieg hebt deine Wertung, eine Niederlage senkt sie. Um wie viel, hängt von der Wertung deines Teams und deiner Gegner ab: Ein Sieg gegen Stärkere bringt mehr.
pvp-guide-leave-title = Gehen verhindert keine Niederlage
pvp-guide-leave-text = Verliert dein Team, verlierst du die volle Wertung, auch wenn du vorher gegangen oder Zuschauer geworden bist. Nichts verlierst du nur, wenn du weniger als [accent]{ $seconds }[] s gespielt hast.
pvp-guide-unrated-title = Wann sich die Wertung nicht ändert
pvp-guide-unrated-text =
    Eine Runde kürzer als [accent]{ $seconds }[] s oder mit weniger als [accent]{ $players }[] gewerteten Spielern zählt nicht.
    Ein Sieger muss mindestens [accent]{ $winner }%[] der Runde spielen, sonst steigt die Wertung nicht.
    Spät einem verlierenden Team beigetreten und weniger als [accent]{ $late }%[] der Runde gespielt: Deine Wertung sinkt nicht.
pvp-guide-seasons-title = Ligen und Saisons
pvp-guide-seasons-text = Deine Wertung bestimmt deine Liga. Die Wertung läuft in Saisons: Am Ende einer Saison bekommen die Besten Preise. Ergebnisse jedes Matches: [accent]/matches[].
# ==============================================================================
# Events & Notifications
# ==============================================================================
player-joined-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]ist beigetreten.
player-joined-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]ist beigetreten.
player-joined-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]ist beigetreten.
player-joined-none = { $nickname } [accent]ist beigetreten.

player-left-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]ist gegangen.
player-left-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]ist gegangen.
player-left-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]ist gegangen.
player-left-none = { $nickname } [accent]ist gegangen.

player-settings-identity-mode = [accent]Kennung in Meldungen:[]
player-settings-identity-mode-pid = Nur ID (#12)
player-settings-identity-mode-username = Nur Benutzername (@Steve)
player-settings-identity-mode-both = Beides (@Steve #12)
player-settings-identity-mode-none = Ausgeblendet

notification-votekick-playtime =
    [accent]Glückwunsch! Du hast [lightgray]{ $votekickPlayTime }[] { $votekickPlayTime ->
        [one] Minute
       *[other] Minuten
    } gespielt und kannst jetzt Kick-Abstimmungen starten.
notification-global-chat-playtime =
    [accent]Glückwunsch! Du hast [lightgray]{ $globalChatPlayTime }[] { $globalChatPlayTime ->
        [one] Minute
       *[other] Minuten
    } gespielt und kannst jetzt im globalen Chat schreiben.
    [lightgray]Gib [accent]/g [gray]<Nachricht…>[lightgray] ein, um eine Nachricht zu senden.
notification-admin-kick = { $admin }[accent] hat { $target }[] gekickt.
notification-admin-wave-skip = { $admin }[accent] hat die Welle übersprungen.
new-year-greeting = [gold]★[] [white]Frohes neues Jahr 2027![]
new-year-midnight = [gold]★[] [white]In [accent]{ $zone }[] hat gerade 2027 begonnen. Frohes neues Jahr![]
server-restart-countdown =
    Neustart in { $seconds ->
        [one] { $seconds } Sekunde
       *[other] { $seconds } Sekunden
    }
like-map-success = [green]Dir gefällt diese Karte!
like-map-changed = [green]Du hast deine Meinung zu „Gefällt mir“ geändert!
dislike-map-success = [orange]Dir gefällt diese Karte nicht.
dislike-map-changed = [orange]Du hast deine Meinung zu „Gefällt mir nicht“ geändert.
like-event-success = [green]Dir gefällt dieses Event!
like-event-changed = [green]Du hast deine Meinung zu „Gefällt mir“ geändert!
dislike-event-success = [orange]Dir gefällt dieses Event nicht.
dislike-event-changed = [orange]Du hast deine Meinung zu „Gefällt mir nicht“ geändert.

# ==============================================================================
# Events (Server)
# ==============================================================================

commands-event-description = Menü zur Event-Verwaltung.
commands-events-description = Liste aller Events auf den Servern.
event-events = Events
event-menu-main = Haupt-Events
event-menu-event = Event
event-menu-create-start-default = Event von { $playerName }
event-menu-create-start-map = Event für diese Karte erstellen
event-ui-title = Events
event-ui-server-time = Serverzeit: { $zone }
event-ui-tab-upcoming = Bald
event-ui-tab-major = Große
event-ui-tab-past = Vergangene
event-ui-tab-mine = Meine
event-ui-now-running = Läuft gerade
event-ui-now-vote = Abstimmung
event-ui-empty-upcoming = Noch keine Events geplant. Erstelle das erste!
event-ui-empty-major = Noch keine großen Events geplant.
event-ui-empty-past = Noch kein Event ist beendet.
event-ui-empty-mine = Du hast noch kein Event erstellt.
event-ui-create = Event erstellen
event-ui-load-failed = Die Events konnten nicht geladen werden. Versuche es erneut.
event-ui-state-active = Läuft gerade
event-ui-state-active-until = Läuft bis { $time }
event-ui-state-finished = Beendet
event-ui-state-finished-at = Beendet am { $date }
event-ui-state-unscheduled = Ohne Datum
event-ui-major = Groß
event-ui-major-hint = Mit einem Stern markiert und in einem eigenen Tab gesammelt
event-ui-temporary = Zeitlich begrenzt
event-ui-temporary-hint = Endet von selbst zur Endzeit
event-ui-about = Über das Event
event-ui-no-description = Keine Beschreibung.
event-ui-author = Autor: { $author }
event-ui-created = Erstellt: { $date }
event-ui-map-schedule = Karte und Zeitplan
event-ui-map-none = Keine Karte
event-ui-map-pick = Karte wählen
event-ui-planned-start = Beginn: { $time }
event-ui-planned-end = Ende: { $time }
event-ui-started = Begonnen: { $time }
event-ui-ended = Beendet: { $time }
event-ui-not-set = nicht festgelegt
event-ui-open-map = Karte öffnen
event-ui-rating = Bewertung
event-ui-launch = Start
event-ui-launch-hint = Die Spieler starten ein Event selbst — per Abstimmung. Es beginnt beim nächsten Kartenwechsel.
event-ui-launch-again = Dieses Event fand schon statt. Es kann erneut gestartet werden.
event-ui-launch-active = Das Event läuft gerade.
event-ui-launch-voting = Die Abstimmung läuft: { $votes } von { $required }. Schreibe y oder n in den Chat.
event-ui-launch-busy = Es läuft eine andere Abstimmung. Warte, bis sie endet.
event-ui-vote = Abstimmung starten
event-ui-vote-busy = Es läuft bereits eine Abstimmung.
event-ui-vote-stopped = Die Abstimmung wurde gestoppt.
event-ui-force = Sofort starten
event-ui-force-confirm = Wirklich starten?
event-ui-stop = Event stoppen
event-ui-stop-confirm = Wirklich stoppen?
event-ui-stop-vote = Abstimmung stoppen
event-ui-stopped = Das Event wurde gestoppt.
event-ui-to-list = Zur Liste
event-ui-edit = Ändern
event-ui-editor-new = Neues Event
event-ui-editor-edit = Event ändern
event-ui-texts = Name und Beschreibung
event-ui-name = Name
event-ui-description = Beschreibung
event-ui-description-hint = Worum es bei dem Event geht
event-ui-map = Karte
event-ui-schedule = Zeitplan und Art
event-ui-start = Beginn
event-ui-end = Ende
event-ui-save = Speichern
event-ui-saved = Das Event wurde gespeichert.
event-ui-draft-restored = Dein unfertiges Event ist wieder da.
event-ui-maps-title = Kartenauswahl
event-ui-to-editor = Zum Editor
event-ui-time-start = Beginn des Events
event-ui-time-end = Ende des Events
event-ui-time-unset = Nicht festgelegt
event-ui-time-unset-hint = Mit den Pfeilen oder einer Taste unten festlegen
event-ui-time-hours = { $value } Std.
event-ui-time-minutes = { $value } Min.
event-ui-time-now = Jetzt
event-ui-time-in-hour = In einer Stunde
event-ui-time-today-evening = Heute 20:00
event-ui-time-tomorrow-noon = Morgen 12:00
event-ui-time-plus-hour = +1 Std.
event-ui-time-plus-three-hours = +3 Std.
event-ui-time-plus-day = +1 Tag
event-ui-time-apply = Fertig
event-ui-time-clear = Löschen
event-ui-error-no-map = Wähle zuerst eine Karte.
event-ui-error-no-end = Ein zeitlich begrenztes Event braucht eine Endzeit.
event-ui-error-end-before-start = Das Ende muss nach dem Beginn liegen.
event-ui-error-not-allowed = Du darfst dieses Event nicht ändern.
event-ui-error-gone = Dieses Event gibt es nicht mehr.
event-ui-error-save-failed = Das Event konnte nicht gespeichert werden. Versuche es erneut.
vote-event-vote =
    { $nickname }[lightgray] hat dafür gestimmt, das aktuelle Event zu [orange]{ $name }[lightgray] zu wechseln. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Gib [orange]y[] oder [orange]n[] ein, um abzustimmen.
vote-event-left = { $nickname }[lightgray] ist gegangen. Die Stimme für den Event-Wechsel wurde zurückgezogen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vote-event-fail = [lightgray]Abstimmung gescheitert. Nicht genug Stimmen für den Wechsel zu [orange]{ $name }[].
vote-event-success = [orange]Abstimmung erfolgreich. Das Event [accent]{ $name }[] wird beim nächsten Kartenwechsel geladen.
vote-event-cancelled = [lightgray]Die Abstimmung für den Wechsel zu [orange]{ $name }[lightgray] wurde von Administrator { $admin } abgebrochen.
event-end = Das Event [green]{ $name }[] ist beendet!
# ==============================================================================
# Errors
# ==============================================================================
error-access-denied = [scarlet]⚠ Zugriff verweigert.
error-ip-changed = [scarlet]⚠ Deine IP-Adresse hat sich geändert. Die Admin-Rechte wurden entzogen.
error-player-not-found = [scarlet]Spieler nicht gefunden.
error-player-not-teammate = [scarlet]⚠ Der Spieler ist nicht in deinem Team.
error-player-admin = [scarlet]⚠ Versuch nicht, einen Admin zu kicken. ⚠
error-already-voted = [scarlet]⚠ Du hast bereits abgestimmt. Immer mit der Ruhe.
error-playtime-requirement =
    [scarlet]⚠ Du musst mindestens { $time } { $time ->
        [one] Minute
       *[other] Minuten
    } gespielt haben, um diese Funktion zu nutzen.
error-vote-yourself = [scarlet]⚠ Du kannst nicht in deiner eigenen Abstimmung abstimmen.
error-vote-in-progress = [scarlet]⚠ Es läuft bereits eine Abstimmung.
error-no-voting = [scarlet]⚠ Im Moment läuft keine Abstimmung.
error-wave-vote-unavailable = [scarlet]⚠ Eine Welle früher zu starten geht nur in wellenbasierten Modi.
error-map-not-event = [scarlet]⚠ Die Karte gehört nicht zum aktuellen Event.
error-map-not-found = [scarlet]⚠ Karte nicht gefunden! [accent]Mit [cyan]/maps[] siehst du alle verfügbaren Karten.
error-event-not-found = [scarlet]⚠ Event nicht gefunden! [accent]Mit [cyan]/events[] siehst du alle verfügbaren Events.
error-wrong-period-format = [scarlet]⚠ Falsches Zeitformat. Beispiel: 1h 30m, 30 ({ hours })
error-wrong-ban-period = [scarlet]⚠ Falsche Sperrdauer. Höchstens { $days } Tage, z. B. 1d, 12h, 30m, oder perm für eine dauerhafte Sperre.
error-admin-password-too-short = [scarlet]⚠ Das Admin-Passwort muss mindestens 8 Zeichen lang sein.
error-wrong-admin-password = [scarlet]⚠ Falsches Admin-Passwort.
error-internal = [scarlet]Interner Fehler.
error-processing-request = [scarlet]Bei der Verarbeitung der Anfrage ist ein Fehler aufgetreten.
error-no-access = [scarlet]⚠ Kein Zugriff.
error-nickname-too-long = [scarlet]⚠ Der Name ist zu lang. Höchstens { $max } sichtbare Zeichen.
error-private-message-self = [scarlet]⚠ Du kannst dir selbst keine private Nachricht senden.
error-private-message-empty = [scarlet]⚠ Die Nachricht darf nicht leer sein.
error-private-message-too-long = [scarlet]⚠ Die Nachricht ist zu lang. Höchstens { $max } Zeichen.
error-private-message-cooldown = [scarlet]⚠ Warte { DURATION($seconds) }, bevor du die nächste private Nachricht sendest.
error-private-message-target-unavailable = [scarlet]⚠ Dieser Spieler kann gerade keine privaten Nachrichten empfangen.
error-private-message-no-reply-target = [scarlet]⚠ Kein aktueller Kontakt, dem du antworten kannst.
error-private-message-not-found = [scarlet]⚠ Nachricht nicht gefunden.
error-private-message-block-self = [scarlet]⚠ Du kannst dich nicht selbst blockieren.
error-private-message-block-limit = [scarlet]⚠ Grenze der Blockliste erreicht ({ $limit }).
ban-menu-duration-title = [orange]{ -xcore } - Dauer der Sperre
ban-menu-duration-message = Gib die Dauer der Sperre für { $nickname } ein. Beispiel: 1d, 12h, 30m, perm
ban-menu-reason-title = [orange]{ -xcore } - Grund der Sperre
ban-menu-reason-message = Gib den Grund der Sperre für { $nickname } ein. Leer lassen für den Standardgrund.
ban-menu-confirm-title = [orange]{ -xcore } - Sperre bestätigen
ban-menu-confirm-content =
    [white]Spieler: { $nickname }[]
    [white]Dauer: [accent]{ $duration }[]
    [white]Grund: [accent]{ $reason }[]
ban-menu-confirm-action = [scarlet]Spieler sperren
error-invalid-syntax = [scarlet]⚠ Ungültige Befehlssyntax. Verwendung: [lightgray]/'{ $syntax }'.
error-argument-parse-generic = [scarlet]⚠ Ungültiges Argument.
exception-unexpected = [scarlet]⚠ Beim Ausführen dieses Befehls ist ein interner Fehler aufgetreten.
exception-invalid-argument = [scarlet]⚠ Ungültiges Befehlsargument: '{ $cause }'.
exception-no-such-command = [scarlet]⚠ Unbekannter Befehl.
exception-no-permission = [scarlet]⚠ Zugriff verweigert.
exception-invalid-sender = [scarlet]⚠ '{ $actual }' kann diesen Befehl nicht ausführen. Benötigter Absender: [lightgray]{ $expected }[].
exception-invalid-sender-list = [scarlet]⚠ '{ $actual }' kann diesen Befehl nicht ausführen. Erlaubte Absender: [lightgray]{ $expected }[].
exception-invalid-syntax = [scarlet]⚠ Ungültige Befehlssyntax. Verwendung: [lightgray]/'{ $syntax }'.
argument-parse-failure-boolean = [scarlet]⚠ '{ $input }' ist kein gültiger Wahrheitswert.
argument-parse-failure-number = [scarlet]⚠ '{ $input }' ist keine gültige Zahl im Bereich [{ $min }, { $max }].
argument-parse-failure-char = [scarlet]⚠ '{ $input }' ist kein gültiges Zeichen.
argument-parse-failure-enum = [scarlet]⚠ '{ $input }' ist keine gültige Option. Erlaubt: [lightgray]{ $acceptableValues }
argument-parse-failure-string = [scarlet]⚠ Ungültiges Textformat für '{ $input }'.
argument-parse-failure-uuid = [scarlet]⚠ Ungültiges UUID-Format: '{ $input }'.
argument-parse-failure-regex = [scarlet]⚠ Die Eingabe '{ $input }' passt nicht zum Muster '{ $pattern }'.
argument-parse-failure-color = [scarlet]⚠ '{ $input }' ist keine gültige Farbe.
argument-parse-failure-duration = [scarlet]⚠ '{ $input }' ist kein gültiges Zeitformat.
argument-parse-failure-aggregate-missing = [scarlet]⚠ Fehlender Bestandteil '{ $component }'.
argument-parse-failure-aggregate-failure = [scarlet]⚠ Ungültiger Bestandteil '{ $component }': '{ $failure }'.
argument-parse-failure-either = [scarlet]⚠ Aus '{ $input }' konnte weder { $primary } noch { $fallback } ermittelt werden.
argument-parse-failure-flag-unknown = [scarlet]⚠ Unbekanntes Flag: '{ $flag }'.
argument-parse-failure-flag-duplicate = [scarlet]⚠ Doppeltes Flag: '{ $flag }'.
argument-parse-failure-flag-duplicate-flag = [scarlet]⚠ Doppeltes Flag: '{ $flag }'.
argument-parse-failure-flag-no-flag-started = [scarlet]⚠ Kein Flag begonnen. Unklar, was mit '{ $input }' passieren soll.
argument-parse-failure-flag-missing-argument = [scarlet]⚠ Fehlendes Argument für Flag: '{ $flag }'.
argument-parse-failure-flag-no-permission = [scarlet]⚠ Du darfst das Flag '{ $flag }' nicht verwenden.
argument-parse-failure-selector-syntax = [scarlet]⚠ Ungültiger Selektor '{ $input }': [lightgray]{ $reason }
argument-parse-failure-selector-no-such-target = [scarlet]⚠ Nichts passt zu '{ $input }'.
argument-parse-failure-selector-too-many-targets = [scarlet]⚠ '{ $input }' passt zu mehreren Zielen, dieser Befehl braucht aber genau eines.
argument-parse-failure-selector-denied = [scarlet]⚠ Selektoren sind hier nicht erlaubt: [lightgray]{ $reason }
argument-parse-failure-selector-kind-not-allowed = [scarlet]⚠ Der Selektor '{ $kind }' ist hier nicht erlaubt.
argument-parse-failure-selector-sender-required = [scarlet]⚠ Der Selektor '{ $kind }' geht nur im Spiel.
argument-parse-failure-selector-limit-exceeded = [scarlet]⚠ Der Selektor passt zu { $count } Zielen, erlaubt sind { $limit }.
argument-parse-failure-team = [scarlet]⚠ Team '{ $input }' nicht gefunden.
argument-parse-failure-content = [scarlet]⚠ '{ $input }' ist kein gültiger Wert für { $type }.
argument-parse-failure-player-info = [scarlet]⚠ Kein Spielereintrag passt zu '{ $input }'.
argument-parse-failure-player-info-ambiguous = [scarlet]⚠ '{ $input }' passt zu mehreren Spielereinträgen ({ $count }); verwende stattdessen eine UUID.
argument-parse-failure-player-info-ip-denied = [scarlet]⚠ Spieler können nur über die Konsole per IP gesucht werden.
mindustry-sender-player-required = [scarlet]⚠ Dieser Befehl kann nur von Spielern verwendet werden.
# ==============================================================================
# Miscellaneous
# ==============================================================================
hours = Stunden
days = Tage
success = [green]Erfolgreich
empty = [accent]Leer
never = Nie
save = Speichern
close = [scarlet]Schließen
previous = [accent]« Zurück
next = [accent]Weiter »
cancel = Abbrechen
back = Zurück
yes = Ja
no = Nein
test = Test
site = Website
discord = Discord
github = Github
donatello = Donatello
weblate = Weblate
discord-red-vs-blue = RedVSBlue
auto = Auto
on = An
off = Aus
error-command-disabled = [scarlet]⚠ Der Befehl [accent]/{ $command }[scarlet] ist auf diesem Server deaktiviert.
error-feature-disabled = [scarlet]⚠ Diese Funktion ist auf diesem Server deaktiviert.
none = Keine
unknown = Unbekannt
error-nickname-badge-glyph = [scarlet]⚠ Der eigene Name darf keine reservierten Abzeichen-Symbole enthalten.

# Server browser (/servers)
player-servers-title = XCORE-SERVERNETZWERK
player-servers-cat-all = Alle
player-servers-cat-attack = Angriff
player-servers-cat-pvp = PvP
player-servers-cat-survival = Überleben
player-servers-cat-special = Spezial
player-servers-hint = Tippe auf eine Serverkarte, um dich zu verbinden
player-servers-refresh = Aktualisieren
player-servers-already-connected = [gold]● Du bist bereits mit diesem Server verbunden!
player-servers-transferring = [accent]Wechsel zum Server [white]{ $server }[]...
player-servers-full = [scarlet]Server { $server } ist voll! Bitte warte auf einen freien Platz.
player-servers-offline = [scarlet]Server { $server } ist gerade offline.
player-servers-not-found = [scarlet]Server '{ $server }' nicht gefunden.
player-servers-empty-category = [lightgray]In dieser Kategorie sind keine Server verfügbar.[]
player-servers-online-summary = [green]● { $players } [gray]spielen[] [darkgray]|[] [sky]{ $servers } [gray]online[]
player-servers-badge-current = [gold]● DU BIST HIER[]
player-servers-offline-badge = [darkgray]● OFFLINE[]
player-servers-capacity-full = [scarlet]● { $players }/{ $max } VOLL[]
player-servers-capacity-normal = [green]● { $players }/{ $max } { $bar }
player-servers-card-current = [lightgray]Du bist mit diesem Server verbunden[]
player-servers-card-wave = [darkgray]|[] [accent]Welle { $wave }[]
player-servers-card-empty = [sky]Sei der Erste! Starte eine Runde[]
player-servers-card-map = [gray]Karte:[] [white]{ $map }[]
player-servers-card-mode = [gray]Modus:[] [white]{ $mode }[]

announcement-hub =
    [gold]★ [accent]XCore-Server [lightgray]» [white]Langweilt dich diese Partie?
    [lightgray]Mit [accent]/hub[lightgray] kannst du jederzeit andere Server besuchen!
announcement-discord =
    [gold]★ [accent]XCore-Community [lightgray]» [white]Suchst du Mitspieler und Neuigkeiten?
    [lightgray]Tritt mit [accent]/discord[lightgray] unserem Discord-Server bei!
announcement-help =
    [gold]★ [accent]XCore-Hilfe [lightgray]» [white]Brauchst du Hilfe oder die Befehlsliste?
    [lightgray]Gib [accent]/help[lightgray] ein, um alle verfügbaren Befehle zu sehen!
announcement-report =
    [gold]★ [accent]XCore Meldungen [lightgray]» [white]Jemand griefet oder bricht die Regeln?
    [lightgray]Melde ihn mit [accent]/report[lightgray] — das Team kümmert sich darum!

announcement-friends =
    [gold]★ [accent]XCore Freunde [lightgray]» [white]Gute Runde mit jemandem gespielt?
    [lightgray]Füge ihn unter [accent]/friends[lightgray] hinzu: Du siehst, auf welchem Server er spielt, und kannst mit einem Tipp nachkommen.

error-only-players = [scarlet]⚠ Dieser Befehl kann nur von Spielern verwendet werden.

player-settings-username-editable = [gold]★ Benutzername (Event-Belohnung):[]
player-settings-username-hint = Eindeutigen Benutzernamen eingeben (4–32 Zeichen)...
player-settings-username-locked = [gray]Benutzername:[] [accent]@{ $username }[] [darkgray](Gesperrt)[]
player-settings-username-none = [gray]Benutzername: [darkgray]Nicht gesetzt (gewinne ein Event zum Freischalten)[]

error-username-empty = Der Benutzername darf nicht leer sein!
error-username-length = Der Benutzername muss 4 bis 32 Zeichen lang sein!
error-username-invalid-chars = Der Benutzername darf nur lateinische Buchstaben, Ziffern und Unterstriche enthalten!
error-username-taken = Dieser Benutzername ist bereits von einem anderen Spieler vergeben!

# ==============================================================================
# Permission nodes
# ==============================================================================
permission-mindustry-admin = Das eingebaute Admin-Menü des Spiels nutzen und Wellen überspringen
permission-xcore-moderation-mute = Spieler stummschalten
permission-xcore-moderation-unmute = Stummschaltung aufheben
permission-xcore-moderation-warn = Spieler verwarnen
permission-xcore-moderation-unwarn = Verwarnungen zurücknehmen
permission-xcore-moderation-kick = Spieler kicken
permission-xcore-moderation-ban = Spieler sperren
permission-xcore-moderation-unban = Spieler entsperren
permission-xcore-moderation-audit-others = Den Moderationsverlauf anderer Spieler ansehen
permission-xcore-moderation-votekick-immune = Kann nicht per Abstimmung gekickt werden
permission-xcore-admin-tp = Spieler teleportieren
permission-xcore-admin-broadcast = Ankündigungen an alle senden
permission-xcore-admin-kill = Einheiten und Spieler töten
permission-xcore-admin-heal = Einheiten und Spieler heilen
permission-xcore-admin-set-team = Das Team eines Spielers ändern
permission-xcore-maps-force-rtv = Die Karte ohne Abstimmung wechseln
permission-xcore-maps-force-vnw = Eine Welle ohne Abstimmung überspringen
permission-xcore-votes-cancel = Eine laufende Abstimmung abbrechen
permission-xcore-events-create-major = Große Events erstellen
permission-xcore-events-edit-others = Events anderer Spieler bearbeiten
permission-xcore-events-force-vote = Ein Event ohne Abstimmung starten
permission-xcore-events-stop = Das laufende Event beenden
permission-xcore-players-settings-others = Die Einstellungen anderer Spieler ändern
permission-xcore-players-private-info = Private Daten von Spielern sehen, etwa ihre IP-Adressen
permission-xcore-bypass-playtime = Spielzeit-Voraussetzungen von Befehlen umgehen
permission-xcore-permissions-inspect = Sehen, wer welche Berechtigungen hat
permission-xcore-permissions-manage = Rollen und Berechtigungen ändern

error-target-outranks = [scarlet]⚠ Das geht nicht bei einem Spieler, dessen Rolle nicht unter deiner liegt.
perm-me-header = [accent]Deine Rollen hier (Gewicht [white]{ $weight }[accent]):
perm-me-none = [lightgray] - keine
perm-me-logged-in = [green]Du bist als Teammitglied angemeldet.
perm-me-not-logged-in = [yellow]Du bist nicht als Teammitglied angemeldet. Nutze [white]/login <Passwort>[yellow].
perm-me-stale = [scarlet]Deine Team-Rechte sind pausiert: Der Server konnte sie nicht aktualisieren. Sie kommen von selbst zurück.

help-ui-search-hint = Befehle, Aliase oder Beschreibungen suchen
help-ui-search-empty = [lightgray]Keine Befehle für diese Suche gefunden.[]

match-history-title = Matchverlauf
match-history-rank = #{ $rank } in dieser Saison
match-history-form = Letzte { $count }:
match-history-empty = Hier erscheinen deine Wertungsmatches.
match-history-since = Der Verlauf wird seit { $date } geführt.
match-history-load-failed = Der Matchverlauf konnte nicht geladen werden. Versuche es gleich noch einmal.
match-history-back-to-list = Zur Liste
match-history-your-result = Dein Ergebnis
match-history-places = Platzierungen
match-history-team-title = #{ $place } · { $team } · Schnitt { $average }
match-history-time-now = gerade eben
match-history-time-minutes = vor { $count } Min.
match-history-time-hours = vor { $count } Std.
match-history-time-yesterday = gestern
match-history-outcome-win = [lime]Sieg[]
match-history-outcome-loss = [scarlet]Niederlage[]
match-history-outcome-unrated = [lightgray]Ohne Wertung[]
match-history-outcome-uncounted = [lightgray]Nicht gewertet[]
match-history-lineup = { $own } gegen { $other }
match-history-team-place = #{ $place } von { $teams } Teams
match-history-place = #{ $place } von { $players }
match-history-counted = Gewertet: { $reason }
match-history-not-counted = Nicht gewertet: { $reason }
match-history-counted-share = Zu { $percent } % des Matches gewertet
match-history-reason-winner = gewonnen
match-history-reason-defeated = verloren
match-history-reason-short-play = weniger als die Hälfte des Matches gespielt
match-history-reason-late-join = ganz am Ende beigetreten
match-history-reason-left-at-once = fast sofort gegangen
match-history-reason-match-unrated = das Match war ohne Wertung
match-history-reason-unknown = kein Grund gespeichert
match-history-skip-not-enough-players = zu wenige Spieler
match-history-skip-admin-stop = von einem Admin gestoppt
match-history-skip-technical-error = technischer Fehler
match-history-skip-unknown = ohne Wertung
match-history-finish-surrender = durch Aufgabe
match-history-finish-timeout = durch Zeitablauf
match-history-finish-admin-stop = von einem Admin gestoppt
match-history-finish-technical-error = technischer Fehler

# Discord submission attribution; the declared creator is supplied by the uploader.
map-upload-file-author = Autor in der Datei: { $author }
map-upload-creator = Angegebener Autor: { $person }
map-upload-submitter = Über Discord hinzugefügt: { $person }
map-upload-date = Hochgeladen: [lightgray]{ $date }[] (UTC)
map-upload-fixed-by = Korrigiert von: { $person }
map-upload-review = Prüfung #{ $case }, Revision { $revision }

map-upload-current-creator = [accent]{ $map }[] — { $creator }

discord-link-menu-website = Kontowebseite öffnen
commands-discord-link-website = [accent]Bestätige die Verknüpfung auf der Webseite:[] { $url }

# Materialized player statistics
player-stats-rebuilding = Statistiken werden neu berechnet.
player-stats-participation = Vorzeitig verlassen: { $left } · Siegesserie: { $streak }
player-stats-recent = Letzte Spiele
player-stats-outcome-win = Sieg
player-stats-outcome-loss = Niederlage
player-stats-outcome-left = Verlassen
player-stats-outcome-not_counted = Nicht gewertet
player-stats-tile-games = Spiele
player-stats-tile-wins = Siege
player-stats-tile-left = verlassen
player-stats-tile-time = in Spielen
player-stats-win-hint = Im Überleben zählt nur das Halten bis zur letzten Welle als Sieg, in Hexed nur der 1. Platz
player-stats-mode-pvp = PvP
player-stats-mode-survival = Überleben
player-stats-mode-hexed = Hexed
player-stats-mode-tower-defense = Tower Defense
player-stats-mode-rvsb = Red vs Blue
player-stats-mode-other = Events und Sonstiges
player-stats-building = Bauen
player-stats-row-games = Spiele
player-stats-row-wins = Siege
player-stats-row-left = Vorzeitig verlassen
player-stats-row-best-streak = Beste Siegesserie
player-stats-row-time = In Spielen
player-stats-row-completed = Zu Ende gespielt
player-stats-row-last-wave = Bis zur letzten Welle
player-stats-row-waves = Wellen: max. · Schnitt
player-stats-row-firsts = 1. Plätze
player-stats-row-best-place = Bester Platz · Top 3
player-stats-row-built = Gebaut
player-stats-row-deconstructed = Abgebaut
player-stats-today = heute { $time }
player-stats-yesterday = gestern { $time }
