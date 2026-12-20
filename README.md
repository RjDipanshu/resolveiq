# ResolveIQ — AI-Triaged Incident & Ticket Management Platform

**ResolveIQ** is a production-hardened, full-stack incident and support ticket management system built with **Spring Boot 4 (Java 21)**, **PostgreSQL 18**, **Flyway**, **RabbitMQ (Transactional Outbox)**, **Resilience4j**, and **React + Tailwind CSS**.

It is engineered around real-world distributed-systems and OWASP security patterns: crash-proof async event delivery, optimistic concurrency control, idempotent writes, automated SLA escalation, and resilient LLM triage with rule-based fallback.

---

## Architecture Overview

```mermaid
flowchart LR
    UI["React + Vite Dashboard<br/>(Port 5173)"] -->|JWT Bearer + Idempotency-Key| Sec["RateLimitFilter (Bucket4j)<br/>+ JwtAuthFilter + Security Headers"]
    Sec --> API["TicketController / AuthController / AdminUserController"]
    API --> Svc["TicketService (RBAC + IDOR + State Machine + @Version)"]
    Svc --> PG[("PostgreSQL 18<br/>(Flyway V1–V3)")]
    Outbox["OutboxRelayScheduler<br/>(Every 5s)"] -->|Reads PENDING| PG
    Outbox -->|Publishes| RMQ["RabbitMQ<br/>(resolveiq.exchange)"]
    RMQ -->|ticket.triage.queue| Triage["TicketTriageConsumer<br/>+ AiTriageService (@CircuitBreaker + @Retry)"]
    RMQ -->|ticket.email.queue| Mail["EmailNotificationConsumer<br/>+ EmailService (HTML SMTP)"]
    Triage -->|Gemini API / Fallback| PG
    SLA["SlaEscalationScheduler<br/>(Every 60s)"] -->|Escalates overdue -> CRITICAL| PG
```

---

## Key Features

### 1. Core Incident & Ticket Workflow
- **Paginated & Filtered Search (`GET /api/v1/tickets`)**: Dynamic JPQL filtering by `status` and `priority` with `Pageable` sorting (`createdAt,desc`), preventing unbounded memory loads.
- **Enum State Machine (`TicketStatus`)**: Rich domain model enforcing valid lifecycle transitions (`OPEN → IN_PROGRESS → RESOLVED → CLOSED`, plus `CLOSED → OPEN` reopen), rejecting invalid jumps (e.g., `OPEN → RESOLVED`) with `409 Conflict`.
- **Paginated Comments (`POST` & `GET /api/v1/tickets/{id}/comments`)**: Validated replies persisted with foreign-key integrity and paginated retrieval.
- **Immutable Audit Trail (`GET /api/v1/tickets/{id}/audit-logs`)**: Records `CREATED`, `ASSIGNED`, `STATUS_CHANGED`, `SLA_BREACHED`, `AI_TRIAGED` / `AI_TRIAGE_FALLBACK`, and `USER_ROLE_CHANGED` with acting user identity and timestamps.

### 2. Concurrency, Reliability & Distributed Systems
- **Idempotent Ticket Creation (`Idempotency-Key` Header)**: Prevents duplicate tickets on network retries or double-clicks using both application lookup and a PostgreSQL `UNIQUE` constraint (`DataIntegrityViolationException` race-condition recovery).
- **Optimistic Locking (`@Version`)**: Protects agent assignment (`PATCH /api/v1/tickets/{id}/assign`) against lost updates, rejecting stale `expectedVersion` writes with `409 Conflict`.
- **Transactional Outbox + RabbitMQ**: Ticket creation, SLA breaches, and email alerts write `PENDING` events to `outbox_events` inside the same database transaction as the entity change, relayed reliably by `OutboxRelayScheduler` to RabbitMQ (`ticket.triage.queue` & `ticket.email.queue`).
- **Automated SLA Escalation Engine**: `SlaEscalationScheduler` computes priority-based SLA deadlines (`CRITICAL`: 1h, `HIGH`: 4h, `MEDIUM`: 24h, `LOW`: 72h) and automatically escalates overdue active tickets to `CRITICAL` with audit logging and email alerts.
- **Resilient Gemini AI Triage (`AiTriageService`)**: Uses Spring `RestClient` wrapped in Resilience4j `@Retry` and `@CircuitBreaker` to classify category, priority, sentiment, and a suggested reply—falling back to deterministic keyword rules when the AI API is unavailable or the circuit is `OPEN`.
- **Asynchronous HTML Email Notifications**: `EmailService` + `EmailNotificationConsumer` send formatted HTML incident alerts on ticket creation, agent assignment, new comments, and SLA breaches.

### 3. Production OWASP Security Hardening
- **Stateless JWT & Role Hardening**: `JwtAuthFilter` + `BCryptPasswordEncoder`; public `/api/v1/auth/register` enforces strong passwords and always assigns `Role.USER`. Role promotions (`USER` / `AGENT` / `ADMIN`) are restricted to `ADMIN` via `PATCH /api/v1/admin/users/{id}/role`.
- **IDOR / BOLA Protection**: `USER` callers can only view or comment on tickets they created (`createdBy`), while `AGENT` and `ADMIN` have workspace-wide access.
- **Brute-Force Account Lockout**: 5 consecutive failed logins lock the account for 15 minutes (`423 Locked`), with generic `401` responses to prevent email enumeration.
- **Token-Bucket Rate Limiting (Bucket4j)**: Caps `/api/v1/auth/**` at `5 req/min` per IP and `POST /api/v1/tickets` at `10 req/min` per IP (`429 Too Many Requests` + `Retry-After`).
- **Prompt Injection & Output Sanitization (OWASP LLM01)**: Isolates ticket text in `<untrusted_ticket_data>` XML delimiters, validates AI categories against a strict allowlist, and strips HTML tags and URLs from `aiSuggestedReply`.
- **Security Headers & RFC 7807 Errors**: Enforces `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Content-Security-Policy: default-src 'self'`, `Referrer-Policy: no-referrer`, and consistent `ProblemDetail` JSON error responses across all `400`/`401`/`403`/`404`/`409`/`423`/`429` errors.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 4.2.0, Spring WebMVC, Spring Data JPA (Hibernate 7), Spring Security (JJWT `0.12.6`), Spring Validation, Spring AMQP (RabbitMQ), Spring Mail, Spring Actuator |
| **Resilience & Rate Limiting** | Resilience4j (`2.4.0` CircuitBreaker + Retry), Bucket4j (`8.23.0`) |
| **Database & Migrations** | PostgreSQL 18, Flyway (`V1` schema, `V2` `created_by`, `V3` account lockout) |
| **API Docs** | SpringDoc OpenAPI / Swagger UI (`3.0.0`) |
| **Frontend** | React, Vite, Tailwind CSS v4, Axios, Lucide Icons |
| **Testing & DevOps** | JUnit 5, MockMvc, Testcontainers (`postgres:18-alpine`), Docker, Docker Compose, GitHub Actions CI |

---

## Project Structure

```text
resolveiq/
├── .github/workflows/ci.yml        # GitHub Actions CI (Backend compile + Frontend build)
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/resolveiq/ticketservice/
│       │   ├── config/             # DataSeeder, OpenApiConfig, RabbitMqConfig
│       │   ├── controller/         # AuthController, TicketController, AdminUserController
│       │   ├── dto/                # Validated Java record DTOs
│       │   ├── entity/             # Ticket, Comment, AppUser, TicketAuditLog, OutboxEvent, Enums
│       │   ├── event/              # TicketCreatedEvent, EmailNotificationEvent, Consumers
│       │   ├── exception/          # GlobalExceptionHandler (RFC 7807) & custom exceptions
│       │   ├── repository/         # Spring Data JPA repositories
│       │   ├── security/           # SecurityConfig, JwtAuthFilter, JwtService, RateLimitFilter
│       │   └── service/            # TicketService, AiTriageService, EmailService, Schedulers
│       ├── main/resources/
│       │   ├── db/migration/       # V1__init_schema.sql, V2__..., V3__...
│       │   ├── application.yaml
│       │   ├── application-dev.yml
│       │   └── application-prod.yml
│       └── test/java/com/resolveiq/ticketservice/
│           ├── SecurityHardeningTest.java
│           ├── ResolveIqEndToEndTest.java
│           └── TicketIntegrationTest.java
├── frontend/
│   ├── Dockerfile
│   ├── package.json
│   └── src/
│       ├── api/client.js           # Axios JWT + 401 interceptor
│       ├── components/             # CreateTicketModal.jsx (idempotent UUID key)
│       ├── pages/                  # TicketDetailPage.jsx (409 conflict banner + AI triage card)
│       └── App.jsx
├── .env.example
├── .gitignore
└── docker-compose.yml              # Postgres 18 + RabbitMQ + Backend + Frontend
```

---

## API Endpoints Summary

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public (5/min) | Register a new `USER` account |
| `POST` | `/api/v1/auth/login` | Public (5/min) | Authenticate & receive JWT (locks after 5 failures) |
| `POST` | `/api/v1/tickets` | Authenticated (10/min) | Create ticket (supports `Idempotency-Key` header) |
| `GET` | `/api/v1/tickets` | Authenticated | Paginated & filtered tickets (scoped for `USER`) |
| `GET` | `/api/v1/tickets/{id}` | Owner / `AGENT` / `ADMIN` | Get ticket details |
| `PATCH` | `/api/v1/tickets/{id}/status` | `AGENT` / `ADMIN` | Transition status via state machine |
| `PATCH` | `/api/v1/tickets/{id}/assign` | `AGENT` / `ADMIN` | Assign agent with optimistic locking (`expectedVersion`) |
| `POST` | `/api/v1/tickets/{id}/comments` | Owner / `AGENT` / `ADMIN` | Add a comment |
| `GET` | `/api/v1/tickets/{id}/comments` | Owner / `AGENT` / `ADMIN` | Paginated comments |
| `GET` | `/api/v1/tickets/{id}/audit-logs` | `ADMIN` | Full immutable audit history |
| `PATCH` | `/api/v1/admin/users/{id}/role` | `ADMIN` | Promote/demote user role |
| `GET` | `/swagger-ui.html` | Public | Interactive Swagger UI |
| `GET` | `/actuator/health` | Public | Health check |
| `GET` | `/actuator/circuitbreakers` | `ADMIN` | Resilience4j circuit breaker state |

---

## Quick Start

### Option 1: Full Stack with Docker Compose
```bash
cp .env.example .env
docker compose up --build
```
- **Frontend:** `http://localhost:3000`
- **Backend Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **RabbitMQ Management:** `http://localhost:15672` (`guest` / `guest`)

### Option 2: Local Development (Without Docker)
1. **Start Backend** (requires PostgreSQL 18 on `localhost:5432` with database `resolveiq_db`):
   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```
2. **Start Frontend**:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open `http://localhost:5173`.

### Running Tests
```bash
cd backend
./mvnw test
```
- `SecurityHardeningTest` & `TicketserviceApplicationTests` run against PostgreSQL (`dev` profile).
- `ResolveIqEndToEndTest` & `TicketIntegrationTest` use **Testcontainers** (`postgres:18-alpine`) when Docker is running.
