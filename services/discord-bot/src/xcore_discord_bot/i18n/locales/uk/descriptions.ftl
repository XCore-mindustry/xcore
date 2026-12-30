## Описи слеш-команд та їхніх параметрів. Ідентифікатори описані в i18n/translator.py.
## Не довші за 100 символів: довший опис Discord не прийме.

cmd-audit-description = Історія покарань і дій
cmd-audit-target-description = Що робили з гравцем
cmd-audit-target-param-player_id-description = ID гравця
cmd-audit-actor-description = Що гравець робив як модератор
cmd-audit-actor-param-player_id-description = ID гравця

cmd-stats-description = Профіль гравця; якщо нікого не вказати — ваш прив'язаний акаунт
cmd-stats-param-player_id-description = ID гравця, нік або @username
cmd-stats-param-user-description = Користувач Discord із прив'язаним ігровим акаунтом

cmd-servers-description = Показати всі працюючі сервери Mindustry

cmd-online-description = Хто зараз грає на серверах
cmd-online-param-server-description = Лише цей сервер

cmd-admin-description = Видача та зняття ролей персоналу
cmd-admin-add-description = Видати гравцеві роль персоналу (staff.manage)
cmd-admin-add-param-player_id-description = ID гравця
cmd-admin-add-param-role-description = Роль із permissions.toml, нижча за вашу
cmd-admin-remove-description = Зняти з гравця роль персоналу (staff.manage)
cmd-admin-remove-param-player_id-description = ID гравця
cmd-admin-remove-param-role-description = Роль із permissions.toml, нижча за вашу
cmd-admin-sync-description = Передати в гру ролі всіх прив'язаних учасників (staff.manage)

cmd-badge-description = Значки гравців
cmd-badge-grant-description = Видати гравцеві значок (badges.manage)
cmd-badge-grant-param-player_id-description = ID гравця
cmd-badge-grant-param-badge_id-description = ID значка
cmd-badge-revoke-description = Забрати в гравця значок (badges.manage)
cmd-badge-revoke-param-player_id-description = ID гравця
cmd-badge-revoke-param-badge_id-description = ID значка

cmd-search-description = Знайти гравців за ніком (персонал)
cmd-search-param-name-description = Нік або його частина

cmd-player-description = Покарання, варни та звернення гравця і дії з ним (персонал)
cmd-player-param-player_id-description = ID гравця

cmd-bans-description = Список банів, можна відібрати за ніком (персонал)
cmd-bans-param-name-description = Нік або його частина (необов'язково)

cmd-ban-description = Забанити гравця (персонал)
cmd-ban-param-player_id-description = ID гравця
cmd-ban-param-period-description = Строк до 1000 днів: 1d, 2w, 1y або perm (назавжди)
cmd-ban-param-reason-description = Причина бану

cmd-unban-description = Зняти бан (персонал)
cmd-unban-param-player_id-description = ID гравця
cmd-unban-ip-description = Зняти з бану лише IP, UUID лишиться забаненим (персонал)
cmd-unban-ip-param-ban-description = Номер бану, наприклад B-123

cmd-pardon-description = Помилувати гравця (персонал)
cmd-pardon-param-player_id-description = ID гравця

cmd-mute-description = Замутити гравця (персонал)
cmd-mute-param-player_id-description = ID гравця
cmd-mute-param-period-description = Строк, наприклад 10m, 1h
cmd-mute-param-reason-description = Причина муту

cmd-unmute-description = Зняти мут (персонал)
cmd-unmute-param-player_id-description = ID гравця

cmd-warn-description = Видати варн (персонал)
cmd-warn-param-player_id-description = ID гравця
cmd-warn-param-reason-description = Причина варну

cmd-unwarn-description = Зняти варн (персонал)
cmd-unwarn-param-warn-description = Номер варну, наприклад W-12

cmd-warns-description = Активні варни гравця, видно лише вам (персонал)
cmd-warns-param-player_id-description = ID гравця

cmd-alts-description = Пов'язані акаунти гравця; кожен запит записується (персонал)
cmd-alts-param-player_id-description = ID гравця
cmd-alts-param-include_weak-description = Показати й зв'язки за підмережею: часто це сторонні

cmd-merge_player-description = Об'єднати два акаунти гравця (персонал)
cmd-merge_player-param-source_pid-description = ID акаунта, який закриється
cmd-merge_player-param-target_pid-description = ID акаунта, який залишиться
cmd-merge_player-param-keep_pid-description = Який PID залишиться (UUID завжди береться від акаунта, що лишається)
choice-target = PID того, що лишається (типово)
choice-source = PID закритого
cmd-merge_player-param-reason-description = Причина об'єднання

cmd-reset-password-description = Скинути ігровий пароль співробітника (staff.manage)
cmd-reset-password-param-player_id-description = ID гравця

cmd-test-error-description = Викликати помилку, щоб перевірити журнал (персонал)

cmd-link-description = Прив'язати Discord до акаунта Mindustry
cmd-link-param-code-description = Одноразовий код із гри
cmd-link-status-description = Показати ваші прив'язані акаунти Mindustry

cmd-unlink-description = Відв'язати один із ваших акаунтів Mindustry
cmd-unlink-param-player_id-description = ID гравця

cmd-maps-description = Карти серверів
cmd-maps-review-param-server-description = Сервер, де ця карта вже встановлена (необов'язково)
cmd-maps-review-param-replaces-description = Встановлена карта, яку оновлює допис (разом із сервером)
cmd-maps-list-description = Список карт сервера
cmd-maps-list-param-server-description = Назва сервера
cmd-maps-list-param-creator-description = Лише карти цього автора
cmd-maps-remove-description = Видалити карту із сервера (перевіряльник карт)
cmd-maps-remove-param-server-description = Назва сервера
cmd-maps-remove-param-file_name-description = Файл карти (.msav), який видалити
cmd-maps-duplicates-param-server-description = Назва сервера
cmd-maps-trash-param-server-description = Назва сервера
cmd-maps-upload-description = Завантажити карти .msav на сервер (до 3 за раз)
cmd-maps-upload-param-server-description = Назва сервера
cmd-maps-upload-param-file1-description = Файл карти (.msav)
cmd-maps-upload-param-file2-description = Другий файл .msav (необов'язково)
cmd-maps-upload-param-file3-description = Третій файл .msav (необов'язково)
cmd-maps-upload-param-creator-description = Автор усіх файлів (необов'язково)
cmd-maps-upload-param-creator1-description = Автор file1 (замість спільного)
cmd-maps-upload-param-creator2-description = Автор file2 (замість спільного)
cmd-maps-upload-param-creator3-description = Автор file3 (замість спільного)

cmd-subnet-description = Правила підмереж
cmd-subnet-list-description = Список правил підмереж
cmd-subnet-check-description = Перевірити IP за правилами підмереж
cmd-subnet-check-param-server-description = Сервер
cmd-subnet-check-param-ip-description = IP-адреса
cmd-subnet-allow-description = Дозволити мережу CIDR
cmd-subnet-allow-param-cidr-description = Мережа CIDR
cmd-subnet-allow-param-reason-description = Причина (необов'язково)
cmd-subnet-allow-param-expires-description = Строк (30m, 2h, 7d, never), необов'язково
cmd-subnet-deny-description = Заборонити мережу CIDR
cmd-subnet-deny-param-cidr-description = Мережа CIDR
cmd-subnet-deny-param-reason-description = Причина (необов'язково)
cmd-subnet-deny-param-expires-description = Строк (30m, 2h, 7d, never), необов'язково
cmd-subnet-remove-description = Видалити мережу CIDR
cmd-subnet-remove-param-cidr-description = Мережа CIDR
cmd-subnet-reload-description = Перечитати правила підмереж
cmd-subnet-reload-param-server-description = Сервер
cmd-subnet-import-description = Імпортувати мережі CIDR
cmd-subnet-import-param-text-description = Мережі CIDR через кому або з нового рядка
cmd-subnet-import-param-expires-description = Строк (30m, 2h, 7d, never), необов'язково
cmd-subnet-sweep-description = Прогнати правила підмереж
cmd-subnet-sweep-param-server-description = Сервер
cmd-subnet-sweep-param-cluster-description = На всіх серверах

cmd-season-description = Рейтингові сезони
cmd-season-prize-description = Призи сезону (головний адмін)
cmd-season-info-description = Поточний рейтинговий сезон
cmd-season-info-param-ladder-description = Рейтинг (усі, якщо не вказати)
cmd-season-top-description = Таблиця лідерів сезону
cmd-season-top-param-ladder-description = Рейтинг
cmd-season-top-param-season-description = Номер сезону (поточний, якщо не вказати)
cmd-season-extend-description = Продовжити сезон (головний адмін)
cmd-season-extend-param-ladder-description = Рейтинг
cmd-season-extend-param-duration-description = На скільки, наприклад 3d, 2w, 12h
cmd-season-extend-param-reason-description = Чому (видно в оголошенні)
cmd-season-end-at-description = Призначити точний кінець сезону (головний адмін)
cmd-season-end-at-param-ladder-description = Рейтинг
cmd-season-end-at-param-when-description = Дата й час за UTC, наприклад 2026-07-01 або 2026-07-01 18:00
cmd-season-end-at-param-reason-description = Чому (видно в оголошенні)
cmd-season-end-now-description = Завершити сезон просто зараз (головний адмін)
cmd-season-end-now-param-ladder-description = Рейтинг
cmd-season-end-now-param-reason-description = Чому (видно в оголошенні)
cmd-season-prize-set-description = Додати приз до поточного сезону
cmd-season-prize-set-param-ladder-description = Рейтинг
cmd-season-prize-set-param-places-description = Місце або діапазон, наприклад 1 або 1-3
cmd-season-prize-set-param-kind-description = badge — значок видається сам; custom — приз вручає адмін
cmd-season-prize-set-param-value-description = ID значка або сам приз (наприклад, Discord Nitro на місяць)
cmd-season-prize-set-param-description-description = Текст для гравців замість значення
cmd-season-prize-clear-description = Прибрати призи з поточного сезону
cmd-season-prize-clear-param-ladder-description = Рейтинг
cmd-season-prize-clear-param-places-description = Місце або діапазон, наприклад 1 або 1-3
cmd-season-prize-list-description = Призи сезону та хто їх отримав
cmd-season-prize-list-param-ladder-description = Рейтинг
cmd-season-prize-list-param-season-description = Номер сезону (поточний, якщо не вказати)
cmd-season-prize-delivered-description = Позначити, що призи за місце вручено
cmd-season-prize-delivered-param-ladder-description = Рейтинг
cmd-season-prize-delivered-param-season-description = Номер сезону
cmd-season-prize-delivered-param-place-description = Місце на п'єдесталі
cmd-season-prize-delivered-param-note-description = Наприклад, як передано приз
cmd-season-prize-delivered-param-player-description = PID переможця, якщо вручено лише його приз (інакше все місце)

cmd-staff-description = Інструменти персоналу
cmd-staff-access-description = Що учасник може робити в боті та яка роль це дає
cmd-staff-access-param-member-description = Хтось інший (потрібне право discord.staff.manage)
cmd-staff-activity-description = Що робив кожен співробітник за останні дні
cmd-staff-activity-param-days-description = За скільки днів, рахуючи сьогодні (1-90)
cmd-staff-activity-param-member-description = Один співробітник за днями

cmd-applications-description = Заявки в персонал із сайту
cmd-applications-open-description = Відкрити приймання заявок на посаду
cmd-applications-open-param-position-description = Ключ посади з налаштувань заявок
cmd-applications-close-description = Закрити приймання заявок на посаду
cmd-applications-close-param-position-description = Ключ посади з налаштувань заявок
cmd-maps-search-description = Знайти мапи на всіх серверах
cmd-maps-search-param-query-description = Назва, автор або файл; без нього — усі мапи
cmd-maps-search-param-mode-description = Лише мапи цього режиму
cmd-maps-search-param-size-description = Лише мапи цього розміру, за довшою стороною
cmd-maps-search-param-server-description = Лише на цьому сервері
cmd-maps-random-description = Вибрати випадкову мапу для гри
cmd-maps-random-param-mode-description = Лише мапи цього режиму
cmd-maps-random-param-size-description = Лише мапи цього розміру, за довшою стороною
cmd-maps-random-param-server-description = Лише на цьому сервері
cmd-maps-top-description = Найкращі, найпопулярніші або найменш улюблені мапи
cmd-maps-top-param-order-description = Які мапи; без нього — найкращі
cmd-maps-top-param-mode-description = Лише мапи цього режиму
cmd-maps-top-param-server-description = Лише на цьому сервері
cmd-maps-mine-description = Ваші мапи на всіх серверах та їхні оцінки
choice-pvp = PvP
choice-attack = Атака
choice-survival = Виживання
choice-sandbox = Пісочниця
choice-small = Маленькі (до 150)
choice-medium = Середні (151-300)
choice-large = Великі (понад 300)
choice-best = Найкращі за оцінками
choice-popular = Найпопулярніші
choice-worst = Найменш улюблені
choice-badge = Значок
choice-custom = Свій приз
