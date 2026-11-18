# Worker & HR — СОА, лабораторная работа №3

API сохраняет контракт лабы 2. Файлы `docs/openapi/worker-service.yaml` и `docs/openapi/hr-service.yaml` — источник правды и не изменяются при сборке. Веб-клиент, оба API и Swagger UI доступны через один HTTPS API Gateway.

```text
                          Config Service
                           │ настройки
                    ┌──────┼───────────┐
                    ▼      ▼           ▼
Клиент ──HTTPS──► Zuul ◄── Eureka ◄── Worker × 2 ──► PostgreSQL
                   │          discovery     ▲
                   ├── /api/** ── Ribbon ───┘
                   ├── /** ────── Ribbon ──► React / Swagger UI на Worker
                   │
                   └── /hr/** ──► HAProxy ──┬──► Payara 1: WAR + EJB-пул
                                          └──► Payara 2: WAR + EJB-пул
                                                   │
                                             Worker API через Zuul
```

## Модули

| Модуль | Назначение |
|---|---|
| `worker-service` | Spring Boot, Jersey/JAX-RS, Spring JPA, PostgreSQL; регистрируется в Eureka и получает настройки из Config Service |
| `config-service` | Spring Cloud Config Server, native repository `config-repo/` |
| `discovery-service` | Eureka Server |
| `api-gateway` | Zuul Proxy; маршруты Worker используют Eureka и Ribbon, HR направляется в HAProxy |
| `hr-service` | JAX-RS WAR: контроллер обращается к бизнес-интерфейсу, фильтры и обработчики ошибок |
| `hr-ejb` | EJB JAR: `@Stateless HrService`, `@Remote HrBusiness`, валидация параметров и HTTPS-клиент Worker |
| `hr-app` | EAR, объединяющий WAR и EJB JAR; общие библиотеки находятся в `EAR/lib` |
| `frontend` | React + Vite; обе группы API вызываются на адресе текущего шлюза |

На каждом узле Payara разворачивается одинаковый EAR. Классы Remote-интерфейса и моделей находятся в EJB JAR и доступны WAR внутри EAR. Модели результатов и детали ошибок сериализуемы; `ApiException` объявлен EJB application exception, поэтому сохраняются HTTP-коды 400/409/410/422.

HR `fire` сохраняет документированный ответ `307`: клиент продолжает PATCH на Worker через публичный адрес Zuul. `move` вызывает атомарное назначение организации в Worker; позиция и зарплата сохраняются. Автоматические повторы изменяющих запросов в Ribbon и Zuul отключены.

## Версии и сборка

Нужны JDK 17, Node.js/npm и Docker Compose. Для требуемых Zuul 1 и Ribbon используется Spring Cloud **Hoxton.SR12** с runtime Spring Boot **2.3.12.RELEASE**. Spring Framework **5.3.39** закреплён для работы с Java 17; YAML-зависимости закреплены в `gradle/cloud.gradle`. Gradle-плагин Spring Boot **2.7.18** используется для упаковки executable JAR на Gradle 8 и не определяет версию Boot внутри приложения.

Совместимость Hoxton с Boot 2.3 описана в [анонсе Spring](https://spring.io/blog/2021/07/07/spring-cloud-hoxton-sr12-has-been-released/). Ribbon и Zuul используются именно в этих версиях, без замены на Spring Cloud Gateway или Spring Cloud LoadBalancer.

```sh
./gradlew build
./gradlew verifyOpenApi
```

Артефакты:

- `worker-service/build/libs/worker.jar`
- `config-service/build/libs/config-service.jar`
- `discovery-service/build/libs/discovery-service.jar`
- `api-gateway/build/libs/api-gateway.jar`
- `hr-app/build/libs/hr.ear`

Интерфейсы JAX-RS и модели ответов генерируются из OpenAPI. Worker использует namespace `javax`, необходимый для этой ветки Spring; HR — `jakarta`, необходимый для Payara 6. Задача `verifyOpenApi` восстанавливает спецификации из скомпилированных классов и сравнивает с исходными YAML. Результат проверки записывается в `docs/openapi-from-code/`.

## Локальный стенд

Стенд лабы 3 отдельный: имя Compose-проекта `soa-lab3`, собственные сеть, БД и сертификаты. Он не останавливает работающие контейнеры лабы 2. Старый `docker/compose.yaml` относится к прежней архитектуре; для текущего кода используется `docker/lab3/compose.yaml`.

Нужен дистрибутив Payara 6.2025.11 в `.local/dist/payara.zip`. Если файла ещё нет:

```sh
mkdir -p .local/dist
curl -fLo .local/dist/payara.zip https://repo.maven.apache.org/maven2/fish/payara/distributions/payara/6.2025.11/payara-6.2025.11.zip
shasum -a 256 .local/dist/payara.zip
```

Ожидаемый SHA-256: `4f8248f1fc2cedf14a829dbec73768bc824c2c418d60843c30a365a6ef76f486`.

```sh
bash docker/lab3/init.sh
./gradlew build
docker compose -f docker/lab3/compose.yaml up -d --build --wait --wait-timeout 300
```

- Клиент: **https://localhost:18543/**
- Worker: **https://localhost:18543/api/workers**
- HR: **https://localhost:18543/hr/**
- Swagger UI: **https://localhost:18543/docs/swagger-ui.html**

Swagger UI направляет интерактивные запросы на текущий шлюз; сами YAML отдаются без изменения. Для доверия HTTPS используется `.local/lab3/tls/server.crt`. Сертификаты, приватные ключи и случайные пароли остаются в игнорируемых `.local/lab3/` и `docker/lab3/.env`.

Снаружи Docker опубликован только HTTPS-порт Zuul на loopback. Все внутренние REST-соединения также используют HTTPS с проверкой сертификатов: Config, Eureka, Worker, HAProxy и Payara. HTTP-listener приложений Payara отключён. Узлы HR слушают разные порты: 8181 и 8281.

Порт шлюза можно задать через `GATEWAY_PORT` в `docker/lab3/.env`. Остановка сохраняет БД:

```sh
docker compose -f docker/lab3/compose.yaml down
```

Повторный деплой после сборки:

```sh
bash docker/lab3/deploy.sh
```

## EJB-пулы и балансировка

Пул настраивается на уровне каждого сервера Payara через `asadmin`. Параметры в `docker/lab3/.env`:

| Переменная | По умолчанию | Назначение |
|---|---:|---|
| `EJB_POOL_MIN` | 2 | Начальный и минимальный размер |
| `EJB_POOL_MAX` | 32 | Максимальный размер |
| `EJB_POOL_RESIZE` | 2 | Шаг расширения и сокращения |
| `EJB_POOL_IDLE` | 60 | Время простоя до сокращения, секунды |

После изменения параметров пересоздайте узлы: `docker compose -f docker/lab3/compose.yaml up -d --force-recreate hr-1 hr-2`. HAProxy использует round robin и проверяет доступность JAX-RS приложения по OPTIONS. Метрики EJB включены; пример получения:

```sh
docker compose -f docker/lab3/compose.yaml exec -T hr-1 /opt/payara6/bin/asadmin get --monitor 'server.applications.hr.*'
```

`X-Worker-Instance` и `X-HR-Node` в ответах позволяют проверить распределение запросов. Worker использует общий PostgreSQL, транзакции и блокировки строк. Справочник организаций 10, 20, 30 создаётся идемпотентно, в том числе при одновременном старте экземпляров.

## Проверки

```sh
./gradlew test verifyOpenApi
python3 tests/lab3/check.py
npx --yes newman@6 run postman/soa-lab2.postman_collection.json \
  --env-var workerBaseUrl=https://localhost:18543 \
  --env-var hrBaseUrl=https://localhost:18543 \
  --ssl-extra-ca-certs .local/lab3/tls/server.crt
bash tests/lab3/failover.sh
```

Postman-коллекция лабы 2 проверяет 54 запроса и 235 утверждений, включая схемы ответов исходного OpenAPI. `tests/lab3/check.py` дополнительно проверяет оба узла каждого сервиса, JSON и специальные символы в URL, передачу ошибок через Remote EJB, сохранение полей при переносе, конкурентную нагрузку и побайтовое совпадение опубликованных спецификаций. Параллелизм нагрузочной части задаётся `--concurrency` (по умолчанию 32; для helios используется 2). Скрипт создаёт отдельного тестового работника и удаляет его в `finally`.

`failover.sh` останавливает второй Worker и вторую Payara, ждёт обновления discovery/балансировщиков, повторяет проверки на оставшихся узлах и запускает остановленные контейнеры через EXIT trap.

## Helios

Публичный адрес: **https://se.ifmo.ru/~s409361/soa-lab3/**. Проброс портов для него не нужен: PHP-прокси в отдельном `~/public_html/soa-lab3` передаёт все запросы в Zuul с проверкой самоподписанного сертификата. OpenAPI YAML передаются без изменения. Старая лаба 2 удалена. Её прежний публичный URL также направлен в лабу 3 для совместимости адресов OpenAPI.

Схема запуска без Docker: процессы Spring Boot и собранный для FreeBSD HAProxy, два домена Payara. Всё размещено в `~/soa-lab3`; библиотеки Payara находятся в `~/soa-lab3/payara-base`, конфигурация и домены отдельные. В `~/soa-lab2` осталась только совместимая ссылка на эти библиотеки. На helios по умолчанию один Worker (`WORKER_INSTANCES=1`): два экземпляра по заданию нужны для HR. Ribbon выбирает Worker через Eureka; локальный Docker-стенд содержит два Worker. Данные находятся в таблицах `s409361.lab3_workers` и `s409361.lab3_organizations`: прав на создание новой схемы БД на helios нет. Именование таблиц включается только для helios через переменную окружения.

| Компонент | HTTPS-порт на localhost |
|---|---:|
| Zuul | 18543 |
| Config Service | 18888 |
| Eureka | 18761 |
| Worker | 18444 |
| HAProxy | 18446 |
| Payara 1 / 2 | 21081 / 22081 |

Администрирование Payara: 21048 / 22048, также localhost. JVM используют ограниченные heap, metaspace, code cache и стеки, Serial GC и один доступный процессор. В профиле helios JIT отключён (`-Xint`) ради квоты потоков; локальный стенд работает с обычной JIT-компиляцией; служебные пулы ограничены для работы в квотах helios. Hazelcast в Payara отключён, так как приложение его не использует. Бизнес-пулы Stateless EJB сохраняют границы 2–32 и шаг роста 2. `resource-guard.py` контролирует суммарное число потоков учётной записи; при достижении 245 останавливает только процессы лабы 3, сохраняя запас для SSH. Неудачный запуск также останавливает процессы лабы 3, автоматических повторов запуска нет.

Неизменяемые архивы OSGi-кешей, совпадающие по SHA-256, разделяются через жёсткие ссылки; конфигурации и приложения доменов остаются отдельными. Это устраняет дублирование примерно 120 МБ библиотек на каждый домен.

На helios `APP_HR_MAX_CONCURRENT_MOVES=2` ограничивает одновременные операции переноса в Zuul. При перегрузке возвращается документированный для `move` ответ 503 в JSON и `Retry-After: 1`. Это оставляет потоки шлюза для вложенных запросов HR → Zuul → Worker. В локальном стенде ограничение выключено по умолчанию.

```sh
bash deploy/deploy-helios.sh
```

Скрипт собирает проект, загружает артефакты и серверные скрипты, настраивает TLS и домены, запускает сервисы и публикует прокси. Пароль SSH запрашивается стандартным SSH-клиентом; в репозиторий не записывается. БД использует существующий `~/.pgpass` на сервере. Пароли TLS генерируются на helios в `~/soa-lab3/secrets.env` с доступом только владельцу.

На helios: `bash ~/soa-lab3/deploy/start.sh` и `bash ~/soa-lab3/deploy/stop.sh`. Для доступа напрямую к Zuul можно открыть необязательный туннель:

```sh
ssh -p 2222 -N -L 28543:127.0.0.1:18543 s409361@helios.cs.ifmo.ru
```

Для работы через `se.ifmo.ru` этот туннель не требуется. Публичный `Location` HR настроен на публичный адрес, поэтому для проверки всех операций используйте его.

`tests/lab3/helios-failover.sh` приостанавливает HR-2 сигналом `SIGSTOP`, ждёт исключения узла из HAProxy и проверяет операции через оставшийся HR-1. EXIT trap возвращает HR-2 в работу сигналом `SIGCONT`. Для существующего SSH-соединения путь к control socket передаётся через `SOA_SSH_CONTROL`.

```sh
python3 tests/lab3/check.py --base https://se.ifmo.ru/~s409361/soa-lab3 --ca .local/helios/lab3.crt --worker-nodes 1 --concurrency 2
npx --yes newman@6 run postman/soa-lab2.postman_collection.json \
  --env-var workerBaseUrl=https://se.ifmo.ru/~s409361/soa-lab3 \
  --env-var hrBaseUrl=https://se.ifmo.ru/~s409361/soa-lab3
```
