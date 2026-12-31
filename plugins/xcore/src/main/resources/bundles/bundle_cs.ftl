# ==============================================================================
# Terms
# ==============================================================================
-xcore = Server XCore
# ==============================================================================
# General & Help
# ==============================================================================
commands-main-description = Otevře interaktivní hlavní menu.
main-menu-title = Hlavní menu
main-menu-online = { $online } online
main-menu-new = nové: { $count }
main-menu-section-play = Hrát
main-menu-section-rating = Hodnocení
main-menu-section-you = Ty
main-menu-section-help = Nápověda
main-menu-servers = Servery
main-menu-servers-hint = Hrát na jiném serveru
main-menu-maps-hint = Prohlížet, hodnotit, volit
main-menu-players-hint = Kdo je právě tady
main-menu-events-hint = Probíhající a chystané
main-menu-pvp-guide-hint = Pravidla, týmy a ligy
main-menu-top = Žebříček
main-menu-top-hint = Nejlepší a tvoje místo
main-menu-season-hint = Tvoje liga a ceny
main-menu-profile = Profil
main-menu-profile-hint = Statistiky a zápasy
main-menu-friends = Přátelé
main-menu-friends-hint = Kde právě hrají
main-menu-messages = Zprávy
main-menu-messages-hint = Číst, odpovídat, psát
main-menu-settings-hint = Jméno, chat a jazyk
main-menu-commands = Příkazy
main-menu-commands-hint = Co lze psát do chatu
main-menu-discord-hint = Propojit účet
main-menu-about = O serveru
main-menu-about-hint = Verze a odkazy
main-menu-community = Komunita
main-menu-project = Projekt
main-menu-site-link = Hráči, zápasy, žebříčky
main-menu-discord-link = Chat s hráči a týmem
main-menu-discord-red-vs-blue-link = Discord server
main-menu-github-link = Zdrojový kód
main-menu-weblate-link = Pomoz s překladem XCore
main-menu-donatello-link = Podpoř servery
commands-help-description = Otevře interaktivní menu nápovědy.
help-no-arg-description = Bez popisu.
help-no-description = Tento příkaz nemá popis.

# ==============================================================================
# Modern Reactive Help & Commands Guide (xcore-ui)
# ==============================================================================
help-ui-title = PŘEHLED PŘÍKAZŮ
help-ui-summary = [gray]Dostupné příkazy: { $count }
help-ui-empty-category = [lightgray]V této kategorii nejsou žádné příkazy.[]
help-ui-overloads = (variant: { $count })
help-ui-aliases = [lightgray]Aliasy:[] { $aliases }
help-ui-syntax-title = Syntaxe
help-ui-args-title = Parametry
help-ui-arg-required = [scarlet]Povinný
help-ui-arg-optional = [sky]Volitelný
help-ui-btn-run = Spustit
help-ui-btn-copy = Do chatu
help-ui-btn-back = Zpět
help-ui-copied = [accent]Příkaz: [white]/{ $syntax }
help-ui-executed = [accent]Spouští se příkaz: [white]/{ $syntax }

# Categories
help-cat-all = Vše
help-cat-general = Obecné
help-cat-game = Hra
help-cat-social = Chat
help-cat-votes = Hlasování
help-cat-admin = Admin
# ==============================================================================
# Command Argument Descriptions
# ==============================================================================
# help
commands-help-page-description = Číslo strany k zobrazení.
# login
commands-login-password-description = Tvoje administrátorské heslo.
# ban
commands-ban-id-description = ID hráče, který bude zabanován.
commands-ban-period-description = Délka banu (např. 1d, 2h, 30m, perm).
commands-ban-reason-description = Důvod banu.
# unban
commands-unban-id-description = ID hráče, kterému bude zrušen ban.
# mute
commands-mute-id-description = ID hráče, který bude umlčen.
commands-mute-period-description = Délka umlčení (např. 1h, 30m).
commands-mute-reason-description = Důvod umlčení.
# unmute
commands-unmute-id-description = ID hráče, kterému bude zrušeno umlčení.
# warn
commands-warn-target-description = Hráč, který dostane varování (ID nebo jméno).
commands-warn-reason-description = Důvod varování.
# unwarn
commands-unwarn-warn-description = Číslo varování, např. W-12.
# warns
commands-warns-target-description = Čí varování zobrazit; bez něj vaše vlastní.
# votekick
commands-votekick-target-description = Hráč k vyhození (ID nebo jméno).
commands-votekick-reason-description = Důvod vyhození.
# vote
commands-vote-choice-description = Tvůj hlas: y (ano), n (ne) nebo c (zrušit, jen admini).
# t (team chat)
commands-t-message-description = Zpráva pro spoluhráče.
# g (global chat)
commands-g-message-description = Zpráva pro všechny servery.
# tr (translator)
commands-tr-language-description = Kód jazyka, 'auto' nebo 'off'.
# stats
commands-stats-id-description = ID hráče, jehož statistiky chceš zobrazit
# rank
commands-rank-player-description = Hráč, jehož hodnost chceš zobrazit
# map
commands-map-map-description = Název nebo číslo mapy.
# maps / maps-text
commands-maps-page-description = Číslo strany.
commands-maps-text-page-description = Číslo strany.
# rtv / artv
commands-rtv-map-description = Mapa, pro kterou hlasuješ (volitelné).
commands-artv-map-description = Mapa, na kterou se okamžitě přepne.
# ai
commands-ai-state-description = Stav AI: attack (a) nebo idle (i).
# event / events
commands-events-page-description = Číslo strany.
# ==============================================================================
# General & Help (continued)
# ==============================================================================
commands-information-description = Zobrazí informace o serveru.
main-menu-about-text =
    [accent]XCore[white] je [cyan]bezplatný[white] server pro hraní [accent]Mindustry[white].
    { "" }
    Verze XCore — [accent]{ $version }[white]
commands-sync-description = Synchronizuje tvou hru se serverem. Pomáhá při chybách, jako jsou jednotky-duchové.
commands-discord-description = Přesměruje tě na Discord server.
discord-menu-title = [orange]{ -xcore } — Discord
discord-menu-content =
    [white]Tady spravuješ propojení s Discordem.
    { "" }
    [white]Stav: { $status }
    [white]Server: [accent]{ $discordUrl }[]
discord-menu-open = Otevřít Discord
discord-menu-link = Propojit účet
discord-menu-status = Obnovit stav
discord-menu-unlink = Zrušit propojení
discord-menu-status-not-linked = [lightgray]nepropojeno[]
discord-menu-status-linked = [green]{ $discordUsername }[] [gray]({ $discordId })[]
discord-link-menu-title = [orange]{ -xcore } — Propojit účet Discord
discord-link-menu-content =
    [white]Na našem Discord serveru spusť příkaz bota:
    { "" }
    [accent]/link { $code }[]
    { "" }
    [white]Vyprší za: [accent]{ $expireMinutes }[] min
    [white]Discord: [accent]{ $discordUrl }[]
discord-link-menu-refresh = Obnovit kód
discord-link-menu-copy = Kopírovat kód
discord-link-menu-regenerate = Vytvořit nový kód
discord-link-menu-status = Zpět do menu Discordu
welcome =
    [accent]Vítej na { $serverName }!
    [lightgray]Napiš [accent]/help[lightgray] a zobrazí se seznam příkazů
    [lightgray]Napiš [accent]/vote [gray]<y/n>[lightgray] a hlasuj o vyhození hráče
    [lightgray]Napiš [accent]/votekick [gray]<ID/jméno> <důvod…>[lightgray] a zahaj hlasování o vyhození
    [lightgray]Napiš [accent]/t [gray]<zpráva…>[lightgray] a pošli zprávu svému týmu
    [lightgray]Napiš [accent]/g [gray]<zpráva…>[lightgray] a pošli zprávu na všechny servery
    [lightgray]Napiš [accent]/tr [gray]<jazyk/auto>[lightgray] a zapni překladač
    [lightgray]Napiš [accent]/discord[lightgray] a otevři menu Discordu pro propojení účtu
# ==============================================================================
# Chat & Social
# ==============================================================================
commands-t-description = Pošle zprávu jen tvému týmu.
commands-t-chat = [{ "#" }{ $color }][Tým] [coral]> { $badge }[accent]{ $name }[lightgray]: [white]{ $message }
commands-g-description = Pošle zprávu na všechny servery.
commands-a-description = Pošle zprávu jen adminům.
commands-msg-description = Pošle hráči soukromou zprávu.
commands-msg-id-description = ID hráče.
commands-msg-message-description = Text soukromé zprávy.
commands-reply-description = Odpoví poslednímu hráči v soukromých zprávách.
commands-reply-message-description = Text odpovědi.
commands-inbox-description = Otevře menu soukromých zpráv.
commands-inbox-id-description = ID hráče.
commands-tr-description = Nastaví jazyk překladače.
commands-badge-description = Otevře menu odznaků a správu aktivního odznaku.
commands-tr-success = [accent]Jazyk překladače byl změněn na [grey]{ $translatorLanguage }[]!
commands-tr-off = [accent]Překladač je [scarlet]vypnutý[]!
commands-tr-not-found = [scarlet]⚠ Takový jazyk neexistuje.
discord-chat-format = [#5865F2][DISCORD][] [lightgray]| [accent]{ ESCAPE($author) }[lightgray] >> [white]{ ESCAPE($message) }
global-chat-format = [royal][[[orange]GLOBÁLNÍ [lightgray](z [accent]{ $server }[])[] { $author }[]]: [white]{ $message }
private-message-received = [sky][SZ][] [lightgray]od [accent]{ $author } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-sent = [sky][SZ][] [lightgray]pro [accent]{ $target } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-unread-count =
    [accent]Máš [white]{ $count }[accent] { $count ->
        [one] nepřečtenou soukromou zprávu
        [few] nepřečtené soukromé zprávy
       *[other] nepřečtených soukromých zpráv
    }.
private-message-join-notification =
    [accent]Máš [white]{ $count }[accent] { $count ->
        [one] nepřečtenou soukromou zprávu
        [few] nepřečtené soukromé zprávy
       *[other] nepřečtených soukromých zpráv
    }. Otevři { $count ->
        [one] ji
       *[other] je
    } příkazem [white]/inbox[accent].
private-message-block-success = [accent]Soukromé zprávy od [white]{ $target } [gray]#{ $pid }[accent] jsou nyní blokované.
private-message-block-already = [lightgray]Soukromé zprávy od [white]{ $target } [gray]#{ $pid }[lightgray] už jsou blokované.
private-message-unblock-success = [accent]Soukromé zprávy od [white]{ $target } [gray]#{ $pid }[accent] už nejsou blokované.
private-message-unblock-missing = [lightgray][white]{ $target } [gray]#{ $pid }[lightgray] není blokován.
private-message-menu-title = [orange]{ -xcore } — Soukromé zprávy
private-message-menu-empty = [lightgray]Tvoje schránka je prázdná.
private-message-blocked-empty = [lightgray]Nemáš žádné blokované hráče.
private-message-inbox = Přijaté
private-message-write = Napsat
private-message-unread = Nepřečtené: { $count }
private-message-no-unread = Nic nepřečteného
private-message-to = Komu
private-message-to-hint = #123 nebo @username
private-message-text-hint = Tvoje zpráva
private-message-send = Odeslat
private-message-here = Hráči na tomto serveru
private-message-delete = Smazat
private-message-delete-confirm = Stiskni znovu
private-message-deleted = Zpráva smazána
private-message-sent-short = Zpráva odeslána
private-message-refused = Nepovedlo se. Důvod je v chatu.
private-message-unblock-short = Odblokovat
private-message-blocked-hint = Tito hráči ti nemohou psát. Stisknutím hráče odblokuješ.
private-message-blocked = Blokovaní
private-message-block = Blokovat odesílatele
private-message-unblock = Odblokovat odesílatele
private-message-reply-title = Odpovědět
private-message-compose-body-title = Text zprávy
# ==============================================================================
# Authentication & Admin Access
# ==============================================================================
commands-login-description = Aktivuje admin práva, pokud ti některá z tvých rolí na tomto serveru umožňuje přihlášení jako staff.
commands-login-success = [green]Admin práva udělena.
commands-login-admin-password-created =
    [green]Admin heslo vytvořeno.
    [red]Nezapomeň své heslo! Pokud ho zapomeneš, budeš muset požádat hlavního administrátora o reset.
commands-login-request-approval-discord = [accent]Žádná z vašich rolí na tomto serveru neumožňuje přihlášení jako staff. Požádejte vedení o roli a zkuste to znovu.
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
commands-login-verifying = [lightgray]Ověřování hesla správce...
commands-login-already-processing = [scarlet]⚠ Požadavek na přihlášení již probíhá. Počkejte prosím.
commands-login-rate-limited = [scarlet]⚠ Příliš mnoho neúspěšných pokusů o přihlášení. Zkuste to prosím později.
commands-discord-link-created =
    [green]Kód pro propojení s Discordem vytvořen: [accent]{ $code }[]
    [lightgray]Na našem Discord serveru spusť do [accent]{ $expireMinutes }[] min příkaz bota [accent]/link { $code }[].
    [cyan]{ $discordUrl }
commands-discord-link-confirmed = [green]Discord účet propojen: [accent]{ $discordUsername }[]
commands-discord-link-already-linked = [lightgray]Tento Mindustry účet už je propojený. Použij [accent]/discord status[] nebo [accent]/discord unlink[].
commands-discord-link-error = [scarlet]Kód pro propojení s Discordem se nepodařilo vytvořit. Zkus to později.
commands-discord-status-not-linked = [lightgray]Tvůj účet není propojený s Discordem.
commands-discord-status-linked = [green]Propojený Discord: [accent]{ $discordUsername }[] [gray]({ $discordId })[]
commands-discord-unlink-not-linked = [lightgray]Tvůj účet není propojený s Discordem.
commands-discord-unlink-success = [green]Propojení s Discordem odstraněno.
commands-discord-unknown-place = [scarlet]Z tohoto zařízení a sítě tento účet dosud nehrál, proto odsud nelze změnit propojení s Discordem. [lightgray]Připoj se ze zařízení nebo sítě, odkud obvykle hraješ. Nové se uznají { $days } dní po prvním použití.
commands-logout-description = Odhlásit se. Tím [scarlet]přijdeš o admin práva.
commands-logout-successful = [green]Admin práva odebrána.
# ==============================================================================
# Moderation (Ban, Mute, Kick)
# ==============================================================================
commands-ban-description = Zabanuje hráče.
commands-ban-success = { $nickname } [scarlet]zabanován
commands-unban-description = Zruší ban hráče.
commands-unban-success = { $nickname }[accent] #{ $pid } [green]byl odbanován.
commands-mute-description = Umlčí hráče.
commands-mute-success = [accent]{ $nickname } byl umlčen
commands-unmute-description = Zruší umlčení hráče.
commands-unmute-success = [green]Umlčení zrušeno pro []{ $nickname }
commands-warn-description = Udělí hráči varování.
commands-warn-success = [accent]{ $nickname }[accent] dostal varování [white]{ $warn }[accent]. Aktivní varování: [white]{ $active }
commands-warn-escalation = [orange]{ $punishment ->
        [ban] Automatický ban
       *[mute] Automatické umlčení
    }: { $outcome ->
        [applied] uděleno.
        [kept] není potřeba, hráč už má alespoň stejně dlouhý trest.
       *[failed] se nezdařilo. Udělte trest ručně.
    }
commands-unwarn-description = Zruší varování.
commands-unwarn-success = [green]Varování [accent]{ $warn }[green] hráče []{ $nickname }[green] zrušeno. Aktivní varování: [white]{ $active }
commands-unwarn-invalid = [scarlet]Zadejte číslo varování, např. [accent]W-12[scarlet].
commands-unwarn-not-found = [scarlet]Aktivní varování [accent]{ $warn }[scarlet] nenalezeno.
commands-warns-description = Zobrazí aktivní varování: vaše nebo hráče.
commands-warns-own-only = [scarlet]Můžete zobrazit jen vlastní varování: [accent]/warns[].
commands-warns-header = [accent]Aktivní varování hráče []{ $nickname }[accent]: [white]{ $count }
commands-warns-line = [orange]» [accent]{ $warn }[] [white]{ $adminName }[]: [gold]{ $reason }[] [lightgray]({ DURATION($duration, style: "full", colored: "true", maxUnits: 2) }[lightgray])
commands-alert-description = Zobrazí vybraným nebo všem hráčům výrazný banner s oznámením.
commands-toast-description = Zobrazí vybraným hráčům varovné upozornění.
commands-announcement-description = Odešle pravidelné oznámení podle klíče nebo další v pořadí.
commands-audit-description = Zobrazí historii a akce týmu a moderace.
ban-content = [scarlet]⚠ Zabanován[]
    [accent]{ $nickname }[white] — na tomto serveru máš trvalý ban.
    [orange]» [accent]ID hráče: [white]{ $pid }
    [lightgray]Pro odvolání navštiv Discord kanál [gray]{ support-channel }[]:
    [cyan]{ $discordUrl }
ban-cancelled = [accent]Ban hráče [scarlet]{ $nickname }[accent] byl zrušen
tempban-content = [scarlet]⚠ Zabanován[]
    { $permanent ->
        [true] [accent]{ $nickname }[white] — na tomto serveru máš trvalý ban.
       *[false] [accent]{ $nickname }[white] — na tomto serveru máš dočasný ban.
    }
    [orange]» [accent]Ban: [white]{ $banId }
    [orange]» [accent]ID hráče: [white]{ $pid }
    { "" }
    [orange]» [accent]Admin: [white]{ $adminName }
    [orange]» [accent]Důvod: [gold]{ $reason }
    { $permanent ->
        [true] [orange]» [accent]{ audit-menu-duration-permanent }[]
       *[false] [orange]» [accent]Zbývá: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
            { "" }[orange]» [accent]Vyprší: [white]{ DATETIME($expireDate, dateStyle: "medium", timeStyle: "short") }
    }
    { "" }
    [lightgray]Pro odvolání navštiv Discord kanál [gray]{ support-channel }[]:
    [lightgray]V odvolání uveďte { $banId }.
    [cyan]{ $discordUrl }
tempban-player-banned = [scarlet] Admin { $adminName }[scarlet] zabanoval hráče [gray]'[]{ $playerName }[gray]'
you-are-muted-by =
    [orange]⚠ Chat omezen[]
    [lightgray]Administrátor [accent]{ $adminName }[lightgray] tě umlčel.
    [orange]» [accent]Důvod: [gold]{ $reason }
    [orange]» [accent]Zbývá: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Pro odvolání navštiv Discord kanál [gray]{ support-channel }[].
you-are-muted =
    [orange]⚠ Chat omezen[]
    [lightgray]Dokud platí umlčení, nemůžeš posílat zprávy.
    [orange]» [accent]Admin: [white]{ $adminName }
    [orange]» [accent]Důvod: [gold]{ $reason }
    [orange]» [accent]Zbývá: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Pro odvolání navštiv Discord kanál [gray]{ support-channel }[].
warn-notice =
    [orange]⚠ Varování[]
    [lightgray]Administrátor [accent]{ $adminName }[lightgray] vám udělil varování [accent]{ $warn }[lightgray].
    [orange]» [accent]Důvod: [gold]{ $reason }
    [orange]» [accent]Platí ještě: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Několik aktivních varování může vést k umlčení nebo banu. Vaše: [accent]/warns[lightgray].
    [lightgray]Pro odvolání navštivte Discord kanál [gray]{ support-channel }[].
kick-pirated-game = [accent]Zjištěn neautorizovaný klient. [scarlet]Přístup odepřen[]. Hraj prosím [lime]oficiální[] verzi ze [blue]Steamu[], [blue]Google Play[] nebo [blue]itch.io[].
kick-recently-kicked =
    [accent]Z tohoto serveru jsi byl nedávno vyhozen.
    Počkej [cyan]{ DURATION($remaining, style: "timer") }[accent], než se znovu připojíš.
kick-admintools-outdated =
    [green]Požadovaná verze AdminTools: [grey]{ $requiredVersion }[]
    [scarlet]Tvoje verze AdminTools: [grey]{ $version }[]
    { "" }
    [cyan]Aktualizuj AdminTools, aby ses mohl připojit k tomuto serveru.
support-channel = #tickets

# ==============================================================================
# Cases: player reports, in-game notices and the /report menu
# ==============================================================================
report-menu-title = [orange]{ -xcore } — Nahlásit hráče
report-menu-pick-player = Vyber hráče
report-menu-left-recently = Nedávno odešli
report-menu-left-ago = před { $minutes } min
report-menu-empty = Není koho nahlásit
report-menu-staff-hint = [lightgray]Stížnosti na administraci řeš přes Discord.
report-menu-pick-reason = Vyber důvod
report-menu-comment = Komentář (volitelné)
report-menu-comment-required = Pro důvod „Jiné“ je komentář povinný.
report-menu-confirm-title = Potvrdit nahlášení
report-menu-confirm-note = [lightgray]Bude přiložen nedávný chat a historie stavění. Falešná nahlášení se trestají.
report-menu-next = Další
report-menu-back = Zpět
report-menu-send = Odeslat
report-menu-close = Zavřít
report-result-sent = [green]Nahlášení odesláno. Děkujeme!
report-result-cooldown = [scarlet]Počkej [accent]{ $seconds } s[scarlet] před dalším nahlášením.
report-result-same-target = [scarlet]Tohoto hráče jsi nedávno už nahlásil.
report-result-daily-limit = [scarlet]Denní limit nahlášení byl vyčerpán. Zkus to zítra.
report-result-invalid-target = [scarlet]Tohoto hráče nelze nahlásit.
report-result-playtime = [scarlet]Hraj ještě [accent]{ $minutes } min[scarlet], než budeš moci odesílat nahlášení.
report-result-disabled = [scarlet]Nahlášení jsou na tomto serveru vypnutá.
report-result-failed = [scarlet]Nahlášení se nepodařilo odeslat. Zkus to znovu.
report-reason-griefing = Griefing
report-reason-toxicity = Toxicita
report-reason-cheating = Podvádění
report-reason-nsfw = NSFW
report-reason-evasion = Obcházení banu
report-reason-other = Jiné
case-notice-report-received = [lightgray]Nahlášení zaevidováno jako [accent]#{ $number }[lightgray]. Děkujeme!
case-notice-report-resolved = [lightgray]Nahlášení [accent]#{ $number }[lightgray] vyřešeno: [green]byla podniknuta opatření[lightgray]. Děkujeme.
case-notice-report-rejected =
    { $reason ->
        [no_violation] [lightgray]Nahlášení [accent]#{ $number }[lightgray] posouzeno: žádné porušení pravidel nebylo zjištěno. Děkujeme.
        [no_evidence] [lightgray]Nahlášení [accent]#{ $number }[lightgray] posouzeno: nedostatek důkazů. Děkujeme.
        [already_handled] [lightgray]Nahlášení [accent]#{ $number }[lightgray] uzavřeno: tento případ již byl vyřešen. Děkujeme.
        [duplicate] [lightgray]Nahlášení [accent]#{ $number }[lightgray] uzavřeno: toto již bylo nahlášeno dříve. Děkujeme.
        [abuse] [lightgray]Nahlášení [accent]#{ $number }[lightgray] zamítnuto: [scarlet]samotné nahlášení porušuje pravidla serveru.
       *[other] [lightgray]Nahlášení [accent]#{ $number }[lightgray] posouzeno: nebyla podniknuta žádná opatření. Děkujeme.
    }
case-notice-report-not-accepted = [scarlet]Tvoje nahlášení nebylo přijato.
case-notice-appeal-accepted = [lightgray]Odvolání [accent]#{ $number }[lightgray] přijato: ban byl zrušen.
case-notice-appeal-shortened = [lightgray]Odvolání [accent]#{ $number }[lightgray] přijato: délka banu byla zkrácena.
case-notice-appeal-unmuted = [lightgray]Odvolání [accent]#{ $number }[lightgray] přijato: umlčení bylo zrušeno.
case-notice-appeal-mute-shortened = [lightgray]Odvolání [accent]#{ $number }[lightgray] přijato: délka umlčení byla zkrácena.
case-notice-badge-granted = [lightgray]Žádost o odznak [accent]#{ $number }[lightgray] schválena: udělen odznak [green]{ $badge }[lightgray].
case-notice-badge-rejected = [lightgray]Žádost o odznak [accent]#{ $number }[lightgray] byla zamítnuta.
case-notice-map-accepted = [lightgray]Kontrola mapy [accent]#{ $number }[lightgray]: mapa [green]{ $map }[lightgray] byla přijata.
case-notice-map-rejected = [lightgray]Kontrola mapy [accent]#{ $number }[lightgray]: mapa [scarlet]{ $map }[lightgray] byla zamítnuta.
case-notice-complaint-closed = [lightgray]Podání [accent]#{ $number }[lightgray] bylo uzavřeno. Děkujeme.

# ==============================================================================
# Voting (VoteKick)
# ==============================================================================
commands-votekick-description = Hlasování o vyhození hráče ze serveru.
commands-vote-description = Hlasuj v probíhajícím hlasování.
commands-vote-vote-with = [scarlet]⚠ Hlasuj pomocí [orange]/vote <y/n/c>
votekick-vote =
    { $starter } [grey]#[white]{ $starterId }[lightgray] hlasoval pro vyhození { $target } [grey]#[white]{ $targetId }[lightgray] z důvodu [orange]{ ESCAPE($reason) }[lightgray]. ([accent]{ $votes }[]/[accent]{ $required }[])
    [lightgray]Napiš [orange]/vote <y/n>[] a hlasuj.
votekick-left = { $player }[lightgray] odešel. Jeho hlas byl zrušen. ([accent]{ $votes }[]/[accent]{ $required }[])
votekick-fail = [lightgray]Hlasování neuspělo. Málo hlasů pro vyhození { $target }[lightgray].
votekick-cancelled = [scarlet]Hlasování o vyhození { $target }[scarlet] zrušil { $admin }.
votekick-success-disconnected = { votekick-success } [lightgray]Vyloučení bylo schváleno automaticky: hráč se během hlasování odpojil.
votekick-success =
    [orange]Hlasování prošlo. { $target }[orange] je vyhozen na [scarlet]{ $minutes }[] { $minutes ->
        [one] minutu
        [few] minuty
       *[other] minut
    }.
# ==============================================================================
# Maps & RTV
# ==============================================================================
commands-map-description = Statistiky konkrétní mapy.
commands-maps-description = Seznam všech map na tomto serveru.
commands-maps-text-description = Seznam všech map na tomto serveru.
commands-artv-description = Okamžitě změní mapu.
commands-artv-map-skipped = { $nickname }[accent] přeskočil mapu. Další mapa: { $name }.
commands-artv-event-skipped = { $nickname }[accent] přeskočil událost. Další událost: { $name }.
commands-rtv-description = Hlasování o změně mapy.
commands-vnw-description = Hlasování o dřívějším spuštění další vlny.
commands-avnw-description = Okamžitě spustí další vlnu.
commands-like-description = Hlasuj pro aktuální mapu (zvyšuje její reputaci).
commands-dislike-description = Hlasuj proti aktuální mapě.
map-vote-title = [orange]{ -xcore } — [scarlet]KONEC HRY!
map-vote-content =
    { "" }
    Další mapa: [accent]{ $mapName }[], autor [accent]{ $author }[white].
    Nová hra začne za [accent]{ $seconds }[white] { $seconds ->
        [one] sekundu
        [few] sekundy
       *[other] sekund
    }.
    { "" }
    [cyan]Líbila se ti tato mapa?
map-vote-like = [green]👍 Líbí se mi
map-vote-dislike = [red]👎 Nelíbí se mi
map-vote-like-selected = [gray]Líbila se ti
map-vote-dislike-selected = [gray]Nelíbila se ti
map-maps = Mapy
map-maps-back = Zpět na seznam map
current-map = Aktuální mapa
next-map = Další mapa

# Map UI Modernized
map-ui-search-hint = Hledat mapu nebo autora...
map-ui-total = [lightgray]Mapy: [white]{ $count }[]
map-ui-about-title = O mapě
map-ui-rtv-title = Změna mapy
map-ui-no-maps-found = [lightgray]Žádné mapy neodpovídají hledání.[]
map-ui-by = autor [lightgray]{ $author }[]
map-ui-mode = Režim: [white]{ $mode }[]
map-ui-loading = [gray]Načítání...[]
map-ui-no-preview = [gray]Bez náhledu[]
map-ui-dimensions = [gray]Rozměry: [white]{ $width } x { $height }[]
map-ui-total-plays = [gray]Odehráno: [white]{ $played } [lightgray]({ $playedYear } letos)[]
map-ui-last-played = [gray]Naposledy hráno: [white]{ $lastPlayed }[]
map-ui-description = [gray]Popis: [lightgray]{ $description }[]
map-ui-no-description = [gray]Popis: [lightgray]Bez popisu.[]

map-ui-col-duration = Délka
map-ui-duration-min = [gray]Min.: [white]{ $value }[]
map-ui-duration-avg = [gray]Prům.: [white]{ $value }[]
map-ui-duration-max = [gray]Max.: [white]{ $value }[]

map-ui-col-popularity = Popularita
map-ui-popularity-score = [gray]Skóre: [white]{ $value }[]
map-ui-popularity-pop = [gray]Popularita: [white]{ $value }[]
map-ui-popularity-interest = [gray]Zájem: [white]{ $value }[]

map-ui-col-community = Komunita
map-ui-community-approval = [gray]Schválení: [green]{ $rate }%[]

map-ui-btn-like = Líbí se mi ({ $count })
map-ui-btn-dislike = Nelíbí se mi ({ $count })

map-ui-rtv-active-status = [accent]● Probíhá hlasování: [white]{ $votes }/{ $required }[] [gray](konec za [white]{ $seconds } s[gray])[]
map-ui-rtv-vote-yes = Hlasovat pro tuto mapu
map-ui-rtv-start = Zahájit hlasování o této mapě
map-ui-admin-rtv = Změnit mapu hned
map-ui-admin-rtv-confirm = Stiskni znovu pro potvrzení

gamemode-survival = Přežití
gamemode-attack = Útok
gamemode-pvp = PvP
gamemode-sandbox = Sandbox
gamemode-editor = Editor
rtv-vote =
    { $nickname }[lightgray] hlasoval pro změnu mapy na [orange]{ $mapName }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Napiš [orange]y[] nebo [orange]n[] a hlasuj.
rtv-left = { $nickname }[lightgray] odešel. Jeho hlas pro změnu mapy byl zrušen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
rtv-fail = [lightgray]Hlasování neuspělo. Málo hlasů pro změnu mapy na [orange]{ $mapName }[].
rtv-success = [orange]Hlasování prošlo. Mapa [accent]{ $mapName }[] se načte za [accent]{ $mapLoadDelay }[] { $mapLoadDelay ->
    [one] sekundu
    [few] sekundy
   *[other] sekund
}…
rtv-cancelled = [lightgray]Hlasování o změně mapy na [orange]{ $mapName }[lightgray] zrušil { $admin }.
vnw-vote =
    { $nickname }[lightgray] hlasoval pro dřívější spuštění vlny [orange]{ $wave }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Napiš [orange]y[] nebo [orange]n[] a hlasuj.
vnw-left = { $nickname }[lightgray] odešel. Jeho hlas pro dřívější spuštění vlny [orange]{ $wave }[lightgray] byl zrušen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vnw-fail = [lightgray]Hlasování neuspělo. Málo hlasů pro dřívější spuštění vlny [orange]{ $wave }[].
vnw-success = [orange]Hlasování prošlo. Vlna [accent]{ $wave }[] právě začíná.
vnw-cancelled = [lightgray]Hlasování o dřívějším spuštění vlny [orange]{ $wave }[lightgray] zrušil { $admin }.
vnw-obsolete = [lightgray]Vlna [orange]{ $wave }[lightgray] už začala, výsledek hlasování už není potřeba.
# ==============================================================================
# Statistics & Ranks & Players
# ==============================================================================
commands-player-description = Zobrazí statistiky hráče.
commands-settings-description = Otevře tvoje nastavení hráče.
player-menu-player = Hráč

# Modern Player Stats UI
player-stats-title = [orange]{ -xcore } — Profil hráče
player-stats-tab-overview = Přehled
player-stats-tab-stats = Statistiky
player-stats-tab-players = Online ({ $count })

player-stats-status-online = [lime]● Online[]
player-stats-status-offline = [gray]○ Offline[]
player-stats-no-bio = [gray]Zatím bez popisu.[]
player-stats-loading = [lightgray]Načítání dat...[]
player-stats-no-stats = [gray]Zatím nejsou zaznamenaná žádná data ze zápasů.[]
player-stats-filter-all = Filtr: Všichni
player-stats-filter-admins = Filtr: Jen admini
player-stats-filter-non-admins = Filtr: Bez adminů
player-stats-max-rank = [gold]★ DOSAŽENA NEJVYŠŠÍ HODNOST ★[]
player-stats-max-league = [gold]★ DOSAŽENA NEJVYŠŠÍ LIGA ★[]
player-stats-hexed-wins-left = [lightgray]Výher do [white]{ $rank }[]: { $wins }
player-stats-league-elo-left = [lightgray]ELO do [white]{ $league }[]: { $elo }
player-stats-ratio-legend = [lightgray]Poměr bloků[]

player-stats-account-created = [gray]Připojen:[]
player-stats-play-time = [gray]Herní čas:[]
player-stats-legacy-pvp-rating = [gray]Staré PvP:[]
player-stats-hexed-rank = [gray]Starý Hexed:[]
player-stats-hexed-leaderboard = [gray]Hexed top:[]

player-stats-all-modes-hint = [gray]Všechny režimy dohromady; podle režimů na kartě „Statistiky“[]

player-stats-blocks-built = [gray]Postavené bloky:[]
player-stats-row-destroyed = Zničené
player-stats-row-units-produced = Vyrobené jednotky
player-stats-row-units-lost = Ztracené jednotky

player-stats-victories-value = [gray]Výhry:[] [lime]{ $wins }[] [gray]z[] [white]{ $games }[]  [darkgray]|[]  [sky]{ $winRate }%[] [gray]úspěšnost[]
player-stats-hexed-points = [gray]({ $points } b.)[]

player-stats-btn-settings = Nastavení
player-stats-btn-matches = Zápasy
player-stats-btn-audit = Historie
player-menu-players = Hráči online
player-menu-players-title = [orange]{ -xcore } — Hráči online
player-menu-players-empty = Žádní hráči online
player-menu-settings-title = [orange]{ -xcore } — Nastavení hráče
player-menu-settings-chat = Nastavení chatu

# Modern Player Settings Form
player-settings-tab-profile = Profil
player-settings-tab-chat = Chat
player-settings-tab-badges = Odznaky
player-settings-chat-preview = Náhled chatu
player-settings-chat-preview-sample = Ukázka
player-settings-chat-preview-message = Ahoj světe!
player-settings-symbol-color-mode = Barva odznaku
player-settings-badges-my = Moje odznaky
player-settings-badges-all = Všechny odznaky
player-settings-badge-equip = Nasadit
player-settings-badge-unequip = Sundat
player-settings-badge-preview = Náhled
player-settings-badge-previewing = V náhledu
player-settings-translator-lang = Překladač chatu
player-settings-translator-off = Vypnuto
player-settings-badges-empty = Zatím nemáš odemčené žádné odznaky.
player-settings-manage-badges = Spravovat odznaky
player-settings-global-chat = Globální chat
player-settings-discord-relay = Přenos z Discordu
player-settings-leaderboard = Zobrazovat žebříček
player-settings-language = Jazyk
player-settings-saved = [lime]Nastavení uloženo![]
player-settings-reset-feedback = [lightgray]Vlastní jméno bylo obnoveno.[]
player-settings-tab-language = Jazyk
player-settings-identity = Jméno a popis
player-settings-interface = Obrazovka
player-settings-leaderboard-hint = Seznam nejlepších hráčů nad hrou. Funguje v Mini-PvP.
player-settings-global-chat-hint = Zprávy hráčů z ostatních serverů XCore.
player-settings-discord-relay-hint = Zprávy z Discord kanálu serveru v herním chatu.
player-settings-translator-hint = Zprávy ostatních hráčů se překládají do zvoleného jazyka.
player-settings-language-hint = Jazyk menu a zpráv serveru. Auto se řídí jazykem tvé hry.
player-menu-settings-customNickname = Upravit jméno
player-menu-settings-customNickname-message = [lightgray]Nech prázdné pro obnovení
player-menu-settings-customNickname-reset = [scarlet]Obnovit jméno
player-menu-settings-description = Upravit popis
audit-menu-actions-open = Akce
audit-menu-tab-sanctions = Obdržené tresty
audit-menu-tab-actions = Provedené akce
audit-menu-filter-all = Vše
audit-menu-filter-bans = Bany
audit-menu-filter-mutes = Umlčení
audit-menu-filter-warns = Varování
audit-menu-filter-other = Ostatní
audit-menu-btn-back = Zpět na historii
audit-menu-btn-copy-id = Kopírovat ID
audit-menu-copy-id-success = ID záznamu bylo odesláno do chatu
audit-menu-field-id = ID záznamu
audit-menu-page = Strana { $page }
audit-menu-details-unavailable = Záznam není dostupný.
audit-menu-field-target = Hráč
audit-menu-field-actor = Provedl
audit-menu-field-server = Server
audit-menu-field-reason = Důvod
audit-menu-section-time = Čas
audit-menu-field-occurred = Kdy
audit-menu-field-duration = Délka
audit-menu-field-expires = Vyprší
audit-menu-status-active = AKTIVNÍ
audit-menu-status-expired = VYPRŠEL
audit-menu-status-permanent = TRVALÝ
audit-menu-history-empty = Pro tohoto hráče zatím nejsou žádné záznamy.
audit-menu-history-hint = Vyber níže záznam a zobrazí se podrobnosti.
audit-menu-actions-empty = Tento hráč zatím neprovedl žádné akce.
audit-menu-actions-hint = Vyber níže záznam a uvidíš, co tento hráč udělal.
audit-menu-unknown-actor = Neznámý
audit-menu-unknown-target = Neznámý
audit-menu-reason-unspecified = Neuvedeno
audit-menu-duration-permanent = Trvale
audit-menu-action-ban = Ban
audit-menu-action-unban = Zrušení banu
audit-menu-action-mute = Umlčení
audit-menu-action-unmute = Zrušení umlčení
audit-menu-action-warn = Varování
audit-menu-action-kick = Vyhození
audit-menu-action-note = Poznámka
audit-menu-action-quarantine = Karanténa
audit-menu-action-unquarantine = Zrušení karantény
player-menu-time-days = { $value } d
player-menu-time-hours = { $value } h
player-menu-time-minutes = { $value } min
badge-menu-symbol-color-default = Výchozí barva odznaku
badge-menu-symbol-color-player-color = Symbol v barvě hráče
badge-menu-symbol-color-player-color-full = Celý odznak v barvě hráče
badge-state-system = Systémový
badge-state-system-active = Systémový aktivní
badge-state-active = Aktivní
badge-state-unlocked = Odemčený
badge-state-locked = Zamčený
badge-set-success = [accent]Aktivní odznak: [green]{ $badge }[].
badge-clear-success = [accent]Aktivní odznak sundán.
error-badge-not-found = [scarlet]⚠ Odznak [accent]{ $badge }[scarlet] nebyl nalezen.
error-badge-not-unlocked = [scarlet]⚠ Odznak [accent]{ $badge }[scarlet] není odemčený.
error-badge-not-selectable = [scarlet]⚠ Odznak [accent]{ $badge }[scarlet] nelze vybrat ručně.
badge-admin-name = Admin
badge-admin-description = Automatický odznak pro administrátory.
badge-developer-name = Vývojář
badge-developer-description = Udělován vývojářům XCore.
badge-translator-name = Překladatel
badge-translator-description = Udělován těm, kdo překládají XCore.
badge-map-maker-name = Tvůrce map
badge-map-maker-description = Udělován autorům map používaných na serveru.
badge-contributor-name = Přispěvatel
badge-contributor-description = Udělován za přínos pro XCore nebo jeho komunitu.
badge-bug-finder-name = Lovec chyb
badge-bug-finder-description = Udělován za pravidelná a kvalitní hlášení chyb.
badge-event-winner-name = Vítěz události
badge-event-winner-description = Udělován vítězům speciálních událostí na serveru.
badge-veteran-name = Veterán
badge-veteran-description = Udělován dlouholetým a váženým hráčům.
badge-season-champion-name = Šampion sezóny
badge-season-champion-description = Udělován za umístění na stupních vítězů hodnocené sezóny.
commands-lb-description = Zapne/vypne žebříček.
commands-lb-success =
    { $leaderboardEnabled ->
        [true] [accent]Žebříček [green]zapnut.
       *[other] [accent]Žebříček [scarlet]vypnut.
    }
leaderboard = [blue]Žebříček
commands-observer-description = Přepne do režimu pozorovatele. Tvoje aktuální jednotka zmizí a přesuneš se do týmu diváků.
commands-rank-description = Zobrazí tvoji hodnost nebo hodnost jiného hráče.
commands-ranks-description = Zobrazí informace o hodnostech.
commands-top-description = Nejlepší hráči.
commands-season-description = Hodnocená sezóna: zbývající čas, tvoje umístění a vítězové minulé sezóny.
commands-matches-description = Tvoje hodnocené zápasy: výsledky, změny hodnocení a s kým jsi hrál.
commands-pvp-description = Průvodce MiniPvP: kolo, pravidla serveru a jak funguje hodnocení.
top-menu-title = [orange]{ -xcore } — Nejlepší hráči: [accent]{ $category }
top-menu-empty =
    [accent]Kategorie: [green]{ $category }[]
    [gray]Zatím žádní hráči.
top-menu-category-mini-pvp = MiniPvP
top-menu-category-playtime = Herní čas
top-menu-category-hexed = Hexed
top-menu-entry-playtime = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [green]{ $value }[]
top-menu-entry-hexed = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [violet]{ $rankName }[] [gold]•[] [cyan]{ $value }[]
top-menu-total-count = Hráči: { $count }
top-menu-on-this-page = na této stránce
top-menu-unranked = V této kategorii zatím nejsi hodnocen
top-menu-self-rank-line = Tvoje pořadí: { $rank }
top-menu-score-points = { $points } b.
# ==============================================================================
# Game Modes (Hexed, PvP, Surrender, AI)
# ==============================================================================
commands-surrender-description = Vzdát se v Hexed. Tvůj aktuální tým bude zničen, jednotka zmizí a přesuneš se do týmu diváků.
commands-observer-success = [green]Teď sleduješ hru
commands-observer-exit-success = [green]Už hru nesleduješ
commands-ai-description = Ovládá AI.
hexed-ranks-newbie = Nováček
hexed-ranks-regular = Stálý hráč
hexed-ranks-advanced = Pokročilý
hexed-ranks-veteran = Veterán
hexed-ranks-davastator = Ničitel
hexed-ranks-the_legend = Legenda
rating_league_scrap = Šrot
rating_league_copper = Měď
rating_league_lead = Olovo
rating_league_graphite = Grafit
rating_league_silicon = Křemík
rating_league_titanium = Titan
rating_league_thorium = Thorium
rating_league_plastanium = Plastanium
rating_league_phase_fabric = Fázová tkanina
rating_league_surge_alloy = Rázová slitina
pvp-match-settlement-win = [accent]■ Výsledek: [green]Výhra![] Tvoje hodnocení: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [green](+{ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-loss = [accent]■ Výsledek: [scarlet]Prohra![] Tvoje hodnocení: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [scarlet]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-draw = [accent]■ Výsledek: [yellow]Remíza![] Tvoje hodnocení: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [yellow]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-exempt = [accent]■ Výsledek: [lightgray]Bez změny hodnocení (málo aktivního hraní).[]
pvp-match-settlement-details = [lightgray]Podrobnosti zápasu: [white]/matches[][]
season-ending-soon = [accent]■ [white]{ $ladder }[]: sezóna { $number } končí za [stat]{ $remaining }[]. Využij poslední zápasy!
season-started = [accent]■ [white]{ $ladder }[]: sezóna { $previous } skončila. Začala sezóna { $number }!
season-reset-soft = [lightgray]Hodnocení se přiblížila výchozí hodnotě a počítadla zápasů začínají od nuly.[]
season-reset-hard = [lightgray]Všichni začínají znovu s výchozím hodnocením.[]
season-reset-none = [lightgray]Hodnocení zůstávají, počítadla zápasů začínají od nuly.[]
season-title = Sezóna { $number }
top-menu-scope-current = { $season } [lightgray]· končí za { $remaining }[]
top-menu-scope-past = { $season } [gray]· { $from } – { $to }[]
ladder-profile-standing = { $leagueIcon } [white]{ $league }[] [accent]{ $rating } ELO[]
ladder-profile-headline = [accent]{ $icon }[] [lightgray]{ $ladder }:[] { $standing }
ladder-profile-unplaced = [gray]v této sezóně žádné hodnocené zápasy[]
ladder-profile-matches = [lightgray]Zápasy:[] [white]{ $matches }[]
ladder-profile-wins = [lightgray]Výhry:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-firsts = [lightgray]1. místa:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-top3 = [lightgray]Top 3:[] [white]{ $top3 }[] [gray]({ $rate }%)[]
ladder-profile-rank = [lightgray]Místo:[] [accent]#{ $rank }[]
ladder-profile-peak = [lightgray]Maximum:[] [white]{ $rating }[]
ladder-profile-season = [lightgray]{ $season } · končí za [white]{ $remaining }[][]
ladder-profile-season-closing = [lightgray]{ $season } · výsledky se sčítají[]
ladder-profile-history = [gray]{ $season } — { $rank }, { $league }, { $rating } ELO[]
season-menu-title = Hodnocené sezóny
season-menu-card-title = { $ladder } — { $season }
season-menu-ends = [lightgray]Končí za [white]{ $remaining }[] ({ $date })[]
season-menu-closing = [lightgray]Sezóna skončila, výsledky se sčítají.[]
season-menu-participants = [lightgray]Hráči v této sezóně: [white]{ $count }[][]
season-menu-you = [lightgray]Ty:[] { $standing }
season-menu-previous = [lightgray]{ $season } — vítězové:[]
season-menu-podium-entry = [gold]{ $place }.[] [white]{ $name }[] [gray]—[] { $league } [accent]{ $rating }[]
season-menu-open-top = Žebříček
season-menu-prizes = [lightgray]Ceny v této sezóně:[]
season-menu-prize-entry = [gold]{ $places }.[] [white]{ $prize }[]
season-menu-podium-prizes = [gray] · [gold]{ $prizes }[]
prize-grant-line = [lightgray]{ $season } · cena:[] [gold]{ $prize }[] [gray]({ $status })[]
prize-status-pending = čeká na předání
prize-status-granted = obdržena
prize-status-delivered = doručena
prize-status-failed = vyřeší to admin
season-menu-empty = Zatím nejsou žádné hodnocené sezóny.
pvp-hud-status = [accent]MiniPvP[] | [stat]Naživu:[] { $teams } | [gray]{ $time }[]
pvp-you-spectator = [scarlet]Byl jsi vyřazen. Počkej na další hru.

# MiniPvP guide (/pvp info)
pvp-guide-title = Jak se tu hraje
pvp-guide-subtitle = Běžné PvP v Mindustry: týmy staví základny a ničí si navzájem jádra. Tady je, čím se tento server liší a jak funguje hodnocení.
pvp-guide-hint = Otevřít znovu: [accent]/pvp info[]
pvp-guide-join-hint = [lightgray]Pravidla a hodnocení MiniPvP:[] [accent]/pvp info[]
pvp-guide-menu-button = Jak hrát MiniPvP
pvp-guide-tab-round = Kolo
pvp-guide-tab-rules = Pravidla
pvp-guide-tab-rating = Hodnocení
pvp-guide-stat-minutes = minut hraní
pvp-guide-stat-teams = týmů ve hře
pvp-guide-stat-players = hráčů v týmech
pvp-guide-stat-zone = polí kolem jádra
pvp-guide-stat-unitcap = limit jednotek
pvp-guide-stat-banned = zakázaných bloků
pvp-guide-stat-start = počáteční hodnocení
pvp-guide-stat-top = nejlepší hráči
pvp-guide-stat-matches = historie zápasů

pvp-guide-now-title = Právě teď
pvp-guide-now-map = Mapa: [accent]{ $map }[]
pvp-guide-now-players = { $count } { $count ->
        [one] hráč
        [few] hráči
        [many] hráče
       *[other] hráčů
    }
pvp-guide-win-title = Jak vyhrát
pvp-guide-win-text = Znič všechna nepřátelská jádra. Vyhrává poslední tým, kterému zůstala jádra i hráči. Tým, ve kterém nikdo nezůstal, vypadává.
pvp-guide-out-title = Vyřazen: díváš se do konce
pvp-guide-out-text =
    Tvůj tým ztratil poslední jádro: díváš se až do dalšího kola.
    Odešel jsi uprostřed kola a vrátil ses: dostaneš se do stejného týmu.
pvp-guide-commands-title = Příkazy
pvp-guide-cmd-info = toto okno
pvp-guide-cmd-top = žebříček
pvp-guide-cmd-season = sezóna a ceny
pvp-guide-cmd-matches = tvoje zápasy a jejich hodnocení
pvp-guide-cmd-rtv = hlasovat o změně mapy
pvp-guide-cmd-observer = dívat se z boku

pvp-guide-zone-title = Nestav u cizích jader
pvp-guide-zone-text = Blíž než [accent]{ $tiles }[] polí k nepřátelskému jádru stavět nelze. Chceš-li postoupit, nejdřív to jádro znič.
pvp-guide-zone-polygon-title = Území je rozdělené mezi jádra
pvp-guide-zone-polygon-text = Stavět můžeš jen tam, kde je nejbližší jádro tvoje. Chceš-li zabrat cizí území, znič jádro, ke kterému patří.
pvp-guide-unitcap-title = Limit jednotek
pvp-guide-unitcap-text = Tým začíná s limitem [accent]{ $cap }[] a každé jádro ho zvyšuje.
pvp-guide-unitcap-fixed-title = Limit jednotek
pvp-guide-unitcap-fixed-text = Tým má nejvýš [accent]{ $cap }[] jednotek bez ohledu na počet jader.
pvp-guide-multipliers-title = Jiné vyvážení
pvp-guide-multipliers-text = Na této mapě se tyto hodnoty liší od obvyklých:
pvp-guide-rule-unit-damage = Poškození jednotek
pvp-guide-rule-unit-health = Odolnost jednotek
pvp-guide-rule-unit-cost = Cena jednotek
pvp-guide-rule-unit-build-speed = Rychlost výroby jednotek
pvp-guide-rule-block-damage = Poškození budov
pvp-guide-rule-block-health = Odolnost budov
pvp-guide-rule-build-cost = Cena budov
pvp-guide-rule-build-speed = Rychlost stavění
pvp-guide-banned-blocks-title = Zakázané bloky
pvp-guide-banned-units-title = Zakázané jednotky
pvp-guide-other-title = Dále
pvp-guide-other-fog = Mlha války: vidíš jen to, co vidí tvoje budovy a jednotky.
pvp-guide-other-capture = Zničené jádro připadne týmu, který ho zničil.
pvp-guide-other-reactors = Reaktory nevybuchují.
pvp-guide-vanilla-title = Běžná pravidla
pvp-guide-vanilla-text = Tato mapa se hraje podle pravidel běžného PvP v Mindustry.

pvp-guide-elo-title = Hodnocení ELO
pvp-guide-elo-text = Všichni začínají na [accent]{ $start }[]. Výhra hodnocení zvyšuje, prohra snižuje. O kolik, záleží na hodnocení tvého týmu a soupeřů: výhra nad silnějšími dává víc.
pvp-guide-leave-title = Odchod prohru nezachrání
pvp-guide-leave-text = Když tvůj tým prohraje, ztratíš celé hodnocení, i když jsi předtím odešel nebo přešel mezi diváky. Nic neztratíš, jen pokud jsi hrál méně než [accent]{ $seconds }[] s.
pvp-guide-unrated-title = Kdy se hodnocení nemění
pvp-guide-unrated-text =
    Kolo kratší než [accent]{ $seconds }[] s nebo s méně než [accent]{ $players }[] hodnocenými hráči se nepočítá.
    Vítěz musí odehrát aspoň [accent]{ $winner }%[] kola, jinak mu hodnocení neroste.
    Přidal ses pozdě k týmu, který prohrál, a odehrál méně než [accent]{ $late }%[] kola: hodnocení ti neklesne.
pvp-guide-seasons-title = Ligy a sezóny
pvp-guide-seasons-text = Hodnocení určuje tvou ligu. Hodnocení běží po sezónách: na konci sezóny dostanou nejlepší ceny. Výsledky každého zápasu: [accent]/matches[].
# ==============================================================================
# Events & Notifications
# ==============================================================================
player-joined-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]se připojil.
player-joined-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]se připojil.
player-joined-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]se připojil.
player-joined-none = { $nickname } [accent]se připojil.

player-left-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]odešel.
player-left-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]odešel.
player-left-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]odešel.
player-left-none = { $nickname } [accent]odešel.

player-settings-identity-mode = [accent]Identifikátor v oznámeních:[]
player-settings-identity-mode-pid = Jen ID (#12)
player-settings-identity-mode-username = Jen uživatelské jméno (@Steve)
player-settings-identity-mode-both = Obojí (@Steve #12)
player-settings-identity-mode-none = Skryté

notification-votekick-playtime =
    [accent]Gratulujeme! Odehrál jsi [lightgray]{ $votekickPlayTime }[] { $votekickPlayTime ->
        [one] minutu
        [few] minuty
       *[other] minut
    } a teď můžeš zahajovat hlasování o vyhození.
notification-global-chat-playtime =
    [accent]Gratulujeme! Odehrál jsi [lightgray]{ $globalChatPlayTime }[] { $globalChatPlayTime ->
        [one] minutu
        [few] minuty
       *[other] minut
    } a teď můžeš psát do globálního chatu.
    [lightgray]Napiš [accent]/g [gray]<zpráva…>[lightgray] a pošli zprávu.
notification-admin-kick = { $admin }[accent] vyhodil { $target }[].
notification-admin-wave-skip = { $admin }[accent] přeskočil vlnu.
new-year-greeting = [gold]★[] [white]Šťastný nový rok 2027![]
new-year-midnight = [gold]★[] [white]V [accent]{ $zone }[] právě začal rok 2027. Šťastný nový rok![]
server-restart-countdown =
    Restart za { $seconds ->
        [one] { $seconds } sekundu
        [few] { $seconds } sekundy
       *[other] { $seconds } sekund
    }
like-map-success = [green]Tahle mapa se ti líbí!
like-map-changed = [green]Změnil jsi názor na „líbí se mi“!
dislike-map-success = [orange]Tahle mapa se ti nelíbí.
dislike-map-changed = [orange]Změnil jsi názor na „nelíbí se mi“.
like-event-success = [green]Tahle událost se ti líbí!
like-event-changed = [green]Změnil jsi názor na „líbí se mi“!
dislike-event-success = [orange]Tahle událost se ti nelíbí.
dislike-event-changed = [orange]Změnil jsi názor na „nelíbí se mi“.

# ==============================================================================
# Events (Server)
# ==============================================================================

commands-event-description = Menu správy událostí.
commands-events-description = Seznam všech událostí na serverech.
event-events = Události
event-menu-main = Hlavní události
event-menu-event = Událost
event-menu-create-start-default = Událost hráče { $playerName }
event-menu-create-start-map = Vytvořit událost pro tuto mapu
event-ui-title = Události
event-ui-server-time = Čas serveru: { $zone }
event-ui-tab-upcoming = Brzy
event-ui-tab-major = Velké
event-ui-tab-past = Minulé
event-ui-tab-mine = Moje
event-ui-now-running = Právě běží
event-ui-now-vote = Hlasování
event-ui-empty-upcoming = Zatím nejsou naplánované žádné události. Vytvořte první!
event-ui-empty-major = Zatím nejsou naplánované žádné velké události.
event-ui-empty-past = Žádná událost zatím neskončila.
event-ui-empty-mine = Zatím jste nevytvořili žádnou událost.
event-ui-create = Vytvořit událost
event-ui-load-failed = Události se nepodařilo načíst. Zkuste to znovu.
event-ui-state-active = Právě běží
event-ui-state-active-until = Běží do { $time }
event-ui-state-finished = Dokončeno
event-ui-state-finished-at = Dokončeno { $date }
event-ui-state-unscheduled = Bez data
event-ui-major = Velká
event-ui-major-hint = Označená hvězdou a uvedená na vlastní kartě
event-ui-temporary = Dočasná
event-ui-temporary-hint = Skončí sama v čase konce
event-ui-about = O události
event-ui-no-description = Bez popisu.
event-ui-author = Autor: { $author }
event-ui-created = Vytvořeno: { $date }
event-ui-map-schedule = Mapa a rozvrh
event-ui-map-none = Mapa není zadána
event-ui-map-pick = Vyberte mapu
event-ui-planned-start = Začátek: { $time }
event-ui-planned-end = Konec: { $time }
event-ui-started = Začala: { $time }
event-ui-ended = Skončila: { $time }
event-ui-not-set = nezadáno
event-ui-open-map = Otevřít mapu
event-ui-rating = Hodnocení
event-ui-launch = Spuštění
event-ui-launch-hint = Událost spouštějí sami hráči — hlasováním. Začne při příští změně mapy.
event-ui-launch-again = Tato událost už proběhla. Lze ji spustit znovu.
event-ui-launch-active = Událost právě běží.
event-ui-launch-voting = Probíhá hlasování: { $votes } z { $required }. Napište y nebo n do chatu.
event-ui-launch-busy = Probíhá jiné hlasování. Počkejte na jeho konec.
event-ui-vote = Zahájit hlasování
event-ui-vote-busy = Hlasování už probíhá.
event-ui-vote-stopped = Hlasování bylo zastaveno.
event-ui-force = Spustit hned
event-ui-force-confirm = Opravdu spustit?
event-ui-stop = Zastavit událost
event-ui-stop-confirm = Opravdu zastavit?
event-ui-stop-vote = Zastavit hlasování
event-ui-stopped = Událost byla zastavena.
event-ui-to-list = Na seznam
event-ui-edit = Upravit
event-ui-editor-new = Nová událost
event-ui-editor-edit = Úprava události
event-ui-texts = Název a popis
event-ui-name = Název
event-ui-description = Popis
event-ui-description-hint = O čem tato událost je
event-ui-map = Mapa
event-ui-schedule = Rozvrh a typ
event-ui-start = Začátek
event-ui-end = Konec
event-ui-save = Uložit
event-ui-saved = Událost byla uložena.
event-ui-draft-restored = Vaše rozepsaná událost je zpět.
event-ui-maps-title = Výběr mapy
event-ui-to-editor = Do editoru
event-ui-time-start = Začátek události
event-ui-time-end = Konec události
event-ui-time-unset = Nezadáno
event-ui-time-unset-hint = Nastavte šipkami nebo tlačítkem níže
event-ui-time-hours = { $value } h
event-ui-time-minutes = { $value } min
event-ui-time-now = Teď
event-ui-time-in-hour = Za hodinu
event-ui-time-today-evening = Dnes 20:00
event-ui-time-tomorrow-noon = Zítra 12:00
event-ui-time-plus-hour = +1 h
event-ui-time-plus-three-hours = +3 h
event-ui-time-plus-day = +1 den
event-ui-time-apply = Hotovo
event-ui-time-clear = Vymazat
event-ui-error-no-map = Nejdřív vyberte mapu.
event-ui-error-no-end = Dočasná událost potřebuje čas konce.
event-ui-error-end-before-start = Konec musí být později než začátek.
event-ui-error-not-allowed = Tuto událost nesmíte měnit.
event-ui-error-gone = Tato událost už neexistuje.
event-ui-error-save-failed = Událost se nepodařilo uložit. Zkuste to znovu.
vote-event-vote =
    { $nickname }[lightgray] hlasoval pro změnu události na [orange]{ $name }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Napiš [orange]y[] nebo [orange]n[] a hlasuj.
vote-event-left = { $nickname }[lightgray] odešel. Jeho hlas pro změnu události byl zrušen. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vote-event-fail = [lightgray]Hlasování neuspělo. Málo hlasů pro změnu události na [orange]{ $name }[].
vote-event-success = [orange]Hlasování prošlo. Událost [accent]{ $name }[] se načte při příští změně mapy.
vote-event-cancelled = [lightgray]Hlasování o změně události na [orange]{ $name }[lightgray] zrušil administrátor { $admin }.
event-end = Událost [green]{ $name }[] skončila!
# ==============================================================================
# Errors
# ==============================================================================
error-access-denied = [scarlet]⚠ Přístup odepřen.
error-ip-changed = [scarlet]⚠ Tvoje IP adresa se změnila. Admin práva byla odebrána.
error-player-not-found = [scarlet]Hráč nebyl nalezen.
error-player-not-teammate = [scarlet]⚠ Tento hráč není ve tvém týmu.
error-player-admin = [scarlet]⚠ Nezkoušej vyhodit admina. ⚠
error-already-voted = [scarlet]⚠ Už jsi hlasoval. Klid.
error-playtime-requirement =
    [scarlet]⚠ Pro použití této funkce musíš odehrát aspoň { $time } { $time ->
        [one] minutu
        [few] minuty
       *[other] minut
    }.
error-vote-yourself = [scarlet]⚠ Nemůžeš hlasovat ve vlastním hlasování.
error-vote-in-progress = [scarlet]⚠ Hlasování už probíhá.
error-no-voting = [scarlet]⚠ Momentálně neprobíhá žádné hlasování.
error-wave-vote-unavailable = [scarlet]⚠ Dřívější spuštění vlny je dostupné jen v režimech s vlnami.
error-map-not-event = [scarlet]⚠ Mapa není součástí aktuální události.
error-map-not-found = [scarlet]⚠ Mapa nenalezena! [accent]Příkazem [cyan]/maps[] zobrazíš všechny dostupné mapy.
error-event-not-found = [scarlet]⚠ Událost nenalezena! [accent]Příkazem [cyan]/events[] zobrazíš dostupné události.
error-wrong-period-format = [scarlet]⚠ Špatný formát doby. Příklad: 1h 30m, 30 ({ hours })
error-wrong-ban-period = [scarlet]⚠ Špatná délka banu. Nejvýše { $days } dní, např. 1d, 12h, 30m, nebo perm pro trvalý ban.
error-admin-password-too-short = [scarlet]⚠ Heslo administrátora musí mít alespoň 8 znaků.
error-wrong-admin-password = [scarlet]⚠ Špatné admin heslo.
error-internal = [scarlet]Interní chyba.
error-processing-request = [scarlet]Při zpracování požadavku došlo k chybě.
error-no-access = [scarlet]⚠ Bez přístupu.
error-nickname-too-long = [scarlet]⚠ Jméno je příliš dlouhé. Nejvýše { $max } viditelných znaků.
error-private-message-self = [scarlet]⚠ Nemůžeš poslat soukromou zprávu sám sobě.
error-private-message-empty = [scarlet]⚠ Zpráva nemůže být prázdná.
error-private-message-too-long = [scarlet]⚠ Zpráva je příliš dlouhá. Nejvýše { $max } znaků.
error-private-message-cooldown = [scarlet]⚠ Počkej { DURATION($seconds) }, než pošleš další soukromou zprávu.
error-private-message-target-unavailable = [scarlet]⚠ Tento hráč teď nemůže přijímat soukromé zprávy.
error-private-message-no-reply-target = [scarlet]⚠ Nemáš nedávný kontakt, kterému bys mohl odpovědět.
error-private-message-not-found = [scarlet]⚠ Zpráva nenalezena.
error-private-message-block-self = [scarlet]⚠ Nemůžeš zablokovat sám sebe.
error-private-message-block-limit = [scarlet]⚠ Dosažen limit seznamu blokovaných ({ $limit }).
ban-menu-duration-title = [orange]{ -xcore } - Délka banu
ban-menu-duration-message = Zadej délku banu pro { $nickname }. Příklad: 1d, 12h, 30m, perm
ban-menu-reason-title = [orange]{ -xcore } - Důvod banu
ban-menu-reason-message = Zadej důvod banu pro { $nickname }. Nech prázdné pro výchozí důvod.
ban-menu-confirm-title = [orange]{ -xcore } - Potvrdit ban
ban-menu-confirm-content =
    [white]Hráč: { $nickname }[]
    [white]Délka: [accent]{ $duration }[]
    [white]Důvod: [accent]{ $reason }[]
ban-menu-confirm-action = [scarlet]Zabanovat hráče
error-invalid-syntax = [scarlet]⚠ Neplatná syntaxe příkazu. Použití: [lightgray]/'{ $syntax }'.
error-argument-parse-generic = [scarlet]⚠ Neplatný argument.
exception-unexpected = [scarlet]⚠ Při provádění tohoto příkazu došlo k interní chybě.
exception-invalid-argument = [scarlet]⚠ Neplatný argument příkazu: '{ $cause }'.
exception-no-such-command = [scarlet]⚠ Neznámý příkaz.
exception-no-permission = [scarlet]⚠ Přístup odepřen.
exception-invalid-sender = [scarlet]⚠ '{ $actual }' nemůže spustit tento příkaz. Požadovaný odesílatel: [lightgray]{ $expected }[].
exception-invalid-sender-list = [scarlet]⚠ '{ $actual }' nemůže spustit tento příkaz. Povolení odesílatelé: [lightgray]{ $expected }[].
exception-invalid-syntax = [scarlet]⚠ Neplatná syntaxe příkazu. Použití: [lightgray]/'{ $syntax }'.
argument-parse-failure-boolean = [scarlet]⚠ Z '{ $input }' nelze přečíst logickou hodnotu.
argument-parse-failure-number = [scarlet]⚠ '{ $input }' není platné číslo v rozsahu [{ $min }, { $max }].
argument-parse-failure-char = [scarlet]⚠ '{ $input }' není platný znak.
argument-parse-failure-enum = [scarlet]⚠ '{ $input }' není platná možnost. Povoleno: [lightgray]{ $acceptableValues }
argument-parse-failure-string = [scarlet]⚠ Neplatný formát textu pro '{ $input }'.
argument-parse-failure-uuid = [scarlet]⚠ Neplatný formát UUID: '{ $input }'.
argument-parse-failure-regex = [scarlet]⚠ Vstup '{ $input }' neodpovídá vzoru '{ $pattern }'.
argument-parse-failure-color = [scarlet]⚠ '{ $input }' není platná barva.
argument-parse-failure-duration = [scarlet]⚠ '{ $input }' není platný formát doby.
argument-parse-failure-aggregate-missing = [scarlet]⚠ Chybí součást '{ $component }'.
argument-parse-failure-aggregate-failure = [scarlet]⚠ Neplatná součást '{ $component }': '{ $failure }'.
argument-parse-failure-either = [scarlet]⚠ Z '{ $input }' nelze získat { $primary } ani { $fallback }.
argument-parse-failure-flag-unknown = [scarlet]⚠ Neznámý přepínač: '{ $flag }'.
argument-parse-failure-flag-duplicate = [scarlet]⚠ Duplicitní přepínač: '{ $flag }'.
argument-parse-failure-flag-duplicate-flag = [scarlet]⚠ Duplicitní přepínač: '{ $flag }'.
argument-parse-failure-flag-no-flag-started = [scarlet]⚠ Žádný přepínač nezačal. Nevím, co dělat s '{ $input }'.
argument-parse-failure-flag-missing-argument = [scarlet]⚠ Chybí argument přepínače: '{ $flag }'.
argument-parse-failure-flag-no-permission = [scarlet]⚠ Nemáš oprávnění použít přepínač '{ $flag }'.
argument-parse-failure-selector-syntax = [scarlet]⚠ Neplatný selektor '{ $input }': [lightgray]{ $reason }
argument-parse-failure-selector-no-such-target = [scarlet]⚠ Nic neodpovídá '{ $input }'.
argument-parse-failure-selector-too-many-targets = [scarlet]⚠ '{ $input }' odpovídá více cílům, ale tento příkaz potřebuje jeden.
argument-parse-failure-selector-denied = [scarlet]⚠ Selektory tu nejsou povoleny: [lightgray]{ $reason }
argument-parse-failure-selector-kind-not-allowed = [scarlet]⚠ Selektor '{ $kind }' tu není povolen.
argument-parse-failure-selector-sender-required = [scarlet]⚠ Selektor '{ $kind }' lze použít jen ve hře.
argument-parse-failure-selector-limit-exceeded = [scarlet]⚠ Selektor odpovídá { $count } cílům, limit je { $limit }.
argument-parse-failure-team = [scarlet]⚠ Tým '{ $input }' nebyl nalezen.
argument-parse-failure-content = [scarlet]⚠ '{ $input }' není platná hodnota typu { $type }.
argument-parse-failure-player-info = [scarlet]⚠ Žádný záznam hráče neodpovídá '{ $input }'.
argument-parse-failure-player-info-ambiguous = [scarlet]⚠ '{ $input }' odpovídá více záznamům hráčů ({ $count }); použijte UUID.
argument-parse-failure-player-info-ip-denied = [scarlet]⚠ Hráče lze podle IP vyhledávat pouze z konzole.
mindustry-sender-player-required = [scarlet]⚠ Tento příkaz mohou používat pouze hráči.
# ==============================================================================
# Miscellaneous
# ==============================================================================
hours = hodiny
days = dny
success = [green]Úspěšně
empty = [accent]Prázdné
never = Nikdy
save = Uložit
close = [scarlet]Zavřít
previous = [accent]« Předchozí
next = [accent]Další »
cancel = Zrušit
back = Zpět
yes = Ano
no = Ne
test = Test
site = Web
discord = Discord
github = Github
donatello = Donatello
weblate = Weblate
discord-red-vs-blue = RedVSBlue
auto = Auto
on = Zapnuto
off = Vypnuto
error-command-disabled = [scarlet]⚠ Příkaz [accent]/{ $command }[scarlet] je na tomto serveru vypnutý.
error-feature-disabled = [scarlet]⚠ Tato funkce je na tomto serveru vypnutá.
none = Žádné
unknown = Neznámé
error-nickname-badge-glyph = [scarlet]⚠ Vlastní jméno nesmí obsahovat vyhrazené ikony odznaků.

# Server browser (/servers)
player-servers-title = SÍŤ SERVERŮ XCORE
player-servers-cat-all = Vše
player-servers-cat-attack = Útok
player-servers-cat-pvp = PvP
player-servers-cat-survival = Přežití
player-servers-cat-special = Speciální
player-servers-hint = Klikni na kartu serveru a připoj se
player-servers-refresh = Obnovit
player-servers-already-connected = [gold]● K tomuto serveru už jsi připojen!
player-servers-transferring = [accent]Přesun na server [white]{ $server }[]...
player-servers-full = [scarlet]Server { $server } je plný! Počkej na volné místo.
player-servers-offline = [scarlet]Server { $server } je momentálně offline.
player-servers-not-found = [scarlet]Server '{ $server }' nebyl nalezen.
player-servers-empty-category = [lightgray]V této kategorii nejsou dostupné žádné servery.[]
player-servers-online-summary = [green]● { $players } [gray]hraje[] [darkgray]|[] [sky]{ $servers } [gray]online[]
player-servers-badge-current = [gold]● JSI TADY[]
player-servers-offline-badge = [darkgray]● OFFLINE[]
player-servers-capacity-full = [scarlet]● { $players }/{ $max } PLNÝ[]
player-servers-capacity-normal = [green]● { $players }/{ $max } { $bar }
player-servers-card-current = [lightgray]K tomuto serveru jsi připojen[]
player-servers-card-wave = [darkgray]|[] [accent]Vlna { $wave }[]
player-servers-card-empty = [sky]Buď první! Začni hru[]
player-servers-card-map = [gray]Mapa:[] [white]{ $map }[]
player-servers-card-mode = [gray]Režim:[] [white]{ $mode }[]

announcement-hub =
    [gold]★ [accent]Servery XCore [lightgray]» [white]Nudí tě tento zápas?
    [lightgray]Kdykoli můžeš navštívit jiné servery příkazem [accent]/hub[lightgray]!
announcement-discord =
    [gold]★ [accent]Komunita XCore [lightgray]» [white]Hledáš spoluhráče a novinky?
    [lightgray]Připoj se na náš Discord server příkazem [accent]/discord[lightgray]!
announcement-help =
    [gold]★ [accent]Nápověda XCore [lightgray]» [white]Potřebuješ pomoc nebo seznam příkazů?
    [lightgray]Napiš [accent]/help[lightgray] a uvidíš všechny dostupné příkazy!
announcement-report =
    [gold]★ [accent]Nahlášení XCore [lightgray]» [white]Někdo griefuje nebo porušuje pravidla?
    [lightgray]Nahlas ho příkazem [accent]/report[lightgray] — tým se na to podívá!

announcement-friends =
    [gold]★ [accent]Přátelé XCore [lightgray]» [white]Zahráli jste si s někým dobrou hru?
    [lightgray]Přidejte si ho v [accent]/friends[lightgray]: uvidíte, na kterém serveru hraje, a připojíte se jedním klepnutím.

error-only-players = [scarlet]⚠ Tento příkaz mohou používat pouze hráči.

player-settings-username-editable = [gold]★ Uživatelské jméno (odměna z události):[]
player-settings-username-hint = Zadej jedinečné uživatelské jméno (4–32 znaků)...
player-settings-username-locked = [gray]Uživatelské jméno:[] [accent]@{ $username }[] [darkgray](Zamčeno)[]
player-settings-username-none = [gray]Uživatelské jméno: [darkgray]Nenastaveno (vyhraj událost a odemkni ho)[]

error-username-empty = Uživatelské jméno nesmí být prázdné!
error-username-length = Uživatelské jméno musí mít 4 až 32 znaků!
error-username-invalid-chars = Uživatelské jméno smí obsahovat jen latinská písmena, číslice a podtržítka!
error-username-taken = Toto uživatelské jméno už používá jiný hráč!

# ==============================================================================
# Permission nodes
# ==============================================================================
permission-mindustry-admin = Používat vestavěné admin menu hry a přeskakovat vlny
permission-xcore-moderation-mute = Umlčovat hráče
permission-xcore-moderation-unmute = Rušit umlčení hráčů
permission-xcore-moderation-warn = Udělovat varování
permission-xcore-moderation-unwarn = Rušit varování
permission-xcore-moderation-kick = Vyhazovat hráče
permission-xcore-moderation-ban = Banovat hráče
permission-xcore-moderation-unban = Rušit bany hráčů
permission-xcore-moderation-audit-others = Prohlížet historii moderace ostatních hráčů
permission-xcore-moderation-votekick-immune = Nelze vyhodit hlasováním
permission-xcore-admin-tp = Teleportovat hráče
permission-xcore-admin-broadcast = Posílat oznámení všem
permission-xcore-admin-kill = Zabíjet jednotky a hráče
permission-xcore-admin-heal = Léčit jednotky a hráče
permission-xcore-admin-set-team = Měnit tým hráče
permission-xcore-maps-force-rtv = Měnit mapu bez hlasování
permission-xcore-maps-force-vnw = Přeskočit vlnu bez hlasování
permission-xcore-votes-cancel = Zrušit probíhající hlasování
permission-xcore-events-create-major = Vytvářet velké události
permission-xcore-events-edit-others = Upravovat události ostatních hráčů
permission-xcore-events-force-vote = Spustit událost bez hlasování
permission-xcore-events-stop = Zastavit probíhající událost
permission-xcore-players-settings-others = Měnit nastavení ostatních hráčů
permission-xcore-players-private-info = Vidět soukromé údaje hráčů, například jejich IP adresy
permission-xcore-bypass-playtime = Obejít požadavky příkazů na herní čas
permission-xcore-permissions-inspect = Vidět, kdo má jaká oprávnění
permission-xcore-permissions-manage = Měnit role a oprávnění

error-target-outranks = [scarlet]⚠ Tohle nemůžeš udělat hráči, jehož role není nižší než tvoje.
perm-me-header = [accent]Tvoje role tady (váha [white]{ $weight }[accent]):
perm-me-none = [lightgray] - žádné
perm-me-logged-in = [green]Jsi přihlášen jako člen týmu.
perm-me-not-logged-in = [yellow]Nejsi přihlášen jako člen týmu. Použij [white]/login <heslo>[yellow].
perm-me-stale = [scarlet]Tvoje týmová práva jsou pozastavena: server je nemohl obnovit. Vrátí se sama.

help-ui-search-hint = Hledat příkazy, aliasy nebo popisy
help-ui-search-empty = [lightgray]Žádné příkazy neodpovídají hledání.[]

match-history-title = Historie zápasů
match-history-rank = #{ $rank } v sezóně
match-history-form = Posledních { $count }:
match-history-empty = Zde se objeví tvoje hodnocené zápasy.
match-history-since = Historie se vede od { $date }.
match-history-load-failed = Historii zápasů se nepodařilo načíst. Zkus to za chvíli znovu.
match-history-back-to-list = Zpět na seznam
match-history-your-result = Tvůj výsledek
match-history-places = Umístění
match-history-team-title = #{ $place } · { $team } · průměr { $average }
match-history-time-now = právě teď
match-history-time-minutes = před { $count } min
match-history-time-hours = před { $count } h
match-history-time-yesterday = včera
match-history-outcome-win = [lime]Výhra[]
match-history-outcome-loss = [scarlet]Prohra[]
match-history-outcome-unrated = [lightgray]Bez hodnocení[]
match-history-outcome-uncounted = [lightgray]Nezapočítán[]
match-history-lineup = { $own } na { $other }
match-history-team-place = #{ $place } z { $teams } týmů
match-history-place = #{ $place } z { $players }
match-history-counted = Započítán: { $reason }
match-history-not-counted = Nezapočítán: { $reason }
match-history-counted-share = Započítáno { $percent } % zápasu
match-history-reason-winner = výhra
match-history-reason-defeated = prohra
match-history-reason-short-play = hrál méně než polovinu zápasu
match-history-reason-late-join = připojil se až na konci
match-history-reason-left-at-once = odešel téměř hned
match-history-reason-match-unrated = zápas byl bez hodnocení
match-history-reason-unknown = důvod nebyl zaznamenán
match-history-skip-not-enough-players = málo hráčů
match-history-skip-admin-stop = zastaven adminem
match-history-skip-technical-error = technická chyba
match-history-skip-unknown = bez hodnocení
match-history-finish-surrender = vzdáním
match-history-finish-timeout = časovým limitem
match-history-finish-admin-stop = zastaven adminem
match-history-finish-technical-error = technická chyba

# Discord submission attribution; the declared creator is supplied by the uploader.
map-upload-file-author = Autor v souboru: { $author }
map-upload-creator = Uvedený autor: { $person }
map-upload-submitter = Přidal přes Discord: { $person }
map-upload-date = Nahráno: [lightgray]{ $date }[] (UTC)
map-upload-fixed-by = Opravil(a): { $person }
map-upload-review = Kontrola č. { $case }, revize { $revision }

map-upload-current-creator = [accent]{ $map }[] — { $creator }

discord-link-menu-website = Otevřít web účtu
commands-discord-link-website = [accent]Potvrďte propojení na webu:[] { $url }

# Materialized player statistics
player-stats-rebuilding = Statistiky se přepočítávají.
player-stats-participation = Odchody: { $left } · Série výher: { $streak }
player-stats-recent = Poslední zápasy
player-stats-outcome-win = Výhra
player-stats-outcome-loss = Prohra
player-stats-outcome-left = Odchod
player-stats-outcome-not_counted = Nezapočítáno
player-stats-tile-games = her
player-stats-tile-wins = výher
player-stats-tile-left = odchodů
player-stats-tile-time = v zápasech
player-stats-win-hint = Výhra v přežití znamená vydržet do poslední vlny, v Hexed se počítá jen 1. místo
player-stats-mode-pvp = PvP
player-stats-mode-survival = Přežití
player-stats-mode-hexed = Hexed
player-stats-mode-tower-defense = Tower Defense
player-stats-mode-rvsb = Red vs Blue
player-stats-mode-other = Eventy a ostatní
player-stats-building = Stavění
player-stats-row-games = Hry
player-stats-row-wins = Výhry
player-stats-row-left = Odchody
player-stats-row-best-streak = Nejlepší série
player-stats-row-time = V zápasech
player-stats-row-completed = Dohráno
player-stats-row-last-wave = Do poslední vlny
player-stats-row-waves = Vlny: max. · prům.
player-stats-row-firsts = 1. místa
player-stats-row-best-place = Nejlepší místo · top 3
player-stats-row-built = Postaveno
player-stats-row-deconstructed = Rozebráno
player-stats-today = dnes { $time }
player-stats-yesterday = včera { $time }
