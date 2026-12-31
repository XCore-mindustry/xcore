# ==============================================================================
# Terms
# ==============================================================================
-xcore = XCore сервер
# ==============================================================================
# General & Help
# ==============================================================================
commands-main-description = Открыть интерактивное главное меню.
main-menu-title = Главное меню
main-menu-online = { $online } в сети
main-menu-new = новых: { $count }
main-menu-section-play = Играть
main-menu-section-rating = Рейтинг
main-menu-section-you = Вы
main-menu-section-help = Помощь
main-menu-servers = Серверы
main-menu-servers-hint = Играть на другом сервере
main-menu-maps-hint = Смотреть, оценивать, голосовать
main-menu-players-hint = Кто сейчас здесь
main-menu-events-hint = Текущие и будущие
main-menu-pvp-guide-hint = Правила, команды и лиги
main-menu-top = Таблица лидеров
main-menu-top-hint = Лучшие и ваше место
main-menu-season-hint = Ваша лига и призы
main-menu-profile = Профиль
main-menu-profile-hint = Статистика и матчи
main-menu-friends = Друзья
main-menu-friends-hint = Где они играют
main-menu-messages = Сообщения
main-menu-messages-hint = Читать, отвечать, писать
main-menu-settings-hint = Имя, чат и язык
main-menu-commands = Команды
main-menu-commands-hint = Что можно писать в чате
main-menu-discord-hint = Привязать аккаунт
main-menu-about = О сервере
main-menu-about-hint = Версия и ссылки
main-menu-community = Сообщество
main-menu-project = Проект
main-menu-site-link = Игроки, матчи, топы
main-menu-discord-link = Общение с игроками
main-menu-discord-red-vs-blue-link = Сервер в Discord
main-menu-github-link = Исходный код
main-menu-weblate-link = Помочь с переводом XCore
main-menu-donatello-link = Поддержать серверы
commands-help-description = Открыть интерактивное меню помощи.
help-no-arg-description = Нет описания.
help-no-description = Описание для этой команды не предоставлено.

# ==============================================================================
# Modern Reactive Help & Commands Guide (xcore-ui)
# ==============================================================================
help-ui-title = СПРАВОЧНИК КОМАНД
help-ui-summary = [gray]{ $count } команд доступно
help-ui-empty-category = [lightgray]В этой категории нет доступных команд.[]
help-ui-overloads = ({ $count } вар.)
help-ui-aliases = [lightgray]Псевдонимы:[] { $aliases }
help-ui-syntax-title = Синтаксис
help-ui-args-title = Параметры
help-ui-arg-required = [scarlet]Обязательный
help-ui-arg-optional = [sky]Опциональный
help-ui-btn-run = Выполнить
help-ui-btn-copy = В чат
help-ui-btn-back = Назад
help-ui-copied = [accent]Команда: [white]/{ $syntax }
help-ui-executed = [accent]Выполняется команда: [white]/{ $syntax }

# Categories
help-cat-all = Все
help-cat-general = Общие
help-cat-game = Игра
help-cat-social = Чат
help-cat-votes = Голоса
help-cat-admin = Админ
# ==============================================================================
# Command Argument Descriptions
# ==============================================================================
# help
commands-help-page-description = Номер страницы для отображения
# login
commands-login-password-description = Ваш пароль администратора
# ban
commands-ban-id-description = ID игрока для бана
commands-ban-period-description = Длительность бана (например: 1d, 2h, 30m, perm)
commands-ban-reason-description = Причина бана
# unban
commands-unban-id-description = ID игрока для разбана
commands-unbanip-ban-description = Номер бана, например B-123.
# alts
commands-alts-target-description = Ник, @логин, #ID или UUID игрока.
# mute
commands-mute-id-description = ID игрока для мута
commands-mute-period-description = Длительность мута (например: 1h, 30m)
commands-mute-reason-description = Причина мута
# unmute
commands-unmute-id-description = ID игрока для снятия мута
# warn
commands-warn-target-description = Игрок для варна (ID или имя).
commands-warn-reason-description = Причина варна.
# unwarn
commands-unwarn-warn-description = Номер варна, например W-12.
# warns
commands-warns-target-description = Чьи варны показать; без него — ваши.
# votekick
commands-votekick-target-description = Игрок для кика (ID или имя)
commands-votekick-reason-description = Причина кика
# vote
commands-vote-choice-description = Ваш голос: y (да), n (нет), c (отмена, только админ)
# t (team chat)
commands-t-message-description = Сообщение для союзников
# g (global chat)
commands-g-message-description = Сообщение для всех серверов
# tr (translator)
commands-tr-language-description = Код языка, 'ru', 'en', ..., 'auto' или 'off'
# stats
commands-stats-id-description = ID игрока для просмотра статистики
# rank
commands-rank-player-description = Игрок для просмотра ранга
# map
commands-map-map-description = Название или номер карты
# maps / maps-text
commands-maps-page-description = Номер страницы
commands-maps-text-page-description = Номер страницы
# rtv / artv
commands-rtv-map-description = Карта для голосования (опционально)
commands-artv-map-description = Карта для принудительной смены
# ai
commands-ai-state-description = Состояние ИИ: attack (a) или idle (i)
# event / events
commands-events-page-description = Номер страницы
# ==============================================================================
# General & Help (continued)
# ==============================================================================
commands-information-description = Показать информацию о сервере
main-menu-about-text =
    [accent]XCore[white] — это [cyan]бесплатный[white] сервер для игры в [accent]Mindustry[white].
    { "" }
    Версия XCore — [accent]{ $version }[white]
commands-sync-description = Синхронизировать игру с сервером. Запустите это для исправления ошибок, таких как фантомные юниты.
commands-discord-description = Перенаправляет вас на сервер discord.
discord-menu-title = [orange]{ -xcore } — Discord
discord-menu-content =
    [white]Управляйте привязкой Discord здесь.
    { "" }
    [white]Статус: { $status }
    [white]Сервер: [accent]{ $discordUrl }[]
discord-menu-open = Открыть Discord
discord-menu-link = Привязать аккаунт
discord-menu-status = Обновить статус
discord-menu-unlink = Отвязать аккаунт
discord-menu-status-not-linked = [lightgray]не привязан[]
discord-menu-status-linked = [green]{ $discordUsername }[] [gray]({ $discordId })[]
discord-link-menu-title = [orange]{ -xcore } — Привязка Discord аккаунта
discord-link-menu-content =
    [white]На нашем Discord сервере вызовите slash-команду бота:
    { "" }
    [accent]/link { $code }[]
    { "" }
    [white]Истекает через: [accent]{ $expireMinutes }[] мин
    [white]Discord: [accent]{ $discordUrl }[]
discord-link-menu-refresh = Обновить код
discord-link-menu-copy = Скопировать код
discord-link-menu-regenerate = Сгенерировать новый код
discord-link-menu-status = Назад в меню Discord
welcome =
    [accent]Добро пожаловать в { $serverName }!
    [lightgray]Введите [accent]/help[lightgray], чтобы увидеть список команд
    [lightgray]Введите [accent]/vote [gray]<y/n>[lightgray], чтобы проголосовать за наказание игрока
    [lightgray]Введите [accent]/votekick [gray]<ID/имя> <причина...>[lightgray], чтобы начать голосование-кик
    [lightgray]Введите [accent]/t [gray]<сообщение...>[lightgray], чтобы отправить сообщение своим союзникам
    [lightgray]Введите [accent]/g [gray]<сообщение...>[lightgray], чтобы отправить сообщение всем серверам
    [lightgray]Введите [accent]/tr [gray]<язык/auto>[lightgray], чтобы включить переводчик
    [lightgray]Введите [accent]/discord[lightgray], чтобы открыть меню Discord и привязать аккаунт
# ==============================================================================
# Chat & Social
# ==============================================================================
commands-t-description = Отправить сообщение только своим товарищам по команде
commands-t-chat = [{ "#" }{ $color }][Команде] [coral]> { $badge }[accent]{ $name }[lightgray]: [white]{ $message }
commands-g-description = Отправить сообщение на все сервера
commands-a-description = Отправить сообщение только администраторам
commands-msg-description = Отправить игроку личное сообщение
commands-msg-id-description = ID игрока
commands-msg-message-description = Текст личного сообщения
commands-reply-description = Ответить последнему собеседнику в личных сообщениях
commands-reply-message-description = Текст ответа
commands-inbox-description = Открыть меню личных сообщений
commands-inbox-id-description = ID игрока
commands-friends-description = Открыть друзей: кто в сети, заявки, приватность.
commands-friend-description = Добавить, удалить или ответить другу: add, remove, accept, deny, cancel.
commands-friend-player-description = Ник, #id или @username игрока.
commands-join-description = Зайти на сервер, где играет друг.
commands-join-player-description = Ник, #id или @username друга.
commands-invite-description = Позвать друга на свой сервер.
commands-invite-player-description = Ник, #id или @username друга.
commands-tr-description = Установить язык переводчика
commands-badge-description = Открыть меню бейджей и управлять активным бейджем
commands-tr-success = [accent]Язык переводчика был успешно изменен на [grey]{ $translatorLanguage }[]!
commands-tr-off = [accent]Переводчик [scarlet]выключен[]!
commands-tr-not-found = [scarlet]⚠ Нет такого языка
discord-chat-format = [#5865F2][DISCORD][] [lightgray]| [accent]{ ESCAPE($author) }[lightgray] >> [white]{ ESCAPE($message) }
global-chat-format = [royal][[[orange]GLOBAL [lightgray](из [accent]{ $server }[])[] { $author }[]]: [white]{ $message }
private-message-received = [sky][ЛС][] [lightgray]от [accent]{ $author } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-sent = [sky][ЛС][] [lightgray]для [accent]{ $target } [gray]#{ $pid }[lightgray]: [white]{ $message }
private-message-unread-count =
    [accent]У вас [white]{ $count }[accent] { $count ->
        [one] непрочитанное личное сообщение
        [few] непрочитанных личных сообщения
        [many] непрочитанных личных сообщений
       *[other] непрочитанных личных сообщений
    }.
private-message-join-notification =
    [accent]У вас [white]{ $count }[accent] { $count ->
        [one] непрочитанное личное сообщение
        [few] непрочитанных личных сообщения
        [many] непрочитанных личных сообщений
       *[other] непрочитанных личных сообщений
    }. Используйте [white]/inbox[accent], чтобы открыть { $count ->
        [one] его
       *[other] их
    }.
private-message-block-success = [accent]Личные сообщения от [white]{ $target } [gray]#{ $pid }[accent] теперь заблокированы.
private-message-block-already = [lightgray]Личные сообщения от [white]{ $target } [gray]#{ $pid }[lightgray] уже заблокированы.
private-message-unblock-success = [accent]Личные сообщения от [white]{ $target } [gray]#{ $pid }[accent] снова разрешены.
private-message-unblock-missing = [lightgray]Игрок [white]{ $target } [gray]#{ $pid }[lightgray] не находится в блок-листе.
private-message-menu-title = [orange]{ -xcore } — Личные сообщения
private-message-menu-empty = [lightgray]У вас пока нет личных сообщений.
private-message-blocked-empty = [lightgray]У вас нет заблокированных игроков.
private-message-inbox = Входящие
private-message-write = Написать
private-message-unread = Не прочитано: { $count }
private-message-no-unread = Непрочитанных нет
private-message-to = Кому
private-message-to-hint = #123 или @username
private-message-text-hint = Ваше сообщение
private-message-send = Отправить
private-message-here = Игроки на этом сервере
private-message-delete = Удалить
private-message-delete-confirm = Нажмите ещё раз
private-message-deleted = Сообщение удалено
private-message-sent-short = Сообщение отправлено
private-message-refused = Не получилось. Причина написана в чате.
private-message-unblock-short = Разблокировать
private-message-blocked-hint = Эти игроки не могут вам писать. Нажмите на игрока, чтобы разблокировать.
private-message-blocked = Заблокированные
private-message-block = Блокировать отправителя
private-message-unblock = Разблокировать отправителя
private-message-reply-title = Ответ
private-message-compose-body-title = Текст сообщения
# ==============================================================================
# Authentication & Admin Access
# ==============================================================================
commands-login-description = Активировать права админа, если одна из ваших ролей на этом сервере даёт вход как стафф.
commands-login-success = [green]Права админа получены
commands-login-admin-password-created =
    [green]Пароль админа создан
    [red]Не забудьте свой пароль! Если Вы его забудете, Вам придется обратиться к главному администратору с просьбой сбросить его.
commands-login-request-approval-discord = [accent]Ни одна из ваших ролей на этом сервере не даёт вход как стафф. Попросите роль у администрации и попробуйте снова.
commands-login-setup-required =
    [accent]У вашего аккаунта есть роль стаффа, но ещё нет пароля.
    [lightgray]Попросите администратора пригласить вас, пока вы на этом сервере. Откроется окно для пароля.
commands-staff-setup-description = Открыть окно для первого пароля стаффа после приглашения администратора.
commands-staff-setup-invite =
    [green]Администратор предлагает вам задать пароль стаффа.
    [lightgray]Введите его в окне. Если вы его закрыли, введите [accent]/staff-setup[] в течение [accent]{ $minutes }[] мин., не переподключаясь.
commands-staff-setup-title = Пароль стаффа
commands-staff-setup-content = Придумайте пароль: не короче { $min } символов, без пробелов. Он понадобится для /login.
commands-staff-setup-password-spaces = [scarlet]⚠ В пароле не должно быть пробелов.
commands-staff-setup-no-invite = [scarlet]⚠ Приглашения задать пароль нет, или оно истекло. Попросите администратора прислать его, пока вы на этом сервере.
commands-staff-setup-has-password = [lightgray]У вашего аккаунта уже есть пароль стаффа. Используйте [accent]/login[].
commands-login-verifying = [lightgray]Проверка пароля администратора...
commands-login-already-processing = [scarlet]⚠ Запрос на вход уже обрабатывается. Подождите.
commands-login-rate-limited = [scarlet]⚠ Слишком много неудачных попыток входа. Подождите перед повторной попыткой.
commands-discord-link-created =
    [green]Код привязки Discord создан: [accent]{ $code }[]
    [lightgray]На нашем Discord сервере вызовите slash-команду бота [accent]/link { $code }[] в течение [accent]{ $expireMinutes }[] мин.
    [cyan]{ $discordUrl }
commands-discord-link-confirmed = [green]Discord аккаунт привязан: [accent]{ $discordUsername }[]
commands-discord-link-already-linked = [lightgray]Этот аккаунт Mindustry уже привязан. Используйте [accent]/discord status[] или [accent]/discord unlink[].
commands-discord-link-error = [scarlet]Не удалось создать код привязки Discord. Попробуйте позже.
commands-discord-status-not-linked = [lightgray]Ваш аккаунт не привязан к Discord.
commands-discord-status-linked = [green]Привязанный Discord: [accent]{ $discordUsername }[] [gray]({ $discordId })[]
commands-discord-unlink-not-linked = [lightgray]Ваш аккаунт не привязан к Discord.
commands-discord-unlink-success = [green]Привязка Discord удалена.
commands-discord-unknown-place = [scarlet]С этого устройства и из этой сети аккаунт раньше не играл, поэтому привязку Discord отсюда изменить нельзя. [lightgray]Зайдите с устройства или из сети, откуда играете обычно. Новые принимаются через { $days } дн. после первого входа.
commands-logout-description = Выйти. Это [scarlet]отзовет ваши права администратора.
commands-logout-successful = [green]Вы лишены прав администратора
# ==============================================================================
# Moderation (Ban, Mute, Kick)
# ==============================================================================
commands-ban-description = Забанить игрока.
commands-ban-success = { $nickname } [scarlet]забанен
ban-rollback-map-changed = [orange]Карта сменилась, пока { $nickname } получал бан, поэтому его действия не откачены.
commands-unban-description = Разбанить игрока.
commands-unban-success = { $nickname }[accent] #{ $pid } успешно разбанен
commands-unbanip-description = Снять с бана только IP; забаненный аккаунт остаётся в бане.
commands-unbanip-success = [green]IP бана [accent]B-{ $banId }[green] освобождён.[] { $nickname }[accent] #{ $pid }[] остаётся забанен по UUID.
commands-unbanip-still-banned = [orange]Этот IP всё ещё в бане: { $bans }.
commands-unbanip-invalid = [scarlet]Укажите номер бана, например [accent]B-123[scarlet].
commands-unbanip-not-found = [scarlet]Бан [accent]B-{ $banId }[scarlet] не найден.
commands-unbanip-no-ip = [scarlet]У бана [accent]B-{ $banId }[scarlet] нет IP.
commands-unbanip-no-uuid = [scarlet]Бан [accent]B-{ $banId }[scarlet] только по IP: используйте [accent]/unban[scarlet].
commands-alts-description = Аккаунты, связанные с игроком по устройству, адресу или Discord. Каждый запрос записывается.
alts-disabled = [scarlet]Учёт связанных аккаунтов на этом сервере выключен.
alts-header = [accent]Связанные аккаунты [white]{ $name }[accent] #{ $pid }[]: { $count }
alts-line = [lightgray]•[] { $strength ->
        [confirmed] [green]подтверждено[]
        [definitive] [scarlet]точно[]
        [strong] [orange]сильная[]
        [medium] [yellow]средняя[]
        [household] [sky]одна сеть[]
       *[weak] [gray]слабая[]
    } [white]{ $account }[] [lightgray]{ $kinds } · { $ago } назад[]{ $banned ->
        [true] {" "}[scarlet]в бане { $ban }[]
       *[false] {""}
    }{ $flagged ->
        [true] {" "}[orange]отмечен[]
       *[false] {""}
    }
alts-truncated = [orange]Совпадающих записей слишком много: список может быть неполным.
alts-shared-skipped = [lightgray]Пропущено общих адресов: { $count } — ими пользуется слишком много аккаунтов.
alts-new-device = [orange]⚠ Мульты:[] [white]{ $name }[] #{ $pid } зашёл с незнакомых для этого аккаунта устройства и адреса. Возможно, это не владелец.
alts-votekick = [orange]⚠ Мульты:[] [white]{ $name }[] #{ $pid } пытался проголосовать в голосовании за кик [white]{ $target }[] после связанного аккаунта [white]{ $earlierName }[] #{ $earlierPid }. Голос не засчитан. Проверьте: [accent]/alts #{ $lookup }[].
alts-flag = [orange]⚠ Мульты:[] [white]{ $name }[] #{ $pid } похож на [white]{ $bannedName }[] #{ $bannedPid } из бана [accent]B-{ $banId }[] ({ $signals }).{ $action ->
        [deny] {" "}[scarlet]Доступ запрещён.[]
       *[other] {" "}Проверьте: [accent]/alts #{ $lookup }[].
    }
commands-mute-description = Замьютить игрока.
commands-mute-success = [accent]Игрок { $nickname }[accent] успешно замьючен
commands-unmute-description = Размутить игрока.
commands-unmute-success = Успешно размучено игрока { $nickname }
commands-warn-description = Выдать игроку варн.
commands-warn-success = [accent]{ $nickname }[accent] получил варн [white]{ $warn }[accent]. Активных варнов: [white]{ $active }
commands-warn-escalation = [orange]{ $punishment ->
        [ban] Автоматический бан
       *[mute] Автоматический мут
    }: { $outcome ->
        [applied] выдан.
        [kept] не нужен, у игрока уже есть не менее долгий.
       *[failed] не удалось выдать. Выдайте вручную.
    }
commands-unwarn-description = Снять варн.
commands-unwarn-success = [green]Варн [accent]{ $warn }[green] игрока []{ $nickname }[green] снят. Активных варнов: [white]{ $active }
commands-unwarn-invalid = [scarlet]Укажите номер варна, например [accent]W-12[scarlet].
commands-unwarn-not-found = [scarlet]Активный варн [accent]{ $warn }[scarlet] не найден.
commands-warns-description = Показать активные варны: свои или игрока.
commands-warns-own-only = [scarlet]Вы можете смотреть только свои варны: [accent]/warns[].
commands-warns-header = [accent]Активные варны []{ $nickname }[accent]: [white]{ $count }
commands-warns-line = [orange]» [accent]{ $warn }[] [white]{ $adminName }[]: [gold]{ $reason }[] [lightgray]({ DURATION($duration, style: "full", colored: "true", maxUnits: 2) }[lightgray])
commands-alert-description = Отправить важное объявление игрокам или всем.
commands-toast-description = Отправить всплывающее уведомление игрокам.
commands-announcement-description = Отправить периодическое объявление или следующее из ротации.
commands-audit-description = Открыть журнал аудита действий персонала и модераторов.
ban-content = [scarlet]⚠ Доступ запрещён[]
    [accent]{ $nickname }[white] — вы навсегда заблокированы на этом сервере.
    [orange]» [accent]ID игрока: [white]{ $pid }
    [lightgray]Чтобы обжаловать блокировку, перейдите в Discord-канал [gray]{ support-channel }[]:
    [cyan]{ $discordUrl }
ban-cancelled = [accent]Бан игрока { $nickname }[accent] был отменен
tempban-content = [scarlet]⚠ Доступ запрещён[]
    { $permanent ->
        [true] [accent]{ $nickname }[white] — вы навсегда заблокированы на этом сервере.
       *[false] [accent]{ $nickname }[white] — вы временно заблокированы на этом сервере.
    }
    [orange]» [accent]Блокировка: [white]{ $banId }
    [orange]» [accent]ID игрока: [white]{ $pid }
    { "" }
    [orange]» [accent]Администратор: [white]{ $adminName }
    [orange]» [accent]Причина: [gold]{ $reason }
    { $permanent ->
        [true] [orange]» [accent]{ audit-menu-duration-permanent }[]
       *[false] [orange]» [accent]До разблокировки: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
            { "" }[orange]» [accent]Истекает: [white]{ DATETIME($expireDate, dateStyle: "medium", timeStyle: "short") }
    }
    { "" }
    [lightgray]Чтобы обжаловать блокировку, перейдите в Discord-канал [gray]{ support-channel }[]:
    [lightgray]Укажите { $banId } в обращении.
    [cyan]{ $discordUrl }
tempban-player-banned = [scarlet] Админ { $adminName }[scarlet] забанил игрока [gray]'[]{ $playerName }[gray]'
you-are-muted-by =
    [orange]⚠ Чат ограничен[]
    [lightgray]Администратор [accent]{ $adminName }[lightgray] выдал вам мут.
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]До снятия: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Чтобы обжаловать мут, перейдите в Discord-канал [gray]{ support-channel }[].
you-are-muted =
    [orange]⚠ Чат ограничен[]
    [lightgray]Вы не можете отправлять сообщения, пока действует мут.
    [orange]» [accent]Администратор: [white]{ $adminName }
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]До снятия: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Чтобы обжаловать мут, перейдите в Discord-канал [gray]{ support-channel }[].
warn-notice =
    [orange]⚠ Предупреждение[]
    [lightgray]Администратор [accent]{ $adminName }[lightgray] выдал вам варн [accent]{ $warn }[lightgray].
    [orange]» [accent]Причина: [gold]{ $reason }
    [orange]» [accent]Действует ещё: { DURATION($duration, style: "full", colored: "true", maxUnits: 2) }
    [lightgray]Несколько активных варнов могут привести к муту или бану. Ваши варны: [accent]/warns[lightgray].
    [lightgray]Чтобы обжаловать варн, перейдите в Discord-канал [gray]{ support-channel }[].
kick-pirated-game = [accent]Обнаружен неавторизованный клиент. [scarlet]Доступ запрещен[]. Пожалуйста, используйте [lime]официальную[] версию из [blue]Steam[], [blue]Google Play[] или [blue]itch.io[].
kick-recently-kicked =
    [accent]Вы недавно были кикнуты с этого сервера.
    Подождите [cyan]{ DURATION($remaining, style: "timer") }[accent] перед повторным входом.
kick-admintools-outdated =
    [green]Требуемая версия AdminTools: [grey]{ $requiredVersion }[]
    [scarlet]Ваша версия AdminTools: [grey]{ $version }[]
    { "" }
    [cyan]Пожалуйста, обновите AdminTools для входа на сервер.
support-channel = #tickets
# ==============================================================================
# Жалобы: уведомления и меню /report
# ==============================================================================
report-menu-title = [orange]{ -xcore } — Жалоба на игрока
report-menu-pick-player = Выберите игрока
report-menu-left-recently = Недавно вышли
report-menu-left-ago = { $minutes } мин назад
report-menu-empty = Нет игроков для жалобы
report-menu-staff-hint = [lightgray]Жалобы на администрацию — в Discord.
report-menu-pick-reason = Выберите причину
report-menu-comment = Комментарий (необязательно)
report-menu-comment-required = Для причины «Другое» нужен комментарий.
report-menu-confirm-title = Подтвердите жалобу
report-menu-confirm-note = [lightgray]Прикрепим последний чат и историю строительства. Ложные жалобы наказываются.
report-menu-next = Далее
report-menu-back = Назад
report-menu-send = Отправить
report-menu-close = Закрыть
report-result-sent = [green]Жалоба отправлена. Спасибо!
report-result-cooldown = [scarlet]Подождите [accent]{ $seconds } с[scarlet] до следующей жалобы.
report-result-same-target = [scarlet]Вы недавно уже жаловались на этого игрока.
report-result-daily-limit = [scarlet]Дневной лимит жалоб исчерпан. Попробуйте завтра.
report-result-invalid-target = [scarlet]На этого игрока нельзя пожаловаться.
report-result-playtime = [scarlet]Чтобы отправлять жалобы, наиграйте ещё [accent]{ $minutes } мин.
report-result-disabled = [scarlet]Жалобы отключены на этом сервере.
report-result-failed = [scarlet]Не удалось отправить жалобу. Попробуйте ещё раз.
report-reason-griefing = Гриферство
report-reason-toxicity = Токсичность
report-reason-cheating = Читерство
report-reason-nsfw = NSFW
report-reason-evasion = Обход бана
report-reason-other = Другое
case-notice-report-received = [lightgray]Жалоба зарегистрирована под номером [accent]#{ $number }[lightgray]. Спасибо!
case-notice-report-resolved = [lightgray]Жалоба [accent]#{ $number }[lightgray] рассмотрена: [green]меры приняты[lightgray]. Спасибо!
case-notice-report-rejected =
    { $reason ->
        [no_violation] [lightgray]Жалоба [accent]#{ $number }[lightgray] рассмотрена: нарушений не обнаружено. Спасибо!
        [no_evidence] [lightgray]Жалоба [accent]#{ $number }[lightgray] рассмотрена: доказательств недостаточно. Спасибо!
        [already_handled] [lightgray]Жалоба [accent]#{ $number }[lightgray] закрыта: с этим случаем уже разобрались. Спасибо!
        [duplicate] [lightgray]Жалоба [accent]#{ $number }[lightgray] закрыта: об этом уже сообщили раньше. Спасибо!
        [abuse] [lightgray]Жалоба [accent]#{ $number }[lightgray] отклонена: [scarlet]она сама нарушает правила сервера.
       *[other] [lightgray]Жалоба [accent]#{ $number }[lightgray] рассмотрена: мер не принято. Спасибо!
    }
case-notice-report-not-accepted = [scarlet]Ваша жалоба не принята.
case-notice-appeal-accepted = [lightgray]Апелляция [accent]#{ $number }[lightgray] принята: блокировка снята.
case-notice-appeal-shortened = [lightgray]Апелляция [accent]#{ $number }[lightgray] принята: срок блокировки сокращён.
case-notice-appeal-unmuted = [lightgray]Апелляция [accent]#{ $number }[lightgray] принята: мут снят.
case-notice-appeal-mute-shortened = [lightgray]Апелляция [accent]#{ $number }[lightgray] принята: срок мута сокращён.
case-notice-appeal-ip-released = [lightgray]Апелляция [accent]#{ $number }[lightgray] принята: ваш IP больше не забанен.
case-notice-badge-granted = [lightgray]Заявка на значок [accent]#{ $number }[lightgray] одобрена: значок [green]{ $badge }[lightgray] выдан.
case-notice-badge-rejected = [lightgray]Заявка на значок [accent]#{ $number }[lightgray] отклонена.
case-notice-map-accepted = [lightgray]Проверка карты [accent]#{ $number }[lightgray]: карта [green]{ $map }[lightgray] принята.
case-notice-map-rejected = [lightgray]Проверка карты [accent]#{ $number }[lightgray]: карта [scarlet]{ $map }[lightgray] отклонена.
case-notice-complaint-closed = [lightgray]Обращение [accent]#{ $number }[lightgray] закрыто. Спасибо!
# ==============================================================================
# Voting (VoteKick)
# ==============================================================================
commands-votekick-description = Голосование за кик игрока.
commands-vote-description = Проголосовать в текущем активном голосовании
commands-vote-vote-with = [scarlet]⚠ Голосуйте с помощью [orange]/vote <y/n/c>
votekick-vote =
    { $starter } [grey]#[white]{ $starterId }[lightgray] хочет выгнать { $target } [grey]#[white]{ $targetId }[lightgray]. Причина: [orange]{ ESCAPE($reason) }[lightgray]. ([accent]{ $votes }[]/[accent]{ $required }[])
    [lightgray]Напишите [orange]/vote <y/n>[], чтобы проголосовать.
votekick-left = { $player }[lightgray] покинул игру. Голос аннулирован. ([accent]{ $votes }[]/[accent]{ $required }[])
votekick-fail = [lightgray]Голосование не состоялось. Недостаточно голосов для изгнания { $target }[lightgray].
votekick-cancelled = [scarlet]Голосование за кик { $target }[scarlet] отменено администратором { $admin }[scarlet].
votekick-success-disconnected = { votekick-success } [lightgray]Кик засчитан автоматически: игрок отключился во время голосования.
votekick-success =
    [orange]Голосование успешно. { $target }[orange] изгнан на [scarlet]{ $minutes }[] { $minutes ->
        [one] минуту
        [few] минуты
        [many] минут
       *[other] минуты
    }.
# ==============================================================================
# Maps & RTV
# ==============================================================================
commands-map-description = Статистика конкретной карты
commands-maps-description = Список всех карт на этом сервере.
commands-maps-text-description = Список всех карт на этом сервере.
commands-artv-description = Изменить карту.
commands-artv-map-skipped = { $nickname }[accent] пропустил карту. Следующая карта: { $name }.
commands-artv-event-skipped = { $nickname }[accent] пропустил событие. Следующее событие: { $name }.
commands-rtv-description = Голосование за изменение карты
commands-vnw-description = Голосование за досрочный старт следующей волны
commands-avnw-description = Принудительно запустить следующую волну досрочно.
commands-like-description = Проголосовать за карту (повышает репутацию)
commands-dislike-description = Проголосовать против карты
map-vote-title = [orange]{ -xcore } — [scarlet]ИГРА ОКОНЧЕНА!
map-vote-content =
    { "" }
    Следующая карта: [accent]{ $mapName }[] от [accent]{ $author }[white].
    Новая игра начнется через [accent]{ $seconds }[white] { $seconds ->
        [one] секунду
        [few] секунды
        [many] секунд
       *[other] секунды
    }.
    { "" }
    [cyan]Понравилась эта карта?
map-vote-like = [green]👍 Нравится
map-vote-dislike = [red]👎 Не нравится
map-vote-like-selected = [gray]Вам нравится
map-vote-dislike-selected = [gray]Вам не нравится
map-maps = Карты
map-maps-back = К списку карт
current-map = Текущая карта
next-map = Следующая карта

# Map UI Modernized
map-ui-search-hint = Поиск карты или автора...
map-ui-total = [lightgray]Всего карт: [white]{ $count }[]
map-ui-about-title = О карте
map-ui-rtv-title = Смена карты
map-ui-no-maps-found = [lightgray]Карты по вашему запросу не найдены.[]
map-ui-by = от [lightgray]{ $author }[]
map-ui-mode = Режим: [white]{ $mode }[]
map-ui-loading = [gray]Загрузка...[]
map-ui-no-preview = [gray]Нет превью[]
map-ui-dimensions = [gray]Размеры: [white]{ $width } x { $height }[]
map-ui-total-plays = [gray]Всего сыграно: [white]{ $played } [lightgray]({ $playedYear } за год)[]
map-ui-last-played = [gray]Последняя игра: [white]{ $lastPlayed }[]
map-ui-description = [gray]Описание: [lightgray]{ $description }[]
map-ui-no-description = [gray]Описание: [lightgray]Описание отсутствует.[]

map-ui-col-duration = Длительность
map-ui-duration-min = [gray]Мин: [white]{ $value }[]
map-ui-duration-avg = [gray]Сред: [white]{ $value }[]
map-ui-duration-max = [gray]Макс: [white]{ $value }[]

map-ui-col-popularity = Популярность
map-ui-popularity-score = [gray]Рейтинг: [white]{ $value }[]
map-ui-popularity-pop = [gray]Популярность: [white]{ $value }[]
map-ui-popularity-interest = [gray]Интерес: [white]{ $value }[]

map-ui-col-community = Сообщество
map-ui-community-approval = [gray]Одобрение: [green]{ $rate }%[]

map-ui-btn-like = Лайк ({ $count })
map-ui-btn-dislike = Дизлайк ({ $count })

map-ui-rtv-active-status = [accent]● Идёт голосование: [white]{ $votes }/{ $required }[] [gray](осталось [white]{ $seconds } с[gray])[]
map-ui-rtv-vote-yes = Голосовать за карту
map-ui-rtv-start = Голосовать за эту карту
map-ui-admin-rtv = Сменить карту сразу
map-ui-admin-rtv-confirm = Нажмите ещё раз

gamemode-survival = Выживание
gamemode-attack = Атака
gamemode-pvp = PvP
gamemode-sandbox = Песочница
gamemode-editor = Редактор
rtv-vote =
    { $nickname }[lightgray] проголосовал за смену текущей карты на [orange]{ $mapName }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишите [orange]y[] или [orange]n[], чтобы проголосовать.
rtv-left = { $nickname }[lightgray] покинул игру. Голос за смену карты аннулирован. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
rtv-fail = [lightgray]Голосование провалилось. Не хватило голосов, чтобы изменить текущую карту на [orange]{ $mapName }[].
rtv-success = [orange]Голосование завершено успешно. Карта [accent]{ $mapName }[] будет загружена через [accent]{ $mapLoadDelay }[] { $mapLoadDelay ->
    [one] секунду
    [few] секунды
    [many] секунд
   *[other] секунды
}…
rtv-cancelled = [lightgray]Голосование за смену карты на [orange]{ $mapName }[lightgray] было отменено администратором { $admin }.
vnw-vote =
    { $nickname }[lightgray] проголосовал за досрочный запуск волны [orange]{ $wave }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишите [orange]y[] или [orange]n[], чтобы проголосовать.
vnw-left = { $nickname }[lightgray] вышел. Его голос за досрочный запуск волны [orange]{ $wave }[lightgray] отменён. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vnw-fail = [lightgray]Голосование не прошло. Недостаточно голосов для досрочного запуска волны [orange]{ $wave }[].
vnw-success = [orange]Голосование прошло. Волна [accent]{ $wave }[] запускается прямо сейчас.
vnw-cancelled = [lightgray]Голосование за досрочный запуск волны [orange]{ $wave }[lightgray] было отменено администратором { $admin }.
vnw-obsolete = [lightgray]Волна [orange]{ $wave }[lightgray] уже началась, поэтому результат голосования больше не нужен.
# ==============================================================================
# Statistics & Ranks & Players
# ==============================================================================
commands-player-description = Статистика игрока
commands-settings-description = Открыть настройки игрока
player-menu-player = Игрок

# Modern Player Stats UI
player-stats-title = [orange]{ -xcore } — Профиль игрока
player-stats-tab-overview = Обзор
player-stats-tab-stats = Статистика
player-stats-tab-players = Онлайн ({ $count })

player-stats-status-online = [lime]● Онлайн[]
player-stats-status-offline = [gray]○ Офлайн[]
player-stats-no-bio = [gray]Описание отсутствует.[]
player-stats-loading = [lightgray]Загрузка статистики...[]
player-stats-no-stats = [gray]Нет записей матчей[]
player-stats-filter-all = Фильтр: Все
player-stats-filter-admins = Фильтр: Только админы
player-stats-filter-non-admins = Фильтр: Обычные
player-stats-max-rank = [gold]★ МАКСИМАЛЬНЫЙ РАНГ ★[]
player-stats-max-league = [gold]★ МАКСИМАЛЬНАЯ ЛИГА ★[]
player-stats-hexed-wins-left = [lightgray]{ $wins } побед до [white]{ $rank }[]
player-stats-league-elo-left = [lightgray]{ $elo } ELO до [white]{ $league }[]
player-stats-ratio-legend = [lightgray]Соотношение блоков[]

player-stats-account-created = [gray]Регистрация:[]
player-stats-play-time = [gray]Время в игре:[]
player-stats-legacy-pvp-rating = [gray]Прошлый PvP:[]
player-stats-hexed-rank = [gray]Бывший Hexed:[]
player-stats-hexed-leaderboard = [gray]Топ Hexed:[]

player-stats-all-modes-hint = [gray]Все режимы вместе; по режимам — во вкладке «Статистика»[]

player-stats-blocks-built = [gray]Построено:[]
player-stats-row-destroyed = Уничтожено
player-stats-row-units-produced = Юнитов создано
player-stats-row-units-lost = Юнитов потеряно

player-stats-victories-value = [gray]Победы:[] [lime]{ $wins }[] [gray]из[] [white]{ $games }[]  [darkgray]|[]  [sky]{ $winRate }%[] [gray]винрейт[]
player-stats-hexed-points = [gray]({ $points } очк.)[]

player-stats-btn-settings = Настройки
player-stats-btn-matches = Матчи
player-stats-btn-audit = Аудит
player-menu-players = Онлайн игроки
player-menu-players-title = [orange]{ -xcore } — Онлайн игроки
player-menu-players-empty = Онлайн игроков не найдено
player-menu-settings-title = [orange]{ -xcore } — Настройки игрока
player-menu-settings-chat = Настройки чата

# Modern Player Settings Form
player-settings-tab-profile = Профиль
player-settings-tab-chat = Чат
player-settings-tab-badges = Значки
player-settings-chat-preview = Превью в чате
player-settings-chat-preview-sample = Пример
player-settings-chat-preview-message = Всем привет!
player-settings-symbol-color-mode = Цвет бейджа
player-settings-badges-my = Мои значки
player-settings-badges-all = Все значки
player-settings-badge-equip = Надеть
player-settings-badge-unequip = Снять
player-settings-badge-preview = Превью
player-settings-badge-previewing = В превью
player-settings-translator-lang = Переводчик чата
player-settings-translator-off = Выкл
player-settings-badges-empty = У вас пока нет открытых значков.
player-settings-manage-badges = К значкам
player-settings-global-chat = Global чат
player-settings-discord-relay = Discord relay
player-settings-leaderboard = Показывать таблицу лидеров
player-settings-language = Язык
player-settings-saved = [lime]Настройки сохранены![]
player-settings-reset-feedback = [lightgray]Имя сброшено.[]
player-settings-tab-language = Язык
player-settings-identity = Имя и описание
player-settings-interface = Экран
player-settings-leaderboard-hint = Список лучших игроков поверх игры. Работает на Mini-PvP.
player-settings-global-chat-hint = Сообщения игроков с других серверов XCore.
player-settings-discord-relay-hint = Сообщения из Discord-канала сервера в игровом чате.
player-settings-translator-hint = Сообщения других игроков переводятся на выбранный язык.
player-settings-language-hint = Язык меню и сообщений сервера. Auto берёт язык вашей игры.
player-menu-settings-customNickname = Изменить имя
player-menu-settings-customNickname-message = [lightgray]Оставьте пустым, чтобы сбросить
player-menu-settings-customNickname-reset = [scarlet]Сбросить имя
player-menu-settings-description = Изменить описание
player-menu-time-days = { $value }д
player-menu-time-hours = { $value }ч
player-menu-time-minutes = { $value }м
badge-menu-symbol-color-default = Стандартный цвет бейджа
badge-menu-symbol-color-player-color = Символ цвета игрока
badge-menu-symbol-color-player-color-full = Весь бейдж цвета игрока
badge-state-system = Системный
badge-state-system-active = Системный активен
badge-state-active = Активен
badge-state-unlocked = Открыт
badge-state-locked = Закрыт
badge-set-success = [accent]Активный бейдж установлен: [green]{ $badge }[].
badge-clear-success = [accent]Активный бейдж снят.
error-badge-not-found = [scarlet]⚠ Бейдж [accent]{ $badge }[scarlet] не найден.
error-badge-not-unlocked = [scarlet]⚠ Бейдж [accent]{ $badge }[scarlet] не открыт.
error-badge-not-selectable = [scarlet]⚠ Бейдж [accent]{ $badge }[scarlet] нельзя выбрать вручную.
badge-admin-name = Админ
badge-admin-description = Автоматический бейдж для администраторов.
badge-developer-name = Разработчик
badge-developer-description = Выдаётся разработчикам XCore.
badge-translator-name = Переводчик
badge-translator-description = Выдаётся тем, кто помогает с переводом XCore.
badge-map-maker-name = Мапмейкер
badge-map-maker-description = Выдаётся авторам карт, используемых на сервере.
badge-contributor-name = Контрибьютор
badge-contributor-description = Выдаётся за вклад в XCore или сообщество.
badge-bug-finder-name = Багхантер
badge-bug-finder-description = Выдаётся за регулярные качественные баг-репорты.
badge-event-winner-name = Победитель ивента
badge-event-winner-description = Выдаётся победителям специальных серверных событий.
badge-veteran-name = Ветеран
badge-veteran-description = Выдаётся уважаемым старым игрокам.
badge-season-champion-name = Чемпион сезона
badge-season-champion-description = Выдаётся за место на подиуме рейтингового сезона.
commands-lb-description = Включить/выключить таблицу лидеров
commands-lb-success =
    { $leaderboardEnabled ->
        [true] [accent]Таблица лидеров [green]включена
       *[other] [accent]Таблица лидеров [scarlet]выключена
    }
leaderboard = [blue]Таблица лидеров
commands-observer-description = Перейти в режим наблюдателя. Это уничтожит вашего текущего юнита и переведёт вас в команду наблюдателей.
commands-rank-description = Показать ваш ранг или ранг другого игрока.
commands-ranks-description = Показывает информацию о рангах
commands-top-description = Топ-игроки
commands-season-description = Рейтинговый сезон: сколько осталось, ваше место и победители прошлого
commands-matches-description = Ваши рейтинговые матчи: итоги, изменения рейтинга и с кем вы играли.
commands-pvp-description = Гайд по MiniPvP: раунд, правила сервера и как считается рейтинг.
top-menu-title = [orange]{ -xcore } — Топ игроков: [accent]{ $category }
top-menu-empty =
    [accent]Категория: [green]{ $category }[]
    [gray]Игроков пока нет.
top-menu-category-mini-pvp = MiniPvP
top-menu-category-playtime = Время игры
top-menu-category-hexed = Hexed
top-menu-entry-playtime = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [green]{ $value }[]
top-menu-entry-hexed = { $rankLabel } [accent]{ $nickname }[] [gray]—[] [violet]{ $rankName }[] [gold]•[] [cyan]{ $value }[]
top-menu-total-count = { $count } игроков
top-menu-on-this-page = на этой странице
top-menu-unranked = Вы пока не квалифицированы в этой категории
top-menu-self-rank-line = Ваша позиция: { $rank }
top-menu-score-points = { $points } очк.
# ==============================================================================
# Game Modes (Hexed, PvP, Surrender, AI)
# ==============================================================================
commands-surrender-description = Сдаться в Hexed. Это уничтожит вашу текущую команду, уберёт юнита и переведёт вас в команду наблюдателей.
commands-observer-success = [green]Теперь вы наблюдаете за игрой
commands-observer-exit-success = [green]Вы больше не наблюдаете за игрой
commands-ai-description = Контролировать ИИ
hexed-ranks-newbie = Новичок
hexed-ranks-regular = Базовый
hexed-ranks-advanced = Продвинутый
hexed-ranks-veteran = Ветеран
hexed-ranks-davastator = Разрушитель
hexed-ranks-the_legend = Легенда
rating_league_scrap = Лом
rating_league_copper = Медь
rating_league_lead = Свинец
rating_league_graphite = Графит
rating_league_silicon = Кремний
rating_league_titanium = Титан
rating_league_thorium = Торий
rating_league_plastanium = Пластан
rating_league_phase_fabric = Фазовая ткань
rating_league_surge_alloy = Кинетический сплав
pvp-match-settlement-win = [accent]■ Итоги матча: [green]Победа![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [green](+{ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-loss = [accent]■ Итоги матча: [scarlet]Поражение![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [scarlet]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-draw = [accent]■ Итоги матча: [yellow]Ничья![] Ваш рейтинг: [stat]{ $oldRating }[] -> [stat]{ $newRating }[] [yellow]({ $delta })[] { $leagueIcon } { $leagueName }
pvp-match-settlement-exempt = [accent]■ Итоги матча: [lightgray]Рейтинг не изменился (недостаточно активного времени в матче).[]
pvp-match-settlement-details = [lightgray]Подробнее о матче: [white]/matches[][]
season-ending-soon = [accent]■ [white]{ $ladder }[]: сезон { $number } закончится через [stat]{ $remaining }[]. Успейте сыграть последние матчи!
season-started = [accent]■ [white]{ $ladder }[]: сезон { $previous } завершён. Начался сезон { $number }!
season-reset-soft = [lightgray]Рейтинги подтянуты к стартовому значению, счётчики матчей обнулены.[]
season-reset-hard = [lightgray]Все начинают заново со стартового рейтинга.[]
season-reset-none = [lightgray]Рейтинги сохранены; счётчики матчей обнулены.[]
season-title = Сезон { $number }
top-menu-scope-current = { $season } [lightgray]· до конца { $remaining }[]
top-menu-scope-past = { $season } [gray]· { $from } – { $to }[]
ladder-profile-standing = { $leagueIcon } [white]{ $league }[] [accent]{ $rating } ELO[]
ladder-profile-headline = [accent]{ $icon }[] [lightgray]{ $ladder }:[] { $standing }
ladder-profile-unplaced = [gray]в этом сезоне рейтинговых матчей нет[]
ladder-profile-matches = [lightgray]Матчи:[] [white]{ $matches }[]
ladder-profile-wins = [lightgray]Победы:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-firsts = [lightgray]1-е места:[] [white]{ $wins }[] [gray]({ $rate }%)[]
ladder-profile-top3 = [lightgray]Топ-3:[] [white]{ $top3 }[] [gray]({ $rate }%)[]
ladder-profile-rank = [lightgray]Место:[] [accent]#{ $rank }[]
ladder-profile-peak = [lightgray]Пик:[] [white]{ $rating }[]
ladder-profile-season = [lightgray]{ $season } · до конца [white]{ $remaining }[][]
ladder-profile-season-closing = [lightgray]{ $season } · подводятся итоги[]
ladder-profile-history = [gray]{ $season } — { $rank }, { $league }, { $rating } ELO[]
season-menu-title = Рейтинговые сезоны
season-menu-card-title = { $ladder } — { $season }
season-menu-ends = [lightgray]До конца [white]{ $remaining }[] ({ $date })[]
season-menu-closing = [lightgray]Сезон завершён, подводятся итоги.[]
season-menu-participants = [lightgray]Игроков в сезоне: [white]{ $count }[][]
season-menu-you = [lightgray]Вы:[] { $standing }
season-menu-previous = [lightgray]{ $season } — победители:[]
season-menu-podium-entry = [gold]{ $place }.[] [white]{ $name }[] [gray]—[] { $league } [accent]{ $rating }[]
season-menu-open-top = Таблица лидеров
season-menu-prizes = [lightgray]Призы этого сезона:[]
season-menu-prize-entry = [gold]{ $places }.[] [white]{ $prize }[]
season-menu-podium-prizes = [gray] · [gold]{ $prizes }[]
prize-grant-line = [lightgray]{ $season } · приз:[] [gold]{ $prize }[] [gray]({ $status })[]
prize-status-pending = ждёт выдачи
prize-status-granted = получен
prize-status-delivered = выдан
prize-status-failed = администратор разберётся
season-menu-empty = Рейтинговых сезонов пока нет.
pvp-hud-status = [accent]MiniPvP[] | [stat]Живые:[] { $teams } | [gray]{ $time }[]
pvp-you-spectator = [scarlet]Вы выбыли. Пожалуйста, дождитесь следующей игры.
pvp-upset = [accent]Сенсация![] { $team } победили, хотя по рейтингу их шанс был всего [accent]{ $chance }%[].

# MiniPvP guide (/pvp info)
pvp-guide-title = Как здесь играть
pvp-guide-subtitle = Обычный PvP Mindustry: команды строят базы и уничтожают ядра друг друга. Здесь собрано, чем этот сервер отличается и как считается рейтинг.
pvp-guide-hint = Открыть снова: [accent]/pvp info[]
pvp-guide-join-hint = [lightgray]Правила MiniPvP и рейтинг:[] [accent]/pvp info[]
pvp-guide-menu-button = Как играть в MiniPvP
pvp-guide-tab-round = Раунд
pvp-guide-tab-rules = Правила
pvp-guide-tab-rating = Рейтинг
pvp-guide-stat-minutes = минут идёт раунд
pvp-guide-stat-teams = команд в игре
pvp-guide-stat-players = игроков в командах
pvp-guide-stat-zone = тайлов вокруг ядра
pvp-guide-stat-unitcap = лимит юнитов
pvp-guide-stat-banned = блоков под запретом
pvp-guide-stat-start = рейтинг на старте
pvp-guide-stat-top = лучшие игроки
pvp-guide-stat-matches = история матчей

pvp-guide-now-title = Сейчас
pvp-guide-now-map = Карта: [accent]{ $map }[]
pvp-guide-now-players = { $count } { $count ->
        [one] игрок
        [few] игрока
        [many] игроков
       *[other] игрока
    }
pvp-guide-win-title = Как победить
pvp-guide-win-text = Уничтожь все ядра соперников. Побеждает последняя команда, у которой остались ядра и игроки. Команда, в которой никого не осталось, выбывает.
pvp-guide-out-title = Выбыл: смотришь до конца
pvp-guide-out-text =
    Твоя команда потеряла последнее ядро: ты наблюдаешь до следующего раунда.
    Вышел посреди раунда и вернулся: попадёшь в ту же команду.
pvp-guide-teams-title = Честные команды
pvp-guide-teams-text = В начале карты игроки делятся по рейтингу, чтобы у всех команд были примерно равные шансы. Кто зашёл позже, попадает в меньшую команду или в ту, которую он уравняет.
pvp-guide-commands-title = Команды
pvp-guide-cmd-info = это окно
pvp-guide-cmd-top = таблица лидеров
pvp-guide-cmd-season = сезон и призы
pvp-guide-cmd-matches = твои матчи и рейтинг за них
pvp-guide-cmd-rtv = голосовать за смену карты
pvp-guide-cmd-observer = смотреть со стороны

pvp-guide-zone-title = Не строй у чужого ядра
pvp-guide-zone-text = Ближе [accent]{ $tiles }[] тайлов к вражескому ядру строить нельзя. Чтобы продвинуться, сначала уничтожь это ядро.
pvp-guide-zone-polygon-title = Земля поделена между ядрами
pvp-guide-zone-polygon-text = Строить можно только там, где ближайшее ядро твоё. Чтобы занять чужую землю, уничтожь ядро, к которому она относится.
pvp-guide-unitcap-title = Лимит юнитов
pvp-guide-unitcap-text = Команда начинает с лимитом [accent]{ $cap }[], и каждое ядро поднимает его.
pvp-guide-unitcap-fixed-title = Лимит юнитов
pvp-guide-unitcap-fixed-text = У команды не больше [accent]{ $cap }[] юнитов, сколько бы ядер у неё ни было.
pvp-guide-multipliers-title = Другой баланс
pvp-guide-multipliers-text = На этой карте числа отличаются от обычных:
pvp-guide-rule-unit-damage = Урон юнитов
pvp-guide-rule-unit-health = Прочность юнитов
pvp-guide-rule-unit-cost = Цена юнитов
pvp-guide-rule-unit-build-speed = Скорость производства юнитов
pvp-guide-rule-block-damage = Урон построек
pvp-guide-rule-block-health = Прочность построек
pvp-guide-rule-build-cost = Цена построек
pvp-guide-rule-build-speed = Скорость строительства
pvp-guide-banned-blocks-title = Запрещённые постройки
pvp-guide-banned-units-title = Запрещённые юниты
pvp-guide-other-title = Ещё
pvp-guide-other-fog = Туман войны: видно только то, что видят твои постройки и юниты.
pvp-guide-other-capture = Уничтоженное ядро переходит к тому, кто его уничтожил.
pvp-guide-other-reactors = Реакторы не взрываются.
pvp-guide-vanilla-title = Обычные правила
pvp-guide-vanilla-text = На этой карте правила как в обычном PvP Mindustry.

pvp-guide-elo-title = Рейтинг ELO
pvp-guide-elo-text = Все начинают с [accent]{ $start }[]. Победа поднимает рейтинг, поражение опускает. Насколько, зависит от рейтинга твоей команды и соперников: победа над сильными даёт больше.
pvp-guide-leave-title = Выход не спасает от поражения
pvp-guide-leave-text = Если твоя команда проиграла, ты теряешь рейтинг полностью, даже если вышел или ушёл в наблюдатели раньше. Без потерь, только если ты пробыл в игре меньше [accent]{ $seconds }[] с.
pvp-guide-unrated-title = Когда рейтинг не меняется
pvp-guide-unrated-text =
    Раунд короче [accent]{ $seconds }[] с или в нём меньше [accent]{ $players }[] игроков с рейтингом: раунд не засчитывается.
    Победителю нужно отыграть хотя бы [accent]{ $winner }%[] раунда, иначе рейтинг не растёт.
    Зашёл поздно в проигравшую команду и отыграл меньше [accent]{ $late }%[] раунда: рейтинг не падает.
pvp-guide-seasons-title = Лиги и сезоны
pvp-guide-seasons-text = Рейтинг определяет лигу. Рейтинг идёт по сезонам: в конце сезона лучшие получают призы. Итоги каждого матча: [accent]/matches[].
# ==============================================================================
# Events & Notifications
# ==============================================================================
player-joined-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]присоединился.
player-joined-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]присоединился.
player-joined-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]присоединился.
player-joined-none = { $nickname } [accent]присоединился.

player-left-pid = { $nickname } [grey]#[white]{ $pid }[grey] [accent]покинул игру.
player-left-username = { $nickname } [grey]@[white]{ $username }[grey] [accent]покинул игру.
player-left-both = { $nickname } [accent]@{ $username } [grey]#[white]{ $pid }[grey] [accent]покинул игру.
player-left-none = { $nickname } [accent]покинул игру.

player-settings-identity-mode = [accent]Отображение идентификатора в оповещениях:[]
player-settings-identity-mode-pid = Только номер (#12)
player-settings-identity-mode-username = Только имя (@Steve)
player-settings-identity-mode-both = Имя и номер (@Steve #12)
player-settings-identity-mode-none = Скрыть все

notification-votekick-playtime =
    [accent]Поздравляем! Вы отыграли [lightgray]{ $votekickPlayTime }[] { $votekickPlayTime ->
        [one] минуту
        [few] минуты
        [many] минут
       *[other] минуты
    } и теперь можете начать голосование за кик игрока.
notification-global-chat-playtime =
    [accent]Поздравляем! Вы отыграли [lightgray]{ $globalChatPlayTime }[] { $globalChatPlayTime ->
        [one] минуту
        [few] минуты
        [many] минут
       *[other] минуты
    } и теперь можете писать в глобальный чат.
    [lightgray]Введите [accent]/g [gray]<сообщение...>[lightgray], чтобы отправить сообщение.
notification-admin-kick = { $admin }[accent] кикнул { $target }[].
notification-admin-wave-skip = { $admin }[accent] пропустил волну.
new-year-greeting = [gold]★[] [white]С Новым 2027 годом![]
new-year-midnight = [gold]★[] [white]В [accent]{ $zone }[] только что наступил 2027 год. С Новым годом![]
server-restart-countdown =
    Перезагрузка через { $seconds ->
        [one] { $seconds } секунду
        [few] { $seconds } секунды
        [many] { $seconds } секунд
       *[other] { $seconds } секунды
    }
like-map-success = [green]Вам понравилась эта карта!
like-map-changed = [green]Вы изменили мнение на лайк!
dislike-map-success = [orange]Вам не понравилась эта карта.
dislike-map-changed = [orange]Вы изменили мнение на дизлайк.
like-event-success = [green]Вам понравилось это событие!
like-event-changed = [green]Вы изменили мнение на лайк!
dislike-event-success = [orange]Вам не понравилось это событие.
dislike-event-changed = [orange]Вы изменили мнение на дизлайк.

# ==============================================================================
# Events (Server)
# ==============================================================================

commands-event-description = Меню управления событиями.
commands-events-description = Список всех событий на серверах.
event-events = События
event-menu-main = Основные события
event-menu-event = Событие
event-menu-create-start-default = Событие игрока { $playerName }
event-menu-create-start-map = Создать событие для этой карты
event-ui-title = События
event-ui-server-time = Время сервера: { $zone }
event-ui-tab-upcoming = Скоро
event-ui-tab-major = Крупные
event-ui-tab-past = Прошедшие
event-ui-tab-mine = Мои
event-ui-now-running = Идёт сейчас
event-ui-now-vote = Голосование
event-ui-empty-upcoming = Событий пока не запланировано. Создайте первое!
event-ui-empty-major = Крупных событий пока не запланировано.
event-ui-empty-past = Ещё ни одно событие не завершилось.
event-ui-empty-mine = Вы пока не создали ни одного события.
event-ui-create = Создать событие
event-ui-load-failed = Не удалось загрузить события. Попробуйте ещё раз.
event-ui-state-active = Идёт сейчас
event-ui-state-active-until = Идёт до { $time }
event-ui-state-finished = Завершено
event-ui-state-finished-at = Завершено { $date }
event-ui-state-unscheduled = Без даты
event-ui-major = Крупное
event-ui-major-hint = Отмечено звездой и собрано на отдельной вкладке
event-ui-temporary = Временное
event-ui-temporary-hint = Закончится само во время конца
event-ui-about = О событии
event-ui-no-description = Описания нет.
event-ui-author = Автор: { $author }
event-ui-created = Создано: { $date }
event-ui-map-schedule = Карта и расписание
event-ui-map-none = Карта не указана
event-ui-map-pick = Выберите карту
event-ui-planned-start = Начало: { $time }
event-ui-planned-end = Конец: { $time }
event-ui-started = Началось: { $time }
event-ui-ended = Завершилось: { $time }
event-ui-not-set = не задано
event-ui-open-map = Открыть карту
event-ui-rating = Оценка
event-ui-launch = Запуск
event-ui-launch-hint = Событие запускают сами игроки — голосованием. Оно начнётся со следующей сменой карты.
event-ui-launch-again = Это событие уже проводилось. Его можно запустить снова.
event-ui-launch-active = Событие идёт прямо сейчас.
event-ui-launch-voting = Идёт голосование: { $votes } из { $required }. Напишите y или n в чат.
event-ui-launch-busy = Сейчас идёт другое голосование. Дождитесь его конца.
event-ui-vote = Начать голосование
event-ui-vote-busy = Голосование уже идёт.
event-ui-vote-stopped = Голосование остановлено.
event-ui-force = Запустить сразу
event-ui-force-confirm = Точно запустить?
event-ui-stop = Остановить событие
event-ui-stop-confirm = Точно остановить?
event-ui-stop-vote = Остановить голосование
event-ui-stopped = Событие остановлено.
event-ui-to-list = К списку
event-ui-edit = Изменить
event-ui-editor-new = Новое событие
event-ui-editor-edit = Изменение события
event-ui-texts = Название и описание
event-ui-name = Название
event-ui-description = Описание
event-ui-description-hint = О чём это событие
event-ui-map = Карта
event-ui-schedule = Расписание и тип
event-ui-start = Начало
event-ui-end = Конец
event-ui-save = Сохранить
event-ui-saved = Событие сохранено.
event-ui-draft-restored = Ваше недописанное событие на месте.
event-ui-maps-title = Выбор карты
event-ui-to-editor = К редактору
event-ui-time-start = Начало события
event-ui-time-end = Конец события
event-ui-time-unset = Не задано
event-ui-time-unset-hint = Задайте стрелками или кнопкой ниже
event-ui-time-hours = { $value } ч
event-ui-time-minutes = { $value } мин
event-ui-time-now = Сейчас
event-ui-time-in-hour = Через час
event-ui-time-today-evening = Сегодня 20:00
event-ui-time-tomorrow-noon = Завтра 12:00
event-ui-time-plus-hour = +1 ч
event-ui-time-plus-three-hours = +3 ч
event-ui-time-plus-day = +1 день
event-ui-time-apply = Готово
event-ui-time-clear = Сбросить
event-ui-error-no-map = Сначала выберите карту.
event-ui-error-no-end = Временному событию нужно время конца.
event-ui-error-end-before-start = Конец должен быть позже начала.
event-ui-error-not-allowed = Вам нельзя менять это событие.
event-ui-error-gone = Этого события больше нет.
event-ui-error-save-failed = Не удалось сохранить событие. Попробуйте ещё раз.
vote-event-vote =
    { $nickname }[lightgray] проголосовал за смену текущего события на [orange]{ $name }[lightgray]. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
    Напишите [orange]y[] или [orange]n[], чтобы проголосовать.
vote-event-left = { $nickname }[lightgray] вышел. Его голос за смену события отменен. ([accent]{ $votes }[]/[accent]{ $votesRequired }[])
vote-event-fail = [lightgray]Голосование не прошло. Недостаточно голосов для смены события на [orange]{ $name }[].
vote-event-success = [orange]Голосование прошло. Событие [accent]{ $name }[] будет загружено при следующей смене карты.
vote-event-cancelled = [lightgray]Голосование за смену события на [orange]{ $name }[lightgray] было отменено администратором { $admin }.
event-end = Событие [green]{ $name }[] завершилось!
# ==============================================================================
# Errors
# ==============================================================================
error-access-denied = [scarlet]⚠ Доступ запрещен
error-ip-changed = [scarlet]⚠ Ваш IP адрес изменился. Привилегии администратора были отозваны.
error-player-not-found = [scarlet]Игрок не найден.
error-player-not-teammate = [scarlet]⚠ Игрок не в вашей команде
error-player-admin = [scarlet]⚠ Попытка выгнать администратора ⚠
error-already-voted = [scarlet]⚠ Вы уже проголосовали.
error-vote-linked = [scarlet]⚠ Связанный с вами аккаунт уже проголосовал. У связанных аккаунтов один голос на всех.
error-votekick-not-allowed = [scarlet]⚠ Этот аккаунт не может голосовать за кик игроков. Если это ошибка, напишите администрации.
error-votekick-checking = [scarlet]⚠ Ваш аккаунт ещё проверяется. Попробуйте через несколько секунд.
error-playtime-requirement =
    [scarlet]⚠ Вам нужно отыграть минимум { $time } { $time ->
        [one] минуту
        [few] минуты
        [many] минут
       *[other] минуты
    } для использования этой функции.
error-vote-yourself = [scarlet]⚠ Вы не можете голосовать за себя.
error-vote-in-progress = [scarlet]⚠ Голосование уже идет
error-no-voting = [scarlet]⚠ На данный момент голосование не проводится.
error-wave-vote-unavailable = [scarlet]⚠ Досрочный запуск новой волны доступен только в режимах с волнами.
error-map-not-event = [scarlet]⚠ Карта не относится к текущему событию.
error-map-not-found = [scarlet]⚠ Карта не найдена! [accent]Используйте [cyan]/maps[] для просмотра списка всех доступных карт
error-event-not-found = [scarlet]⚠ Событие не найдено! [accent]Используйте [cyan]/events[] для просмотра списка доступных событий.
error-wrong-period-format = [scarlet]⚠ Неправильный формат периода. Пример: 1h 30m, 30 ({ hours })
error-wrong-ban-period = [scarlet]⚠ Неправильный срок бана. Не больше { $days } дней, например 1d, 12h, 30m, или perm — навсегда.
error-admin-password-too-short = [scarlet]⚠ Пароль должен быть длиннее 8 символов
error-wrong-admin-password = [scarlet]⚠ Неправильный пароль
error-internal = [scarlet]Внутренняя ошибка сервера
error-processing-request = [scarlet]Произошла ошибка при обработке запроса.
error-no-access = [scarlet]⚠ Нет доступа.
error-nickname-too-long = [scarlet]⚠ Никнейм слишком длинный. Максимум { $max } видимых символов.
error-private-message-self = [scarlet]⚠ Нельзя отправить личное сообщение самому себе.
error-private-message-empty = [scarlet]⚠ Сообщение не может быть пустым.
error-private-message-too-long = [scarlet]⚠ Сообщение слишком длинное. Максимум { $max } символов.
error-private-message-cooldown = [scarlet]⚠ Подождите { DURATION($seconds) } перед отправкой следующего личного сообщения.
error-private-message-target-unavailable = [scarlet]⚠ Этот игрок сейчас недоступен для личных сообщений.
error-private-message-no-reply-target = [scarlet]⚠ Некому ответить в личных сообщениях.
error-private-message-not-found = [scarlet]⚠ Сообщение не найдено.
error-private-message-block-self = [scarlet]⚠ Нельзя заблокировать самого себя.
error-private-message-block-limit = [scarlet]⚠ Достигнут лимит блок-листа ({ $limit }).
ban-menu-duration-title = [orange]{ -xcore } - Длительность бана
ban-menu-duration-message = Введите длительность бана для { $nickname }. Например: 1d, 12h, 30m, perm
ban-menu-reason-title = [orange]{ -xcore } - Причина бана
ban-menu-reason-message = Введите причину бана для { $nickname }. Оставьте пустым для причины по умолчанию.
ban-menu-confirm-title = [orange]{ -xcore } - Подтверждение бана
ban-menu-confirm-content =
    [white]Игрок: { $nickname }[]
    [white]Длительность: [accent]{ $duration }[]
    [white]Причина: [accent]{ $reason }[]
ban-menu-confirm-action = [scarlet]Забанить игрока
error-invalid-syntax = [scarlet]⚠ Неверный синтаксис команды. Использование: [lightgray]/'{ $syntax }'.
error-argument-parse-generic = [scarlet]⚠ Ошибка аргумента.
exception-unexpected = [scarlet]⚠ Внутренняя ошибка при выполнении команды.
exception-invalid-argument = [scarlet]⚠ Неверный аргумент команды: '{ $cause }'.
exception-no-such-command = [scarlet]⚠ Неизвестная команда.
exception-no-permission = [scarlet]⚠ Доступ запрещен.
exception-invalid-sender = [scarlet]⚠ '{ $actual }' не может выполнить эту команду. Требуется: [lightgray]{ $expected }[].
exception-invalid-sender-list = [scarlet]⚠ '{ $actual }' не может выполнить эту команду. Допустимые отправители: [lightgray]{ $expected }[].
exception-invalid-syntax = [scarlet]⚠ Неверный синтаксис команды. Использование: [lightgray]/'{ $syntax }'.
argument-parse-failure-boolean = [scarlet]⚠ Не удалось распознать '{ $input }' как логическое значение (true/false).
argument-parse-failure-number = [scarlet]⚠ Число '{ $input }' вне допустимого диапазона [{ $min }, { $max }].
argument-parse-failure-char = [scarlet]⚠ '{ $input }' не является допустимым символом.
argument-parse-failure-enum = [scarlet]⚠ '{ $input }' недопустимая опция. Доступно: [lightgray]{ $acceptableValues }
argument-parse-failure-string = [scarlet]⚠ Неверный формат строки: '{ $input }'.
argument-parse-failure-uuid = [scarlet]⚠ Неверный формат UUID: '{ $input }'.
argument-parse-failure-regex = [scarlet]⚠ Ввод '{ $input }' не соответствует шаблону '{ $pattern }'.
argument-parse-failure-color = [scarlet]⚠ '{ $input }' не является допустимым цветом.
argument-parse-failure-duration = [scarlet]⚠ '{ $input }' не является допустимым форматом длительности.
argument-parse-failure-aggregate-missing = [scarlet]⚠ Отсутствует компонент '{ $component }'.
argument-parse-failure-aggregate-failure = [scarlet]⚠ Некорректный компонент '{ $component }': '{ $failure }'.
argument-parse-failure-either = [scarlet]⚠ Не удалось определить { $primary } или { $fallback } из '{ $input }'.
argument-parse-failure-flag-unknown = [scarlet]⚠ Неизвестный флаг: '{ $flag }'.
argument-parse-failure-flag-duplicate = [scarlet]⚠ Повторяющийся флаг: '{ $flag }'.
argument-parse-failure-flag-duplicate-flag = [scarlet]⚠ Повторяющийся флаг: '{ $flag }'.
argument-parse-failure-flag-no-flag-started = [scarlet]⚠ Флаг не был начат. Непонятно, что делать с '{ $input }'.
argument-parse-failure-flag-missing-argument = [scarlet]⚠ Отсутствует аргумент для флага: '{ $flag }'.
argument-parse-failure-flag-no-permission = [scarlet]⚠ У вас нет прав на использование флага '{ $flag }'.
argument-parse-failure-selector-syntax = [scarlet]⚠ Неверный селектор '{ $input }': [lightgray]{ $reason }
argument-parse-failure-selector-no-such-target = [scarlet]⚠ Под '{ $input }' ничего не подходит.
argument-parse-failure-selector-too-many-targets = [scarlet]⚠ Под '{ $input }' подходит несколько целей, а команде нужна одна.
argument-parse-failure-selector-denied = [scarlet]⚠ Селекторы здесь запрещены: [lightgray]{ $reason }
argument-parse-failure-selector-kind-not-allowed = [scarlet]⚠ Селектор '{ $kind }' здесь запрещён.
argument-parse-failure-selector-sender-required = [scarlet]⚠ Селектор '{ $kind }' можно использовать только в игре.
argument-parse-failure-selector-limit-exceeded = [scarlet]⚠ Селектор нашёл { $count } целей, лимит — { $limit }.
argument-parse-failure-team = [scarlet]⚠ Команда '{ $input }' не найдена.
argument-parse-failure-content = [scarlet]⚠ '{ $input }' не является допустимым { $type }.
argument-parse-failure-player-info = [scarlet]⚠ Нет записи об игроке '{ $input }'.
argument-parse-failure-player-info-ambiguous = [scarlet]⚠ '{ $input }' подходит под несколько записей игроков ({ $count }); укажите UUID.
argument-parse-failure-player-info-ip-denied = [scarlet]⚠ Искать игроков по IP можно только из консоли.
mindustry-sender-player-required = [scarlet]⚠ Эту команду могут использовать только игроки.
# ==============================================================================
# Button Status
# ==============================================================================
audit-menu-actions-open = Действия
audit-menu-tab-sanctions = Полученные санкции
audit-menu-tab-actions = Административные действия
audit-menu-filter-all = Все
audit-menu-filter-bans = Баны
audit-menu-filter-mutes = Муты
audit-menu-filter-warns = Варны
audit-menu-filter-other = Прочее
audit-menu-btn-back = Назад к истории
audit-menu-btn-copy-id = Копировать ID
audit-menu-copy-id-success = ID записи отправлен в чат
audit-menu-field-id = ID записи
audit-menu-page = Стр. { $page }
audit-menu-details-unavailable = Запись недоступна.
audit-menu-field-target = Игрок
audit-menu-field-actor = Кто выполнил
audit-menu-field-server = Сервер
audit-menu-field-reason = Причина
audit-menu-section-time = Время
audit-menu-field-occurred = Когда
audit-menu-field-duration = Длительность
audit-menu-field-expires = Истекает
audit-menu-status-active = АКТИВНО
audit-menu-status-expired = ИСТЕКЛО
audit-menu-status-permanent = НАВСЕГДА
audit-menu-history-empty = Для этого игрока пока нет записей аудита.
audit-menu-history-hint = Выберите запись ниже, чтобы посмотреть детали.
audit-menu-actions-empty = Для этого игрока пока нет действий аудита.
audit-menu-actions-hint = Выберите запись ниже, чтобы посмотреть, что делал этот игрок.
audit-menu-unknown-actor = Неизвестно
audit-menu-unknown-target = Неизвестно
audit-menu-reason-unspecified = Не указано
audit-menu-duration-permanent = Постоянно
audit-menu-action-ban = Бан
audit-menu-action-unban = Разбан
audit-menu-action-mute = Мут
audit-menu-action-unmute = Размут
audit-menu-action-warn = Предупреждение
audit-menu-action-kick = Кик
audit-menu-action-note = Заметка
audit-menu-action-quarantine = Карантин
audit-menu-action-unquarantine = Снятие карантина
# ==============================================================================
# Miscellaneous
# ==============================================================================
hours = часы
days = дни
success = [green]Успешно
empty = [accent]Пусто
never = Никогда
save = Сохранить
close = [scarlet]Закрыть
previous = [accent]« Предыдущая
next = [accent]Следующая »
cancel = Отмена
back = Назад
yes = Да
no = Нет
test = Тест
site = Сайт
discord = Discord
github = GitHub
donatello = Donatello
weblate = Weblate
discord-red-vs-blue = RedVSBlue
auto = Авто
on = Включено
off = Выключено
error-command-disabled = [scarlet]⚠ Команда [accent]/{ $command }[scarlet] отключена на этом сервере.
error-feature-disabled = [scarlet]⚠ Эта функция отключена на этом сервере.
none = Нет
unknown = Неизвестно
error-nickname-badge-glyph = [scarlet]⚠ Пользовательский ник не может содержать зарезервированные иконки бейджей.

# Серверный браузер (/servers)
player-servers-title = ИГРОВЫЕ СЕРВЕРЫ XCORE
player-servers-cat-all = Все
player-servers-cat-attack = Нападение
player-servers-cat-pvp = PvP
player-servers-cat-survival = Выживание
player-servers-cat-special = Спец
player-servers-hint = Нажмите на сервер для подключения
player-servers-refresh = Обновить
player-servers-already-connected = [gold]● Вы уже подключены к этому серверу!
player-servers-transferring = [accent]Переключение на сервер [white]{ $server }[]...
player-servers-full = [scarlet]Сервер { $server } заполнен! Подождите освобождения слота.
player-servers-offline = [scarlet]Сервер { $server } сейчас оффлайн.
player-servers-not-found = [scarlet]Сервер '{ $server }' не найден.
player-servers-empty-category = [lightgray]В этой категории нет доступных серверов.[]
player-servers-online-summary = [green]● { $players } [gray]в игре[] [darkgray]|[] [sky]{ $servers } [gray]онлайн[]
player-servers-badge-current = [gold]● ВЫ ЗДЕСЬ[]
player-servers-offline-badge = [darkgray]● ОФФЛАЙН[]
player-servers-capacity-full = [scarlet]● { $players }/{ $max } МЕСТ НЕТ[]
player-servers-capacity-normal = [green]● { $players }/{ $max } { $bar }
player-servers-card-current = [lightgray]Вы подключены к этому серверу[]
player-servers-card-wave = [darkgray]|[] [accent]Волна { $wave }[]
player-servers-card-empty = [sky]Будьте первым! Запустите сессию[]
player-servers-card-map = [gray]Карта:[] [white]{ $map }[]
player-servers-card-mode = [gray]Режим:[] [white]{ $mode }[]

announcement-hub =
    [gold]★ [accent]Серверы XCore [lightgray]» [white]Наскучила эта игра?
    [lightgray]Откройте навигатор серверов командой [accent]/hub[lightgray]!
announcement-discord =
    [gold]★ [accent]Сообщество XCore [lightgray]» [white]Хотите общаться и следить за новостями?
    [lightgray]Присоединяйтесь к нашему Discord: [accent]/discord[lightgray]!
announcement-help =
    [gold]★ [accent]Помощь XCore [lightgray]» [white]Нужны все доступные команды?
    [lightgray]Используйте [accent]/help[lightgray], чтобы ознакомиться со всеми командами!
announcement-report =
    [gold]★ [accent]Жалобы XCore [lightgray]» [white]Кто-то гриферит или нарушает правила?
    [lightgray]Пожалуйтесь командой [accent]/report[lightgray] — администрация разберётся!

announcement-friends =
    [gold]★ [accent]Друзья XCore [lightgray]» [white]Сыграли с кем-то хорошую катку?
    [lightgray]Добавьте его в [accent]/friends[lightgray]: будет видно, на каком он сервере, и можно зайти к нему в одно нажатие.

error-only-players = [scarlet]⚠ Эту команду могут использовать только игроки.

player-settings-username-editable = [gold]★ Имя пользователя (Награда за событие):[]
player-settings-username-hint = Введите уникальное имя (4-32 симв.)...
player-settings-username-locked = [gray]Имя пользователя:[] [accent]@{ $username }[] [darkgray](Заблокировано)[]
player-settings-username-none = [gray]Имя пользователя: [darkgray]Не установлено (Выиграйте в событии)[]

error-username-empty = Имя пользователя не может быть пустым!
error-username-length = Длина имени пользователя должна быть от 4 до 32 символов!
error-username-invalid-chars = Имя пользователя может содержать только латинские буквы, цифры и знак подчеркивания!
error-username-taken = Это имя пользователя уже занято другим игроком!

# ==============================================================================
# Permission nodes
# ==============================================================================
permission-mindustry-admin = Встроенное меню администратора игры и пропуск волн
permission-xcore-moderation-mute = Выдавать мут
permission-xcore-moderation-unmute = Снимать мут
permission-xcore-moderation-warn = Выдавать варны
permission-xcore-moderation-unwarn = Снимать варны
permission-xcore-moderation-kick = Кикать игроков
permission-xcore-moderation-alts = Видеть связанные аккаунты и узнавать о новых аккаунтах забаненных
permission-xcore-moderation-ban = Банить игроков
permission-xcore-moderation-unban = Снимать баны
permission-xcore-moderation-audit-others = Смотреть историю модерации других игроков
permission-xcore-moderation-votekick-immune = Нельзя выгнать голосованием
permission-xcore-admin-tp = Телепортировать игроков
permission-xcore-admin-broadcast = Отправлять объявления всем
permission-xcore-admin-kill = Убивать юнитов и игроков
permission-xcore-admin-heal = Лечить юнитов и игроков
permission-xcore-admin-set-team = Менять команду игрока
permission-xcore-maps-force-rtv = Менять карту без голосования
permission-xcore-maps-force-vnw = Пропускать волну без голосования
permission-xcore-votes-cancel = Отменять идущее голосование
permission-xcore-events-create-major = Создавать крупные ивенты
permission-xcore-events-edit-others = Редактировать чужие ивенты
permission-xcore-events-force-vote = Запускать ивент без голосования
permission-xcore-events-stop = Останавливать идущий ивент
permission-xcore-players-settings-others = Менять настройки других игроков
permission-xcore-players-private-info = Видеть приватные данные игроков, например IP-адреса
permission-xcore-bypass-playtime = Не учитывать требования к наигранному времени в командах
permission-xcore-permissions-inspect = Смотреть, у кого какие права
permission-xcore-permissions-manage = Менять роли и права

error-target-outranks = [scarlet]⚠ Нельзя применить это к игроку, чья роль не ниже вашей.
perm-me-header = [accent]Ваши роли здесь (вес [white]{ $weight }[accent]):
perm-me-none = [lightgray] - нет
perm-me-logged-in = [green]Вы вошли как стафф.
perm-me-not-logged-in = [yellow]Вы не вошли как стафф. Используйте [white]/login <пароль>[yellow].
perm-me-stale = [scarlet]Права стаффа приостановлены: сервер не смог их обновить. Они вернутся сами.

help-ui-search-hint = Поиск по командам, алиасам и описаниям
help-ui-search-empty = [lightgray]По вашему запросу команды не найдены.[]

match-history-title = История матчей
match-history-rank = #{ $rank } в сезоне
match-history-form = Последние { $count }:
match-history-empty = Здесь появятся ваши рейтинговые матчи.
match-history-since = История ведётся с { $date }.
match-history-load-failed = Не удалось загрузить историю матчей. Попробуйте чуть позже.
match-history-back-to-list = К списку
match-history-your-result = Ваш результат
match-history-places = Места
match-history-team-title = { $place } место · { $team } · средний { $average }
match-history-time-now = только что
match-history-time-minutes = { $count } мин назад
match-history-time-hours = { $count } ч назад
match-history-time-yesterday = вчера
match-history-outcome-win = [lime]Победа[]
match-history-outcome-loss = [scarlet]Поражение[]
match-history-outcome-unrated = [lightgray]Без рейтинга[]
match-history-outcome-uncounted = [lightgray]Не засчитан[]
match-history-lineup = { $own } на { $other }
match-history-team-place = { $place } место из { $teams } команд
match-history-place = #{ $place } из { $players }
match-history-counted = Засчитан: { $reason }
match-history-not-counted = Не засчитан: { $reason }
match-history-counted-share = Засчитано { $percent }% матча
match-history-reason-winner = победа
match-history-reason-defeated = поражение
match-history-reason-short-play = сыграл меньше половины матча
match-history-reason-late-join = зашёл в конце
match-history-reason-left-at-once = почти сразу вышел
match-history-reason-match-unrated = матч без рейтинга
match-history-reason-unknown = причина не записана
match-history-skip-not-enough-players = мало игроков
match-history-skip-admin-stop = остановлен администратором
match-history-skip-technical-error = техническая ошибка
match-history-skip-unknown = без рейтинга
match-history-finish-surrender = сдачей
match-history-finish-timeout = по таймеру
match-history-finish-admin-stop = остановлен администратором
match-history-finish-technical-error = техническая ошибка

# Discord submission attribution; the declared creator is supplied by the uploader.
map-upload-file-author = Автор из файла: { $author }
map-upload-creator = Указанный автор: { $person }
map-upload-submitter = Добавил через Discord: { $person }
map-upload-date = Загружена: [lightgray]{ $date }[] (UTC)
map-upload-fixed-by = Исправил(а): { $person }
map-upload-review = Заявка №{ $case }, ревизия { $revision }

map-upload-current-creator = [accent]{ $map }[] — { $creator }

discord-link-menu-website = Открыть сайт аккаунта
commands-discord-link-website = [accent]Подтвердите привязку на сайте:[] { $url }
# ==============================================================================
# Admin commands (tp, heal, kill, alert, announcement)
# ==============================================================================
admin-cmd-tp-not-in-game = [scarlet]Чтобы телепортироваться, нужно быть в игре и управлять юнитом.
admin-cmd-tp-target-no-unit = [scarlet]У выбранного игрока нет юнита.
admin-cmd-tp-not-below = [scarlet]Нельзя телепортироваться к игроку, чья роль не ниже вашей.
admin-cmd-tp-done = [accent]Вы телепортированы к [white]{ $player }
admin-cmd-bring-not-in-game = [scarlet]Чтобы перенести игроков к себе, нужно быть в игре и управлять юнитом.
admin-cmd-bring-done = [accent]Перенесено к вам игроков: [green]{ $count }[accent].
admin-cmd-tp-destination-no-unit = [scarlet]У игрока-цели нет юнита.
admin-cmd-tpto-done = [accent]Телепортировано игроков: [green]{ $count }[accent], к [white]{ $player }
admin-cmd-tp-invalid-coordinates = [scarlet]Неверные координаты: { $x }, { $y }
admin-cmd-tppos-done = [accent]Телепортировано игроков: [green]{ $count }[accent], в точку ([white]{ $x }, { $y }[accent]).
admin-cmd-heal-no-unit = [scarlet]Чтобы вылечиться, нужен юнит.
admin-cmd-heal-self-done = [accent]Ваш юнит полностью вылечен.
admin-cmd-heal-done = [accent]Вылечено юнитов: [green]{ $count }[accent].
admin-cmd-killunits-done = [accent]Уничтожено юнитов: [green]{ $count }[accent].
admin-cmd-kill-done = [accent]Убито игроков: [green]{ $count }[accent].
admin-cmd-suicide-no-unit = [scarlet]Чтобы уничтожить свой юнит, он должен у вас быть.
admin-cmd-suicide-done = [accent]Ваш юнит уничтожен.
admin-cmd-alert-message = [gold][Оповещение][white] { $message }
admin-cmd-alert-done = [accent]Оповещение отправлено игрокам: [green]{ $count }[accent].
admin-cmd-toast-done = [accent]Уведомление отправлено игрокам: [green]{ $count }[accent].
admin-cmd-announcement-list = [accent]Активные объявления ([gold]{ $count }[accent]): [white]{ $keys } [gray](use_custom_list={ $custom })
admin-cmd-announcement-sent = [accent]Объявление [white]'{ $key }'[accent] отправлено игрокам: [green]{ $count }[accent].
admin-cmd-announcement-rotated = [accent]Отправлено объявление из ротации: [white]'{ $key }'[accent].
admin-cmd-announcement-skipped = [scarlet]Объявление пропущено (выключено, нет игроков или игра не идёт).

# Materialized player statistics
player-stats-rebuilding = Статистика пересчитывается.
player-stats-participation = Уходы: { $left } · Серия побед: { $streak }
player-stats-recent = Последние матчи
player-stats-outcome-win = Победа
player-stats-outcome-loss = Поражение
player-stats-outcome-left = Уход
player-stats-outcome-not_counted = Не засчитано
player-stats-tile-games = игр
player-stats-tile-wins = побед
player-stats-tile-left = уходов
player-stats-tile-time = в матчах
player-stats-win-hint = Победа в выживании — до последней волны, в Hexed — только 1-е место
player-stats-mode-pvp = PvP
player-stats-mode-survival = Выживание
player-stats-mode-hexed = Hexed
player-stats-mode-tower-defense = Tower Defense
player-stats-mode-rvsb = Red vs Blue
player-stats-mode-other = Ивенты и другое
player-stats-building = Строительство
player-stats-row-games = Игр
player-stats-row-wins = Побед
player-stats-row-left = Уходов
player-stats-row-best-streak = Лучшая серия
player-stats-row-time = В матчах
player-stats-row-completed = Доиграно
player-stats-row-last-wave = До последней волны
player-stats-row-waves = Волны: макс · ср
player-stats-row-firsts = 1-х мест
player-stats-row-best-place = Лучшее место · топ-3
player-stats-row-built = Построено
player-stats-row-deconstructed = Разобрано
player-stats-today = сегодня { $time }
player-stats-yesterday = вчера { $time }

# Друзья
friend-request-sent = [accent]Заявка в друзья отправлена: [white]{ $target } [gray]#{ $pid }[][accent].
friend-accepted = [lime]Вы с [white]{ $target } [gray]#{ $pid }[][lime] теперь друзья.
friend-declined = [lightgray]Заявка от [white]{ $target } [gray]#{ $pid }[][lightgray] отклонена.
friend-cancelled = [lightgray]Заявка для [white]{ $target } [gray]#{ $pid }[][lightgray] отменена.
friend-removed = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] больше не в друзьях.
friend-already = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] уже у вас в друзьях.
friend-already-requested = [lightgray]Вы уже отправили заявку [white]{ $target } [gray]#{ $pid }[][lightgray].
friend-no-request = [lightgray]Между вами и [white]{ $target } [gray]#{ $pid }[][lightgray] нет заявки.
friend-not-friends = [scarlet][white]{ $target } [gray]#{ $pid }[][scarlet] не у вас в друзьях.
friend-you-blocked = [scarlet]Вы заблокировали [white]{ $target } [gray]#{ $pid }[][scarlet]. Сначала разблокируйте в [white]/inbox[scarlet].
friend-requests-closed = [scarlet][white]{ $target } [gray]#{ $pid }[][scarlet] не принимает заявки в друзья.
friend-their-limit = [scarlet]У [white]{ $target } [gray]#{ $pid }[][scarlet] слишком много друзей.
friend-limit = [scarlet]У вас уже { $limit } друзей — это максимум.
friend-too-many-requests = [scarlet]У вас { $limit } заявок без ответа. Сначала отмените часть.
friend-self = [scarlet]Нельзя добавить самого себя.
friend-offline = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] не в сети.
friend-server-hidden = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] не показывает, где играет.
friend-joining = [accent]Переходим к [white]{ $target } [gray]#{ $pid }[][accent]...
friend-invite-sent = [accent]Приглашение отправлено: [white]{ $target } [gray]#{ $pid }[][accent].
friend-invite-here = [lightgray][white]{ $target } [gray]#{ $pid }[][lightgray] уже на этом сервере.
friend-invite-cooldown = [lightgray]Подождите { $seconds } с, прежде чем звать снова.
friend-settings-saved = [lime]Сохранено.
friend-notice-online = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] в сети.
friend-notice-online-here = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] зашёл на этот сервер.
friend-notice-online-on = [#98d982][white]{ $name } [gray]#{ $pid }[][#98d982] играет на [white]{ $server }[]. [lightgray]/join #{ $pid }[]
friend-notice-moved = [lightgray][white]{ $name } [gray]#{ $pid }[][lightgray] перешёл на [white]{ $server }[].
friend-notice-request = [accent][white]{ $name } [gray]#{ $pid }[][accent] хочет дружить. [white]/friend accept #{ $pid }[] или [white]/friends[]
friend-notice-accepted = [lime][white]{ $name } [gray]#{ $pid }[][lime] принял вашу заявку в друзья.
friend-notice-invite = [accent][white]{ $name } [gray]#{ $pid }[][accent] зовёт вас на [white]{ $server }[]. [white]/join #{ $pid }[]
friend-notice-pending = [accent]Заявок в друзья: { $count }. [white]/friends[]
friends-menu-title = Друзья
friends-menu-online = { $online } в сети из { $total }
friends-menu-tab-friends = Друзья
friends-menu-tab-add = Добавить
friends-menu-tab-requests = Заявки
friends-menu-tab-settings = Приватность
friends-menu-empty = Друзей пока нет. Добавить игроков можно на вкладке «Добавить».
friends-menu-add-hint = Игроки на этом сервере. Нажмите на игрока, чтобы отправить заявку. Если человек на другом сервере: /friend add <ник>.
friends-menu-add-empty = Здесь некого добавить. Если человек на другом сервере: /friend add <ник>.
friends-menu-here = На этом сервере
friends-menu-online-somewhere = В сети
friends-menu-offline = Не в сети
friends-menu-seen = Был(а) { $when }
friends-menu-join = Зайти
friends-menu-invite = Позвать
friends-menu-remove = Удалить
friends-menu-remove-confirm = Нажмите ещё раз
friends-menu-no-requests = Заявок нет.
friends-menu-incoming = Хотят дружить
friends-menu-outgoing = Отправленные
friends-menu-accept = Принять
friends-menu-decline = Отклонить
friends-menu-cancel = Отменить
friends-menu-sent = { $when }
friends-menu-refresh = Обновить
friends-menu-visibility = Что видят друзья
friends-menu-visibility-server = Сервер
friends-menu-visibility-online = Только «в сети»
friends-menu-visibility-hidden = Ничего
friends-menu-visibility-server-hint = Друзья видят, на каком вы сервере, и могут зайти к вам.
friends-menu-visibility-online-hint = Друзья видят, что вы в сети, но не где.
friends-menu-visibility-hidden-hint = Для друзей вы не в сети.
friends-menu-requests = Заявки в друзья
friends-menu-requests-on = Принимать
friends-menu-requests-off = Не принимать
friends-menu-notices = Уведомления
friends-menu-notices-all = Все
friends-menu-notices-invites = Заявки и приглашения
friends-menu-notices-off = Выключены
friends-time-now = только что
friends-time-minutes = { $count } мин назад
friends-time-hours = { $count } ч назад
friends-time-days = { $count } д назад
