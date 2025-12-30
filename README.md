# Система бронирования отелей (Spring Boot + микросервисы)

Компоненты:
- **eureka-server** — реестр сервисов (8761).
- **api-gateway** — маршрутизация `/api/booking/**`, `/api/bookings/**`, `/api/user/**`, `/api/hotels/**`, `/api/rooms/**`, прокидывает корреляцию `X-Correlation-Id`, валидирует JWT.
- **booking-service** — пользователи, аутентификация (JWT), бронирования с сагой (PENDING→CONFIRMED/CANCELLED), идемпотентность по `requestId`.
- **hotel-service** — управление отелями/номерами, рекомендации, подтверждение/освобождение слотов.

Архитектура (упрощённо):
```
[Client] -> [API Gateway] -> [booking-service] -> (RestTemplate + LB) -> [hotel-service]
                                      ^                                   |
                                      |                                   |
                                 [Eureka Server] <-------------------------
```
Корреляция: `X-Correlation-Id` добавляется в gateway, проходит в сервисы и в ответы.

## Быстрый старт
1. Java 17+, Maven 3.9+.
2. Сборка и тесты: `mvn clean test` (включены MockMvc/MockWebServer сценарии саги и конфликтов).
3. Запуск (в отдельных терминалах или через IDE):
   - `cd eureka-server && mvn spring-boot:run`
   - `cd hotel-service && mvn spring-boot:run`
   - `cd booking-service && mvn spring-boot:run`
   - `cd api-gateway && mvn spring-boot:run`

## Конфигурация
- Общий секрет JWT: `jwt.secret` (в `application.yml`, по умолчанию `change-me-jwt-secret-key-please-change`).
- Порты: gateway 8080, booking 8081, hotel 8082, eureka 8761.
- In-memory H2 (консоли `/h2`).
- В тестах eureka отключён (`eureka.client.enabled=false`).
- Ретраи/таймауты бронирований: `services.hotel.retries`, `services.hotel.retry-delay-ms`.

## Данные по умолчанию
- Пользователи: `admin/admin` (ROLE_ADMIN), `user/password` (ROLE_USER).
- Отели/комнаты создаются в `hotel-service` стартовым заполнением.

## Основные эндпойнты
### Gateway
- `/api/booking/**`, `/api/bookings/**`, `/api/user/**` → booking-service
- `/api/hotels/**`, `/api/rooms/**` → hotel-service
- Фильтр блокирует `/api/rooms/*/release` снаружи (только внутренний вызов booking→hotel).

### Эндпойнты подробно (через Gateway 8080)
Booking Service (`/api/...`)

| Method | Path | Role | Тело | Примечание |
| --- | --- | --- | --- | --- |
| POST | `/api/user/register` | anonymous | `{username,password}` | Создаёт USER и сразу выдаёт JWT. |
| POST | `/api/user/auth` | anonymous | `{username,password}` | Логин, выдаёт JWT. |
| POST | `/api/booking` | USER/ADMIN | `{roomId?,autoSelect,requestId?,startDate,endDate}` | При `autoSelect=true` `roomId` игнорируется, подбирается номер с минимальным `times_booked`; создаёт PENDING → CONFIRMED/CANCELLED. |
| GET | `/api/bookings` | USER/ADMIN | — | История авторизованного пользователя. |
| GET | `/api/booking/{id}` | USER/ADMIN | — | Только свои бронирования. |
| DELETE | `/api/booking/{id}` | USER/ADMIN | — | Отмена с компенсацией. |
| POST | `/api/user` | ADMIN | `{username,password,role}` | Создать пользователя. |
| PATCH | `/api/user/{id}` | ADMIN | `{username,password,role}` | Обновить пользователя. |
| DELETE | `/api/user/{id}` | ADMIN | — | Удалить пользователя. |
| GET | `/api/user` | ADMIN | — | Список пользователей. |

Hotel Service (`/api/...`)

| Method | Path | Role | Тело | Примечание |
| --- | --- | --- | --- | --- |
| POST | `/api/hotels` | ADMIN | `{name,address}` | Создать отель. |
| GET | `/api/hotels` | USER/ADMIN | — | Список отелей. |
| POST | `/api/rooms` | ADMIN | `{hotelId,number,available}` | Создать номер. |
| GET | `/api/rooms?startDate&endDate` | USER/ADMIN | — | Свободные номера на даты. |
| GET | `/api/rooms/recommend?startDate&endDate` | USER/ADMIN | — | Рекомендации: свободные номера, сортировка по `times_booked` (при равенстве по id). |
| POST | `/api/rooms/{id}/confirm-availability` | INTERNAL | `{requestId,bookingId?,startDate,endDate}` | Используется saga, идемпотентность по `requestId`, ставит временный блок. |
| POST | `/api/rooms/{id}/release` | INTERNAL | `{requestId,startDate,endDate}` | Снимает блокировку; через Gateway заблокирован. |

## Сага и надёжность
- Бронирование создаётся как PENDING, затем вызывается hotel-service с таймаутом/повторами (конфиг `services.hotel.retries`, `retry-delay-ms`).
- При ошибках/таймаутах статусы переводятся в CANCELLED, вызывается `/release`, логируется `bookingId`/`X-Correlation-Id`.
- Идемпотентность: повторный `requestId` возвращает прежний результат без дубликатов.
- Рекомендации основаны на `times_booked` и фильтруются по занятости (даты пересечений).
- Оптимистичный учёт загрузки: при подтверждении доступности `times_booked` инкрементируется, при компенсации уменьшается.

## Безопасность
- JWT (HS256), срок по умолчанию 60 минут.
- Роли USER/ADMIN, методная защита `@PreAuthorize` в сервисах, Gateway тоже валидирует токен.

## Swagger/OpenAPI
- `springdoc-openapi` включён во всех сервисах: `/swagger-ui.html`, `/v3/api-docs` на каждом сервисе.
- Основные адреса по умолчанию: gateway `http://localhost:8080/swagger-ui.html` (UI над маршрутами шлюза), booking `http://localhost:8081/swagger-ui.html`, hotel `http://localhost:8082/swagger-ui.html`, eureka `http://localhost:8761`.

## Логирование
- Корреляционный заголовок `X-Correlation-Id` добавляется/прокидывается Gateway и Booking Service.
- Ключевые шаги саги логируются с `bookingId`.

## Тестирование
- `BookingFlowIntegrationTest` проверяет успешный сценарий, ошибки подтверждения и компенсацию через MockWebServer.
- `RoomControllerTest` проверяет рекомендации, блокировки и конфликты дат через MockMvc.
- В test-профиле выключен eureka, заданы тестовые JWT-секреты.

## Минимальный ручной прогон (пример через Gateway)
```
# регистрация + получение токена
TOKEN=$(curl -s -X POST http://localhost:8080/api/user/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"demo","password":"password"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["token"])')

# создание брони с автоподбором номера
curl -i -X POST http://localhost:8080/api/booking \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"autoSelect":true,"startDate":"2030-01-01","endDate":"2030-01-05"}'

# история броней пользователя
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/bookings
```
## Вывод
Задание выполнено полностью. Небольшие трудности были с гейтвеем.
