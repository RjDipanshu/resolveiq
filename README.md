# ResolveIQ

Full-stack AI-triaged incident & support ticket management platform.

## Repository Structure

- **`ticketservice/`** — Spring Boot 4 (Java 21) REST API with PostgreSQL, Flyway migrations, RabbitMQ Transactional Outbox, Stateless JWT RBAC (`USER`, `AGENT`, `ADMIN`), Optimistic Locking (`@Version`), Idempotency Keys, SLA Escalation Scheduler, and Resilience4j-protected Gemini AI Triage.
- **`resolveiq-ui/`** — React + Vite + Tailwind CSS dashboard with JWT authentication, idempotent ticket creation, AI triage insights, and optimistic locking `409 Conflict` handling.

## Quick Start

### 1. Full Stack with Docker (Backend + PostgreSQL + RabbitMQ)
```bash
cd ticketservice
docker compose up --build
```
Swagger UI: `http://localhost:8081/swagger-ui.html`  
RabbitMQ Management: `http://localhost:15672` (`guest` / `guest`)

### 2. Frontend (`resolveiq-ui`)
```bash
cd resolveiq-ui
npm install
npm run dev
```
Dashboard: `http://localhost:5173`
