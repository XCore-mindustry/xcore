## Баны, муты и варны: ответы команд персонала, кнопки под логами, /audit, /bans, /search,
## /player и /online. Здесь же используются идентификаторы "stats-" и "reports-".

moderation-pid = PID
moderation-reason = Причина
moderation-reason-details = Подробности или своя причина
moderation-no-reason = Не указана
moderation-duration = Срок
moderation-duration-example-ban = 1d, 2w, 1y, perm
moderation-duration-example-mute = 10m, 1h, 7d
moderation-expires = Истекает
moderation-was-to-expire = Должен был истечь
moderation-permanent = Навсегда
moderation-in-force = Действует сейчас
moderation-history = Раньше
moderation-no-history = Наказаний не было.

moderation-ban-title = Бан { $player }
moderation-mute-title = Мут { $player }
moderation-warn-title = Варн { $player }

moderation-banned = Игрок `{ $player }` забанен до { $until }
moderation-banned-permanently = Игрок `{ $player }` забанен навсегда
moderation-muted = Игрок `{ $player }` замучен до { $until }
moderation-pardoned = Игрок `{ $player }` помилован

moderation-undo = Отменить
moderation-mute-undone = Мут игрока { $player } отменён.
moderation-mute-not-undone = Этот мут игрока { $player } уже не действует: он истёк, снят или заменён другим.
moderation-not-your-action = Эти кнопки доступны только модератору, который начал действие.

moderation-ban-lifted-title = Бан снят: { $player }
moderation-mute-lifted-title = Мут снят: { $player }
moderation-ban-given-by = Кто забанил
moderation-mute-given-by = Кто замутил
moderation-lifted-by = Кто снял

moderation-ip-released-title = С бана { $ban } снят IP
moderation-ip-released = IP игрока `{ $player }` этим баном больше не заблокирован, UUID остаётся забаненным.
moderation-ip-free = Игроки с этого адреса снова могут зайти.
moderation-ip-still-banned = IP всё ещё забанен
moderation-ip-held-by = Тот же IP в других банах: { $bans }

# Отказы

moderation-no-active-ban = Активный бан не найден
moderation-no-active-mute = Активный мут не найден
moderation-bad-ban-number = Укажите номер бана, например `B-123` или `123`.
moderation-bad-duration = Неверный срок. Примеры: 10m, 1h, 1d, 1w, 1y.
moderation-no-uuid = У игрока не записан UUID, поэтому это невозможно.
moderation-no-identifiers = У игрока не записаны ни UUID, ни IP, поэтому это невозможно.
moderation-already-processed = Это уже сделано только что.
moderation-maybe-done = Что-то пошло не так, но действие могло выполниться. Прежде чем повторять, проверьте игрока в `/player`.
moderation-ban-has-no-ip = В этом бане нет IP.
moderation-ban-has-no-uuid = В этом бане нет UUID: без IP он никого не заблокирует. Снимите бан целиком.

# Готовые сроки для /ban и /mute

moderation-period-10m = 10 минут
moderation-period-30m = 30 минут
moderation-period-1h = 1 час
moderation-period-6h = 6 часов
moderation-period-1d = 1 день
moderation-period-3d = 3 дня
moderation-period-1w = 1 неделя
moderation-period-2w = 2 недели
moderation-period-30d = 1 месяц
moderation-period-90d = 3 месяца
moderation-period-1y = 1 год
moderation-period-perm = навсегда

# Кнопки под логами банов и мутов

sanction-button-history = История
sanction-button-lift-ban = Снять бан
sanction-button-lift-mute = Снять мут
sanction-button-term = Изменить срок
sanction-confirm-lift-ban = Снять бан с игрока `{ $player }`? Истекает: { $until }. Причина: `{ $reason }`
sanction-confirm-lift-mute = Снять мут с игрока `{ $player }`? Истекает: { $until }. Причина: `{ $reason }`
sanction-lifted-ban = Бан игрока `{ $player }` снят.
sanction-lifted-mute = Мут игрока `{ $player }` снят.
sanction-term-title = Изменить срок
sanction-term-label = Новый срок, считая с этой минуты
sanction-log-lifted = Снял
sanction-log-changed = Изменил срок

# /audit

audit-title-target = История • { $player }
audit-title-actor = Действия • { $player }
audit-none-target = Записей нет.
audit-none-actor = Действий нет.
audit-entry-target =
    Кто: `{ $name }`
    Причина: `{ $reason }`
    ID записи: `{ $id }`
audit-entry-actor =
    Кого: `{ $name }`
    Причина: `{ $reason }`
    ID записи: `{ $id }`
audit-unknown-time = Время неизвестно

# /bans

bans-title = Баны
bans-none = Банов не найдено.
bans-pid = PID: `{ $pid }`
bans-admin = Админ: { $admin }
bans-reason = Причина: { $reason }
bans-expires = Разбан: { $until }
bans-filter = фильтр: { $name }

# /search

search-title = Поиск: «{ $name }»
search-none = Игроки не найдены.
search-played = в игре `{ $time }`
search-online = 🟢 в сети
search-open = Открыть профиль…

# /player и меню правого клика

player-cases = Обращения
player-case = { $case } · { $kind } · { $status }
player-no-cases = Нет.
player-other-accounts = Другие привязанные аккаунты
player-button-warn = Варн
player-button-warns = Список варнов
player-button-alts = Связанные аккаунты
player-button-profile = Профиль
menu-profile = Профиль XCore
menu-punishments = Наказания
menu-report = Пожаловаться

# /online

online-title = Кто сейчас играет
online-nobody = Сейчас на серверах никого нет.
online-unknown-server = Такого сервера нет в сети.
online-no-names = Показать некого.
online-elsewhere = В сети, сервер не показан
online-more = …и ещё { $count }
