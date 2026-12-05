cases-kind-application = Заявка в стафф
applications-position-game_moderator = Модератор игры
applications-position-discord_moderator = Модератор Discord
applications-question-grief = Игрок разбирает чужие постройки и ломает ядро своей команды. Вы в игре. Что делаете по шагам и какое наказание выдаёте?
applications-question-chat-abuse = Игрок оскорбляет других в глобальном чате и после замечания продолжает. Ваши действия и срок?
applications-question-friend = Ваш друг нарушил правила, игроки просят его наказать, а он просит не трогать. Как поступите?
applications-question-discord-spam = Новый участник рассылает рекламу в несколько каналов. Ваши действия?
applications-question-discord-conflict = Спор в общем канале переходит в оскорбления. Что делаете?
applications-reject-requirements = Не выполнены требования
applications-reject-answers = Ответы не убедили
applications-reject-activity = Мало времени для модерации
applications-reject-closed = Набор закрыт или мест нет
applications-reject-other = Другая причина
applications-position = Должность
applications-age = Возраст
applications-languages = Языки
applications-availability = Время
applications-availability-text = { $timezone } · { $hours } ч в неделю
applications-profiles = Игровые профили
applications-profile = { $name } · PID { $pid } · { $hours } ч
applications-no-profiles = Нет привязанных игровых профилей
applications-checks = Требования
applications-check-age = Возраст: не меньше { $need }
applications-check-account = Привязан игровой аккаунт
applications-check-hours = Сыграно на XCore: { $hours } из { $need } ч
applications-check-days = На XCore { $days } из { $need } дн.
applications-check-month = Играет в Mindustry больше месяца (со слов заявителя)
applications-check-punishments = Действующих наказаний: { $count }
applications-check-recent-ban = Банов за последние 30 дней: { $count }
applications-check-guild = Есть на Discord-сервере XCore
applications-check-guild-days = На Discord-сервере { $days } из { $need } дн.
applications-votes = Голоса
applications-votes-count = За: { $yes } · Против: { $no } · Воздержались: { $abstain }
applications-veto-by = Вето: { $names }
applications-veto = вето
applications-vote-yes = За
applications-vote-no = Против
applications-vote-abstain = Воздержался
applications-no-votes = Голосов пока нет.
applications-voted-yes = Ваш голос «за» учтён.
applications-voted-no = Ваш голос «против» учтён.
applications-voted-abstain = Вы воздержались.
applications-interview = Собеседование
applications-interview-take-first = Сначала возьмите заявку: заявителю пишут, кто с ним свяжется.
applications-interview-sent = Заявителю сообщили о собеседовании.
applications-interview-dm = Ваша заявка в стафф #{ $number } перешла к собеседованию. С вами свяжется { $name }, проверьте личные сообщения.
applications-vetoed = Вето: { $names }. При вето одобрить можно, только если «за» { $need } из { $total }; сейчас { $yes }.
applications-resolution-accepted = Одобрено
applications-message = Сообщение заявителю
applications-approve-message = Сообщение заявителю (необязательно)
applications-approve-trial = Выдать роль стажёра сейчас?
applications-trial-no = Нет, выдам сам
applications-trial-yes = Да
applications-answer-motivation = Почему хочет в стафф
applications-answer-experience = Опыт в стаффе
applications-answer-mindustry = Опыт в Mindustry
applications-button-yes = За
applications-button-no = Против
applications-button-abstain = Воздержаться
applications-button-votes = Голоса
applications-button-interview = Собеседование
applications-button-approve = Одобрить
applications-received = Ваша заявка в стафф #{ $number } получена. Ответ придёт сюда и на сайт.
applications-outcome-accepted = Ваша заявка в стафф #{ $number } одобрена!{ $details }
    Добро пожаловать в команду! С вами свяжутся и расскажут, что дальше.
applications-outcome-rejected = Ваша заявка в стафф #{ $number } отклонена: { $reason ->
        [requirements] не выполнены требования
        [answers] ответы не убедили
        [activity] мало времени для модерации
        [closed] набор закрыт или мест нет
       *[other] см. сообщение ниже
    }.{ $details }
    Подать снова можно с { $date }.
applications-refused = Ваша заявка в стафф не принята: { $reason ->
        [closed] набор на эту должность закрыт
        [blocked] вам запрещено открывать обращения на этом сервере
        [duplicate] у вас уже есть заявка на рассмотрении
        [cooldown] не прошла пауза после прошлого отказа
        [outdated] вопросы изменились, пока вы заполняли форму; отправьте её ещё раз
       *[requirements] не выполнены требования
    }.
applications-retry-after = Подать снова можно с { $date }.
applications-unknown-position = Такой должности нет в конфиге заявок.
applications-now-open = Набор на { $position } открыт.
applications-now-closed = Набор на { $position } закрыт.
applications-veto-unknown = Есть вето, но бот сейчас не видит роль вето. Попробуйте позже.
applications-flow-off = Заявки в стафф выключены (CASES_APPLICATIONS_ENABLED) или не прошли проверку при запуске.
