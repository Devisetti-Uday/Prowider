# Prowider – Lead Generation & Automatic Distribution System

Monorepo implementation for the Book My Packers Full Stack Developer Intern assessment:
- **Backend (`/backend`):** Java 21, Spring Boot 3.4.5, Spring Data JPA, Flyway, SSE (`SseEmitter`)
- **Frontend (`/frontend`):** Next.js 15 (App Router), React, TypeScript, Tailwind CSS
- **Database:** PostgreSQL (no in-memory storage, JSON files, or SQLite)

## Live Demo & Deployment Details
- **Live Demo URL:** `<add-deployed-frontend-url>`
- **Backend API Base URL:** `<add-deployed-backend-url>`
- **Deployment Architecture:** PostgreSQL + Spring Boot container (`backend/Dockerfile`) and Next.js app (`frontend/Dockerfile` / Vercel), with `docker-compose.yml` for local orchestration.

## Local Setup & Installation

### 1. Database
Create a PostgreSQL database named `prowider`:
```bash
psql -U postgres -h localhost -p 5432 -c "CREATE DATABASE prowider;"
