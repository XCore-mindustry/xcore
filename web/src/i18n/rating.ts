import type { Locale } from "./config";

/** Copy for the rating history, the season race and the live server list. */
const en = {
  chartNow: "now",
  tableView: "Show as table",
  when: "When",
  history: "Rating this season",
  historyEmpty: "The line appears after the first rated match of the season.",
  historyChart: (name: string) => `${name}'s rating over the season`,
  race: "Season race",
  raceKind: "Top 10 over time",
  raceAbout:
    "The ten leaders of the season and how they got there. Point at or tap a line or a name to light it up; the full table is on the top page.",
  raceChart: (season: string) => `Rating of the top 10 over ${season}`,
  raceEmpty: "Nobody has played a rated match this season yet. The race starts with the first one.",
  raceNone: "This ladder has no such season.",
  fullTable: "Full table",
  timeLeft: "left",
  endsIn: "Season ends in",
  closing: "The season is over; results are being counted.",
  archived: "The season is over. These are its final standings.",
  noEnd: "No end date is set for this season yet.",
  inSeason: "players this season",
  servers: "Servers",
  serversTitle: "Live servers",
  serversAbout:
    "Every XCore server reports in every 30 seconds. This page updates itself; to join, open Mindustry and pick the server from the XCore list.",
  online: "online",
  playersNow: "players in game now",
  serversEmpty: "No server has reported in the last 90 seconds. They may be restarting.",
  serversStale: "No answer from the site. This is the last list received; the page keeps trying.",
  wave: "Wave",
  tps: "TPS",
  version: "Version",
  heard: (seconds: number) => (seconds < 5 ? "heard just now" : `heard ${seconds} s ago`),
  full: "full",
  unlimited: "no player limit",
};

export type RatingCopy = typeof en;

const ru: RatingCopy = {
  chartNow: "сейчас",
  tableView: "Показать таблицей",
  when: "Когда",
  history: "Рейтинг за сезон",
  historyEmpty: "Линия появится после первого рейтингового матча сезона.",
  historyChart: (name) => `Рейтинг игрока ${name} за сезон`,
  race: "Гонка сезона",
  raceKind: "Топ‑10 во времени",
  raceAbout:
    "Десять лидеров сезона и путь каждого к своему месту. Наведите на линию или имя (или нажмите), чтобы подсветить её; полная таблица — на странице топа.",
  raceChart: (season) => `Рейтинг топ‑10 за ${season}`,
  raceEmpty: "В этом сезоне ещё никто не сыграл рейтинговый матч. Гонка начнётся с первого.",
  raceNone: "У этой лиги нет такого сезона.",
  fullTable: "Вся таблица",
  timeLeft: "осталось",
  endsIn: "До конца сезона",
  closing: "Сезон закончился, итоги подводятся.",
  archived: "Сезон закончился. Это его итоговая таблица.",
  noEnd: "Дата окончания сезона ещё не назначена.",
  inSeason: "игроков в сезоне",
  servers: "Серверы",
  serversTitle: "Серверы онлайн",
  serversAbout:
    "Каждый сервер XCore отмечается раз в 30 секунд. Страница обновляется сама; чтобы зайти, откройте Mindustry и выберите сервер в списке XCore.",
  online: "онлайн",
  playersNow: "игроков в игре сейчас",
  serversEmpty: "За последние 90 секунд ни один сервер не отметился. Возможно, они перезапускаются.",
  serversStale: "Сайт не отвечает. Это последний полученный список; страница продолжает попытки.",
  wave: "Волна",
  tps: "TPS",
  version: "Версия",
  heard: (seconds) => (seconds < 5 ? "отметился только что" : `отметился ${seconds} с назад`),
  full: "полный",
  unlimited: "без лимита игроков",
};

const uk: RatingCopy = {
  chartNow: "зараз",
  tableView: "Показати таблицею",
  when: "Коли",
  history: "Рейтинг за сезон",
  historyEmpty: "Лінія з’явиться після першого рейтингового матчу сезону.",
  historyChart: (name) => `Рейтинг гравця ${name} за сезон`,
  race: "Перегони сезону",
  raceKind: "Топ‑10 у часі",
  raceAbout:
    "Десять лідерів сезону і шлях кожного до свого місця. Наведіть на лінію або ім’я (або натисніть), щоб підсвітити її; повна таблиця — на сторінці топу.",
  raceChart: (season) => `Рейтинг топ‑10 за ${season}`,
  raceEmpty: "У цьому сезоні ще ніхто не зіграв рейтинговий матч. Перегони почнуться з першого.",
  raceNone: "У цієї ліги немає такого сезону.",
  fullTable: "Уся таблиця",
  timeLeft: "залишилось",
  endsIn: "До кінця сезону",
  closing: "Сезон закінчився, підсумки підбиваються.",
  archived: "Сезон закінчився. Це його підсумкова таблиця.",
  noEnd: "Дату закінчення сезону ще не призначено.",
  inSeason: "гравців у сезоні",
  servers: "Сервери",
  serversTitle: "Сервери онлайн",
  serversAbout:
    "Кожен сервер XCore відмічається раз на 30 секунд. Сторінка оновлюється сама; щоб зайти, відкрийте Mindustry і виберіть сервер у списку XCore.",
  online: "онлайн",
  playersNow: "гравців у грі зараз",
  serversEmpty: "За останні 90 секунд жоден сервер не відмітився. Можливо, вони перезапускаються.",
  serversStale: "Сайт не відповідає. Це останній отриманий список; сторінка продовжує спроби.",
  wave: "Хвиля",
  tps: "TPS",
  version: "Версія",
  heard: (seconds) => (seconds < 5 ? "відмітився щойно" : `відмітився ${seconds} с тому`),
  full: "повний",
  unlimited: "без ліміту гравців",
};

const copy: Record<Locale, RatingCopy> = { en, ru, uk };

export function ratingCopy(lang: Locale): RatingCopy {
  return copy[lang];
}
