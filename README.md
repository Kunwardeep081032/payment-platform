# Payment Platform

[![CI](https://github.com/Kunwardeep081032/payment-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/Kunwardeep081032/payment-platform/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-4.1-231F20)

An event-driven payment system built from six Spring Boot microservices. Users register, log in, top up a wallet,
pay each other and refund payments. Every payment is settled by a **saga** between the payment and ledger services
over Kafka, and both parties are notified by email (SMS and push are wired in, backed by mock providers).

The project is about the hard parts of payments, not the CRUD:

- **Money is never lost or duplicated**, even with client retries, duplicate Kafka deliveries, crashes between
  steps and concurrent requests.
- **Notifications are never silently dropped or sent twice**, even when the email provider fails.
- **Every claim is tested**: 83 automated tests, plus k6 load tests against the full stack in Docker.

**Stack:** Java 21 · Spring Boot 4 · Spring Cloud Gateway · Spring Security (OAuth2 resource server, RS256 JWT) ·
Apache Kafka (KRaft) · PostgreSQL · Redis · Flyway · Docker Compose · Testcontainers · k6 · GitHub Actions

---

## Contents

- [Quick start](#quick-start)
- [High-level design](#high-level-design)
  - [Requirements](#1-requirements)
  - [System context](#2-system-context)
  - [Architecture](#3-architecture)
  - [Services and data ownership](#4-services-and-data-ownership)
  - [Communication and event catalogue](#5-communication-and-event-catalogue)
  - [Key flows](#6-key-flows)
  - [Data model](#7-data-model)
  - [Consistency and reliability](#8-consistency-and-reliability)
  - [Security](#9-security)
  - [Rate limiting](#10-rate-limiting)
  - [Scalability and performance](#11-scalability-and-performance)
  - [Deployment](#12-deployment)
- [Design patterns](#design-patterns)
- [API reference](#api-reference)
- [Testing](#testing)
- [Load test results](#load-test-results)
- [Project layout](#project-layout)
- [Limitations and roadmap](#limitations-and-roadmap)

---

## Quick start

Requirements: **Docker**, **JDK 21+** and **Maven 3.9+**.

```bash
# 1. Build the service jars
mvn -DskipTests package

# 2. Start everything: Kafka, Postgres, Redis, MailHog, mock SMS/push APIs and the six services
docker compose -f infra/docker-compose.yml --profile apps up -d --build

# Port 8080 already taken on your machine? Choose another port for the gateway:
GATEWAY_PORT=8088 docker compose -f infra/docker-compose.yml --profile apps up -d --build
```

| What | Where |
|---|---|
| API gateway (the only public entry point) | http://localhost:8080 |
| MailHog inbox (every email the platform sends) | http://localhost:8025 |

The services take a minute or two to start. Then walk through the whole flow:

```bash
GW=http://localhost:8080

# Register two users (password: 8-72 characters)
curl -s -X POST $GW/api/users -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","fullName":"Asha","password":"correct-horse-battery"}'
curl -s -X POST $GW/api/users -H 'Content-Type: application/json' \
  -d '{"email":"ravi@example.com","fullName":"Ravi","password":"correct-horse-battery"}'
# -> note each "id"

# Log in as Asha: returns an access token (15 min) and a refresh token (14 days)
TOKEN=$(curl -s -X POST $GW/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","password":"correct-horse-battery"}' | jq -r .accessToken)

# Add test money to Asha's wallet (enabled by the "demo" profile only)
curl -s -X POST $GW/api/ledger/top-ups -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"requestId":"'$(uuidgen)'","userId":"<asha-id>","amount":1000}'

# Pay Ravi 250 INR. Sending the same Idempotency-Key again returns the same payment, never a second one.
curl -s -X POST $GW/api/payments -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"payerId":"<asha-id>","payeeId":"<ravi-id>","amount":250,"currency":"INR"}'

# About a second later: the payment is COMPLETED, Asha's balance is 750,
# and MailHog shows "Payment sent" to Asha and "Payment received" to Ravi.
curl -s $GW/api/payments/<payment-id> -H "Authorization: Bearer $TOKEN"
curl -s $GW/api/ledger/wallets/<asha-id> -H "Authorization: Bearer $TOKEN"
```

Run only the infrastructure (and the services from your IDE) with
`docker compose -f infra/docker-compose.yml up -d --wait`.

---

## High-level design

### 1. Requirements

**Functional**

| # | Requirement |
|---|---|
| F1 | Users register with email and password, log in, refresh their session and log out. |
| F2 | Each user has a wallet per currency; balances can never go negative. |
| F3 | A user can pay another user from their own wallet. |
| F4 | The payee can refund a completed payment, fully or in parts, never more than was paid. |
| F5 | Payer and payee are notified of every payment and refund outcome (email; SMS and push pluggable). |
| F6 | Users can see only their own profile, wallet, payments and notifications. |

**Non-functional**

| # | Requirement | How it is met |
|---|---|---|
| N1 | **No double charge** when a client retries | Idempotency keys, unique constraints, `INSERT … ON CONFLICT` |
| N2 | **No lost or duplicated money** across services | Transactional outbox, idempotent consumers, double-entry ledger with unique postings |
| N3 | **Survive crashes** at any step | Every state change and its outgoing event commit in one local transaction; Kafka redelivers |
| N4 | **Notifications are eventually delivered** or explicitly given up | Worker retries, delivery reports, scheduled reconciliation, dead-letter topics |
| N5 | **Stateless, horizontally scalable** services | JWT auth, no sessions; Kafka consumer groups; rate-limit state in Redis |
| N6 | **Abuse protection** | Sliding-window rate limits per IP (login) and per user (API) |
| N7 | **Low latency API** | Payment acceptance is one local transaction; settlement is asynchronous |

**Out of scope:** currency conversion, real payment providers (cards, UPI), KYC, admin tooling.

### 2. System context

```mermaid
flowchart LR
    user([End user / client app])
    subgraph platform [Payment Platform]
        gw[API Gateway]
    end
    smtp[(SMTP server<br/>MailHog locally)]
    sms[(SMS provider<br/>mock API locally)]
    push[(Push provider<br/>mock API locally)]

    user -- "REST + JWT over HTTPS" --> gw
    platform -- email --> smtp
    platform -- SMS --> sms
    platform -- push --> push
```

Clients talk only to the gateway. Everything else (services, Kafka, databases, Redis) lives on a private network.

### 3. Architecture

```mermaid
flowchart TB
    client([Client app])

    subgraph edge [Edge]
        gw[API Gateway<br/>JWT check · rate limit · routing]
    end

    subgraph services [Services]
        direction LR
        us[User Service<br/>accounts · login · JWKS]
        ps[Payment Service<br/>payments · refunds]
        ls[Ledger Service<br/>wallets · double entry]
        ns[Notification Service<br/>notifications · tracking]
    end

    kafka{{Kafka event bus<br/>user · payment · ledger · notification topics}}

    subgraph delivery [Delivery]
        direction LR
        w[Notification Workers<br/>retry · de-duplication]
        mail[(SMTP<br/>MailHog)]
        mock[(SMS and push<br/>mock APIs)]
    end

    subgraph data [Data: one database per service]
        direction LR
        udb[(user_db)]
        pdb[(payment_db)]
        ldb[(ledger_db)]
        ndb[(notification_db)]
        redis[(Redis)]
    end

    client -->|HTTPS + JWT| gw
    gw -->|REST| services
    gw -.->|rate-limit counters| redis
    services <-->|events through the outbox| kafka
    kafka -->|notification requests| w
    w -->|delivery reports| kafka
    w --> mail
    w --> mock
    w -.->|de-dup markers| redis
    us --- udb
    ps --- pdb
    ls --- ldb
    ns --- ndb
```

**Architectural style.** Microservices with **database per service**. Requests that need an immediate answer
(register, log in, create a payment, read data) are synchronous REST through the gateway. Everything that
crosses a service boundary after that (settlement, refunds, notifications, delivery reports) is **asynchronous
over Kafka**, which decouples services in time: the ledger or the email provider can be down without failing
the user's request.

**Why choreography, not orchestration.** The saga has two participants and a linear flow, so each service
reacting to events keeps them independent without a central coordinator. Each participant still has an
explicit state machine, so illegal transitions (e.g. `FAILED → COMPLETED`) are rejected.

### 4. Services and data ownership

| Service | Port | Owns (database) | Responsibility |
|---|---|---|---|
| `api-gateway` | 8080 | — (Redis counters) | Single entry point. Validates JWTs, enforces rate limits, routes by path. |
| `user-service` | 8081 | `users`: users, refresh tokens | Registration, BCrypt passwords, login, token rotation, logout. Signs RS256 access tokens and publishes the public key (JWKS). Announces `user.registered` / `user.updated`. |
| `payment-service` | 8082 | `payments`: payments, refunds | Accepts payments and refunds idempotently, starts the saga, records outcomes, enforces refund rules and ownership. |
| `ledger-service` | 8083 | `ledger`: accounts, transactions, entries | Double-entry bookkeeping. Moves money atomically or refuses (insufficient funds), creates a wallet per new user. The source of truth for balances. |
| `notification-service` | 8084 | `notifications`: notifications, user contacts | Turns payment outcomes into per-channel notifications, keeps a copy of contact details (from `user.events`), tracks delivery, re-dispatches stuck notifications. |
| `notification-workers` | — | — (Redis de-dup) | Stateless delivery: email over SMTP, SMS and push over HTTP, with retries and de-duplication. Reports each result. |

No service reads another service's database. Data a service needs from elsewhere arrives as events and is kept
as a local copy (e.g. notification-service's `user_contacts`).

### 5. Communication and event catalogue

| Topic | Producer | Consumers | Key | Events |
|---|---|---|---|---|
| `user.events` | user-service | ledger-service, notification-service | user id | `user.registered`, `user.updated` |
| `payment.events` | payment-service | ledger-service, notification-service | payment id | `payment.requested`, `refund.requested`, `payment.completed`, `payment.failed`, `refund.completed`, `refund.failed` |
| `ledger.events` | ledger-service | payment-service | payment id | `payment.completed`, `payment.failed`, `refund.completed`, `refund.failed` |
| `notification.email` / `.sms` / `.push` | notification-service | notification-workers | user id | `notification.requested` |
| `notification.delivery` | notification-workers | notification-service | notification id | `notification.sent`, `notification.failed` |
| `<topic>-dlt` | any consumer's error handler | operators | as original | messages that can never be processed |

Every message carries `event-id` and `event-type` headers. The **key decides the partition**, so all events
for one payment are consumed in order by a single consumer thread, while different payments are processed in
parallel (3 partitions, 3 consumer threads per service).

### 6. Key flows

#### 6.1 Payment (saga, happy path and failure)

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant G as Gateway
    participant P as Payment Service
    participant PDB as payment_db
    participant K as Kafka
    participant L as Ledger Service
    participant LDB as ledger_db

    C->>G: POST /api/payments (JWT, Idempotency-Key)
    G->>G: verify JWT, apply rate limit
    G->>P: forward request
    P->>PDB: one transaction:<br/>insert payment PENDING (ON CONFLICT DO NOTHING)<br/>insert outbox event payment.requested
    P-->>C: 201 Created, status PENDING (a retry gets 200 + Idempotent-Replayed)
    P->>K: outbox publisher sends payment.requested (key = payment id)
    K->>L: payment.requested
    L->>LDB: one transaction:<br/>record event id, skip if already seen<br/>lock both accounts in id order<br/>debit payer and credit payee, or refuse<br/>insert outbox event with the result
    L->>K: payment.completed or payment.failed
    K->>P: ledger result
    P->>PDB: one transaction:<br/>record event id<br/>PENDING to COMPLETED or FAILED<br/>insert outbox event with the outcome
    P->>K: outcome on payment.events
    Note over K: notification-service picks up the outcome (see 6.4)
```

If any service crashes at any point, the local transaction either committed (and its event is in the outbox,
to be published) or rolled back (and Kafka redelivers the input event). Duplicates are absorbed by
`processed_events` and by unique constraints such as one ledger transaction per payment.

#### 6.2 Refund

```mermaid
sequenceDiagram
    autonumber
    actor Payee
    participant P as Payment Service
    participant K as Kafka
    participant L as Ledger Service

    Payee->>P: POST /api/payments/{id}/refunds (Idempotency-Key)
    P->>P: lock payment row (SELECT … FOR UPDATE)<br/>rules: payment COMPLETED, caller is payee,<br/>amount ≤ paid − already refunded
    P->>P: INSERT refund PENDING + outbox(refund.requested)<br/>trigger keeps payments.refunded_amount
    P-->>Payee: 201 Created
    P->>K: refund.requested
    K->>L: refund.requested
    L->>L: REFUND transaction linked to the original:<br/>DEBIT payee, CREDIT payer (or refuse)
    L->>K: refund.completed | refund.failed
    K->>P: result → refund COMPLETED | FAILED<br/>(a failed refund releases its reserved amount)
```

The row lock serialises concurrent refunds of the same payment, and a `CHECK (refunded_amount BETWEEN 0 AND
amount)` constraint makes over-refunding impossible even if application logic were wrong.

#### 6.3 Login, refresh-token rotation and reuse detection

```mermaid
sequenceDiagram
    autonumber
    actor C as Client
    participant U as User Service
    participant DB as user_db
    participant S as Any other service

    C->>U: POST /api/auth/login (email, password)
    U->>DB: find user by email (case-insensitive), verify BCrypt hash
    Note right of U: unknown emails are checked against a dummy hash,<br/>so both failures take the same time
    U->>DB: store refresh token as SHA-256 hash, new family id
    U-->>C: access token (RS256 JWT, 15 min) + refresh token (opaque, 14 days)
    C->>S: request with Bearer access token
    S->>U: GET /.well-known/jwks.json (once, then cached)
    S->>S: verify signature, issuer and expiry, subject = user id
    C->>U: POST /api/auth/refresh with refresh token R1
    U->>DB: R1 is valid, so revoke R1 and issue R2 in the same family
    U-->>C: new access token + R2
    Note over C,U: If R1 is ever presented again (a stolen copy),<br/>the whole family is revoked: attacker and victim are both logged out.
    C->>U: POST /api/auth/logout with R2
    U-->>C: 204 No Content, family revoked (idempotent)
```

#### 6.4 Notification delivery and reconciliation

```mermaid
sequenceDiagram
    autonumber
    participant K as Kafka
    participant N as Notification Service
    participant W as Worker
    participant R as Redis
    participant M as SMTP (MailHog)

    K->>N: payment.completed
    N->>N: one notification per party and channel, PENDING<br/>(unique on source event + user + channel) + outbox
    N->>K: notification.requested → notification.email
    K->>W: notification.requested
    W->>R: already sent? SET NX claim (expires 2 min)
    alt not sent yet and claim won
        W->>M: send (up to 3 attempts, backoff 1 s then 2 s)
        W->>R: mark sent (kept 7 days)
        W->>K: notification.sent
    else permanent failure / retries exhausted
        W->>K: notification.failed
    end
    K->>N: delivery report → SENT | FAILED
    loop every minute: reconciler
        N->>N: PENDING with no report for 15 min<br/>(FOR UPDATE SKIP LOCKED)
        N->>K: dispatch again (at most 3 dispatches in total), then give up → FAILED
    end
```

The Redis claim and sent marker make a redelivered or re-dispatched message harmless: an email already sent is
reported as `ALREADY_SENT` instead of being sent again.

### 7. Data model

Each service owns its schema, managed by Flyway migrations. All four have `outbox_events` (events waiting to be
published) and the consumers have `processed_events` (ids of events already handled).

```mermaid
erDiagram
    USERS ||--o{ REFRESH_TOKENS : has
    USERS {
        uuid id PK
        varchar email "unique, case-insensitive"
        varchar full_name
        varchar password_hash "BCrypt"
        varchar status "ACTIVE, SUSPENDED, CLOSED"
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        uuid family_id "rotation chain"
        varchar token_hash "SHA-256, unique"
        timestamptz expires_at
        timestamptz revoked_at
    }
```

```mermaid
erDiagram
    PAYMENTS ||--o{ REFUNDS : has
    PAYMENTS {
        uuid id PK
        uuid payer_id
        uuid payee_id "CHECK payer differs"
        varchar idempotency_key "unique per payer"
        numeric amount "CHECK above 0"
        varchar currency "ISO 4217"
        varchar status "PENDING, COMPLETED, FAILED"
        numeric refunded_amount "trigger-maintained, CHECK at most amount"
    }
    REFUNDS {
        uuid id PK
        uuid payment_id FK
        varchar idempotency_key "unique per payment"
        numeric amount
        varchar status "PENDING, COMPLETED, FAILED"
    }
```

```mermaid
erDiagram
    ACCOUNTS ||--o{ LEDGER_ENTRIES : "debited or credited"
    LEDGER_TRANSACTIONS ||--|{ LEDGER_ENTRIES : "exactly one debit and one credit"
    LEDGER_TRANSACTIONS |o--o{ LEDGER_TRANSACTIONS : "refund of"
    ACCOUNTS {
        uuid id PK
        uuid owner_id "unique with currency"
        varchar currency
        varchar type "USER or SYSTEM"
        numeric balance "CHECK not negative for USER"
    }
    LEDGER_TRANSACTIONS {
        uuid id PK
        varchar type "PAYMENT, TOP_UP, REFUND"
        uuid reference_id "unique with type: posted once"
        uuid original_transaction_id FK "set only for refunds"
    }
    LEDGER_ENTRIES {
        bigint id PK
        uuid transaction_id FK
        uuid account_id FK
        varchar direction "DEBIT or CREDIT"
        numeric amount
    }
```

```mermaid
erDiagram
    USER_CONTACTS ||--o{ NOTIFICATIONS : "addressed via"
    USER_CONTACTS {
        uuid user_id PK
        varchar email "copied from user.events"
        varchar full_name
    }
    NOTIFICATIONS {
        uuid id PK
        uuid source_event_id "unique with user and channel"
        uuid user_id
        varchar channel "EMAIL, SMS, PUSH"
        varchar status "PENDING, SENT, FAILED"
        int attempts
        int dispatch_count "reconciliation re-sends"
        timestamptz last_dispatched_at
    }
```

Money is stored as `NUMERIC(19,4)`, never floating point. The database enforces the invariants that matter
most (no overdraft, no over-refund, one posting per payment, one notification per event and channel), so a
bug in application code cannot break them.

### 8. Consistency and reliability

**Delivery guarantees**

| Concern | Guarantee | Mechanism |
|---|---|---|
| State change + event publication | Atomic | Transactional outbox: the event row commits with the state change; a poller publishes it |
| Event publication | At least once, in order per key | Outbox poller with a Postgres advisory lock (one publisher at a time), idempotent Kafka producer, `acks=all` |
| Event processing | Effectively exactly once | `processed_events` insert in the same transaction as the effects; duplicates are skipped |
| Ledger postings | Exactly once per payment / refund | `UNIQUE (type, reference_id)` on ledger transactions |
| API requests | Exactly once per idempotency key | `UNIQUE (payer_id, idempotency_key)` + `ON CONFLICT DO NOTHING`; same body → replay, different body → 409 |
| Email delivery | At least once, de-duplicated | Retries + reconciliation, Redis claim / sent marker |

**Failure scenarios**

| What fails | What happens |
|---|---|
| Payment service crashes after accepting a payment | The payment and its event committed together; the outbox publishes on restart. |
| Kafka is down | APIs keep accepting payments; events wait in the outbox and flow when Kafka returns. |
| Ledger is down | Payments stay `PENDING`; `payment.requested` waits in Kafka and is processed on restart. |
| Ledger crashes mid-transfer | The database transaction rolls back; Kafka redelivers; nothing was half-posted. |
| The same event is delivered twice | `processed_events` skips it; unique constraints back this up. |
| Two refunds race on one payment | Serialised by a row lock; the `CHECK` constraint rejects any over-refund. |
| Opposite transfers A→B and B→A at once | Accounts are always locked in id order, so they cannot deadlock. |
| A message can never be processed (bad JSON, invalid transition) | Sent to `<topic>-dlt` so it cannot block the partition. |
| A transient error while processing | Retried with exponential backoff (1 s up to 30 s). |
| Email provider down | The worker makes up to 3 attempts with backoff, then reports the failure; the reconciler re-dispatches stuck notifications (at most 3 dispatches in total), then marks them `FAILED`. |
| Worker crashes after sending, before reporting | Re-dispatch finds the Redis sent marker: reported as sent, not sent twice. |
| Redis down | Rate limiting fails open (the API stays up); workers retry. |

### 9. Security

| Layer | Control |
|---|---|
| Authentication | RS256 JWT access tokens (15 min) signed by user-service. Every service validates them itself with the public key from `/.well-known/jwks.json`, checking signature, issuer and expiry, so a request that bypasses the gateway gains nothing. |
| Sessions | Opaque refresh tokens (14 days), stored only as SHA-256 hashes, rotated on every use; reuse of an old token revokes the whole family. Logout revokes the family. |
| Passwords | BCrypt. Login answers the same error, in the same time, for an unknown email and a wrong password, so accounts cannot be enumerated. |
| Authorisation | Ownership checks in each service: only the payer creates a payment as themselves, payer and payee may view it, only the payee may refund; users see only their own profile, wallet and notifications. |
| Abuse | Sliding-window rate limits: 10/min per IP on login and registration, 120/min per user on the API. |
| Network | Only the gateway is published; databases, Kafka and Redis are internal. Container ports bind to `127.0.0.1`. Services run as a non-root user. |
| Data | No secrets in the repository; signing keys come from environment variables. Event contents are kept out of error logs. |

### 10. Rate limiting

A **sliding-log** limiter in Redis, run as one atomic Lua script per request:

```lua
ZREMRANGEBYSCORE key -inf (now - window)   -- forget requests older than the window
count = ZCARD key
if count < limit then
    ZADD key now <unique-member>            -- record this request
    PEXPIRE key window                      -- the whole key disappears when idle
    return allowed
end
return refused, retry_after = oldest + window - now
```

- **Exact:** at most *limit* requests in **any** rolling window. A fixed window would let twice the limit
  through around a window boundary.
- **Atomic and shared:** the script runs inside Redis, so several gateway instances cannot both take the last slot.
- **One clock:** the script uses Redis `TIME`, so gateways with drifting clocks still agree.
- **Fail open:** if Redis is unreachable (1 s connect / 500 ms command timeouts), requests are allowed and a
  warning is logged: the limiter must never take the API down.
- **Client feedback:** `X-RateLimit-Limit` and `X-RateLimit-Remaining` on every response; `429` with
  `Retry-After` when refused.
- **Policies** (configurable): login, refresh and registration per client IP; everything else per user id from the token.

### 11. Scalability and performance

- **Stateless services:** any instance can serve any request (JWT, no server sessions), so each service scales
  horizontally behind the gateway.
- **Kafka partitioning:** topics have 3 partitions keyed by aggregate id; each consumer service runs 3 listener
  threads. Adding instances spreads partitions across them; adding partitions raises the ceiling.
- **Asynchronous settlement:** the API's critical path is one local transaction (37 ms median under load),
  independent of the ledger and notification pipeline.
- **Database:** one database per service, so each can move to its own server. Partial indexes keep hot queries
  (unpublished outbox rows, pending notifications) fast as tables grow.
- **Measured bottleneck:** on a single laptop, one shared Postgres's commit (disk flush) latency limits the
  platform to about 15 payments/s; each payment costs about 15 durable commits across the four databases.
  See [Load test results](#load-test-results).

### 12. Deployment

```mermaid
flowchart TB
    client([Client]) -->|"127.0.0.1:8080, the only published port"| gw

    subgraph compose [Private Docker Compose network]
        gw[api-gateway]

        subgraph apps [Application containers]
            direction LR
            us[user-service]
            ps[payment-service]
            ls[ledger-service]
            ns[notification-service]
            w[notification-workers]
        end

        subgraph infra [Infrastructure containers]
            direction LR
            kafka[(Kafka 4.1<br/>KRaft)]
            pg[(PostgreSQL 17<br/>4 databases)]
            redis[(Redis 7.4)]
            mh[MailHog]
            mock[WireMock<br/>SMS and push]
        end

        gw --> apps
        apps --> infra
    end
```

- One image per service from `infra/docker/app.Dockerfile` (JRE 21, non-root user).
- `docker compose --profile apps` runs everything; without the profile, only the infrastructure starts.
- Configuration is by environment variables (`DB_URL`, `KAFKA_BOOTSTRAP_SERVERS`, `REDIS_HOST`,
  `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY`, `GATEWAY_AUTH_LIMIT`, …).
- Health checks: `/actuator/health` on every service; Compose waits for Kafka, Postgres and Redis to be healthy.

For a real deployment: managed Postgres per service, a multi-broker Kafka cluster with replication factor 3,
Redis with a replica, fixed JWT keys from a secret store, TLS at a load balancer in front of the gateway.

---

## Design patterns

| Pattern | Where | Why |
|---|---|---|
| Transactional outbox | `common-lib` `Outbox`, `OutboxPublisher` | Atomic state change + event |
| Idempotent consumer | `ProcessedEvents` in each consumer | Effectively-once processing |
| Saga (choreography) | payment ↔ ledger | Distributed transaction without 2PC |
| State machine | `ProcessingStatus`, `DeliveryStatus` | Reject illegal transitions |
| Strategy | `RefundRule`, `NotificationChannel`, event handlers, `OutboxTopicRouter` | Add rules, channels and events without changing callers |
| Template method | `JsonLedgerEventHandler`, `HttpApiSender` | Shared parsing / HTTP flow, specific steps per subclass |
| Decorator | `RetryingSender`, `DeduplicatingSender` around each sender | Retry and de-dup compose with any channel |
| Ports and adapters | `PaymentEventPublisher`, `DeliveryLog`, `DeliveryReporter`, `RateLimiter` | Business logic independent of Kafka / Redis; easy fakes in tests |
| Repository, facade, DTO, parameter object | throughout | Clear layering: API → service → domain → persistence |

---

## API reference

All endpoints are reached through the gateway. Everything except registration, login/refresh/logout and the
public key needs `Authorization: Bearer <access token>`.

| Method | Path | Who | Notes |
|---|---|---|---|
| `POST` | `/api/users` | anyone | register |
| `GET` / `PATCH` | `/api/users/{id}` | that user | profile, rename |
| `POST` | `/api/auth/login` | anyone | → access + refresh token |
| `POST` | `/api/auth/refresh` | anyone with a refresh token | rotates the refresh token |
| `POST` | `/api/auth/logout` | anyone with a refresh token | 204, idempotent |
| `GET` | `/.well-known/jwks.json` | anyone | public signing key |
| `POST` | `/api/payments` | the payer | requires `Idempotency-Key` |
| `GET` | `/api/payments/{id}` | payer or payee | |
| `POST` | `/api/payments/{id}/refunds` | the payee | requires `Idempotency-Key` |
| `GET` | `/api/payments/{id}/refunds[/{refundId}]` | payer or payee | |
| `GET` | `/api/ledger/wallets/{userId}` | that user | balances |
| `GET` | `/api/ledger/wallets/{userId}/entries` | that user | statement, paginated |
| `POST` | `/api/ledger/top-ups` | that user | test money, `demo`/`local` profile only |
| `GET` | `/api/notifications?userId=…` | that user | recent notifications |
| `GET` | `/api/notifications/{id}` | its recipient | |

Errors use RFC 9457 problem details (`application/problem+json`), with per-field messages for validation errors.

---

## Testing

```bash
mvn verify
```

Only Docker is needed: integration tests start a throwaway PostgreSQL with **Testcontainers**. The same command
runs in GitHub Actions on every push.

| Area | What is tested |
|---|---|
| Payments | Idempotent create (201 / 200 replay / 409), saga outcomes, redelivered events applied once, contradictory events rejected as invalid transitions |
| Refunds | Rules (completed only, payee only, never over the paid amount), failed refunds releasing the reserved amount |
| Ledger | Double entry, insufficient funds, duplicate events, refunds linked to originals, top-ups |
| Auth | Login with real signed tokens, same error for wrong password and unknown email, refresh rotation, reuse revokes the family, logout, JWKS has no private parts, refresh tokens stored only as hashes |
| Ownership | Cross-user access refused (403) in every service |
| Outbox | In-order publishing, a failed send stops the batch and is retried later (no gaps) |
| Notifications | One per event and channel, delivery reports, state transitions, reconciliation and giving up |
| Workers | Retry with backoff, permanent vs retryable failures, Redis de-duplication, SMTP and HTTP senders |
| Gateway | Token required, rate-limit policies, 429 with `Retry-After`, health never limited |

83 tests in total.

---

## Load test results

Measured with [k6](https://k6.io) against the full platform in Docker on a laptop (4 vCPUs and 7 GB given to
Docker; all 11 containers and k6 on the same machine), with production durability settings.

**Sustained load: 10 new payments per second for 2 minutes** (open model, no client polling)

| Metric | Result |
|---|---|
| Payments accepted / settled | **1,201 / 1,201**, 0 errors |
| Duplicates | none: exactly 1,201 ledger transactions and 2,402 entries |
| API latency, `POST /api/payments` | p50 **37 ms** · p95 **229 ms** |
| End-to-end settle time (API → Kafka → ledger → Kafka → `COMPLETED`) | p50 **0.70 s** · p95 **1.15 s** · p99 **1.46 s** |

Settle time comes from the payment database's own timestamps, so measuring it adds no load. Above about
15 payments/s this machine falls behind (see [11](#11-scalability-and-performance)).

**Rate limiter:** one user firing 240 requests in a burst got **exactly 120** through and **exactly 120**
refused with `429` and `Retry-After`.

### Performance work

The first load test was slow: p95 settle time was over 15 s and the backlog kept growing. Measuring each hop
with database timestamps and profiling with **Java Flight Recorder** found three problems:

1. **The outbox publisher was the bottleneck.** It sent one event at a time and waited for each acknowledgement,
   then slept between batches even when events were waiting. It now sends the whole batch, waits for all
   acknowledgements together, marks them with one `UPDATE`, and continues while batches are full (Kafka's
   idempotent producer keeps the order). **Average time for an event to reach Kafka: 13.7 s → 0.57 s.**
2. **Consumers were waiting on the database, not using CPU.** JFR showed listener threads under 1% CPU and
   Postgres reads at p99 348 ms; sampled queries were stuck in `COMMIT`. An experiment with
   `synchronous_commit=off` raised the ceiling from about 15 to about 25 payments/s, confirming disk-flush latency
   as the limit on this hardware. Durability stays on; in production each service would have its own database.
3. **The first test design measured itself.** Every virtual user polled its payment 10 times a second, flooding
   the service under test. The test now sends payments at a fixed rate and reads settle times from the database.

Run it yourself: [`infra/loadtest`](infra/loadtest/README.md).

---

## Project layout

```
api-gateway/            routing, JWT check, Redis sliding-window rate limiter
user-service/           accounts, login, token signing and rotation (auth/)
payment-service/        payments, refunds, refund rules, saga participant
ledger-service/         wallets and double-entry bookkeeping
notification-service/   notifications, delivery tracking, reconciliation
notification-workers/   email / SMS / push delivery with retry and de-duplication
common/common-events/   event, topic and header definitions shared by all services
common/common-lib/      outbox, idempotent consumer, Kafka error handling, current user
infra/                  Docker Compose, Dockerfile, Postgres init, mock APIs, k6 load tests
.github/workflows/      CI: build and test on every push
```

## Limitations and roadmap

- Without `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY`, user-service generates a temporary signing key at startup, so
  tokens stop working when it restarts. Set both in any real deployment.
- The rate limiter reads the client IP from the connection; behind a load balancer it should take
  `X-Forwarded-For` from trusted proxies only.
- One shared Postgres limits throughput on a single machine.
- SMS and push use mock providers; a real provider is one new `NotificationSender`.
- **Next:** distributed tracing with OpenTelemetry (one trace across HTTP and Kafka), Prometheus/Grafana
  dashboards, a user-profile cache in Redis, and a recorded failure demo (stopping the ledger mid-payment).
