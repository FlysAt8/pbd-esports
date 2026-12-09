# Домашнее задание: Киберспортивный турнир (Spring Boot + Hibernate + PostgreSQL)

## Студент
Федоров А.Д.

## Тема
Киберспортивный турнир (Вариант №18)

## Как поднять проект
1. Запустить Docker Desktop
2. В корне проекта выполните команду для запуска базы данных:
```bash
docker compose up -d
```
3. Запустите Spring Boot приложение (через IDE или командой `./mvnw spring-boot:run)`.
4. Приложение будет доступно на порту 8080. При старте Flyway автоматически создаст таблицы и наполнит их тестовыми данными (согласно `V1__init_schema.sql`).

## Таблица самопроверки

| Пункт задания | Где реализовано (Класс / Метод) |
| :--- | :--- |
| 1:N (двусторонняя) | `Team.java` (`@OneToMany`), `Player.java` (`@ManyToOne`). Вспомогательный метод `Team.addPlayer()`. |
| N:M (через сущность) | `Application.java` — связующая сущность с двумя `@ManyToOne` (на `Team` и `Tournament`) и своими атрибутами (`status`, `seedNumber`). |
| 1:1 | `Tournament.java` и `Regulation.java` (через `@MapsId`). Вспомогательный метод `Tournament.setRegulation()`. |
| Запрос из имени метода | `TeamRepository.findByName(String name)` |
| Native SQL запрос | `TournamentRepository.findRichTournaments(Double minPrize)` |
| JPQL запрос | `PlayerRepository.findPlayersByTeamName(String teamName)` |
| Criteria API (динамика) | `TournamentService.findTournamentsDynamic(...)` |
| Транзакции (`@Transactional`) | Все методы в `TournamentService`, `TeamService`, `ApplicationService`. |
| Демонстрация (REST) | `EsportsController` (эндпоинты `/api/...`) |

## Проверка работы

### 1. Проверка динамического запроса Criteria API (GET)
* **URL:** `http://localhost:8080/api/tournaments?minPrize=900000`
* **Ожидание:** Вернётся JSON с одним турниром (`IEM Katowice`), так как призовой фонд второго турнира меньше 900000.

### 2. Проверка загрузки ленивых связей через join fetch (GET)
* **URL:** `http://localhost:8080/api/teams/1/players`
* **Ожидание:** Вернётся JSON команды со списком игроков.

### 3. Проверка транзакции и записи в БД (POST)
* **URL:** `http://localhost:8080/api/applications?teamId=1&tournamentId=2`
* **Метод:** POST
* **Ожидание:** В ответ вернётся JSON созданной заявки со статусом `PENDING`. Это доказывает, что транзакция `@Transactional` успешно открылась, изменила данные и закоммитила их в БД.


# ДЗ 2. Интеграция Redis

Redis добавлен в docker-compose.yml.  
Используется образ с фиксированной версией: `redis:8.2`  
Redis доступен на порту 6379. Для хранения данных используется Docker volume.  
Настройки подключения добавлены в `application.properties`  

## Кэширование регламента турнира
В качестве кэшируемых данных выбран регламент турнира. Регламент редко меняется, но может часто запрашиваться.

Реализация:
- RegulationService.getRegulation() — чтение с @Cacheable.
- RegulationService.updateRegulation() — изменение с @CacheEvict.
- RegulationDto — DTO, который возвращается методом и сохраняется в кэше.
- Время жизни записи — 60 секунд.
- Ключ кэша формируется по ID турнира.

**Проверка через Postman**
При первом запросе - `GET http://localhost:8080/api/tournaments/1/regulation` - в логах Hibernate должен появиться SQL SELECT, так как данные загружаются из PostgreSQL. Второй вызов должен вернуть данные из Redis без повторного SELECT из PostgreSQL.

Изменение регламента - `PUT http://localhost:8080/api/tournaments/1/regulation` например с телом:
```json
{
  "tournamentId": 1,
  "rulesText": "Final cache test rules.",
  "maxTeams": 22
}
```
Вызовет удаление записи из кэша, а прошлый GET запрос снова вызовет данные из PostgreSQL

## Ограничение количества заявок на команду
Реализован лимит: не более 3 попыток создания заявки в минуту для одной команды.

Для ограничения используется StringRedisTemplate:
- SET NX EX — первоначальная установка счётчика с TTL 60 секунд.
- INCR — увеличение счётчика.
- При превышении лимита возвращается HTTP 429 Too Many Requests.

Реализация находится в ApplicationService.createApplication().

**Проверка через Postman**
Выполнить POST-запрос несколько раз:
`POST http://localhost:8080/api/applications?teamId=1&tournamentId=1`
При превышении лимита вместо `500` ошибки, будет ошибка - `HTTP 429 Too Many Requests`

В базе действует ограничение уникальности пары team_id + tournament_id, что и вызовет `500` ошибку. Повторная пара может быть отклонена PostgreSQL, но сама попытка учитывается счётчиком лимита.

## Рейтинг команд через Redis Sorted Set

Реализован рейтинг команд по количеству поданных заявок на турниры.
В Redis используется структура **Sorted Set**:

- участник множества — ID команды;
- score — количество заявок команды.

Названия команд в Redis не хранятся: при получении рейтинга они загружаются из PostgreSQL.

### Основные операции

| Операция | Реализация |
|---|---|
| Добавление команды в рейтинг | `ZADD` через `opsForZSet().add()` |
| Увеличение количества заявок | `ZINCRBY` через `incrementScore()` |
| Получение топ-N команд | `ZREVRANGE ... WITHSCORES` через `reverseRangeWithScores()` |
| Получение позиции команды | `ZREVRANK` через `reverseRank()` |

### Обновление рейтинга

В `ApplicationService.createApplication()` после успешного сохранения заявки и фиксации транзакции вызывается `TeamRankingService.increment()`.

Таким образом, рейтинг увеличивается только после успешного коммита транзакции PostgreSQL.

### REST-эндпоинты

**Получить топ-10 команд:**

```http
GET http://localhost:8080/api/ranking/teams
```

**Получить топ-5 команд:**

```http
GET http://localhost:8080/api/ranking/teams?limit=5
```

**Получить позицию конкретной команды:**

```http
GET http://localhost:8080/api/ranking/teams/1
```

Пример ответа:

```json
{
  "teamId": 1,
  "teamName": "Team Liquid",
  "applicationCount": 3,
  "position": 1
}
```

### Проверка Sorted Set в Redis

```powershell
docker exec -it esports-redis redis-cli ZREVRANGE teams:ranking 0 -1 WITHSCORES
```

Пример результата:

```text
1) "1"
2) "3"
```

Это означает, что у команды с ID `1` три заявки.

### Восстановление рейтинга после очистки Redis

PostgreSQL остается источником истины. При старте приложения метод `TeamRankingService.rebuildRanking()` пересобирает рейтинг на основании данных PostgreSQL.

Проверка:

1. Удалить ключ рейтинга:

```powershell
docker exec -it esports-redis redis-cli DEL teams:ranking
```

2. Перезапустить Spring Boot приложение.

3. Проверить рейтинг в Redis:

```powershell
docker exec -it esports-redis redis-cli ZREVRANGE teams:ranking 0 -1 WITHSCORES
```

После перезапуска рейтинг восстанавливается из PostgreSQL.

## Таблица самопроверки ДЗ 2

| Пункт задания | Где реализовано (класс / метод) |
|---|---|
| 1. Подключение Redis | `docker-compose.yml`, `application.properties` |
| 2. Кэширование с TTL 60 секунд | `RegulationService.getRegulation()` — `@Cacheable` |
| Удаление кэша при изменении | `RegulationService.updateRegulation()` — `@CacheEvict` |
| Кэширование DTO | `RegulationDto` |
| 3. Счётчик и ограничение заявок | `ApplicationService.createApplication()` — `StringRedisTemplate`, `SET NX EX`, `INCR` |
| HTTP 429 при превышении лимита | `ApplicationService.createApplication()` — `ResponseStatusException` |
| 4. Рейтинг Sorted Set | `TeamRankingService.increment()` — `ZINCRBY` |
| Получение топ-N | `TeamRankingService.getTop()` — `ZREVRANGE WITHSCORES` |
| Получение позиции команды | `TeamRankingService.getTeamPosition()` — `ZREVRANK` |
| Восстановление рейтинга | `TeamRankingService.rebuildRanking()` — загрузка данных из PostgreSQL при старте |
| REST-демонстрация | `EsportsController` — `/api/ranking/teams`, `/api/ranking/teams/{teamId}` |

Все основные сценарии проверены через Postman, логи Spring Boot и `redis-cli`.