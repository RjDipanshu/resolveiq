# ResolveIQ

Full-stack AI-triaged incident & support ticket management platform.

## Project Structure

```text
resolveiq/
├── .github/workflows/ci.yml    # GitHub Actions CI (Backend + Frontend)
├── backend/                    # Spring Boot 4 (Java 21) REST API
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── frontend/                   # React + Vite + Tailwind CSS Dashboard
│   ├── Dockerfile
│   ├── package.json
│   └── src/
├── .env.example                # Environment variables template
├── .gitignore
└── docker-compose.yml          # Full-stack local orchestration
```

## Quick Start

### 1. Full Stack with Docker Compose
```bash
docker compose up --build
```
- **Frontend:** `http://localhost:3000`
- **Backend Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **RabbitMQ Management:** `http://localhost:15672` (`guest` / `guest`)

### 2. Local Development (Without Docker)
**Backend:**
```bash
cd backend
./mvnw spring-boot:run
```
**Frontend:**
```bash
cd frontend
npm install
npm run dev
```
Dashboard: `http://localhost:5173`
