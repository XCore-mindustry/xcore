## Спільні відповіді слеш-команд поза зверненнями. Ідентифікатори починаються з "command-".

command-player-not-found = Гравця не знайдено
command-duplicate = Повтор команди пропущено: цю операцію вже нещодавно виконано.
command-failed = Не вдалося виконати команду (код: { $ref }). Якщо помилка повторюється, повідомте адміністратора.
command-missing-permissions = Бракує прав
command-missing-permission = Немає права { $permission }. Воно є в ролей: { $roles }
command-missing-permission-nobody = Немає права { $permission }. Його поки немає в жодної ролі: права ролям видаються в permissions.toml
command-missing-any-permission = Немає права: потрібне одне з { $permission }. Хоча б одне з них є в ролей: { $roles }
command-missing-any-permission-nobody = Немає права: потрібне одне з { $permission }. Їх поки немає в жодної ролі: права ролям видаються в permissions.toml
command-page-previous = ◀ Назад
command-page-next = Далі ▶
command-page-footer = Сторінка { $page }/{ $pages } • усього: { $total }
command-sort = Сортування: { $sort }

# Тривалість у хвилинах, як показується час у грі

command-duration-minutes = { $minutes } хв
command-duration-hours = { $hours } год { $minutes } хв
command-duration-days = { $days } д { $hours } год { $minutes } хв
