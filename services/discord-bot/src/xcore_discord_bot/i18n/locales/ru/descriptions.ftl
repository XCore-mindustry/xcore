## Описания слэш-команд и их параметров. Идентификаторы описаны в i18n/translator.py.
## Не длиннее 100 символов: более длинное описание Discord не примет.

cmd-audit-description = История наказаний и действий
cmd-audit-target-description = Что делали с игроком
cmd-audit-target-param-player_id-description = ID игрока
cmd-audit-actor-description = Что игрок делал как модератор
cmd-audit-actor-param-player_id-description = ID игрока

cmd-stats-description = Профиль игрока; если никого не указать — ваш привязанный аккаунт
cmd-stats-param-player_id-description = ID игрока, ник или @username
cmd-stats-param-user-description = Пользователь Discord с привязанным игровым аккаунтом

cmd-servers-description = Показать все работающие серверы Mindustry

cmd-online-description = Кто сейчас играет на серверах
cmd-online-param-server-description = Только этот сервер

cmd-admin-description = Выдача и снятие ролей персонала
cmd-admin-add-description = Выдать игроку роль персонала (staff.manage)
cmd-admin-add-param-player_id-description = ID игрока
cmd-admin-add-param-role-description = Роль из permissions.toml, ниже вашей
cmd-admin-remove-description = Снять с игрока роль персонала (staff.manage)
cmd-admin-remove-param-player_id-description = ID игрока
cmd-admin-remove-param-role-description = Роль из permissions.toml, ниже вашей
cmd-admin-sync-description = Передать в игру роли всех привязанных участников (staff.manage)

cmd-badge-description = Значки игроков
cmd-badge-grant-description = Выдать игроку значок (badges.manage)
cmd-badge-grant-param-player_id-description = ID игрока
cmd-badge-grant-param-badge_id-description = ID значка
cmd-badge-revoke-description = Забрать у игрока значок (badges.manage)
cmd-badge-revoke-param-player_id-description = ID игрока
cmd-badge-revoke-param-badge_id-description = ID значка

cmd-search-description = Найти игроков по нику (персонал)
cmd-search-param-name-description = Ник или его часть

cmd-player-description = Наказания, варны и обращения игрока и действия с ним (персонал)
cmd-player-param-player_id-description = ID игрока

cmd-bans-description = Список банов, можно отобрать по нику (персонал)
cmd-bans-param-name-description = Ник или его часть (необязательно)

cmd-ban-description = Забанить игрока (персонал)
cmd-ban-param-player_id-description = ID игрока
cmd-ban-param-period-description = Срок до 1000 дней: 1d, 2w, 1y или perm (навсегда)
cmd-ban-param-reason-description = Причина бана

cmd-unban-description = Снять бан (персонал)
cmd-unban-param-player_id-description = ID игрока
cmd-unban-ip-description = Снять с бана только IP, UUID останется забанен (персонал)
cmd-unban-ip-param-ban-description = Номер бана, например B-123

cmd-pardon-description = Помиловать игрока (персонал)
cmd-pardon-param-player_id-description = ID игрока

cmd-mute-description = Замутить игрока (персонал)
cmd-mute-param-player_id-description = ID игрока
cmd-mute-param-period-description = Срок, например 10m, 1h
cmd-mute-param-reason-description = Причина мута

cmd-unmute-description = Снять мут (персонал)
cmd-unmute-param-player_id-description = ID игрока

cmd-warn-description = Выдать варн (персонал)
cmd-warn-param-player_id-description = ID игрока
cmd-warn-param-reason-description = Причина варна

cmd-unwarn-description = Снять варн (персонал)
cmd-unwarn-param-warn-description = Номер варна, например W-12

cmd-warns-description = Активные варны игрока, видны только вам (персонал)
cmd-warns-param-player_id-description = ID игрока

cmd-alts-description = Связанные аккаунты игрока; каждый запрос записывается (персонал)
cmd-alts-param-player_id-description = ID игрока
cmd-alts-param-include_weak-description = Показать и связи по подсети: часто это посторонние

cmd-merge_player-description = Объединить два аккаунта игрока (персонал)
cmd-merge_player-param-source_pid-description = ID аккаунта, который закроется
cmd-merge_player-param-target_pid-description = ID аккаунта, который останется
cmd-merge_player-param-keep_pid-description = Какой PID останется (UUID всегда берётся от оставшегося аккаунта)
choice-target = PID оставшегося (по умолчанию)
choice-source = PID закрытого
cmd-merge_player-param-reason-description = Причина объединения

cmd-reset-password-description = Сбросить игровой пароль сотрудника (staff.manage)
cmd-reset-password-param-player_id-description = ID игрока

cmd-test-error-description = Вызвать ошибку, чтобы проверить журнал (персонал)

cmd-link-description = Привязать Discord к аккаунту Mindustry
cmd-link-param-code-description = Одноразовый код из игры
cmd-link-status-description = Показать ваши привязанные аккаунты Mindustry

cmd-unlink-description = Отвязать один из ваших аккаунтов Mindustry
cmd-unlink-param-player_id-description = ID игрока

cmd-maps-description = Карты серверов
cmd-maps-review-param-server-description = Сервер, где эта карта уже установлена (необязательно)
cmd-maps-review-param-replaces-description = Установленная карта, которую обновляет пост (вместе с сервером)
cmd-maps-list-description = Список карт сервера
cmd-maps-list-param-server-description = Название сервера
cmd-maps-list-param-creator-description = Только карты этого автора
cmd-maps-remove-description = Удалить карту с сервера (проверяющий карт)
cmd-maps-remove-param-server-description = Название сервера
cmd-maps-remove-param-file_name-description = Файл карты (.msav), который удалить
cmd-maps-duplicates-param-server-description = Название сервера
cmd-maps-trash-param-server-description = Название сервера
cmd-maps-upload-description = Загрузить карты .msav на сервер (до 3 за раз)
cmd-maps-upload-param-server-description = Название сервера
cmd-maps-upload-param-file1-description = Файл карты (.msav)
cmd-maps-upload-param-file2-description = Второй файл .msav (необязательно)
cmd-maps-upload-param-file3-description = Третий файл .msav (необязательно)
cmd-maps-upload-param-creator-description = Автор всех файлов (необязательно)
cmd-maps-upload-param-creator1-description = Автор file1 (вместо общего)
cmd-maps-upload-param-creator2-description = Автор file2 (вместо общего)
cmd-maps-upload-param-creator3-description = Автор file3 (вместо общего)

cmd-subnet-description = Правила подсетей
cmd-subnet-list-description = Список правил подсетей
cmd-subnet-check-description = Проверить IP по правилам подсетей
cmd-subnet-check-param-server-description = Сервер
cmd-subnet-check-param-ip-description = IP-адрес
cmd-subnet-allow-description = Разрешить сеть CIDR
cmd-subnet-allow-param-cidr-description = Сеть CIDR
cmd-subnet-allow-param-reason-description = Причина (необязательно)
cmd-subnet-allow-param-expires-description = Срок (30m, 2h, 7d, never), необязательно
cmd-subnet-deny-description = Запретить сеть CIDR
cmd-subnet-deny-param-cidr-description = Сеть CIDR
cmd-subnet-deny-param-reason-description = Причина (необязательно)
cmd-subnet-deny-param-expires-description = Срок (30m, 2h, 7d, never), необязательно
cmd-subnet-remove-description = Удалить сеть CIDR
cmd-subnet-remove-param-cidr-description = Сеть CIDR
cmd-subnet-reload-description = Перечитать правила подсетей
cmd-subnet-reload-param-server-description = Сервер
cmd-subnet-import-description = Импортировать сети CIDR
cmd-subnet-import-param-text-description = Сети CIDR через запятую или с новой строки
cmd-subnet-import-param-expires-description = Срок (30m, 2h, 7d, never), необязательно
cmd-subnet-sweep-description = Прогнать правила подсетей
cmd-subnet-sweep-param-server-description = Сервер
cmd-subnet-sweep-param-cluster-description = На всех серверах

cmd-season-description = Рейтинговые сезоны
cmd-season-prize-description = Призы сезона (главный админ)
cmd-season-info-description = Текущий рейтинговый сезон
cmd-season-info-param-ladder-description = Рейтинг (все, если не указать)
cmd-season-top-description = Таблица лидеров сезона
cmd-season-top-param-ladder-description = Рейтинг
cmd-season-top-param-season-description = Номер сезона (текущий, если не указать)
cmd-season-extend-description = Продлить сезон (главный админ)
cmd-season-extend-param-ladder-description = Рейтинг
cmd-season-extend-param-duration-description = На сколько, например 3d, 2w, 12h
cmd-season-extend-param-reason-description = Почему (видно в объявлении)
cmd-season-end-at-description = Назначить точный конец сезона (главный админ)
cmd-season-end-at-param-ladder-description = Рейтинг
cmd-season-end-at-param-when-description = Дата и время по UTC, например 2026-07-01 или 2026-07-01 18:00
cmd-season-end-at-param-reason-description = Почему (видно в объявлении)
cmd-season-end-now-description = Завершить сезон прямо сейчас (главный админ)
cmd-season-end-now-param-ladder-description = Рейтинг
cmd-season-end-now-param-reason-description = Почему (видно в объявлении)
cmd-season-prize-set-description = Добавить приз в текущий сезон
cmd-season-prize-set-param-ladder-description = Рейтинг
cmd-season-prize-set-param-places-description = Место или диапазон, например 1 или 1-3
cmd-season-prize-set-param-kind-description = badge — значок выдаётся сам; custom — приз вручает админ
cmd-season-prize-set-param-value-description = ID значка или сам приз (например, Discord Nitro на месяц)
cmd-season-prize-set-param-description-description = Текст для игроков вместо значения
cmd-season-prize-clear-description = Убрать призы из текущего сезона
cmd-season-prize-clear-param-ladder-description = Рейтинг
cmd-season-prize-clear-param-places-description = Место или диапазон, например 1 или 1-3
cmd-season-prize-list-description = Призы сезона и кто их получил
cmd-season-prize-list-param-ladder-description = Рейтинг
cmd-season-prize-list-param-season-description = Номер сезона (текущий, если не указать)
cmd-season-prize-delivered-description = Отметить, что призы за место вручены
cmd-season-prize-delivered-param-ladder-description = Рейтинг
cmd-season-prize-delivered-param-season-description = Номер сезона
cmd-season-prize-delivered-param-place-description = Место на пьедестале
cmd-season-prize-delivered-param-note-description = Например, как передан приз
cmd-season-prize-delivered-param-player-description = PID победителя, если вручён только его приз (иначе всё место)

cmd-staff-description = Инструменты персонала
cmd-staff-access-description = Что участник может делать в боте и какая роль это даёт
cmd-staff-access-param-member-description = Кто-то другой (нужно право discord.staff.manage)
cmd-staff-activity-description = Что делал каждый сотрудник за последние дни
cmd-staff-activity-param-days-description = За сколько дней, считая сегодня (1-90)
cmd-staff-activity-param-member-description = Один сотрудник по дням

cmd-applications-description = Заявки в персонал с сайта
cmd-applications-open-description = Открыть приём заявок на должность
cmd-applications-open-param-position-description = Ключ должности из настроек заявок
cmd-applications-close-description = Закрыть приём заявок на должность
cmd-applications-close-param-position-description = Ключ должности из настроек заявок
cmd-maps-search-description = Найти карты на всех серверах
cmd-maps-search-param-query-description = Название, автор или файл; без него — все карты
cmd-maps-search-param-mode-description = Только карты этого режима
cmd-maps-search-param-size-description = Только карты этого размера, по длинной стороне
cmd-maps-search-param-server-description = Только на этом сервере
cmd-maps-random-description = Выбрать случайную карту для игры
cmd-maps-random-param-mode-description = Только карты этого режима
cmd-maps-random-param-size-description = Только карты этого размера, по длинной стороне
cmd-maps-random-param-server-description = Только на этом сервере
cmd-maps-top-description = Лучшие, самые популярные или самые нелюбимые карты
cmd-maps-top-param-order-description = Какие карты; без него — лучшие
cmd-maps-top-param-mode-description = Только карты этого режима
cmd-maps-top-param-server-description = Только на этом сервере
cmd-maps-mine-description = Ваши карты на всех серверах и их оценки
choice-pvp = PvP
choice-attack = Атака
choice-survival = Выживание
choice-sandbox = Песочница
choice-small = Маленькие (до 150)
choice-medium = Средние (151-300)
choice-large = Большие (больше 300)
choice-best = Лучшие по оценкам
choice-popular = Самые популярные
choice-worst = Самые нелюбимые
choice-badge = Значок
choice-custom = Свой приз
