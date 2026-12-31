# ==============================================================================
# Terms
# ==============================================================================
-xcore = XCore сервер

# ==============================================================================
# General & Help
# ==============================================================================
commands-main-description = Відкрийте інтерактивне головне меню.
main-menu-title = Головне меню
main-menu-online = { $online } у мережі
main-menu-new = нових: { $count }
main-menu-section-play = Грати
main-menu-section-rating = Рейтинг
main-menu-section-you = Ви
main-menu-section-help = Допомога
main-menu-servers = Сервери
main-menu-servers-hint = Грати на іншому сервері
main-menu-maps-hint = Переглянути, оцінити, обрати
main-menu-players-hint = Хто зараз тут
main-menu-events-hint = Поточні та майбутні
main-menu-pvp-guide-hint = Правила, команди та ліги
main-menu-top = Таблиця лідерів
main-menu-top-hint = Найкращі та ваше місце
main-menu-season-hint = Ваша ліга та призи
main-menu-profile = Профіль
main-menu-profile-hint = Статистика та матчі
main-menu-friends = Друзі
main-menu-friends-hint = Де вони грають
main-menu-messages = Повідомлення
main-menu-messages-hint = Читати, відповідати, писати
main-menu-settings-hint = Імʼя, чат і мова
main-menu-commands = Команди
main-menu-commands-hint = Що можна писати в чаті
main-menu-discord-hint = Привʼязати акаунт
main-menu-about = Про сервер
main-menu-about-hint = Версія та посилання
main-menu-community = Спільнота
main-menu-project = Проєкт
main-menu-site-link = Гравці, матчі, топи
main-menu-discord-link = Спілкування з гравцями
main-menu-discord-red-vs-blue-link = Сервер у Discord
main-menu-github-link = Вихідний код
main-menu-weblate-link = Допомогти з перекладом XCore
main-menu-donatello-link = Підтримати сервери
commands-help-description = Відкрийте інтерактивне меню довідки.
help-no-arg-description = Немає опису.
help-no-description = Опис для цієї команди не надано.

# ==============================================================================
# Modern Reactive Help & Commands Guide (xcore-ui)
# ==============================================================================
help-ui-title = ДОВІДНИК КОМАНД
help-ui-summary = [gray]{ $count } команд доступно
help-ui-empty-category = [lightgray]У цій категорії немає доступних команд.[]
help-ui-overloads = ({ $count } вар.)
help-ui-aliases = [lightgray]Псевдоніми:[] { $aliases }
help-ui-syntax-title = Синтаксис
help-ui-args-title = Параметри
help-ui-arg-required = [scarlet]Обов'язковий
help-ui-arg-optional = [sky]Опціональний
help-ui-btn-run = Виконати
help-ui-btn-copy = В чат
help-ui-btn-back = Назад
help-ui-copied = [accent]Команда: [white]/{ $syntax }
help-ui-executed = [accent]Виконується команда: [white]/{ $syntax }

# Categories
help-cat-all = Всі
help-cat-general = Загальні
help-cat-game = Гра
help-cat-social = Чат
help-cat-votes = Голоси
help-cat-admin = Адміністратор

# ==============================================================================
# Command Argument Descriptions
# ==============================================================================
# help
commands-help-page-description = Номер сторінки для відображення.
# login
commands-login-password-description = Ваш пароль адміністратора.
# ban
commands-ban-id-description = ID гравця для блокування.
commands-ban-period-description = Тривалість блокування (наприклад: 1d, 2h, 30m, perm).
commands-ban-reason-description = Причина блокування.
# unban
commands-unban-id-description = ID гравця для розблокування.
commands-unbanip-ban-description = Номер бану, наприклад B-123.
# alts
commands-alts-target-description = Нік, @логін, #ID або UUID гравця.
# mute
commands-mute-id-description = ID гравця для вимкнення можливості писати.
commands-mute-period-description = Тривалість вимкнення чату (наприклад: 1h, 30m).
commands-mute-reason-description = Причина вимкнення чату.
# unmute
commands-unmute-id-description = ID гравця для зняття вимкнення чату.
# warn
commands-warn-target-description = Гравець для варну (ID або ім'я).
commands-warn-reason-description = Причина варну.
# unwarn
commands-unwarn-warn-description = Номер варну, наприклад W-12.
# warns
commands-warns-target-description = Чиї варни показати; без нього — ваші.
# votekick
commands-votekick-target-description = Гравець для вигнання (ID або ім'я).
commands-votekick-reason-description = Причина вигнання.
# vote
commands-vote-choice-description = Ваш голос: y (так), n (ні), c (скасувати, тільки для адміна).
# t (team chat)
commands-t-message-description = Повідомлення для союзників.
# g (global chat)
commands-g-message-description = Повідомлення для всіх серверів.
# tr (translator)
commands-tr-language-description = Код мови, 'uk_UA', 'en', '...', 'auto' або 'off'.
# stats
commands-stats-id-description = ID гравця для перегляду статистики
# rank
commands-rank-player-description = Гравець для перегляду рангу
# map
commands-map-map-description = Назва або номер мапи.
# maps / maps-text
commands-maps-page-description = Номер сторінки.
commands-maps-text-page-description = Номер сторінки.
# rtv / artv
commands-rtv-map-description = Мапа для голосування (опціонально).
commands-artv-map-description = Мапа для примусової зміни.
# ai
commands-ai-state-description = Стан ШІ: attack (a) або idle (i).
# event / events
commands-events-page-description = Номер сторінки.

# ==============================================================================
# General & Help (continued)
# ==============================================================================
commands-information-description = Показати інформацію про сервер.
main-menu-about-text =
    [accent]XCore[white] це [cyan]безкоштовний[white] сервер для гри у [accent]Mindustry[white].
    { "" }
    Версія XCore — [accent]{ $version }[white]
commands-sync-description = Синхронізувати гру з сервером. Використовуйте це для виправлення помилок (наприклад, фантомних одиниць).
commands-discord-description = Перенаправляє вас на наш Discord сервер.
discord-menu-title = [orange]{ -xcore } — Discord
discord-menu-content =
    [white]Керуйте привʼязкою Discord тут.
    { "" }
    [white]Статус: { $status }
    [white]Сервер: [accent]{ $discordUrl }[]
discord-menu-open = Відкрити Discord
discord-menu-link = Привʼязати акаунт
discord-menu-status = Оновити статус
discord-menu-unlink = Відвʼязати акаунт
discord-menu-status-not-linked = [lightgray]не привʼязаний[]
discord-menu-status-linked = [green]{ $discordUsername }[] [gray]({ $discordId })[]
discord-link-menu-title = [orange]{ -xcore } — Привʼязка Discord акаунта
discord-link-menu-content =
    [white]На нашому Discord сервері викличте slash-команду бота:
    { "" }
    [accent]/link { $code }[]
    { "" }
    [white]Спливає через: [accent]{ $expireMinutes }[] хв
    [white]Discord: [accent]{ $discordUrl }[]
discord-link-menu-refresh = Оновити код
discord-link-menu-copy = Скопіювати код
discord-link-menu-regenerate = Згенерувати новий код
discord-link-menu-status = Назад до меню Discord
welcome =
    [accent]Ласкаво просимо на { $serverName }!
    [lightgray]Напишіть [accent]/help[lightgray], щоб побачити список команд
    [lightgray]Напишіть [accent]/vote [gray]<y/n>[lightgray], щоб проголосувати за вигнання гравця
    [lightgray]Напишіть [accent]/votekick [gray]<ID/ім'я> <причина...>[lightgray], щоб почати голосування за вигнання
    [lightgray]Напишіть [accent]/t [gray]<повідомлення...>[lightgray], щоб надіслати повідомлення союзникам
    [lightgray]Напишіть [accent]/g [gray]<повідомлення...>[lightgray], щоб надіслати повідомлення на всі сервери
    [lightgray]Напишіть [accent]/tr [gray]<мова/auto>[lightgray], щоб увімкнути перекладач
    [lightgray]Напишіть [accent]/discord[lightgray], щоб відкрити меню Discord і привʼязати акаунт

# ==============================================================================
# Chat & Social
# ==============================================================================
commands-t-description = Надіслати повідомлення тільки своїм союзникам по команді.
commands-t-chat = [{ "#" }{ $color }][Команді] [coral]> { $badge }[accent]{ $name }[lightgray]: [white]{ $message }
commands-g-description = Надіслати повідомлення на всі сервери.
commands-a-description = Надіслати повідомлення тільки адміністраторам.
commands-msg-description = Надіслати гравцю приватне повідомлення.
commands-msg-id-description = ID гравця.
commands-msg-message-description = Текст приватного повідомлення.
commands-reply-description = Відповісти останньому співрозмовнику в приватних повідомленнях.
commands-reply-message-description = Текст відповіді.
commands-inbox-description = Відкрити меню приватних повідомлень.
commands-inbox-id-description = ID гравця.
commands-friends-description = Відкрити друзів: хто в мережі, заявки, приватність.
commands-friend-description = Додати, видалити чи відповісти другу: add, remove, accept, deny, cancel.
commands-friend-player-description = Нік, #id або @username гравця.
commands-join-description = Зайти на сервер, де грає друг.
commands-join-player-description = Нік, #id або @username друга.
commands-invite-description = Покликати друга на свій сервер.
commands-invite-player-description = Нік, #id або @username друга.
commands-tr-description = Встановити мову перекладача.
commands-badge-description = Відкрити меню відзнак і керувати активною відзнакою.
commands-tr-success = [accent]Мову перекладача успішно змінено на [grey]{ $translatorLanguage }[]!
commands-tr-off = [accent]Перекладач [scarlet]вимкнено[]!
commands-tr-not-found = [scarlet]⚠ Такої мови не існує.
discord-chat-format = [#5865F2][DISCORD][] [lightgray]| [accent]{ ESCAPE($author) }[lightgray] >> [white]{ ESCAPE($message) }
global-chat-format = [royal][[[orange]GLOBAL [lightgray](з [accent]{ $server }[])[] { $author }[]]: [white]{ $message }
private-message-received = [sky][ПП][] [lightgray]від [accent]{ $author } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-sent = [sky][ПП][] [lightgray]для [accent]{ $target } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-unread-count =
    [accent]У вас [white]{ $count }[accent] { $count ->
    [one] непрочитане приватне повідомлення
    [few] непрочитаних приватних повідомлення
    [many] непрочитаних приватних повідомлень
    *[other] непрочитаних приватних повідомлень
    }.
private-message-join-notification =
    [accent]У вас [white]{ $count }[accent] { $count ->
    [one] непрочитане приватне повідомлення
    [few] непрочитаних приватних повідомлення
    [many] непрочитаних приватних повідомлень
    *[other] непрочитаних приватних повідомлень
    }. Використайте [white]/inbox[accent], щоб відкрити { $count ->
    [one] його
    *[other] їх
    }.
private-message-block-success = [accent]Приватні повідомлення від [white]{ $target } [gray]#{ $pid }[accent] тепер заблоковані.
private-message-block-already = [lightgray]Приватні повідомлення від [white]{ $target } [gray]#{ $pid }[lightgray] вже заблоковані.
private-message-unblock-success = [accent]Приватні повідомлення від [white]{ $target } [gray]#{ $pid }[accent] знову дозволені.
private-message-unblock-missing = [lightgray]Гравця [white]{ $target } [gray]#{ $pid }[lightgray] немає у списку заблокованих.
private-message-menu-title = [orange]{ -xcore } — Приватні повідомлення
private-message-menu-empty = [lightgray]У вас поки немає приватних повідомлень.
private-message-blocked-empty = [lightgray]У вас немає заблокованих гравців.
private-message-inbox = Вхідні
private-message-write = Написати
private-message-unread = Не прочитано: { $count }
private-message-no-unread = Непрочитаних немає
private-message-to = Кому
private-message-to-hint = #123 або @username
private-message-text-hint = Ваше повідомлення
private-message-send = Надіслати
private-message-here = Гравці на цьому сервері
private-message-delete = Видалити
private-message-delete-confirm = Натисніть ще раз
private-message-deleted = Повідомлення видалено
private-message-sent-short = Повідомлення надіслано
private-message-refused = Не вийшло. Причину написано в чаті.
private-message-unblock-short = Розблокувати
private-message-blocked-hint = Ці гравці не можуть вам писати. Натисніть на гравця, щоб розблокувати.
private-message-blocked = Заблоковані
private-message-block = Заблокувати відправника
private-message-unblock = Розблокувати відправника
private-message-reply-title = Відповідь
private-message-compose-body-title = Текст повідомлення

# ==============================================================================
# Authentication & Admin Access
# ==============================================================================
commands-login-description = Активувати права адміністратора, якщо одна з ваших ролей на цьому сервері дає вхід як стафф.
commands-login-success = [green]Права адміністратора отримано.
commands-login-admin-password-created =
    [green]Пароль адміністратора створено.
    [red]Не забудьте свій пароль! Якщо ви його забудете, вам доведеться просити головного адміністратора скинути його.
commands-login-request-approval-discord = [accent]Жодна з ваших ролей на цьому сервері не дає входу як стафф. Попросіть роль в адміністрації і спробуйте знову.
commands-login-setup-required =
    [accent]Ваш акаунт має роль стаффа, але ще не має пароля.
    [lightgray]Попросіть адміністратора запросити вас, поки ви на цьому сервері. Відкриється вікно для пароля.
commands-staff-setup-description = Відкрити вікно для першого пароля стаффа після запрошення адміністратора.
commands-staff-setup-invite =
    [green]Адміністратор пропонує вам встановити пароль стаффа.
    [lightgray]Введіть його у вікні. Якщо ви його закрили, введіть [accent]/staff-setup[] протягом [accent]{ $minutes }[] хв., не перепідключаючись.
commands-staff-setup-title = Пароль стаффа
commands-staff-setup-content = Придумайте пароль: щонайменше { $min } символів, без пробілів. Він знадобиться для /login.
commands-staff-setup-password-spaces = [scarlet]⚠ У паролі не має бути пробілів.
commands-staff-setup-no-invite = [scarlet]⚠ Запрошення встановити пароль немає, або воно прострочене. Попросіть адміністратора надіслати його, поки ви на цьому сервері.
commands-staff-setup-has-password = [lightgray]Ваш акаунт уже має пароль стаффа. Використовуйте [accent]/login[].
commands-login-verifying = [lightgray]Перевірка пароля адміністратора...
commands-login-already-processing = [scarlet]⚠ Запит на вхід уже обробляється. Зачекайте.
commands-login-rate-limited = [scarlet]⚠ Забагато невдалих спроб входу. Зачекайте перед наступною спробою.
commands-discord-link-created =
    [green]Код привʼязки Discord створено: [accent]{ $code }[]
    [lightgray]На нашому Discord сервері викличте slash-команду бота [accent]/link { $code }[] протягом [accent]{ $expireMinutes }[] хв.
    [cyan]{ $discordUrl }
commands-discord-link-confirmed = [green]Discord акаунт привʼязано: [accent]{ $discordUsername }[]
commands-discord-link-already-linked = [lightgray]Цей акаунт Mindustry уже привʼязаний. Використайте [accent]/discord status[] або [accent]/discord unlink[].
commands-discord-link-error = [scarlet]Не вдалося створити код привʼязки Discord. Спробуйте пізніше.
commands-discord-status-not-linked = [lightgray]Ваш акаунт не привʼязаний до Discord.
commands-discord-status-linked = [green]Привʼязаний Discord: [accent]{ $discordUsername }[] [gray]({ $discordId })[]
commands-discord-unlink-not-linked = [lightgray]Ваш акаунт не привʼязаний до Discord.
commands-discord-unlink-success = [green]Привʼязку Discord видалено.
commands-discord-unknown-place = [scarlet]З цього пристрою та мережі акаунт раніше не грав, тому привʼязку Discord звідси змінити не можна. [lightgray]Зайдіть із пристрою або мережі, звідки граєте зазвичай. Нові приймаються через { $days } дн. після першого входу.
commands-logout-description = Вийти з адмін-панелі. Це [scarlet]відкличе ваші активні права адміністратора.
commands-logout-successful = [green]Права адміністратора відкликано.

# ==============================================================================
# Moderation (Ban, Mute, Kick)
# ==============================================================================
commands-ban-description = Заблокувати гравця.
commands-ban-success = { $nickname } [scarlet]заблокований
ban-rollback-map-changed = [orange]Мапа змінилася, поки { $nickname } отримував бан, тому його дії не відкочено.
commands-unban-description = Розблокувати гравця.
commands-unban-success = { $nickname }[accent] #{ $pid } [green]успішно розблокований.
commands-unbanip-description = Зняти з бану лише IP; заблокований акаунт лишається в бані.
commands-unbanip-success = [green]IP бану [accent]B-{ $banId }[green] звільнено.[] { $nickname }[accent] #{ $pid }[] лишається заблокованим за UUID.
commands-unbanip-still-banned = [orange]Цей IP досі в бані: { $bans }.
commands-unbanip-invalid = [scarlet]Вкажіть номер бану, наприклад [accent]B-123[scarlet].
commands-unbanip-not-found = [scarlet]Бан [accent]B-{ $banId }[scarlet] не знайдено.
commands-unbanip-no-ip = [scarlet]Бан [accent]B-{ $banId }[scarlet] не має IP.
commands-unbanip-no-uuid = [scarlet]Бан [accent]B-{ $banId }[scarlet] лише за IP: використайте [accent]/unban[scarlet].
commands-alts-description = Акаунти, пов'язані з гравцем за пристроєм, адресою чи Discord. Кожен запит записується.
alts-disabled = [scarlet]Облік пов'язаних акаунтів на цьому сервері вимкнено.
alts-header = [accent]Пов'язані акаунти [white]{ $name }[accent] #{ $pid }[]: { $count }
alts-line = [lightgray]•[] { $strength ->
        [confirmed] [green]підтверджено[]
        [definitive] [scarlet]точно[]
        [strong] [orange]сильний[]
        [medium] [yellow]середній[]
        [household] [sky]одна мережа[]
       *[weak] [gray]слабкий[]
    } [white]{ $account }[] [lightgray]{ $kinds } · { $ago } тому[]{ $banned ->
        [true] {" "}[scarlet]заблоковано { $ban }[]
       *[false] {""}
    }{ $flagged ->
        [true] {" "}[orange]позначено[]
       *[false] {""}
    }
alts-truncated = [orange]Збіжних записів забагато: список може бути неповним.
alts-shared-skipped = [lightgray]Пропущено спільних адрес: { $count } — ними користується забагато акаунтів.
alts-new-device = [orange]⚠ Мульти:[] [white]{ $name }[] #{ $pid } зайшов з незнайомих для цього акаунта пристрою та адреси. Можливо, це не власник.
alts-votekick = [orange]⚠ Мульти:[] [white]{ $name }[] #{ $pid } намагався проголосувати в голосуванні за кік [white]{ $target }[] після пов'язаного акаунта [white]{ $earlierName }[] #{ $earlierPid }. Голос не зараховано. Перевірте: [accent]/alts #{ $lookup }[].
alts-flag = [orange]⚠ Мульти:[] [white]{ $name }[] #{ $pid } схожий на [white]{ $bannedName }[] #{ $bannedPid } з бану [accent]B-{ $banId }[] ({ $signals }).{ $action ->
        [deny] {" "}[scarlet]Доступ заборонено.[]
       *[other] {" "}Перевірте: [accent]/alts #{ $lookup }[].
    }
commands-mute-description = Заглушити гравця.
commands-mute-success = [accent]Успішно заглушено гравця { $nickname }
commands-unmute-description = Зняти заглушення з гравця.
commands-unmute-success = [green]Успішно знято заглушення з гравця []{ $nickname }
commands-warn-description = Видати гравцю варн.
commands-warn-success = [accent]{ $nickname }[accent] отримав варн [white]{ $warn }[accent]. Активних варнів: [white]{ $active }
commands-warn-escalation = [orange]{ $punishment ->
        [ban] Автоматичний бан
       *[mute] Автоматичний мут
    }: { $outcome ->
        [applied] видано.
        [kept] не потрібен, гравець уже має не менш тривалий.
       *[failed] не вдалося видати. Видайте вручну.
    }
commands-unwarn-description = Зняти варн.
commands-unwarn-success = [green]Варн [accent]{ $warn }[green] гравця []{ $nickname }[green] знято. Активних варнів: [white]{ $active }
commands-unwarn-invalid = [scarlet]Вкажіть номер варну, наприклад [accent]W-12[scarlet].
commands-unwarn-not-found = [scarlet]Активний варн [accent]{ $warn }[scarlet] не знайдено.
commands-warns-description = Показати активні варни: свої або гравця.
commands-warns-own-only = [scarlet]Ви можете переглядати лише свої варни: [accent]/warns[].
commands-warns-header = [accent]Активні варни []{ $nickname }[accent]: [white]{ $count }
commands-warns-line = [orange]» [accent]{ $warn }[] [white]{ $adminName }[]: [gold]{ $reason }[] [lightgray]({ DURATION($duration, style: "full", colored: "true", maxUnits: 2) }[lightgray])
commands-alert-description = Надіслати важливе оголошення гравцям або всім.
commands-toast-description = Надіслати спливаюче сповіщення гравцям.
commands-announcement-description = Надіслати періодичне оголошення або наступне з ротації.
commands-audit-description = Відкрити журнал аудиту дій персоналу та модераторів.
ban-content = [scarlet]⚠ Доступ заборонено[]
    [accent]{ $nickname }[white] — вас назавжди заблоковано на цьому сервері.
    [orange]» [accent]ID гравця: [white]{ $pid }
    [lightgray]Щоб оскаржити блокування, перейдіть у Discord-канал [gray]{ support-channel }[]:
    [cyan]{ $discordUrl }
ban-cancelled = [accent]Блокування гравця [scarlet]{ $nickname }[accent] було скасовано
tempban-content = [scarlet]⚠ Доступ заборонено[]
    { $permanent ->
         [true] [accent]{ $nickname }[white] — вас назавжди заблоковано на цьому сервері.
        *[false] [accent]{ $nickname }[white] — вас тимчасово заблоковано на цьому сервері.
    }
    [orange]» [accent]Блокування: [white]{ $banId }
    [orange]» [accent]ID гравця: [white]{ $pid }
    { "" }
    [orange]» [accent]Адміністратор: [white]{ $adminName }
    [orange]» [accent]Причина: [gold]{ $reason }
    { $permanent ->
         [true] [orange]» [accent]{ audit-menu-duration-permanent }[]
        *[false] [orange]» [accent]До розблокування: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
            { "" }[orange]» [accent]Спливає: [white]{ DATETIME($expireDate, dateStyle: "medium", timeStyle: "short") }
    }
    { "" }
    [lightgray]Щоб оскаржити блокування, перейдіть у Discord-канал [gray]{ support-channel }[]:
    [lightgray]Вкажіть { $banId } у зверненні.
    [cyan]{ $discordUrl }
tempban-player-banned = [scarlet] Адміністратор { $adminName }[scarlet] заблокував гравця [gray]'[]{ $playerName }[gray]'
you-are-muted-by =
    [orange]⚠ Чат обмежено[]
    [lightgray]Адміністратор [accent]{ $adminName }[lightgray] вимкнув вам чат.
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]До зняття: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Щоб оскаржити мут, перейдіть у Discord-канал [gray]{ support-channel }[].
you-are-muted =
    [orange]⚠ Чат обмежено[]
    [lightgray]Ви не можете надсилати повідомлення, доки діє вимкнення чату.
    [orange]» [accent]Адміністратор: [white]{ $adminName }
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]До зняття: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Щоб оскаржити мут, перейдіть у Discord-канал [gray]{ support-channel }[].
warn-notice =
    [orange]⚠ Попередження[]
    [lightgray]Адміністратор [accent]{ $adminName }[lightgray] видав вам варн [accent]{ $warn }[lightgray].
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]Діє ще: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Кілька активних варнів можуть призвести до муту або бану. Ваші варни: [accent]/warns[lightgray].
    [lightgray]Щоб оскаржити варн, перейдіть у Discord-канал [gray]{ support-channel }[].
kick-pirated-game = [accent]Вхід з неофіційних клієнтів [scarlet]заборонено[]. Будь ласка, використовуйте [lime]офіційну[] версію гри (Steam, Google Play, itch.io).
kick-recently-kicked =
    [accent]Ви були нещодавно вигнані з цього сервера.
    Зачекайте [cyan]{ DURATION($remaining, style: "timer") }[accent] перед повторним входом.
kick-admintools-outdated =
    [green]Необхідна версія AdminTools: [grey]{ $requiredVersion }[]
    [scarlet]Ваша версія AdminTools: [grey]{ $version }[]
    { "" }
    [cyan]Будь ласка, оновіть AdminTools для входу на сервер.
support-channel = #tickets

# ==============================================================================
# Скарги: сповіщення та меню /report
# ==============================================================================
report-menu-title = [orange]{ -xcore } — Скарга на гравця
report-menu-pick-player = Оберіть гравця
report-menu-left-recently = Нещодавно вийшли
report-menu-left-ago = { $minutes } хв тому
report-menu-empty = Немає гравців для скарги
report-menu-staff-hint = [lightgray]Скарги на адміністрацію — у Discord.
report-menu-pick-reason = Оберіть причину
report-menu-comment = Коментар (необов’язково)
report-menu-comment-required = Для причини «Інше» потрібен коментар.
report-menu-confirm-title = Підтвердіть скаргу
report-menu-confirm-note = [lightgray]Додамо останній чат та історію будівництва. Неправдиві скарги караються.
report-menu-next = Далі
report-menu-back = Назад
report-menu-send = Надіслати
report-menu-close = Закрити
report-result-sent = [green]Скаргу надіслано. Дякуємо!
report-result-cooldown = [scarlet]Зачекайте [accent]{ $seconds } с[scarlet] до наступної скарги.
report-result-same-target = [scarlet]Ви нещодавно вже скаржилися на цього гравця.
report-result-daily-limit = [scarlet]Денний ліміт скарг вичерпано. Спробуйте завтра.
report-result-invalid-target = [scarlet]На цього гравця не можна поскаржитися.
report-result-playtime = [scarlet]Щоб надсилати скарги, награйте ще [accent]{ $minutes } хв.
report-result-disabled = [scarlet]Скарги вимкнено на цьому сервері.
report-result-failed = [scarlet]Не вдалося надіслати скаргу. Спробуйте ще раз.
report-reason-griefing = Гриферство
report-reason-toxicity = Токсичність
report-reason-cheating = Читерство
report-reason-nsfw = NSFW
report-reason-evasion = Обхід блокування
report-reason-other = Інше
case-notice-report-received = [lightgray]Скаргу зареєстровано під номером [accent]#{ $number }[lightgray]. Дякуємо!
case-notice-report-resolved = [lightgray]Скаргу [accent]#{ $number }[lightgray] розглянуто: [green]вжито заходів[lightgray]. Дякуємо!
case-notice-report-rejected =
    { $reason ->
    [no_violation] [lightgray]Скаргу [accent]#{ $number }[lightgray] розглянуто: порушень не виявлено. Дякуємо!
    [no_evidence] [lightgray]Скаргу [accent]#{ $number }[lightgray] розглянуто: доказів недостатньо. Дякуємо!
    [already_handled] [lightgray]Скаргу [accent]#{ $number }[lightgray] закрито: з цим випадком уже розібралися. Дякуємо!
    [duplicate] [lightgray]Скаргу [accent]#{ $number }[lightgray] закрито: про це вже повідомили раніше. Дякуємо!
    [abuse] [lightgray]Скаргу [accent]#{ $number }[lightgray] відхилено: [scarlet]вона сама порушує правила сервера.
    *[other] [lightgray]Скаргу [accent]#{ $number }[lightgray] розглянуто: заходів не вжито. Дякуємо!
    }
case-notice-report-not-accepted = [scarlet]Вашу скаргу не прийнято.
case-notice-appeal-accepted = [lightgray]Апеляцію [accent]#{ $number }[lightgray] прийнято: блокування знято.
case-notice-appeal-shortened = [lightgray]Апеляцію [accent]#{ $number }[lightgray] прийнято: строк блокування скорочено.
case-notice-appeal-unmuted = [lightgray]Апеляцію [accent]#{ $number }[lightgray] прийнято: мут знято.
case-notice-appeal-mute-shortened = [lightgray]Апеляцію [accent]#{ $number }[lightgray] прийнято: строк муту скорочено.
case-notice-appeal-ip-released = [lightgray]Апеляцію [accent]#{ $number }[lightgray] прийнято: ваш IP більше не заблоковано.
case-notice-badge-granted = [lightgray]Запит на значок [accent]#{ $number }[lightgray] схвалено: значок [green]{ $badge }[lightgray] видано.
case-notice-badge-rejected = [lightgray]Запит на значок [accent]#{ $number }[lightgray] відхилено.
case-notice-map-accepted = [lightgray]Перевірка карти [accent]#{ $number }[lightgray]: карту [green]{ $map }[lightgray] прийнято.
case-notice-map-rejected = [lightgray]Перевірка карти [accent]#{ $number }[lightgray]: карту [scarlet]{ $map }[lightgray] відхилено.
case-notice-complaint-closed = [lightgray]Звернення [accent]#{ $number }[lightgray] закрито. Дякуємо!

# ==============================================================================
# Voting (VoteKick)
# ==============================================================================
commands-votekick-description = Голосування за вигнання гравця з сервера.
commands-vote-description = Проголосувати в поточному активному голосуванні.
commands-vote-vote-with = [scarlet]⚠ Голосуйте за допомогою [orange]/vote <y/n/c>
votekick-vote =
    { $starter } [grey]#[white]{ $starterId }[lightgray] хоче вигнати { $target } [grey]#[white]{ $targetId }[lightgray]. Причина: [orange]{ ESCAPE($reason) }[lightgray]. ([accent]{ $votes }[]/[accent]{ $required }[])
    [lightgray]Напишіть [orange]/vote <y/n>[], щоб проголосувати.
votekick-left = { $player }[lightgray] покинув гру. Голос анульовано. ([accent]{ $votes }[]/[accent]{ $required }[])
votekick-fail = [lightgray]Голосування не відбулося. Недостатньо голосів для вигнання { $target }[lightgray].
votekick-cancelled = [scarlet]Голосування за вигнання { $target }[scarlet] скасовано адміністратором { $admin }.
votekick-success-disconnected = { votekick-success } [lightgray]Вигнання зараховано автоматично: гравець відключився під час голосування.
votekick-success =
    [orange]Голосування успішне. { $target }[orange] вигнаний на [scarlet]{ $minutes }[] { $minutes ->
    [one] хвилину
    [few] хвилини
    [many] хвилин
    *[other] хвилини
    }.

# ==============================================================================
# Maps & RTV
# ==============================================================================
commands-map-description = Статистика конкретної мапи та швидкі дії.
commands-maps-description = Список усіх мап на цьому сервері.
commands-maps-text-description = Список усіх мап на цьому сервері.
commands-artv-description = Примусово змінити мапу.
commands-artv-map-skipped = { $nickname }[accent] пропустив мапу. Наступна мапа: { $name }.
commands-artv-event-skipped = { $nickname }[accent] пропустив подію. Наступна подія: { $name }
commands-rtv-description = Голосування за зміну мапи (Rock the vote).
commands-vnw-description = Голосування за достроковий запуск наступної хвилі.
commands-avnw-description = Примусово достроково запустити наступну хвилю.
commands-like-description = Проголосувати за мапу (підвищує репутацію).
commands-dislike-description = Проголосувати проти мапи.
map-vote-title = [orange]{ -xcore } — [scarlet]ГРУ ЗАКІНЧЕНО!
map-vote-content =
    { "" }
    Наступна мапа: [accent]{ $mapName }[] від [accent]{ $author }[white].
    Нова гра почнеться через [accent]{ $seconds }[white] { $seconds ->
    [one] секунду
    [few] секунди
    [many] секунд
    *[other] секунди
    }.
    { "" }
    [cyan]Чи сподобалась ця мапа?
map-vote-like = [green]👍 Подобається
map-vote-dislike = [red]👎 Не подобається
map-vote-like-selected = [gray]Вам вже подобається
map-vote-dislike-selected = [gray]Вам вже не подобається
map-maps = Мапи
map-maps-back = До списку мап
current-map = Поточна мапа
next-map = Наступна мапа

# Map UI Modernized
map-ui-search-hint = Пошук мапи або автора...
map-ui-total = [lightgray]Усього мап: [white]{ $count }[]
map-ui-about-title = Про мапу
map-ui-rtv-title = Зміна мапи
map-ui-no-maps-found = [lightgray]Мапи за вашим запитом не знайдено.[]
map-ui-by = від [lightgray]{ $author }[]
map-ui-mode = Режим: [white]{ $mode }[]
map-ui-loading = [gray]Завантаження...[]
map-ui-no-preview = [gray]Немає прев'ю[]
map-ui-dimensions = [gray]Розміри: [white]{ $width } x { $height }[]
map-ui-total-plays = [gray]Усього зіграно: [white]{ $played } [lightgray]({ $playedYear } за рік)[]
map-ui-last-played = [gray]Остання гра: [white]{ $lastPlayed }[]
map-ui-description = [gray]Опис: [lightgray]{ $description }[]
map-ui-no-description = [gray]Опис: [lightgray]Опис відсутній.[]

map-ui-col-duration = Тривалість
map-ui-duration-min = [gray]Мін: [white]{ $value }[]
map-ui-duration-avg = [gray]Сер: [white]{ $value }[]
map-ui-duration-max = [gray]Макс: [white]{ $value }[]

map-ui-col-popularity = Популярність
map-ui-popularity-score = [gray]Рейтинг: [white]{ $value }[]
map-ui-popularity-pop = [gray]Популярність: [white]{ $value }[]
map-ui-popularity-interest = [gray]Інтерес: [white]{ $value }[]

map-ui-col-community = Спільнота
map-ui-community-approval = [gray]Схвалення: [green]{ $rate }%[]

map-ui-btn-like = Подобається ({ $count })
map-ui-btn-dislike = Не подобається ({ $count })

map-ui-rtv-active-status = [accent]● Триває голосування: [white]{ $votes }/{ $required }[] [gray](залишилось [white]{ $seconds } с[gray])[]
map-ui-rtv-vote-yes = Голосувати за мапу
map-ui-rtv-start = Голосувати за цю мапу
map-ui-admin-rtv = Змінити мапу одразу
map-ui-admin-rtv-confirm = Натисніть ще раз

gamemode-survival = Виживання
gamemode-attack = Атака
gamemode-pvp = ГпГ (PvP)
gamemode-sandbox = Пісочниця
gamemode-editor = Редактор
rtv-vote =
    { $nickname }[lightgray] проголосував за зміну поточної мапи на [orange]{ $mapName }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишіть [orange]y[] або [orange]n[], щоб проголосувати.
rtv-left = { $nickname }[lightgray] вийшов. Його голос за зміну мапи скасовано. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
rtv-fail = [lightgray]Голосування не пройшло. Недостатньо голосів для зміни мапи на [orange]{ $mapName }[].
rtv-success = [orange]Голосування пройшло. Мапа [accent]{ $mapName }[] буде завантажена через [accent]{ $mapLoadDelay }[] { $mapLoadDelay ->
[one] секунду
[few] секунди
[many] секунд
*[other] секунди
}…
rtv-cancelled = [lightgray]Голосування за зміну мапи на [orange]{ $mapName }[lightgray] було скасовано адміністратором { $admin }.
vnw-vote =
    { $nickname }[lightgray] проголосував за достроковий запуск хвилі [orange]{ $wave }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишіть [orange]y[] або [orange]n[], щоб проголосувати.
vnw-left = { $nickname }[lightgray] вийшов. Його голос за достроковий запуск хвилі [orange]{ $wave }[lightgray] скасовано. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vnw-fail = [lightgray]Голосування не пройшло. Недостатньо голосів для дострокового запуску хвилі [orange]{ $wave }[].
vnw-success = [orange]Голосування пройшло. Хвиля [accent]{ $wave }[] запускається просто зараз.
vnw-cancelled = [lightgray]Голосування за достроковий запуск хвилі [orange]{ $wave }[lightgray] було скасовано адміністратором { $admin }.
vnw-obsolete = [lightgray]Хвиля [orange]{ $wave }[lightgray] вже почалась, тому результат голосування більше не потрібний.

# ==============================================================================
# Statistics & Ranks & Players
# ==============================================================================
commands-player-description = Переглянути статистику гравця.
commands-settings-description = Відкрити налаштування гравця.
player-menu-player = Гравець

# Modern Player Stats UI
player-stats-title = [orange]{ -xcore } — Профіль гравця
player-stats-tab-overview = Огляд
player-stats-tab-stats = Статистика
player-stats-tab-players = У мережі ({ $count })

player-stats-status-online = [lime]● У мережі[]
player-stats-status-offline = [gray]○ Не у мережі[]
player-stats-no-bio = [gray]Опис відсутній.[]
player-stats-loading = [lightgray]Завантаження статистики...[]
player-stats-no-stats = [gray]Немає записів матчів[]
player-stats-filter-all = Фільтр: Всі
player-stats-filter-admins = Фільтр: Тільки адміни
player-stats-filter-non-admins = Фільтр: Звичайні
player-stats-max-rank = [gold]★ МАКСИМАЛЬНИЙ РАНГ ★[]
player-stats-max-league = [gold]★ МАКСИМАЛЬНА ЛІГА ★[]
player-stats-hexed-wins-left = [lightgray]{ $wins } перемог до [white]{ $rank }[]
player-stats-league-elo-left = [lightgray]{ $elo } ELO до [white]{ $league }[]
player-stats-ratio-legend = [lightgray]Співвідношення блоків[]

player-stats-account-created = [gray]Реєстрація:[]
player-stats-play-time = [gray]Час у грі:[]
player-stats-legacy-pvp-rating = [gray]Минулий PvP:[]
player-stats-hexed-rank = [gray]Колишній Hexed:[]
player-stats-hexed-leaderboard = [gray]Топ Hexed:[]

player-stats-all-modes-hint = [gray]Усі режими разом; за режимами — на вкладці «Статистика»[]

player-stats-blocks-built = [gray]Побудовано:[]
player-stats-row-destroyed = Знищено
player-stats-row-units-produced = Юнітів створено
player-stats-row-units-lost = Юнітів втрачено

player-stats-victories-value = [gray]Перемоги:[] [lime]{ $wins }[] [gray]з[] [white]{ $games }[]  [darkgray]|[]  [sky]{ $winRate }%[] [gray]вінрейт[]
player-stats-hexed-points = [gray]({ $points } очк.)[]

player-stats-btn-settings = Налаштування
player-stats-btn-matches = Матчі
player-stats-btn-audit = Аудит
player-menu-players = У мережі гравці
player-menu-players-title = [orange]{ -xcore } — Гравці у мережі
player-menu-players-empty = Гравців у мережі не знайдено
player-menu-settings-title = [orange]{ -xcore } — Налаштування гравця
player-menu-settings-chat = Налаштування чату

# Modern Player Settings Form
player-settings-tab-profile = Профіль
player-settings-tab-chat = Чат
player-settings-tab-badges = Значки
player-settings-chat-preview = Прев'ю в чаті
player-settings-chat-preview-sample = Приклад
player-settings-chat-preview-message = Всім привіт!
player-settings-symbol-color-mode = Колір відзнаки
player-settings-badges-my = Мої значки
player-settings-badges-all = Всі значки
player-settings-badge-equip = Одягти
player-settings-badge-unequip = Зняти
player-settings-badge-preview = Прев'ю
player-settings-badge-previewing = У прев'ю
player-settings-translator-lang = Перекладач чату
player-settings-translator-off = Вимк
player-settings-badges-empty = У вас поки немає відкритих значків.
player-settings-manage-badges = До значків
player-settings-global-chat = Global чат
player-settings-discord-relay = Discord relay
player-settings-leaderboard = Показувати таблицю лідерів
player-settings-language = Мова
player-settings-saved = [lime]Налаштування збережено![]
player-settings-reset-feedback = [lightgray]Ім'я скинуто.[]
player-settings-tab-language = Мова
player-settings-identity = Ім'я та опис
player-settings-interface = Екран
player-settings-leaderboard-hint = Список найкращих гравців поверх гри. Працює на Mini-PvP.
player-settings-global-chat-hint = Повідомлення гравців з інших серверів XCore.
player-settings-discord-relay-hint = Повідомлення з Discord-каналу сервера в ігровому чаті.
player-settings-translator-hint = Повідомлення інших гравців перекладаються обраною мовою.
player-settings-language-hint = Мова меню та повідомлень сервера. Auto бере мову вашої гри.
player-menu-settings-customNickname = Редагувати ім'я
player-menu-settings-customNickname-message = [lightgray]Залиште пустим для скидання
player-menu-settings-customNickname-reset = [scarlet]Скинути ім'я
player-menu-settings-description = Редагувати опис
audit-menu-actions-open = Дії
audit-menu-tab-sanctions = Отримані санкції
audit-menu-tab-actions = Дії адміністратора
audit-menu-filter-all = Всі
audit-menu-filter-bans = Блокування
audit-menu-filter-mutes = Вимкнення чату
audit-menu-filter-warns = Попередження
audit-menu-filter-other = Інше
audit-menu-btn-back = Назад до історії
audit-menu-btn-copy-id = Копіювати ID
audit-menu-copy-id-success = ID запису надіслано в чат
audit-menu-field-id = ID запису
audit-menu-page = Стор. { $page }
audit-menu-details-unavailable = Запис недоступний.
audit-menu-field-target = Гравець
audit-menu-field-actor = Хто виконав
audit-menu-field-server = Сервер
audit-menu-field-reason = Причина
audit-menu-section-time = Час
audit-menu-field-occurred = Коли
audit-menu-field-duration = Тривалість
audit-menu-field-expires = Спливає
audit-menu-status-active = АКТИВНО
audit-menu-status-expired = ЗАКІНЧИЛОСЯ
audit-menu-status-permanent = НАЗАВЖДИ
audit-menu-history-empty = Для цього гравця ще немає записів аудиту.
audit-menu-history-hint = Виберіть запис нижче, щоб переглянути деталі.
audit-menu-actions-empty = Для цього гравця ще немає дій аудиту.
audit-menu-actions-hint = Виберіть запис нижче, щоб переглянути, що робив цей гравець.
audit-menu-unknown-actor = Невідомо
audit-menu-unknown-target = Невідомо
audit-menu-reason-unspecified = Не вказано
audit-menu-duration-permanent = Постійно
audit-menu-action-ban = Блокувати
audit-menu-action-unban = Розблокувати
audit-menu-action-mute = Вимкнути чат (мут)
audit-menu-action-unmute = Увімкнути чат (розмут)
audit-menu-action-warn = Попередження
audit-menu-action-kick = Вигнати
audit-menu-action-note = Нотатка
audit-menu-action-quarantine = Карантин
audit-menu-action-unquarantine = Зняття карантину
player-menu-time-days = { $value }д
player-menu-time-hours = { $value }г
player-menu-time-minutes = { $value }хв

badge-menu-symbol-color-default = Стандартний колір відзнаки
badge-menu-symbol-color-player-color = Символ у кольорі гравця
badge-menu-symbol-color-player-color-full = Уся відзнака в кольорі гравця
badge-state-system = Системна
badge-state-system-active = Системна активна
badge-state-active = Активна
badge-state-unlocked = Відкрита
badge-state-locked = Закрита
badge-set-success = [accent]Активну відзнаку встановлено: [green]{ $badge }[].
badge-clear-success = [accent]Активну відзнаку прибрано.
error-badge-not-found = [scarlet]⚠ Відзнаку [accent]{ $badge }[scarlet] не знайдено.
error-badge-not-unlocked = [scarlet]⚠ Відзнаку [accent]{ $badge }[scarlet] не відкрито.
error-badge-not-selectable = [scarlet]⚠ Відзнаку [accent]{ $badge }[scarlet] не можна вибрати вручну.
badge-admin-name = Адміністратор
badge-admin-description = Автоматична відзнака для адміністраторів.
badge-developer-name = Розробник
badge-developer-description = Надається розробникам XCore.
badge-translator-name = Перекладач
badge-translator-description = Надається тим, хто допомагає з перекладом XCore.
badge-map-maker-name = Творець мап
badge-map-maker-description = Надається авторам мап, що використовуються на сервері.
badge-contributor-name = Контриб'ютор
badge-contributor-description = Надається за внесок у XCore або спільноту.
badge-bug-finder-name = Шукач багів
badge-bug-finder-description = Надається за регулярні якісні баг-репорти.
badge-event-winner-name = Переможець події
badge-event-winner-description = Надається переможцям особливих серверних подій.
badge-veteran-name = Ветеран
badge-veteran-description = Надається шанованим досвідченим гравцям.
badge-season-champion-name = Чемпіон сезону
badge-season-champion-description = Надається за місце на подіумі рейтингового сезону.

commands-lb-description = Увімкнути/вимкнути таблицю лідерів.
commands-lb-success =
    { $leaderboardEnabled ->
    [true] [accent]Таблиця лідерів [green]увімкнена.
    *[other] [accent]Таблиця лідерів [scarlet]вимкнена.
    }
leaderboard = [blue]Таблиця лідерів
commands-observer-description = Перейти в режим спостерігача. Це знищить вашу поточну одиницю та переведе вас до команди спостерігачів.
commands-rank-description = Показати ваш ранг або ранг іншого гравця.
commands-ranks-description = Показує інформацію про систему рангів.
commands-top-description = Топ гравців.
commands-season-description = Рейтинговий сезон: скільки лишилось, ваше місце та переможці минулого
commands-matches-description = Ваші рейтингові матчі: підсумки, зміни рейтингу та з ким ви грали.
commands-pvp-description = Гайд з MiniPvP: раунд, правила сервера і як рахується рейтинг.
top-menu-title = [orange]{ -xcore } — Топ гравців: [accent]{ $category }
top-menu-empty =
    [accent]Категорія: [green]{ $category }[]
    [gray]Гравців поки немає.
top-menu-category-mini-pvp = MiniPvP
top-menu-category-playtime = Час гри
top-menu-category-hexed = Hexed
top-menu-entry-playtime = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [green]{ $value }[]
top-menu-entry-hexed = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [violet]{ $rankName }[] [gold]•[] [cyan]{ $value }[]
top-menu-total-count = { $count } гравців
top-menu-on-this-page = на цій сторінці
top-menu-unranked = Ви ще не кваліфіковані в цій категорії
top-menu-self-rank-line = Ваша позиція: { $rank }
top-menu-score-points = { $points } очк.

# ==============================================================================
# Game Modes (Hexed, PvP, Surrender, AI)
# ==============================================================================
commands-surrender-description = Здатися в Hexed. Це знищить вашу поточну команду, прибере вашу одиницю та переведе вас до команди спостерігачів.
commands-observer-success = [green]Тепер ви спостерігаєте за грою
commands-observer-exit-success = [green]Ви більше не спостерігаєте за грою
commands-ai-description = Керування ШІ (AI).
hexed-ranks-newbie = Новачок
hexed-ranks-regular = Звичайний
hexed-ranks-advanced = Досвідчений
hexed-ranks-veteran = Ветеран
hexed-ranks-davastator = Руйнівник
hexed-ranks-the_legend = Легенда
rating_league_scrap = Брухт
rating_league_copper = Мідь
rating_league_lead = Свинець
rating_league_graphite = Графіт
rating_league_silicon = Кремній
rating_league_titanium = Титан
rating_league_thorium = Торій
rating_league_plastanium = Пластаній
rating_league_phase_fabric = Фазова тканина
rating_league_surge_alloy = Кінетичний сплав
pvp-match-settlement-win = [accent]■ Підсумки матчу: [green]Перемога![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [green](+{ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-loss = [accent]■ Підсумки матчу: [scarlet]Поразка![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [scarlet]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-draw = [accent]■ Підсумки матчу: [yellow]Нічия![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [yellow]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-exempt = [accent]■ Підсумки матчу: [lightgray]Рейтинг не змінено (недостатньо активного часу у матчі).[]
pvp-match-settlement-details = [lightgray]Докладніше про матч: [white]/matches[][]
season-ending-soon = [accent]■ [white]{ $ladder }[]: сезон { $number } завершиться через [stat]{ $remaining }[]. Встигніть зіграти останні матчі!
season-started = [accent]■ [white]{ $ladder }[]: сезон { $previous } завершено. Розпочався сезон { $number }!
season-reset-soft = [lightgray]Рейтинги підтягнуто до стартового значення, лічильники матчів обнулено.[]
season-reset-hard = [lightgray]Усі починають заново зі стартового рейтингу.[]
season-reset-none = [lightgray]Рейтинги збережено; лічильники матчів обнулено.[]
season-title = Сезон { $number }
top-menu-scope-current = { $season } [lightgray]· до кінця { $remaining }[]
top-menu-scope-past = { $season } [gray]· { $from } – { $to }[]
ladder-profile-standing = { $leagueIcon } [white]{ $league }[] [accent]{ $rating } ELO[]
ladder-profile-headline = [accent]{ $icon }[] [lightgray]{ $ladder }:[] { $standing }
ladder-profile-unplaced = [gray]у цьому сезоні рейтингових матчів немає[]
ladder-profile-matches = [lightgray]Матчі:[] [white]{ $matches }[]
ladder-profile-wins = [lightgray]Перемоги:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-firsts = [lightgray]1-і місця:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-top3 = [lightgray]Топ-3:[] [white]{ $top3 }[] [gray]({ $rate }%)[]
ladder-profile-rank = [lightgray]Місце:[] [accent]#{ $rank }[]
ladder-profile-peak = [lightgray]Пік:[] [white]{ $rating }[]
ladder-profile-season = [lightgray]{ $season } · до кінця [white]{ $remaining }[][]
ladder-profile-season-closing = [lightgray]{ $season } · підбиваються підсумки[]
ladder-profile-history = [gray]{ $season } — { $rank }, { $league }, { $rating } ELO[]
season-menu-title = Рейтингові сезони
season-menu-card-title = { $ladder } — { $season }
season-menu-ends = [lightgray]До кінця [white]{ $remaining }[] ({ $date })[]
season-menu-closing = [lightgray]Сезон завершено, підбиваються підсумки.[]
season-menu-participants = [lightgray]Гравців у сезоні: [white]{ $count }[][]
season-menu-you = [lightgray]Ви:[] { $standing }
season-menu-previous = [lightgray]{ $season } — переможці:[]
season-menu-podium-entry = [gold]{ $place }.[] [white]{ $name }[] [gray]—[] { $league } [accent]{ $rating }[]
season-menu-open-top = Таблиця лідерів
season-menu-prizes = [lightgray]Призи цього сезону:[]
season-menu-prize-entry = [gold]{ $places }.[] [white]{ $prize }[]
season-menu-podium-prizes = [gray] · [gold]{ $prizes }[]
prize-grant-line = [lightgray]{ $season } · приз:[] [gold]{ $prize }[] [gray]({ $status })[]
prize-status-pending = чекає на видачу
prize-status-granted = отримано
prize-status-delivered = видано
prize-status-failed = адміністратор розбереться
season-menu-empty = Рейтингових сезонів поки немає.
pvp-hud-status = [accent]MiniPvP[] | [stat]Живі:[] { $teams } | [gray]{ $time }[]
pvp-you-spectator = [scarlet]Ви програли. Будь ласка, зачекайте наступної гри.
pvp-upset = [accent]Сенсація![] { $team } перемогли, хоча за рейтингом їхній шанс був лише [accent]{ $chance }%[].

# MiniPvP guide (/pvp info)
pvp-guide-title = Як тут грати
pvp-guide-subtitle = Звичайний PvP Mindustry: команди будують бази й знищують ядра одна одної. Тут зібрано, чим цей сервер відрізняється і як рахується рейтинг.
pvp-guide-hint = Відкрити знову: [accent]/pvp info[]
pvp-guide-join-hint = [lightgray]Правила MiniPvP і рейтинг:[] [accent]/pvp info[]
pvp-guide-menu-button = Як грати в MiniPvP
pvp-guide-tab-round = Раунд
pvp-guide-tab-rules = Правила
pvp-guide-tab-rating = Рейтинг
pvp-guide-stat-minutes = хвилин триває раунд
pvp-guide-stat-teams = команд у грі
pvp-guide-stat-players = гравців у командах
pvp-guide-stat-zone = тайлів навколо ядра
pvp-guide-stat-unitcap = ліміт юнітів
pvp-guide-stat-banned = блоків під забороною
pvp-guide-stat-start = рейтинг на старті
pvp-guide-stat-top = найкращі гравці
pvp-guide-stat-matches = історія матчів

pvp-guide-now-title = Зараз
pvp-guide-now-map = Мапа: [accent]{ $map }[]
pvp-guide-now-players = { $count } { $count ->
[one] гравець
[few] гравці
[many] гравців
*[other] гравця
}
pvp-guide-win-title = Як перемогти
pvp-guide-win-text = Знищ усі ядра суперників. Перемагає остання команда, в якої лишилися ядра й гравці. Команда, в якій нікого не лишилося, вибуває.
pvp-guide-out-title = Вибув: дивишся до кінця
pvp-guide-out-text =
    Твоя команда втратила останнє ядро: ти спостерігаєш до наступного раунду.
    Вийшов посеред раунду й повернувся: потрапиш до тієї ж команди.
pvp-guide-teams-title = Чесні команди
pvp-guide-teams-text = На початку карти гравці діляться за рейтингом, щоб усі команди мали приблизно рівні шанси. Хто зайшов пізніше, потрапляє до меншої команди або до тієї, яку він вирівняє.
pvp-guide-commands-title = Команди
pvp-guide-cmd-info = це вікно
pvp-guide-cmd-top = таблиця лідерів
pvp-guide-cmd-season = сезон і призи
pvp-guide-cmd-matches = твої матчі та рейтинг за них
pvp-guide-cmd-rtv = голосувати за зміну мапи
pvp-guide-cmd-observer = дивитися збоку

pvp-guide-zone-title = Не будуй біля чужого ядра
pvp-guide-zone-text = Ближче ніж [accent]{ $tiles }[] тайлів до ворожого ядра будувати не можна. Щоб просунутися, спершу знищ це ядро.
pvp-guide-zone-polygon-title = Земля поділена між ядрами
pvp-guide-zone-polygon-text = Будувати можна лише там, де найближче ядро твоє. Щоб зайняти чужу землю, знищ ядро, до якого вона належить.
pvp-guide-unitcap-title = Ліміт юнітів
pvp-guide-unitcap-text = Команда починає з лімітом [accent]{ $cap }[], і кожне ядро підіймає його.
pvp-guide-unitcap-fixed-title = Ліміт юнітів
pvp-guide-unitcap-fixed-text = У команди не більше [accent]{ $cap }[] юнітів, скільки б ядер у неї не було.
pvp-guide-multipliers-title = Інший баланс
pvp-guide-multipliers-text = На цій мапі ці числа відрізняються від звичайних:
pvp-guide-rule-unit-damage = Шкода юнітів
pvp-guide-rule-unit-health = Міцність юнітів
pvp-guide-rule-unit-cost = Ціна юнітів
pvp-guide-rule-unit-build-speed = Швидкість виробництва юнітів
pvp-guide-rule-block-damage = Шкода будівель
pvp-guide-rule-block-health = Міцність будівель
pvp-guide-rule-build-cost = Ціна будівель
pvp-guide-rule-build-speed = Швидкість будівництва
pvp-guide-banned-blocks-title = Заборонені будівлі
pvp-guide-banned-units-title = Заборонені юніти
pvp-guide-other-title = Ще
pvp-guide-other-fog = Туман війни: видно лише те, що бачать твої будівлі та юніти.
pvp-guide-other-capture = Знищене ядро переходить до того, хто його знищив.
pvp-guide-other-reactors = Реактори не вибухають.
pvp-guide-vanilla-title = Звичайні правила
pvp-guide-vanilla-text = На цій мапі правила як у звичайному PvP Mindustry.

pvp-guide-elo-title = Рейтинг ELO
pvp-guide-elo-text = Усі починають з [accent]{ $start }[]. Перемога підіймає рейтинг, поразка знижує. Наскільки, залежить від рейтингу твоєї команди та суперників: перемога над сильними дає більше.
pvp-guide-leave-title = Вихід не рятує від поразки
pvp-guide-leave-text = Якщо твоя команда програла, ти втрачаєш рейтинг повністю, навіть якщо вийшов або пішов у спостерігачі раніше. Без втрат, лише якщо ти пробув у грі менше ніж [accent]{ $seconds }[] с.
pvp-guide-unrated-title = Коли рейтинг не змінюється
pvp-guide-unrated-text =
    Раунд коротший за [accent]{ $seconds }[] с або в ньому менше ніж [accent]{ $players }[] гравців з рейтингом: раунд не зараховується.
    Переможцю треба відіграти хоча б [accent]{ $winner }%[] раунду, інакше рейтинг не зростає.
    Зайшов пізно до команди, що програла, і відіграв менше ніж [accent]{ $late }%[] раунду: рейтинг не падає.
pvp-guide-seasons-title = Ліги та сезони
pvp-guide-seasons-text = Рейтинг визначає лігу. Рейтинг іде за сезонами: наприкінці сезону найкращі отримують призи. Підсумки кожного матчу: [accent]/matches[].

# ==============================================================================
# Events & Notifications
# ==============================================================================
player-joined-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]приєднався.
player-joined-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]приєднався.
player-joined-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]приєднався.
player-joined-none = { $nickname } [accent]приєднався.

player-left-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]вийшов.
player-left-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]вийшов.
player-left-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]вийшов.
player-left-none = { $nickname } [accent]вийшов.

player-settings-identity-mode = [accent]Показ ідентифікатора у сповіщеннях:[]
player-settings-identity-mode-pid = Тільки номер (#12)
player-settings-identity-mode-username = Тільки ім'я (@Steve)
player-settings-identity-mode-both = Ім'я та номер (@Steve #12)
player-settings-identity-mode-none = Приховати все

notification-votekick-playtime =
    [accent]Вітаємо! Ви відіграли [lightgray]{ $votekickPlayTime }[] { $votekickPlayTime ->
    [one] хвилину
    [few] хвилини
    [many] хвилин
    *[other] хвилини
    } і тепер можете почати голосування за вигнання.
notification-global-chat-playtime =
    [accent]Вітаємо! Ви відіграли [lightgray]{ $globalChatPlayTime }[] { $globalChatPlayTime ->
    [one] хвилину
    [few] хвилини
    [many] хвилин
    *[other] хвилини
    } і тепер можете писати в глобальний чат.
    [lightgray]Напишіть [accent]/g [gray]<повідомлення…>[lightgray], щоб надіслати повідомлення.
notification-admin-kick = { $admin }[accent] вигнав(ла) { $target }[].
notification-admin-wave-skip = { $admin }[accent] пропустив(ла) хвилю.
new-year-greeting = [gold]★[] [white]З Новим 2027 роком![]
new-year-midnight = [gold]★[] [white]У [accent]{ $zone }[] щойно настав 2027 рік. З Новим роком![]
server-restart-countdown =
    Перезавантаження через { $seconds ->
    [one] { $seconds } секунду
    [few] { $seconds } секунди
    [many] { $seconds } секунд
    *[other] { $seconds } секунди
    }
like-map-success = [green]Ви вподобали цю мапу!
like-map-changed = [green]Ви змінили свою думку на Вподобайку!
dislike-map-success = [orange]Ви поставили "Не подобається" цій мапі.
dislike-map-changed = [orange]Ви змінили свою думку на "Не подобається".
like-event-success = [green]Ви вподобали цю подію!
like-event-changed = [green]Ви змінили свою думку на Вподобайку!
dislike-event-success = [orange]Ви поставили "Не подобається" цій події.
dislike-event-changed = [orange]Ви змінили свою думку на "Не подобається".

# ==============================================================================
# Events (Server)
# ==============================================================================
commands-event-description = Меню керування подіями.
commands-events-description = Список усіх подій на серверах.
event-events = Події
event-menu-main = Головних подій
event-menu-event = Подія
event-menu-create-start-default = { $playerName } Подія
event-menu-create-start-map = Створити подію для цієї карти
event-ui-title = Події
event-ui-server-time = Час сервера: { $zone }
event-ui-tab-upcoming = Скоро
event-ui-tab-major = Великі
event-ui-tab-past = Минулі
event-ui-tab-mine = Мої
event-ui-now-running = Триває зараз
event-ui-now-vote = Голосування
event-ui-empty-upcoming = Подій поки не заплановано. Створіть першу!
event-ui-empty-major = Великих подій поки не заплановано.
event-ui-empty-past = Ще жодна подія не завершилася.
event-ui-empty-mine = Ви поки не створили жодної події.
event-ui-create = Створити подію
event-ui-load-failed = Не вдалося завантажити події. Спробуйте ще раз.
event-ui-state-active = Триває зараз
event-ui-state-active-until = Триває до { $time }
event-ui-state-finished = Завершено
event-ui-state-finished-at = Завершено { $date }
event-ui-state-unscheduled = Без дати
event-ui-major = Велика
event-ui-major-hint = Позначена зіркою і зібрана на окремій вкладці
event-ui-temporary = Тимчасова
event-ui-temporary-hint = Закінчиться сама в час кінця
event-ui-about = Про подію
event-ui-no-description = Опису немає.
event-ui-author = Автор: { $author }
event-ui-created = Створено: { $date }
event-ui-map-schedule = Мапа і розклад
event-ui-map-none = Мапу не вказано
event-ui-map-pick = Оберіть мапу
event-ui-planned-start = Початок: { $time }
event-ui-planned-end = Кінець: { $time }
event-ui-started = Почалася: { $time }
event-ui-ended = Завершилася: { $time }
event-ui-not-set = не задано
event-ui-open-map = Відкрити мапу
event-ui-rating = Оцінка
event-ui-launch = Запуск
event-ui-launch-hint = Подію запускають самі гравці — голосуванням. Вона почнеться з наступною зміною мапи.
event-ui-launch-again = Ця подія вже проводилася. Її можна запустити знову.
event-ui-launch-active = Подія триває просто зараз.
event-ui-launch-voting = Триває голосування: { $votes } із { $required }. Напишіть y або n у чат.
event-ui-launch-busy = Зараз триває інше голосування. Дочекайтеся його кінця.
event-ui-vote = Почати голосування
event-ui-vote-busy = Голосування вже триває.
event-ui-vote-stopped = Голосування зупинено.
event-ui-force = Запустити одразу
event-ui-force-confirm = Точно запустити?
event-ui-stop = Зупинити подію
event-ui-stop-confirm = Точно зупинити?
event-ui-stop-vote = Зупинити голосування
event-ui-stopped = Подію зупинено.
event-ui-to-list = До списку
event-ui-edit = Змінити
event-ui-editor-new = Нова подія
event-ui-editor-edit = Зміна події
event-ui-texts = Назва й опис
event-ui-name = Назва
event-ui-description = Опис
event-ui-description-hint = Про що ця подія
event-ui-map = Мапа
event-ui-schedule = Розклад і тип
event-ui-start = Початок
event-ui-end = Кінець
event-ui-save = Зберегти
event-ui-saved = Подію збережено.
event-ui-draft-restored = Ваша недописана подія на місці.
event-ui-maps-title = Вибір мапи
event-ui-to-editor = До редактора
event-ui-time-start = Початок події
event-ui-time-end = Кінець події
event-ui-time-unset = Не задано
event-ui-time-unset-hint = Задайте стрілками або кнопкою нижче
event-ui-time-hours = { $value } год
event-ui-time-minutes = { $value } хв
event-ui-time-now = Зараз
event-ui-time-in-hour = За годину
event-ui-time-today-evening = Сьогодні 20:00
event-ui-time-tomorrow-noon = Завтра 12:00
event-ui-time-plus-hour = +1 год
event-ui-time-plus-three-hours = +3 год
event-ui-time-plus-day = +1 день
event-ui-time-apply = Готово
event-ui-time-clear = Скинути
event-ui-error-no-map = Спочатку оберіть мапу.
event-ui-error-no-end = Тимчасовій події потрібен час кінця.
event-ui-error-end-before-start = Кінець має бути пізніше за початок.
event-ui-error-not-allowed = Вам не можна змінювати цю подію.
event-ui-error-gone = Цієї події більше немає.
event-ui-error-save-failed = Не вдалося зберегти подію. Спробуйте ще раз.
vote-event-vote =
    { $nickname }[lightgray] проголосував за зміну поточної події на [orange]{ $name }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишіть [orange]y[] або [orange]n[], щоб проголосувати.
vote-event-left = { $nickname }[lightgray] вийшов. Його голос за зміну події скасовано. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vote-event-fail = [lightgray]Голосування не пройшло. Недостатньо голосів для зміни події на [orange]{ $name }[].
vote-event-success = [orange]Голосування пройшло. Подія [accent]{ $name }[] буде завантажена при наступній зміни мапи.
vote-event-cancelled = [lightgray]Голосування за зміну події на [orange]{ $name }[lightgray] було скасовано адміністратором { $admin }.
event-end = Подія [green]{ $name }[] завершилася!

# ==============================================================================
# Errors
# ==============================================================================
error-access-denied = [scarlet]⚠ Доступ заборонено.
error-ip-changed = [scarlet]⚠ Ваша IP-адреса змінилася. Права адміністратора було відкликано.
error-player-not-found = [scarlet]⚠ Гравця не знайдено.
error-player-not-teammate = [scarlet]⚠ Цей гравець не у вашій команді.
error-player-admin = [scarlet]⚠ Не намагайтеся вигнати адміністратора. ⚠
error-already-voted = [scarlet]⚠ Ви вже проголосували. Заспокойтесь.
error-vote-linked = [scarlet]⚠ Пов'язаний з вами акаунт уже проголосував. Пов'язані акаунти мають один голос на всіх.
error-votekick-not-allowed = [scarlet]⚠ Цей акаунт не може голосувати за кік гравців. Якщо це помилка, напишіть адміністрації.
error-votekick-checking = [scarlet]⚠ Ваш акаунт ще перевіряється. Спробуйте за кілька секунд.
error-playtime-requirement =
    [scarlet]⚠ Вам потрібно відіграти мінімум { $time } { $time ->
    [one] хвилину
    [few] хвилини
    [many] хвилин
    *[other] хвилини
    } для використання цієї функції.
error-vote-yourself = [scarlet]⚠ Ви не можете голосувати у власному голосуванні.
error-vote-in-progress = [scarlet]⚠ Голосування вже триває.
error-no-voting = [scarlet]⚠ На даний момент голосування не проводиться.
error-wave-vote-unavailable = [scarlet]⚠ Достроковий запуск нової хвилі доступний лише в режимах із хвилями.
error-map-not-event = [scarlet]⚠ Мапа не входить у теперішню подію.
error-map-not-found = [scarlet]⚠ Мапу не знайдено! [accent]Використовуйте [cyan]/maps[], щоб побачити список доступних мап.
error-event-not-found = [scarlet]⚠ Подію не знайдено! [accent]Використовуйте [cyan]/events[], щоб побачити список доступних подій.
error-wrong-period-format = [scarlet]⚠ Неправильний формат періоду. Приклад: 1h 30m, 30 ({ hours })
error-wrong-ban-period = [scarlet]⚠ Неправильний термін блокування. Не більше { $days } днів, наприклад 1d, 12h, 30m, або perm — назавжди.
error-admin-password-too-short = [scarlet]⚠ Пароль адміністратора має бути не коротшим за 8 символів.
error-wrong-admin-password = [scarlet]⚠ Невірний пароль адміністратора.
error-internal = [scarlet]Внутрішня помилка сервера.
error-processing-request = [scarlet]Виникла помилка під час обробки запиту.
error-no-access = [scarlet]⚠ Немає доступу.
error-nickname-too-long = [scarlet]⚠ Ім'я користувача надто довге. Максимум { $max } видимих символів.
error-private-message-self = [scarlet]⚠ Не можна надсилати приватне повідомлення самому собі.
error-private-message-empty = [scarlet]⚠ Повідомлення не може бути порожнім.
error-private-message-too-long = [scarlet]⚠ Повідомлення надто довге. Максимум { $max } символів.
error-private-message-cooldown = [scarlet]⚠ Зачекайте { DURATION($seconds) } перед надсиланням наступного приватного повідомлення.
error-private-message-target-unavailable = [scarlet]⚠ Цей гравець зараз недоступний для приватних повідомлень.
error-private-message-no-reply-target = [scarlet]⚠ Немає кому відповісти в приватних повідомленнях.
error-private-message-not-found = [scarlet]⚠ Повідомлення не знайдено.
error-private-message-block-self = [scarlet]⚠ Не можна заблокувати самого себе.
error-private-message-block-limit = [scarlet]⚠ Досягнуто ліміту списку блокувань ({ $limit }).
ban-menu-duration-title = [orange]{ -xcore } — Тривалість блокування
ban-menu-duration-message = Введіть тривалість блокування для { $nickname }. Наприклад: 1d, 12h, 30m, perm
ban-menu-reason-title = [orange]{ -xcore } — Причина блокування
ban-menu-reason-message = Введіть причину блокування для { $nickname }. Залиште порожнім для причини за замовчуванням.
ban-menu-confirm-title = [orange]{ -xcore } — Підтвердження блокування
ban-menu-confirm-content =
    [white]Гравець: { $nickname }[]
    [white]Тривалість: [accent]{ $duration }[]
    [white]Причина: [accent]{ $reason }[]
ban-menu-confirm-action = [scarlet]Заблокувати гравця
error-invalid-syntax = [scarlet]⚠ Невірний синтаксис команди. Використання: [lightgray]/'{ $syntax }'.
error-argument-parse-generic = [scarlet]⚠ Помилка аргументу.
exception-unexpected = [scarlet]⚠ Внутрішня помилка під час виконання команди.
exception-invalid-argument = [scarlet]⚠ Невірний аргумент команди: '{ $cause }'.
exception-no-such-command = [scarlet]⚠ Невідома команда.
exception-no-permission = [scarlet]⚠ Доступ заборонено.
exception-invalid-sender = [scarlet]⚠ '{ $actual }' не може виконати цю команду. Потрібно: [lightgray]{ $expected }[].
exception-invalid-sender-list = [scarlet]⚠ '{ $actual }' не може виконати цю команду. Дозволені відправники: [lightgray]{ $expected }[].
exception-invalid-syntax = [scarlet]⚠ Невірний синтаксис команди. Використання: [lightgray]/'{ $syntax }'.
argument-parse-failure-boolean = [scarlet]⚠ Не вдалося розпізнати '{ $input }' як логічне значення (true/false).
argument-parse-failure-number = [scarlet]⚠ Число '{ $input }' поза допустимим діапазоном [{ $min }, { $max }].
argument-parse-failure-char = [scarlet]⚠ '{ $input }' не є допустимим символом.
argument-parse-failure-enum = [scarlet]⚠ '{ $input }' недопустима опція. Доступно: [lightgray]{ $acceptableValues }
argument-parse-failure-string = [scarlet]⚠ Невірний формат рядка: '{ $input }'.
argument-parse-failure-uuid = [scarlet]⚠ Невірний формат UUID: '{ $input }'.
argument-parse-failure-regex = [scarlet]⚠ Введення '{ $input }' не відповідає шаблону '{ $pattern }'.
argument-parse-failure-color = [scarlet]⚠ '{ $input }' не є допустимим кольором.
argument-parse-failure-duration = [scarlet]⚠ '{ $input }' не є допустимим форматом тривалості.
argument-parse-failure-aggregate-missing = [scarlet]⚠ Відсутній компонент '{ $component }'.
argument-parse-failure-aggregate-failure = [scarlet]⚠ Некоректний компонент '{ $component }': '{ $failure }'.
argument-parse-failure-either = [scarlet]⚠ Не вдалося визначити { $primary } або { $fallback } з '{ $input }'.
argument-parse-failure-flag-unknown = [scarlet]⚠ Невідомий прапорець: '{ $flag }'.
argument-parse-failure-flag-duplicate = [scarlet]⚠ Прапорець, що повторюється: '{ $flag }'.
argument-parse-failure-flag-duplicate-flag = [scarlet]⚠ Прапорець, що повторюється: '{ $flag }'.
argument-parse-failure-flag-no-flag-started = [scarlet]⚠ Прапорець не було розпочато. Незрозуміло, що робити з '{ $input }'.
argument-parse-failure-flag-missing-argument = [scarlet]⚠ Відсутній аргумент для прапорця: '{ $flag }'.
argument-parse-failure-flag-no-permission = [scarlet]⚠ У вас немає прав на використання прапорця '{ $flag }'.
argument-parse-failure-selector-syntax = [scarlet]⚠ Невірний селектор '{ $input }': [lightgray]{ $reason }
argument-parse-failure-selector-no-such-target = [scarlet]⚠ Під '{ $input }' нічого не підходить.
argument-parse-failure-selector-too-many-targets = [scarlet]⚠ Під '{ $input }' підходить кілька цілей, а команді потрібна одна.
argument-parse-failure-selector-denied = [scarlet]⚠ Селектори тут заборонені: [lightgray]{ $reason }
argument-parse-failure-selector-kind-not-allowed = [scarlet]⚠ Селектор '{ $kind }' тут заборонений.
argument-parse-failure-selector-sender-required = [scarlet]⚠ Селектор '{ $kind }' можна використовувати лише в грі.
argument-parse-failure-selector-limit-exceeded = [scarlet]⚠ Селектор знайшов { $count } цілей, ліміт — { $limit }.
argument-parse-failure-team = [scarlet]⚠ Команду '{ $input }' не знайдено.
argument-parse-failure-content = [scarlet]⚠ '{ $input }' не є допустимим { $type }.
argument-parse-failure-player-info = [scarlet]⚠ Немає запису про гравця '{ $input }'.
argument-parse-failure-player-info-ambiguous = [scarlet]⚠ '{ $input }' відповідає кільком записам гравців ({ $count }); вкажіть UUID.
argument-parse-failure-player-info-ip-denied = [scarlet]⚠ Шукати гравців за IP можна лише з консолі.
mindustry-sender-player-required = [scarlet]⚠ Цю команду можуть використовувати лише гравці.

# ==============================================================================
# Miscellaneous
# ==============================================================================
hours = годин
days = днів
success = [green]Успішно[]
empty = [accent]Порожньо[]
never = Ніколи
save = Зберегти
close = [scarlet]Закрити
previous = [accent]« Попередня
next = [accent]Наступна »
cancel = Скасувати
back = Назад
yes = Так
no = Ні
test = Тест
site = Сторінка проєкту
discord = Discord
github = GitHub
donatello = Donatello
weblate = Weblate
discord-red-vs-blue = RedVSBlue
auto = Авто
on = Увімкнено
off = Вимкнено
error-command-disabled = [scarlet]⚠ Команда [accent]/{ $command }[scarlet] вимкнена на цьому сервері.
error-feature-disabled = [scarlet]⚠ Цю функцію вимкнено на цьому сервері.
none = Немає
unknown = Невідомо
error-nickname-badge-glyph = [scarlet]⚠ Користувацький нік не може містити зарезервовані іконки відзнак.

# Серверний браузер (/servers)
player-servers-title = ІГРОВІ СЕРВЕРИ XCORE
player-servers-cat-all = Всі
player-servers-cat-attack = Наступ
player-servers-cat-pvp = ГпГ (PvP)
player-servers-cat-survival = Виживання
player-servers-cat-special = Спеціальний
player-servers-hint = Натисніть на сервер для підключення
player-servers-refresh = Оновити
player-servers-already-connected = [gold]● Ви вже підключені до цього сервера!
player-servers-transferring = [accent]Перемикання на сервер [white]{ $server }[]...
player-servers-full = [scarlet]Сервер { $server } заповнений! Зачекайте на звільнення слота.
player-servers-offline = [scarlet]Сервер { $server } зараз вимкнений.
player-servers-not-found = [scarlet]Сервер '{ $server }' не знайдено.
player-servers-empty-category = [lightgray]У цій категорії немає доступних серверів.[]
player-servers-online-summary = [green]● { $players } [gray]у грі[] [darkgray]|[] [sky]{ $servers } [gray]У мережі[]
player-servers-badge-current = [gold]● ВИ ТУТ[]
player-servers-offline-badge = [darkgray]● Не у мережі[]
player-servers-capacity-full = [scarlet]● { $players }/{ $max } МІСЦЬ НЕМАЄ[]
player-servers-capacity-normal = [green]● { $players }/{ $max } { $bar }
player-servers-card-current = [lightgray]Ви підключені до цього сервера[]
player-servers-card-wave = [darkgray]|[] [accent]Хвиля { $wave }[]
player-servers-card-empty = [sky]Будьте першим! Запустіть сесію[]
player-servers-card-map = [gray]Мапа:[] [white]{ $map }[]
player-servers-card-mode = [gray]Режим:[] [white]{ $mode }[]

announcement-hub =
    [gold]★ [accent]Сервери XCore [lightgray]» [white]Набридла ця гра?
    [lightgray]Відкрийте навігатор серверів командою [accent]/hub[lightgray]!
announcement-discord =
    [gold]★ [accent]Спільнота XCore [lightgray]» [white]Шукаєте спілкування та новини?
    [lightgray]Приєднуйтесь до нашого Discord: [accent]/discord[lightgray]!
announcement-help =
    [gold]★ [accent]Допомога XCore [lightgray]» [white]Потрібні всі доступні команди?
    [lightgray]Введіть [accent]/help[lightgray], щоб переглянути всі команди!
announcement-report =
    [gold]★ [accent]Скарги XCore [lightgray]» [white]Хтось гриферить або порушує правила?
    [lightgray]Поскаржтеся командою [accent]/report[lightgray] — адміністрація розбереться!

announcement-friends =
    [gold]★ [accent]Друзі XCore [lightgray]» [white]Зіграли з кимось гарну катку?
    [lightgray]Додайте його в [accent]/friends[lightgray]: буде видно, на якому він сервері, і можна зайти до нього в одне натискання.

error-only-players = [scarlet]⚠ Цю команду можуть використовувати лише гравці.

player-settings-username-editable = [gold]★ Ім'я користувача (Нагорода за подію):[]
player-settings-username-hint = Введіть унікальне ім'я (4-32 симв.)...
player-settings-username-locked = [gray]Ім'я користувача:[] [accent]@{ $username }[] [darkgray](Заблоковано)[]
player-settings-username-none = [gray]Ім'я користувача: [darkgray]Не встановлено (Виграйте у події)[]

error-username-empty = Ім'я користувача не може бути порожнім!
error-username-length = Довжина імені користувача має бути від 4 до 32 символів!
error-username-invalid-chars = Ім'я користувача може містити лише латинські літери, цифри та символ підкреслення!
error-username-taken = Це ім'я користувача вже зайнято іншим гравцем!

# ==============================================================================
# Permission nodes
# ==============================================================================
permission-mindustry-admin = Користуватися вбудованим меню адміністратора гри та пропускати хвилі
permission-xcore-moderation-mute = Видати вимкнення чату
permission-xcore-moderation-unmute = Знімати вимкнення чату
permission-xcore-moderation-warn = Видавати варни
permission-xcore-moderation-unwarn = Знімати варни
permission-xcore-moderation-kick = Виганяти гравців
permission-xcore-moderation-alts = Бачити пов'язані акаунти й дізнаватися про нові акаунти заблокованих
permission-xcore-moderation-ban = Блокувати гравців
permission-xcore-moderation-unban = Розблоковувати гравців
permission-xcore-moderation-audit-others = Переглядати історію модерації інших гравців
permission-xcore-moderation-votekick-immune = Не може бути вигнаний голосуванням
permission-xcore-admin-tp = Телепортувати гравців
permission-xcore-admin-broadcast = Надсилати оголошення всім
permission-xcore-admin-kill = Знищувати юнітів і гравців
permission-xcore-admin-heal = Лікувати юнітів і гравців
permission-xcore-admin-set-team = Змінювати команду гравця
permission-xcore-maps-force-rtv = Змінювати карту без голосування
permission-xcore-maps-force-vnw = Пропускати хвилю без голосування
permission-xcore-votes-cancel = Скасовувати поточне голосування
permission-xcore-events-create-major = Створювати великі події
permission-xcore-events-edit-others = Редагувати події інших гравців
permission-xcore-events-force-vote = Запускати подію без голосування
permission-xcore-events-stop = Зупиняти поточну подію
permission-xcore-players-settings-others = Змінювати налаштування інших гравців
permission-xcore-players-private-info = Бачити приватні дані гравців, наприклад їхні IP-адреси
permission-xcore-bypass-playtime = Обходити вимоги до ігрового часу для команд
permission-xcore-permissions-inspect = Бачити, хто має які дозволи
permission-xcore-permissions-manage = Змінювати ролі та дозволи

error-target-outranks = [scarlet]⚠ Не можна застосувати це до гравця, чия роль не нижча за вашу.
perm-me-header = [accent]Ваші ролі тут (вага [white]{ $weight }[accent]):
perm-me-none = [lightgray] - немає
perm-me-logged-in = [green]Ви увійшли як стафф.
perm-me-not-logged-in = [yellow]Ви не увійшли як стафф. Використайте [white]/login <пароль>[yellow].
perm-me-stale = [scarlet]Права стаффу призупинено: сервер не зміг їх оновити. Вони повернуться самі.

help-ui-search-hint = Пошук за командами, псевдонімами й описами
help-ui-search-empty = [lightgray]За вашим запитом команд не знайдено.[]

match-history-title = Історія матчів
match-history-rank = #{ $rank } у сезоні
match-history-form = Останні { $count }:
match-history-empty = Тут з'являться ваші рейтингові матчі.
match-history-since = Історія ведеться з { $date }.
match-history-load-failed = Не вдалося завантажити історію матчів. Спробуйте трохи пізніше.
match-history-back-to-list = До списку
match-history-your-result = Ваш результат
match-history-places = Місця
match-history-team-title = { $place } місце · { $team } · середній { $average }
match-history-time-now = щойно
match-history-time-minutes = { $count } хв тому
match-history-time-hours = { $count } год тому
match-history-time-yesterday = учора
match-history-outcome-win = [lime]Перемога[]
match-history-outcome-loss = [scarlet]Поразка[]
match-history-outcome-unrated = [lightgray]Без рейтингу[]
match-history-outcome-uncounted = [lightgray]Не зараховано[]
match-history-lineup = { $own } на { $other }
match-history-team-place = { $place } місце з { $teams } команд
match-history-place = #{ $place } з { $players }
match-history-counted = Зараховано: { $reason }
match-history-not-counted = Не зараховано: { $reason }
match-history-counted-share = Зараховано { $percent }% матчу
match-history-reason-winner = перемога
match-history-reason-defeated = поразка
match-history-reason-short-play = зіграв менше половини матчу
match-history-reason-late-join = зайшов наприкінці
match-history-reason-left-at-once = майже одразу вийшов
match-history-reason-match-unrated = матч без рейтингу
match-history-reason-unknown = причину не записано
match-history-skip-not-enough-players = замало гравців
match-history-skip-admin-stop = зупинено адміністратором
match-history-skip-technical-error = технічна помилка
match-history-skip-unknown = без рейтингу
match-history-finish-surrender = здачею
match-history-finish-timeout = за таймером
match-history-finish-admin-stop = зупинено адміністратором
match-history-finish-technical-error = технічна помилка

# Discord submission attribution; the declared creator is supplied by the uploader.
map-upload-file-author = Автор із файлу: { $author }
map-upload-creator = Вказаний автор: { $person }
map-upload-submitter = Додав через Discord: { $person }
map-upload-date = Завантажена: [lightgray]{ $date }[] (UTC)
map-upload-fixed-by = Виправив(-ла): { $person }
map-upload-review = Заявка №{ $case }, ревізія { $revision }

map-upload-current-creator = [accent]{ $map }[] — { $creator }
discord-link-menu-website = Відкрити сайт облікового запису
commands-discord-link-website = [accent]Підтвердьте прив’язку на сайті:[] { $url }
# ==============================================================================
# Admin commands (tp, heal, kill, alert, announcement)
# ==============================================================================
admin-cmd-tp-not-in-game = [scarlet]Щоб телепортуватися, потрібно бути в грі й керувати юнітом.
admin-cmd-tp-target-no-unit = [scarlet]У вибраного гравця немає юніта.
admin-cmd-tp-not-below = [scarlet]Не можна телепортуватися до гравця, чия роль не нижча за вашу.
admin-cmd-tp-done = [accent]Вас телепортовано до [white]{ $player }
admin-cmd-bring-not-in-game = [scarlet]Щоб перенести гравців до себе, потрібно бути в грі й керувати юнітом.
admin-cmd-bring-done = [accent]Перенесено до вас гравців: [green]{ $count }[accent].
admin-cmd-tp-destination-no-unit = [scarlet]У гравця-цілі немає юніта.
admin-cmd-tpto-done = [accent]Телепортовано гравців: [green]{ $count }[accent], до [white]{ $player }
admin-cmd-tp-invalid-coordinates = [scarlet]Невірні координати: { $x }, { $y }
admin-cmd-tppos-done = [accent]Телепортовано гравців: [green]{ $count }[accent], у точку ([white]{ $x }, { $y }[accent]).
admin-cmd-heal-no-unit = [scarlet]Щоб вилікуватися, потрібен юніт.
admin-cmd-heal-self-done = [accent]Ваш юніт повністю вилікувано.
admin-cmd-heal-done = [accent]Вилікувано юнітів: [green]{ $count }[accent].
admin-cmd-killunits-done = [accent]Знищено юнітів: [green]{ $count }[accent].
admin-cmd-kill-done = [accent]Убито гравців: [green]{ $count }[accent].
admin-cmd-suicide-no-unit = [scarlet]Щоб знищити свій юніт, він має у вас бути.
admin-cmd-suicide-done = [accent]Ваш юніт знищено.
admin-cmd-alert-message = [gold][Оповіщення][white] { $message }
admin-cmd-alert-done = [accent]Оповіщення надіслано гравцям: [green]{ $count }[accent].
admin-cmd-toast-done = [accent]Сповіщення надіслано гравцям: [green]{ $count }[accent].
admin-cmd-announcement-list = [accent]Активні оголошення ([gold]{ $count }[accent]): [white]{ $keys } [gray](use_custom_list={ $custom })
admin-cmd-announcement-sent = [accent]Оголошення [white]'{ $key }'[accent] надіслано гравцям: [green]{ $count }[accent].
admin-cmd-announcement-rotated = [accent]Надіслано оголошення з ротації: [white]'{ $key }'[accent].
admin-cmd-announcement-skipped = [scarlet]Оголошення пропущено (вимкнено, немає гравців або гра не йде).

# Materialized player statistics
player-stats-rebuilding = Статистика перераховується.
player-stats-participation = Виходи: { $left } · Серія перемог: { $streak }
player-stats-recent = Останні матчі
player-stats-outcome-win = Перемога
player-stats-outcome-loss = Поразка
player-stats-outcome-left = Вихід
player-stats-outcome-not_counted = Не зараховано
player-stats-tile-games = ігор
player-stats-tile-wins = перемог
player-stats-tile-left = виходів
player-stats-tile-time = у матчах
player-stats-win-hint = Перемога у виживанні — до останньої хвилі, у Hexed — лише 1-ше місце
player-stats-mode-pvp = PvP
player-stats-mode-survival = Виживання
player-stats-mode-hexed = Hexed
player-stats-mode-tower-defense = Tower Defense
player-stats-mode-rvsb = Red vs Blue
player-stats-mode-other = Івенти та інше
player-stats-building = Будівництво
player-stats-row-games = Ігор
player-stats-row-wins = Перемог
player-stats-row-left = Виходів
player-stats-row-best-streak = Найкраща серія
player-stats-row-time = У матчах
player-stats-row-completed = Дограно
player-stats-row-last-wave = До останньої хвилі
player-stats-row-waves = Хвилі: макс · сер
player-stats-row-firsts = 1-х місць
player-stats-row-best-place = Найкраще місце · топ-3
player-stats-row-built = Побудовано
player-stats-row-deconstructed = Розібрано
player-stats-today = сьогодні { $time }
player-stats-yesterday = учора { $time }

# Друзі
friend-request-sent = [accent]Заявку в друзі надіслано: [white]{ $target } [gray]#{ $pid }[][accent].
friend-accepted = [lime]Ви з [white]{ $target } [gray]#{ $pid }[][lime] тепер друзі.
friend-declined = [lightgray]Заявку від [white]{ $target } [gray]#{ $pid }[][lightgray] відхилено.
friend-cancelled = [lightgray]Заявку для [white]{ $target } [gray]#{ $pid }[][lightgray] скасовано.
friend-removed = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] більше не в друзях.
friend-already = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] вже у вас у друзях.
friend-already-requested = [lightgray]Ви вже надіслали заявку [white]{ $target } [gray]#{ $pid }[][lightgray].
friend-no-request = [lightgray]Між вами та [white]{ $target } [gray]#{ $pid }[][lightgray] немає заявки.
friend-not-friends = [scarlet][white]{ $target } [gray]#{ $pid }[][scarlet] не у вас у друзях.
friend-you-blocked = [scarlet]Ви заблокували [white]{ $target } [gray]#{ $pid }[][scarlet]. Спершу розблокуйте в [white]/inbox[scarlet].
friend-requests-closed = [scarlet][white]{ $target } [gray]#{ $pid }[][scarlet] не приймає заявки в друзі.
friend-their-limit = [scarlet]У [white]{ $target } [gray]#{ $pid }[][scarlet] забагато друзів.
friend-limit = [scarlet]У вас вже { $limit } друзів — це максимум.
friend-too-many-requests = [scarlet]У вас { $limit } заявок без відповіді. Спершу скасуйте частину.
friend-self = [scarlet]Не можна додати самого себе.
friend-offline = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] не в мережі.
friend-server-hidden = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] не показує, де грає.
friend-joining = [accent]Переходимо до [white]{ $target } [gray]#{ $pid }[][accent]...
friend-invite-sent = [accent]Запрошення надіслано: [white]{ $target } [gray]#{ $pid }[][accent].
friend-invite-here = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] вже на цьому сервері.
friend-invite-cooldown = [lightgray]Зачекайте { $seconds } с, перш ніж кликати знову.
friend-settings-saved = [lime]Збережено.
friend-notice-online = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] у мережі.
friend-notice-online-here = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] зайшов на цей сервер.
friend-notice-online-on = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] грає на [white]{ $server }[]. [lightgray]/join #{ $pid }[]
friend-notice-moved = [lightgray][white]{ $name } [gray]#{ $pid }[][lightgray] перейшов на [white]{ $server }[].
friend-notice-request = [accent][white]{ $name } [gray]#{ $pid }[][accent] хоче дружити. [white]/friend accept #{ $pid }[] або [white]/friends[]
friend-notice-accepted = [lime][white]{ $name } [gray]#{ $pid }[][lime] прийняв вашу заявку в друзі.
friend-notice-invite = [accent][white]{ $name } [gray]#{ $pid }[][accent] кличе вас на [white]{ $server }[]. [white]/join #{ $pid }[]
friend-notice-pending = [accent]Заявок у друзі: { $count }. [white]/friends[]
friends-menu-title = Друзі
friends-menu-online = { $online } у мережі з { $total }
friends-menu-tab-friends = Друзі
friends-menu-tab-add = Додати
friends-menu-tab-requests = Заявки
friends-menu-tab-settings = Приватність
friends-menu-empty = Друзів поки немає. Додати гравців можна на вкладці «Додати».
friends-menu-add-hint = Гравці на цьому сервері. Натисніть на гравця, щоб надіслати заявку. Якщо людина на іншому сервері: /friend add <нік>.
friends-menu-add-empty = Тут нікого додати. Якщо людина на іншому сервері: /friend add <нік>.
friends-menu-here = На цьому сервері
friends-menu-online-somewhere = У мережі
friends-menu-offline = Не в мережі
friends-menu-seen = Був(ла) { $when }
friends-menu-join = Зайти
friends-menu-invite = Покликати
friends-menu-remove = Видалити
friends-menu-remove-confirm = Натисніть ще раз
friends-menu-no-requests = Заявок немає.
friends-menu-incoming = Хочуть дружити
friends-menu-outgoing = Надіслані
friends-menu-accept = Прийняти
friends-menu-decline = Відхилити
friends-menu-cancel = Скасувати
friends-menu-sent = { $when }
friends-menu-refresh = Оновити
friends-menu-visibility = Що бачать друзі
friends-menu-visibility-server = Сервер
friends-menu-visibility-online = Лише «у мережі»
friends-menu-visibility-hidden = Нічого
friends-menu-visibility-server-hint = Друзі бачать, на якому ви сервері, і можуть зайти до вас.
friends-menu-visibility-online-hint = Друзі бачать, що ви в мережі, але не де.
friends-menu-visibility-hidden-hint = Для друзів ви не в мережі.
friends-menu-requests = Заявки в друзі
friends-menu-requests-on = Приймати
friends-menu-requests-off = Не приймати
friends-menu-notices = Сповіщення
friends-menu-notices-all = Усі
friends-menu-notices-invites = Заявки та запрошення
friends-menu-notices-off = Вимкнені
friends-time-now = щойно
friends-time-minutes = { $count } хв тому
friends-time-hours = { $count } год тому
friends-time-days = { $count } д тому
