# Сайт знайомств - ЛР №5 (JdbcTemplate, JdbcClient)

Spring Boot 4.0.8, Java 21, PostgreSQL 17 (Docker), springdoc-openapi 3.0.3.
Проєкт ЛР №4 переведено з даних у пам'яті на реляційну БД; REST API, Swagger UI та HTML-інтерфейс збережено.

## База даних

СУБД - PostgreSQL у Docker (`compose.yaml`). Скрипти з `db/` виконуються при першому запуску контейнера:

- `db/01-schema.sql` - таблиці `profiles`, `profile_keywords`, `invitations`, обмеження (PK, FK, UNIQUE, CHECK);
- `db/02-data.sql` - тестові дані (5 анкет, ключові слова, 3 запрошення). Скрипт можна виконувати повторно.

Генерування первинних ключів:

| Таблиця       | Спосіб                                                        |
|---------------|---------------------------------------------------------------|
| `profiles`    | autoincrement-поле `GENERATED ALWAYS AS IDENTITY`             |
| `invitations` | послідовність `invitations_seq` (`DEFAULT nextval(...)`)      |

```
docker compose up -d                    # запустити БД
docker compose --profile admin up -d    # БД + pgAdmin: http://localhost:5050 (сервер "dating (docker)", пароль dating)
docker compose down -v                  # видалити БД разом з даними
docker compose exec db psql -U dating -d dating -f /docker-entrypoint-initdb.d/02-data.sql   # скинути тестові дані
```

Підключення: `localhost:5432`, БД `dating`, користувач/пароль `dating`/`dating`.
БД можна також відкрити в IntelliJ IDEA (Database → + → PostgreSQL).

## Структура

| Рівень     | Класи                                                                                         |
|------------|-----------------------------------------------------------------------------------------------|
| Repository | `ProfileDao` → `JdbcTemplateProfileDao` (JdbcTemplate: KeyHolder, RowMapper, ResultSetExtractor, batchUpdate) |
|            | `InvitationDao` → `JdbcClientInvitationDao` (JdbcClient: іменовані параметри, `optional()`, `list()`, `single()`, KeyHolder) |
| Service    | `ProfileService` → `ProfileServiceImpl`, `InvitationService` → `InvitationServiceImpl` (`@Transactional`) |
| Controller | `ProfileRestController`, `InvitationRestController` (REST + OpenAPI), HTML-контролери з ЛР3 |

Кожен DAO має CRUD (create повертає згенерований ключ) і методи пошуку
(за ключовим словом, діапазоном віку, кількома критеріями з пагінацією; за відправником, отримувачем, станом).

Транзакційні методи:

- `ProfileService.createProfile` / `updateProfile` - анкета + ключові слова (дві таблиці);
- `ProfileService.deleteProfile` - запрошення анкети + анкета (FK без каскаду);
- `InvitationService.sendInvitations` - `POST /api/invitations/batch`: запрошення кільком отримувачам за принципом «все або нічого».

## Запуск

```
./mvnw spring-boot:run        # або Run у IntelliJ
```

Модуль `spring-boot-docker-compose` сам виконує `docker compose up` під час запуску (Docker Desktop має бути запущений).

- REST API: http://localhost:8080/api/profiles, http://localhost:8080/api/invitations
- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI: http://localhost:8080/v3/api-docs (JSON), `/v3/api-docs.yaml`; копія - `docs/openapi.yaml`
- Веб-інтерфейс: http://localhost:8080

У консолі видно SQL-запити та межі транзакцій (`Committing` / `Rolling back JDBC transaction`).
Операції від імені користувача потребують заголовок `X-User-Id` (імітація автентифікації).

## Postman

1. Postman → Import → `postman/dating-site.postman_collection.json` та `postman/dating-site.postman_environment.json`.
2. Обрати environment `dating-site local` (`baseUrl = http://localhost:8080`).
3. Запустити БД і застосунок, виконати колекцію в Collection Runner.

Папка «5. Транзакції» перевіряє транзакційний метод без помилок (COMMIT) і з помилками (ROLLBACK 404 / 409),
а також пропуски в id після відкату (значення послідовності не повертаються).
Колекцію можна запускати повторно без скидання БД.

## Тести

```
./mvnw test
```

Тести запускають тимчасовий PostgreSQL через Testcontainers (потрібен Docker), перед кожним тестом виконується `db/02-data.sql`.
`DaoTests` (8) + `TransactionTests` (7) + `RestApiTests` (8) + `WebLayerTests` (7) + `DatingSiteApplicationTests` (1).
