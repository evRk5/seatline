# Seatline

A Java 21 reserved-seat ticketing backend. Two people can try to buy overlapping sets of seats, close their browsers, and retry. PostgreSQL decides who acquired every seat in their request. A Kafka consumer issues one ticket per confirmed seat even when the confirmation event arrives twice.

## Run the demo

Install Docker with Compose v2 and Python 3. Run from the repository root:

```bash
python3 scripts/setup.py
docker compose up --build -d
```

Open [Swagger UI](http://localhost:8080/swagger-ui/index.html). Click **Authorize**, select the openid scope, and sign in as **alice** or **bob** with the corresponding password in the generated local .env file. Startup includes realm import and database migrations. Use `docker compose logs -f api gateway worker` to inspect startup.

1. Read `GET /api/shows/1/seats`. The seeded show has 100 seats.
2. Send `POST /api/holds` with a fresh UUID in the Idempotency-Key header and the JSON body below. Save the returned hold ID. The deadline uses the database clock.
3. Sign in as the other customer and try the same seats with a new key. Expect HTTP 409. Reading the first customer's hold or tickets returns 404.
4. As the original customer, call `POST /api/holds/{id}/demo-checkout` before expiry. Poll `GET /api/holds/{id}/tickets`. An empty list immediately after checkout means issuance is pending. Tickets have durable UUIDs.

```json
{"showId":1,"seats":["A1","A2"]}
```

## Run the checks

```bash
# JDK 21, Maven 3.9+, and a running Docker engine
mvn -B -f api/pom.xml verify

# With the demo stack running
python3 tests/acceptance.py
```

JUnit and Testcontainers test the booking service against migrated PostgreSQL. The acceptance runner uses two real Keycloak identities, starts two requests behind a barrier, and checks all-or-nothing allocation. It expires a spare hold, reassigns the seat, tests owner isolation, stops the worker during checkout, and forces a duplicate event. It checks ticket IDs after the Kafka consumer catches up. Run it against a disposable local stack. It deliberately changes database rows and worker availability and consumes seats on each run. GitHub Actions builds and runs both suites on pushes and pull requests.

## Service boundaries

| Component | Responsibility |
| --- | --- |
| Spring Cloud Gateway | Exposes booking and documentation routes on loopback port 8080. Compose DNS resolves the API service. |
| Booking API | Spring MVC, OAuth2 JWT validation including issuer and audience, owner-scoped reads, database transactions, generated OpenAPI. |
| Redis | Caches seat maps for 1.7–2.3 seconds by default. An atomic fixed-window counter admits up to 30 hold requests per subject per minute, including retries. On Redis failure, browsing falls back to SQL and new hold attempts return 503. |
| PostgreSQL + Flyway | Own inventory, hold ownership and deadlines, bookings, outbox records, and issued tickets. |
| Worker + Kafka | Relays confirmed bookings and consumes them in a distinct consumer group. Run multiple workers against the same database and topic. |
| Keycloak | Provides local identities, an authorization-code flow with PKCE for Swagger, and a development-only password grant for automated acceptance tests. |

Configuration comes from environment variables in Compose. A separate discovery registry or Config Server adds little to this fixed deployment. The gateway URL, database connection, issuer, key-set URL, Redis host and Kafka bootstrap servers can be overridden without rebuilding the application.

## Transaction and recovery rules

- A per-owner, per-key transaction lock serializes concurrent retries. Reusing the key for the same sorted seat set returns the existing hold, including its current confirmation state. Changing the requested seats or show returns 409. Failed attempts do not consume a key.
- Each reservation takes inventory row locks in database seat order. Availability is checked in a subsequent statement using the default PostgreSQL READ COMMITTED isolation. Waiting for a lock cannot give the caller a stale transaction-start deadline. Aborting a multi-seat request releases all its locks.
- Checkout takes the same seat locks. A successful confirmation writes the outbox row in the booking transaction. An expired hold can be reclaimed immediately without a timer. Repeating a successful checkout returns the confirmed hold.
- The relay locks an unpublished record with SKIP LOCKED and marks it published after the Kafka acknowledgement. A crash between acknowledgement and commit can cause another publication. The message key and value are the booking UUID. Topic version v1 defines the event as a confirmed booking ID.
- The consumer transaction inserts tickets under a unique (booking, seat) constraint. Recovery retries ticket issuance after transient errors. Malformed UUIDs go directly to the dead-letter topic. The local demo uses a shared database for inventory and issuance.

## Publish and deploy

The archive contains the repository root, workflow, source and tests. Extract it and initialize Git inside the seatline directory. Create an empty GitHub repository under your own account, then use its URL:

```bash
git init -b main
git add .
git commit -m "Build reserved-seat ticketing service"
git remote add origin YOUR_GITHUB_REPOSITORY_URL
git push -u origin main
```

The setup script creates unique local credentials. Rerun it when upgrading an existing checkout to add the Redis password while preserving the database and user credentials. Both Git and Docker build contexts exclude the generated realm and .env. The simulated checkout is registered only under the demo Spring profile. It models a successful payment decision and performs no financial transaction.

Before accepting real customers, integrate a payment provider with authenticated callbacks, reconciliation and refunds. Replace the disposable identity server, remove password grants, configure TLS, managed secrets, database backups and restore drills, replicated Kafka with authenticated clients, and application monitoring. Set retention for completed outbox rows, measure hot-show contention and relay throughput, and run dependency and container vulnerability scans against the versions you deploy. Compose is a single-host demo deployment. Its broker and database volumes survive container restarts. Removing volumes deletes local booking history.

## HTTP contracts and configuration

common.endpoints.Endpoints owns the endpoint path constants. The dto package defines the request and response records used by the controllers and OpenAPI. Hold requests validate the show ID, seat count and seat labels before entering the transaction. The booking service enforces distinct seats, expiry and inventory conflicts.

ApiErrors.java maps MVC exceptions to Problem Details. Clients can branch on the code field, for example VALIDATION_FAILED (400), SEAT_UNAVAILABLE (409), RATE_LIMITED (429) or ADMISSION_UNAVAILABLE (503). Validation failures include an errors array with field names and messages. Authentication failures are handled by the bearer-token security filter.

The API and worker share api/src/main/resources/application.yaml. It defines the Kafka topic and consumer group, Redis key prefixes and cache TTL, relay interval, JDBC, JWT and Swagger settings. Supply database credentials and identity URLs through the environment. Gateway routes live in gateway/src/main/resources/application.yml. Broker topology and container startup settings live in compose.yaml.

## Kafka recovery and deployment

The relay marks an outbox row published after the broker acknowledges it. On timeout the database transaction rolls back and a later poll tries again. Producer idempotence handles broker-level retries. The ticket uniqueness constraint handles a new publication of the same booking.

The ticket listener allows one initial attempt plus three retries spaced two seconds apart by default. A malformed booking ID bypasses retries. An unknown booking ID or persistent database failure exhausts the retry budget and goes to the DLT on the original partition. DLT publication must succeed before recovery completes. Outages can therefore accumulate dead letters even for valid bookings. Operators must monitor both consumer lag and DLT arrivals.

Inspect failed values and source headers in the local demo:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic seatline.booking-confirmed.v1.dlt \
  --from-beginning --property print.headers=true --property print.key=true
```

For a valid affected booking, repair the cause, verify its confirmed database row, and republish its booking UUID as both key and value to the confirmed topic. Confirm ticket IDs using the owner's ticket endpoint. Quarantine malformed records for investigation. Replaying an entire DLT indiscriminately can repeatedly enqueue bad records.

Compose runs one plaintext broker/controller. Production requires independently deployed Kafka nodes, a controller quorum that tolerates node loss, replicated topics across failure domains (including internal topics), and appropriate minimum in-sync replicas. Configure encrypted and authenticated clients, topic ACLs, retention, lag/DLT alerts, and a replay owner. Provision source and DLT with equal partition counts. Changing the application's replication setting does not reassign replicas of existing topics. Verify failover, replay, and throughput in the actual deployment.

## Redis persistence and recovery

Compose mounts config/redis.conf and stores Redis data on the redisdata volume. AOF uses every-second fsync. RDB snapshot thresholds are 1 change in 900 seconds, 10 in 300 seconds, or 10,000 in 60 seconds. Redis uses the AOF on startup when both formats are enabled. The jittered seat-map TTL and one-minute hold-attempt window still apply. Cache entries and throttling counters share an eviction budget, so memory pressure can still evict a counter.

Run `bash tests/redis-recovery.sh` against the disposable local stack. It restores an expiring key from an RDB-only copy using an isolated Redis process. It then updates the original key, waits for local AOF fsync, kills the original Redis process, recreates the container and checks the newer value and TTL. It does not simulate host loss, power failure, or an off-host backup restore. Keep backups outside the Redis host for recovery from volume loss. Compose has one Redis node and no automatic replica promotion.

### Seat-map caching

`RedisConfig` enables Spring Cache and registers `seatMaps` at startup. Unknown cache names fail at resolution. A missing show key in `seatMaps` loads the map from PostgreSQL through `@Cacheable`.

| Setting | Behavior |
| --- | --- |
| `spring.data.redis.*` | Spring Boot configures the Redis client, including credentials, TLS and timeouts. |
| `spring.cache.redis.time-to-live` | Base seat-map TTL, two seconds by default. |
| `spring.cache.redis.key-prefix` | Full seat-map key prefix. The default produces keys such as `seatmap:1`. |
| `spring.cache.redis.enable-statistics` | Enables local cache counters when set to true. |
| `spring.cache.redis.cache-null-values` | Defaults to false in this application. The seat-map query skips empty results. |
| `seatline.redis.seat-map-jitter-percent` | Randomizes each entry's TTL by up to 15% by default. Set it to 0 for fixed expiry. |
| `seatline.redis.hold-attempt-prefix` | Namespace for the Lua rate limiter's counters. |

The previous Seatline TTL and prefix property names still work as fallbacks. Cached values use typed JSON for `List<SeatAvailability>`. The serializer copies the application's Jackson configuration and disables default typing in the cache copy.

The cache manager defers cache changes requested inside a Spring transaction until commit. Seatline evicts after a reservation or checkout commits using `@TransactionalEventListener` and `@CacheEvict`. The cache error handler logs and suppresses Redis access failures on this path. On a read failure, the API loads the map from PostgreSQL. A failed eviction leaves the cached snapshot until its TTL expires.

`HoldLimit` uses Lua to count each attempt and set the counter's initial expiry atomically. The counter persists even if the booking subsequently fails. PostgreSQL owns seat allocation and verifies current availability on every hold.

Kafka's earliest offset policy applies when the ticket group has no usable committed offset. Under normal restart the group resumes from its committed offsets. Record acknowledgements and idempotent ticket inserts handle redelivery.

## Java package layout

The booking module uses the base package dev.seatline under api/src/main/java.

| Package | Contents |
| --- | --- |
| api and api.advice | HTTP controllers and centralized error responses |
| common.exception and common.mapper | Booking exceptions and conversion from a hold to its HTTP response |
| config | HTTP security, OpenAPI and Kafka recovery configuration |
| dto | API request and response records |
| common.enums | Booking error codes and their HTTP statuses |
| common.endpoints | Shared HTTP endpoint path constants |
| model | Hold, show and ticket entities and the seat-availability projection |
| service | Booking transactions, seat-map queries, and admission limits |
| model.postgresql | PostgreSQL access for inventory, bookings, tickets and the outbox |
| messaging | Outbox publication and Kafka ticket issuance |

Runtime configuration and Flyway migrations live in api/src/main/resources. The gateway is a separate Maven module.

## Persistence and mapping

Spring Data JPA and Hibernate load shows, owner-scoped holds and tickets. Flyway owns the PostgreSQL schema, and Hibernate validates the mapped tables at startup. PostgreSQL-specific commands use JdbcTemplate on the same data source and participate in the service's JPA transaction. Confirmation refreshes the managed hold after locking and after the conditional SQL update so that a concurrent checkout cannot leave the response stale.

BookingMapper is a MapStruct Spring bean. Maven generates its implementation and Lombok generates constructors for required dependencies in controllers, services, concrete repositories and workers. Entities have protected no-argument constructors for Hibernate. Request and response DTOs remain Java records. Import api/pom.xml as a Maven project to pick up its annotation processors.

The Spring Data store interfaces extend JpaRepository. Entity columns match Flyway names explicitly. Controllers document operations, status codes and schemas through OpenAPI 3 annotations. The booking service authorizes its owner argument against the authenticated principal before entering each public operation. The owner-scoped database lookup separately prevents access to another customer's booking.

Redis client configuration lives under spring.data.redis in application.yaml. Compose supplies the generated password and keeps Redis off host ports. An external deployment can supply REDIS_HOST, REDIS_PORT, REDIS_PASSWORD, REDIS_SSL_ENABLED, REDIS_COMMAND_TIMEOUT and REDIS_CONNECT_TIMEOUT. Server persistence settings live in config/redis.conf.
