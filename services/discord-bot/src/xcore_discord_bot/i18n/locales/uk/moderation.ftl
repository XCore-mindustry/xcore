## Бани, мути та варни: відповіді команд персоналу, кнопки під логами, /audit, /bans, /search,
## /player та /online. Тут же використовуються ідентифікатори "stats-" і "reports-".

moderation-pid = PID
moderation-reason = Причина
moderation-reason-details = Подробиці або своя причина
moderation-no-reason = Не вказана
moderation-duration = Строк
moderation-duration-example-ban = 1d, 2w, 1y, perm
moderation-duration-example-mute = 10m, 1h, 7d
moderation-expires = Спливає
moderation-was-to-expire = Мав спливти
moderation-permanent = Назавжди
moderation-in-force = Діє зараз
moderation-history = Раніше
moderation-no-history = Покарань не було.

moderation-ban-title = Бан { $player }
moderation-mute-title = Мут { $player }
moderation-warn-title = Варн { $player }

moderation-banned = Гравця `{ $player }` забанено до { $until }
moderation-banned-permanently = Гравця `{ $player }` забанено назавжди
moderation-muted = Гравця `{ $player }` замучено до { $until }
moderation-pardoned = Гравця `{ $player }` помилувано

moderation-undo = Скасувати
moderation-mute-undone = Мут гравця { $player } скасовано.
moderation-mute-not-undone = Цей мут гравця { $player } вже не діє: він сплив, знятий або замінений іншим.
moderation-not-your-action = Ці кнопки доступні лише модератору, який почав дію.

moderation-ban-lifted-title = Бан знято: { $player }
moderation-mute-lifted-title = Мут знято: { $player }
moderation-ban-given-by = Хто забанив
moderation-mute-given-by = Хто замутив
moderation-lifted-by = Хто зняв

moderation-ip-released-title = З бану { $ban } знято IP
moderation-ip-released = IP гравця `{ $player }` цим баном більше не заблоковано, UUID лишається забаненим.
moderation-ip-free = Гравці з цієї адреси знову можуть зайти.
moderation-ip-still-banned = IP досі забанено
moderation-ip-held-by = Той самий IP в інших банах: { $bans }

# Відмови

moderation-no-active-ban = Активний бан не знайдено
moderation-no-active-mute = Активний мут не знайдено
moderation-bad-ban-number = Вкажіть номер бану, наприклад `B-123` або `123`.
moderation-bad-duration = Неправильний строк. Приклади: 10m, 1h, 1d, 1w, 1y.
moderation-no-uuid = У гравця не записано UUID, тому це неможливо.
moderation-no-identifiers = У гравця не записано ні UUID, ні IP, тому це неможливо.
moderation-already-processed = Це щойно вже зроблено.
moderation-maybe-done = Щось пішло не так, але дія могла виконатися. Перш ніж повторювати, перевірте гравця в `/player`.
moderation-ban-has-no-ip = У цьому бані немає IP.
moderation-ban-has-no-uuid = У цьому бані немає UUID: без IP він нікого не заблокує. Зніміть бан повністю.

# Готові строки для /ban і /mute

moderation-period-10m = 10 хвилин
moderation-period-30m = 30 хвилин
moderation-period-1h = 1 година
moderation-period-6h = 6 годин
moderation-period-1d = 1 день
moderation-period-3d = 3 дні
moderation-period-1w = 1 тиждень
moderation-period-2w = 2 тижні
moderation-period-30d = 1 місяць
moderation-period-90d = 3 місяці
moderation-period-1y = 1 рік
moderation-period-perm = назавжди

# Кнопки під логами банів і мутів

sanction-button-history = Історія
sanction-button-lift-ban = Зняти бан
sanction-button-lift-mute = Зняти мут
sanction-button-term = Змінити строк
sanction-confirm-lift-ban = Зняти бан із гравця `{ $player }`? Спливає: { $until }. Причина: `{ $reason }`
sanction-confirm-lift-mute = Зняти мут із гравця `{ $player }`? Спливає: { $until }. Причина: `{ $reason }`
sanction-lifted-ban = Бан гравця `{ $player }` знято.
sanction-lifted-mute = Мут гравця `{ $player }` знято.
sanction-term-title = Змінити строк
sanction-term-label = Новий строк, рахуючи від цієї хвилини
sanction-log-lifted = Зняв
sanction-log-changed = Змінив строк

# /audit

audit-title-target = Історія • { $player }
audit-title-actor = Дії • { $player }
audit-none-target = Записів немає.
audit-none-actor = Дій немає.
audit-entry-target =
    Хто: `{ $name }`
    Причина: `{ $reason }`
    ID запису: `{ $id }`
audit-entry-actor =
    Кого: `{ $name }`
    Причина: `{ $reason }`
    ID запису: `{ $id }`
audit-unknown-time = Час невідомий

# /bans

bans-title = Бани
bans-none = Банів не знайдено.
bans-pid = PID: `{ $pid }`
bans-admin = Адмін: { $admin }
bans-reason = Причина: { $reason }
bans-expires = Розбан: { $until }
bans-filter = фільтр: { $name }

# /search

search-title = Пошук: «{ $name }»
search-none = Гравців не знайдено.
search-played = у грі `{ $time }`
search-online = 🟢 у мережі
search-open = Відкрити профіль…

# /player та меню правого кліку

player-cases = Звернення
player-case = { $case } · { $kind } · { $status }
player-no-cases = Немає.
player-other-accounts = Інші прив'язані акаунти
player-button-warn = Варн
player-button-warns = Список варнів
player-button-alts = Пов'язані акаунти
player-button-profile = Профіль
menu-profile = Профіль XCore
menu-punishments = Покарання
menu-report = Поскаржитися

# /online

online-title = Хто зараз грає
online-nobody = Зараз на серверах нікого немає.
online-unknown-server = Такого сервера немає в мережі.
online-no-names = Показати нікого.
online-elsewhere = У мережі, сервер не показано
online-more = …і ще { $count }
