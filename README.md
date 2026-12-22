# Prowider — Lead Generation & Automatic Distribution System

A production-structured, concurrency-safe full-stack monorepo that automatically routes customer service enquiries to **exactly 3 distinct providers** using mandatory rules, persistent round-robin fairness, strict PostgreSQL row-level locking, real-time Server-Sent Events (SSE), and HMAC-verified idempotent payment webhooks.

---

## Architecture Overview

```text
┌────────────────────┐      HTTP / REST      ┌─────────────────────────────┐      JDBC / Hikari      ┌───────────────────┐
│  Next.js Frontend  │ ────────────────────▶ │  Spring Boot 3.4 (Java 21)  │ ──────────────────────▶ │   PostgreSQL 16   │
│  App Router + TW   │ ◀──────────────────── │  JPA + Flyway + Validation  │ ◀────────────────────── │  Row Locks + UKs  │
│    (/frontend)     │     SSE Stream        │          (/backend)         │    SELECT FOR UPDATE    │   (Strict ACID)   │
└────────────────────┘   /api/events/stream  └─────────────────────────────┘                         └───────────────────┘
```

### Tech Stack
- **Backend (`/backend`):** Java 21, Spring Boot 3.4.5, Spring Web, Spring Data JPA, Spring Validation, Flyway, PostgreSQL Driver, Lombok, Server-Sent Events (`SseEmitter`).
- **Frontend (`/frontend`):** Next.js 15 (App Router), React 19, TypeScript, Tailwind CSS, Lucide Icons.
- **Database:** PostgreSQL 16 with Flyway schema migrations (`V1__init_schema.sql`, `V2__seed_initial_data.sql`) plus idempotent `DataSeeder` verification on startup.

---

## Quick Start (Local Development)

### Option 1: Docker Compose (Recommended)
```bash
docker compose up --build
```
- Frontend: http://localhost:3000
- Backend API: http://localhost:8080
- PostgreSQL: `localhost:5432` (`prowider` / `postgres` / `postgres`)

### Option 2: Run Manually

1. **Create PostgreSQL database:**
   ```sql
   CREATE DATABASE prowider;
   ```
2. **Start the Spring Boot backend:**
   ```bash
   cd backend
   # Copy backend/.env.example values into your shell environment as needed
   mvn spring-boot:run
   ```
   Flyway automatically creates all tables, constraints, indexes, and seeds Services 1–3, Providers 1–8, and `provider_services` idempotently.

3. **Start the Next.js frontend:**
   ```bash
   cd frontend
   cp .env.example .env.local
   npm install
   npm run dev
   ```
   Open http://localhost:3000.

> **Default local dev keys** (override in production!):
> - `ADMIN_TEST_KEY`: `prowider-admin-test-key`
> - `WEBHOOK_SECRET`: `prowider-dev-webhook-secret-change-me`

---

## Cloud Deployment

- **PostgreSQL + Backend (Render / Railway):**
  - Provision a managed PostgreSQL instance.
  - Deploy `/backend` using `backend/Dockerfile`.
  - Set env vars: `DATABASE_URL` (`jdbc:postgresql://<host>:<port>/<db>`), `DB_USERNAME`, `DB_PASSWORD`, `WEBHOOK_SECRET` (strong random secret), `ADMIN_TEST_KEY` (strong random key), `CORS_ALLOWED_ORIGINS` (your Vercel URL), `PORT`.
- **Frontend (Vercel):**
  - Import the repository with Root Directory set to `frontend`.
  - Set `NEXT_PUBLIC_API_URL` to your deployed Spring Boot backend URL (no trailing slash).
  - Deploy.

---

## Database Design & Constraints

```text
services (id PK, code UNIQUE, name, rotation_index)
    ▲                                        ▲
    │                                        │
    │ 1:N (service_id)                       │ M:N via provider_services (PK: provider_id, service_id)
    │                                        │
leads (id PK, customer_name, mobile_number, city, service_id FK,
       description, allocation_status, pending_reason, created_at)
       CONSTRAINT uk_leads_mobile_service UNIQUE (mobile_number, service_id)
    ▲                                        ▼
    │ 1:N (lead_id)                    providers (id PK, name UNIQUE, email, monthly_quota=10,
    │                                             leads_received=0, active=true, subscription_status,
lead_assignments (id PK, lead_id FK,              version, created_at, updated_at)
                  provider_id FK,                 CHECK (monthly_quota > 0 AND leads_received >= 0
                  is_mandatory,                          AND leads_received <= monthly_quota)
                  notification_status,       ▲
                  notification_error,        │ 1:N (provider_id)
                  retry_count, assigned_at)  │
    CONSTRAINT uk_lead_assignments_lead_provider UNIQUE (lead_id, provider_id)
                                             payments (id PK, provider_id FK, amount, status,
                                                       external_order_id UNIQUE, created_at, updated_at)
                                                 ▲
                                                 │ 0..1:N (payment_id nullable)
                                             payment_webhook_events (id PK, event_id UNIQUE, payment_id FK,
                                                                     event_type, signature_valid, status,
                                                                     payload, processed_at)
```

### Seeded Provider–Service Mappings
- **Providers 1, 2, 3, 4:** Service 1 and Service 3
- **Providers 5, 6, 7, 8:** Service 2 and Service 3

---

## Core Engineering Design

### 1. Lead Allocation Algorithm
Every allocated lead must go to **exactly 3 distinct providers**:

| Service | Mandatory Providers | Round-Robin Pool | Pool Picks |
| :--- | :--- | :--- | :--- |
| `SERVICE_1` | Provider 1 | Providers 2, 3, 4 | 2 |
| `SERVICE_2` | Provider 5 | Providers 6, 7, 8 | 2 |
| `SERVICE_3` | Provider 1, Provider 4 | Providers 2, 3, 5, 6, 7, 8 | 1 |

- Eligible providers must satisfy `active = true` **AND** `leads_received < monthly_quota`.
- The non-mandatory selection starts at `services.rotation_index % poolSize` (persisted in PostgreSQL so fairness survives restarts) and walks forward, skipping ineligible providers. On success, `rotation_index` advances atomically by the steps traversed.
- If **any mandatory provider** is inactive or quota-exhausted, or fewer than the required eligible pool providers exist:
  - No partial assignments are created.
  - `leads_received` and `rotation_index` are unchanged.
  - The lead is saved as `PENDING_ALLOCATION` with a clear `pending_reason`.
- Email notification runs *after* persisting the lead and its 3 `lead_assignments`. If notification fails, the assignments stay safely committed with `notification_status = 'FAILED'` and can be retried independently without creating duplicate assignments.

### 2. Concurrency Handling
- Lead creation + allocation executes inside a single `@Transactional` method.
- **Deadlock-free pessimistic locking (`SELECT ... FOR UPDATE`):**
  1. Lock the `services` row (`findByCodeForUpdate`) to serialize `rotation_index` updates.
  2. Lock all linked `providers` rows in **deterministic ascending ID order** (`ORDER BY p.id ASC`) to prevent lock-order inversion deadlocks and guarantee `leads_received` never exceeds `monthly_quota`.
- **Database-level safety nets:**
  - `UNIQUE (mobile_number, service_id)` prevents duplicate enquiries even under simultaneous identical submissions (mapped cleanly to **HTTP 409 Conflict**).
  - `UNIQUE (lead_id, provider_id)` guarantees no provider receives the same lead twice.
  - `CHECK (leads_received <= monthly_quota)` enforces quota integrity inside PostgreSQL itself.
- SSE events are emitted strictly inside `TransactionSynchronization.afterCommit()` so dashboards never read uncommitted or rolled-back data.

### 3. Webhook Security & Idempotency
- **HMAC-SHA256 verification:** The raw JSON request body is signed with `WEBHOOK_SECRET` and passed in the `X-Webhook-Signature` header (raw lowercase hex or `sha256=<hex>`). Verification uses constant-time comparison (`MessageDigest.isEqual`) to prevent timing side-channel attacks. Invalid signatures are rejected with **401 Unauthorized** and recorded in `payment_webhook_events` with `status = 'REJECTED_SIGNATURE'`.
- **Strict idempotency:** `payment_webhook_events.event_id` has a `UNIQUE` constraint. Replaying an already-processed `event_id` returns **200 OK** with `status: "DUPLICATE"` and never double-resets a provider's quota (including under concurrent replay races).
- **Atomic reset on `SUCCESS`:** Only valid, non-duplicate `SUCCESS` webhooks atomically mark `payments.status = 'SUCCESS'`, set `providers.subscription_status = 'ACTIVE'`, reset `providers.leads_received = 0`, set `providers.monthly_quota = 10`, record the audit row, and broadcast a `quota_reset` SSE event.
- **Failed payments (`FAILED`):** Mark `payments.status = 'FAILED'` and record the event without resetting quota.
- **Admin protection:** All `/api/test/**`, `/api/payments/events`, `/api/leads/pending/**`, `/api/notifications/**`, and `PATCH /api/providers/{id}/toggle-active` routes require a valid `X-Admin-Key` header verified in constant time against `ADMIN_TEST_KEY`.

---

## REST API Reference

### Public Endpoints
| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/health` | Health check & active SSE client count |
| `GET` | `/api/services` | List the 3 services and their `rotationIndex` |
| `POST` | `/api/leads` | Submit lead & trigger atomic allocation (`201`, `400`, `409`) |
| `GET` | `/api/dashboard?search=&serviceCode=&page=0&size=10` | All 8 providers, quotas, KPI summary, and paginated/filtered leads |
| `GET` | `/api/events/stream` | SSE stream (`lead_allocated`, `lead_pending`, `quota_reset`, `notification_updated`, `provider_status_changed`, `heartbeat`) |

### Subscription & Webhook Endpoints
| Method | Endpoint | Auth Header | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/subscribe` | Public | Creates a `PENDING` payment; returns `paymentId` & `externalOrderId` (does NOT reset quota) |
| `POST` | `/api/webhook/payment-success` | `X-Webhook-Signature` | Verifies HMAC-SHA256, enforces idempotency, processes `SUCCESS`/`FAILED` |
| `GET` | `/api/payments/events` | `X-Admin-Key` | Returns recent payments & webhook audit events |

### Admin / Testing Endpoints (`X-Admin-Key` required)
| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/test/auth/verify` | Verify `X-Admin-Key` for `/test-tools` unlock gate |
| `POST` | `/api/test/leads/single?serviceCode=` | Generate 1 random lead |
| `POST` | `/api/test/leads/batch?count=10&serviceCode=` | Run `count` (1–100) concurrent submissions via thread pool |
| `POST` | `/api/test/webhook/simulate` | Simulate `payment-success`, `payment-failed`, `duplicate-webhook`, or `invalid-signature` |
| `GET/POST` | `/api/test/notification-config` | Read/toggle `failNextLead` & `failureRatePercent` |
| `GET` | `/api/leads/pending` | List `PENDING_ALLOCATION` leads and reasons |
| `POST` | `/api/leads/pending/{leadId}/retry` | Retry allocation for a pending lead |
| `GET` | `/api/notifications/failed` | List `FAILED` email notifications |
| `POST` | `/api/notifications/{assignmentId}/retry` | Retry a failed notification without creating duplicate assignments |
| `PATCH` | `/api/providers/{id}/toggle-active` | Toggle provider `active` status |

---

## Pages
- `/` — Overview & distribution rules summary
- `/request-service` — Public customer enquiry form (no default service selected)
- `/dashboard` — Real-time SSE dashboard for all 8 providers
- `/test-tools` — Admin-key gated testing panel (load tests, webhooks, toggles, retries, audit logs)
