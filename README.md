# PayCore: HR & Payroll Management System

[![Java](https://img.shields.io/badge/Java-21-orange)](#tech-stack)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen)](#tech-stack)
[![React](https://img.shields.io/badge/React-19-61dafb)](#tech-stack)
[![CI](https://github.com/bipro77/hrm-payroll/actions/workflows/ci.yml/badge.svg?branch=dev)](https://github.com/bipro77/hrm-payroll/actions/workflows/ci.yml)
[![Status](https://img.shields.io/badge/status-active%20development-yellow)](#roadmap)

PayCore is a role-aware HR and payroll platform for small and mid-size businesses. It covers employee records, attendance, leave and payroll in one web application, with a stateless REST API secured by JWT and role-based access control.

It is built as a modular monolith: one deployable backend, organised by feature and layer, so modules can be split out later if the need arises.

**Live demo:** https://bipro-project.duckdns.org. Choose **Try as HR** or **Try as Employee**. The demo accounts are read-only and all data is fictional; please do not enter a real password.

---

## Table of Contents

- [Screenshots](#screenshots)
- [Features](#features)
- [Architecture](#architecture)
- [Tech Stack](#tech-stack)
- [Roles and Permissions](#roles-and-permissions)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Configuration](#configuration)
- [Running with Docker](#running-with-docker)
- [API Reference](#api-reference)
- [Security](#security)
- [Testing](#testing)
- [Known Limitations](#known-limitations)
- [Roadmap](#roadmap)
- [Contributing and Branching](#contributing-and-branching)
- [Contact](#contact)

---

## Screenshots

Every screen has a light and a dark theme. The moon and sun button in the header switches between them, and the choice is remembered.

| Landing page | Landing page, dark |
|---|---|
| ![Landing page with Try as HR and Try as Employee buttons](docs/screenshots/landing.png) | ![Landing page in the dark theme](docs/screenshots/landing-dark.png) |

| Dashboard | Dashboard, dark |
|---|---|
| ![HR dashboard with attendance and payroll charts](docs/screenshots/dashboard.png) | ![HR dashboard in the dark theme](docs/screenshots/dashboard-dark.png) |

| Employees | Attendance, dark |
|---|---|
| ![Employee list with search and login status](docs/screenshots/employees.png) | ![Manage Attendance tab listing every employee's attendance, dark theme](docs/screenshots/attendance-dark.png) |

| Payroll | Leave, dark |
|---|---|
| ![Payroll list with gross, deductions and net pay](docs/screenshots/payroll.png) | ![Leave requests with approve and reject actions, dark theme](docs/screenshots/leave-dark.png) |

| Sign in, dark | Payslip PDF |
|---|---|
| ![Sign-in page in the dark theme with demo buttons](docs/screenshots/login-dark.png) | <img src="docs/screenshots/payslip.png" alt="Sample payslip PDF" width="420"> |

The screenshots show the public demo's invented data.

---

## Features

| Area | Implemented |
|---|---|
| Authentication | JWT access tokens (15 min), refresh-token rotation (7 days) in HttpOnly cookies, logout through a Redis token blacklist |
| Account security | Login rate limiting with temporary lockout, BCrypt password hashing, change password (revokes all refresh tokens), forgot/reset password by email |
| Access control | Four ranked roles, URL rules in `SecurityConfig`, method rules via `@PreAuthorize`, rules for who can create which role |
| Employees | Create, read, update, delete; paginated listing with search by name, email or department. HR adds an employee and, optionally, their login in one step; the employee gets an email to choose a password. Listing needs `HR_MANAGER`+; an `EMPLOYEE` can read only their own linked record |
| Attendance | Check-in and check-out, personal and per-employee summaries, HR override, today's present count. A nightly job records ABSENT (or ON_LEAVE) for working days nobody checked in on |
| Leave | Apply, approve, reject, cancel (including approved leave before it starts); balance counts working days only; personal history; HR review queue |
| Payroll | Payslip generation for one employee or in bulk, own and team payslips, status updates, delete, PDF download. Employees see only finalised and paid payslips; HR can preview a draft, which is watermarked |
| Dashboard | Headline counts, attendance for the last 7 days and net payroll for the last 6 months (HR and above) |
| Errors | Global exception handler returning consistent JSON error bodies |

---

## Architecture

```
┌──────────────────────────────────────────────────┐
│ Frontend: React 19 · TypeScript · Vite · CoreUI  │
│ Served by nginx; /api is proxied to the backend  │
└───────────────────────┬──────────────────────────┘
                        │ REST / JSON (Bearer token + refresh cookie)
┌───────────────────────▼──────────────────────────┐
│ Backend: Spring Boot 3.5 · Spring Security       │
│                                                  │
│  JwtAuthFilter → SecurityConfig (URL rules)      │
│     → Controllers (@PreAuthorize)                │
│     → Services → Repositories (Spring Data JPA)  │
│                                                  │
│  Modules: Auth · Employee · Attendance ·         │
│           Leave · Payroll · Dashboard            │
└───────────┬─────────────────────────┬────────────┘
            │                         │
    ┌───────▼────────┐        ┌───────▼────────┐
    │ PostgreSQL 16  │        │ Redis 7        │
    │ system of      │        │ token blacklist│
    │ record         │        │ login rate     │
    │                │        │ limits         │
    └────────────────┘        └────────────────┘
```

**Design principles**

- **Stateless API.** No server-side HTTP session. Authentication state lives in the signed JWT and the Redis blacklist.
- **Layered code.** Controller → Service → Repository, with request and response objects in a dedicated `dto` package.
- **Defence in depth.** Access is checked in the URL layer and again on each controller method.

---

## Tech Stack

**Backend:** Java 21 · Spring Boot 3.5 · Spring Security · Spring Data JPA (Hibernate) · Spring Validation · Spring Mail · jjwt 0.12.5 · Lombok · PostgreSQL · Redis · Maven

**Frontend:** React 19 · TypeScript · Vite · CoreUI 5 · React Router 7 · Axios

**Infrastructure:** Docker · Docker Compose · nginx (static frontend and `/api` reverse proxy)

---

## Roles and Permissions

Roles are ranked. A higher role can do everything a lower role can. A user can only create accounts with a role strictly below their own.

| Role | Rank | Summary of access |
|---|---|---|
| `SUPER_ADMIN` | 40 | Full access. Seeded at startup. Can create `ADMIN` accounts. |
| `ADMIN` | 30 | Administration endpoints, employee delete, payslip delete. Can create `HR_MANAGER` and `EMPLOYEE` accounts. |
| `HR_MANAGER` | 20 | Employee create and update, attendance and leave review, payroll generation and status. Can create `EMPLOYEE` accounts. |
| `EMPLOYEE` | 10 | Own attendance, leave requests and payslips, and their own employee record. |

Enforcement happens in two places:

1. **URL rules** in `SecurityConfig` (coarse, by path and HTTP method).
2. **`@PreAuthorize`** on controller methods (fine-grained), plus some checks in the service layer.

The role definitions live in `entity/Role.java`. The creation rule is `Role.canCreate`, checked by `RoleSecurityService` during registration.

---

## Project Structure

```
hrm-payroll/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/hrm/payroll/
│       │   ├── controller/   # REST endpoints: auth, employee, attendance, leave, payroll, dashboard
│       │   ├── service/      # Service interfaces; impl/ holds implementations
│       │   ├── entity/       # JPA entities (User, Employee, Attendance, Leave, Payroll, Role, tokens)
│       │   ├── repository/   # Spring Data repositories
│       │   ├── dto/          # Request and response objects
│       │   ├── enums/        # Attendance, leave and payroll status enums
│       │   ├── security/     # JwtAuthFilter, login rate limiter, cookie helper, role checks
│       │   ├── config/       # SecurityConfig, DataLoader (seed data)
│       │   └── exception/    # Global exception handling
│       ├── main/resources/   # application*.properties
│       └── test/             # Unit and startup tests
├── frontend/
│   ├── nginx.conf            # Static hosting and /api proxy
│   └── src/
│       ├── theme.css         # Brand colours on top of CoreUI
│       ├── api/              # Axios client and API calls
│       ├── auth/             # Session initialisation
│       ├── routes/           # Routes and ProtectedRoute
│       ├── layout/           # Sidebar, header, footer, default layout
│       ├── components/       # Shared pieces: logo, status badge, avatar
│       ├── utils/            # Money and date formatting
│       └── views/            # Dashboard, employees, attendance, leave, payroll, auth pages
├── docs/                     # Project documentation (in progress)
├── docker-compose.yml        # Production-style stack
└── docker-compose.dev.yml    # Local PostgreSQL and Redis only
```

---

## Getting Started

### Prerequisites

- Java 21 (or use the bundled `./mvnw`)
- Node.js 20 or later with npm
- Docker and Docker Compose

### Local development

```bash
# 1. Clone the repository
git clone https://github.com/bipro77/hrm-payroll.git
cd hrm-payroll

# 2. Start PostgreSQL and Redis
docker compose -f docker-compose.dev.yml up -d

# 3. Create a .env file in the project root (see Configuration)

# 4. Start the backend (the dev profile is the default)
cd backend
./mvnw spring-boot:run

# 5. In another terminal, start the frontend
cd frontend
npm install
npm run dev
```

| Service | URL |
|---|---|
| Frontend | http://localhost:5173 |
| Backend API | http://localhost:8080/api |

The dev profile also seeds demo employees through `DataLoader`. That seed only runs under the `dev` profile.

If your local dev database was created by Hibernate before Flyway was added, start the backend once with `FLYWAY_BASELINE_ON_MIGRATE=true` so Flyway adopts the existing schema as version 1.

---

## Configuration

The backend loads an optional `.env` file from the project root through `spring.config.import=optional:file:../.env[.properties]`. Values can also come from environment variables. Never commit `.env`. It is already listed in `.gitignore`.

| Variable | Required | Purpose |
|---|---|---|
| `JWT_SECRET` | Yes | HMAC signing key for access tokens. Use a long random value (at least 256 bits). |
| `DB_NAME`, `DB_USER`, `DB_PASS` | Yes | PostgreSQL database name and credentials |
| `SUPER_ADMIN_USERNAME`, `SUPER_ADMIN_EMAIL`, `SUPER_ADMIN_PASSWORD` | Yes | Seeded `SUPER_ADMIN` account, created at startup if missing |
| `ADMIN_USERNAME`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Yes | Seeded `ADMIN` account, created at startup if missing |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | For password reset | SMTP credentials |
| `FRONTEND_URL` | For password reset | Base URL used in reset-password links |
| `SERVER_COOKIE_SECURE` | No | `true` in production (HTTPS). Defaults to `true` in Docker Compose. |
| `SPRING_PROFILES_ACTIVE` | No | `dev` (default) or `prod` |
| `FLYWAY_BASELINE_ON_MIGRATE` | No | `true` only for a dev database created before Flyway. Leave `false` elsewhere. |

### Key settings

| Property | Default | Notes |
|---|---|---|
| `jwt.expiration-ms` | `900000` (15 min) | Access token lifetime |
| `jwt.refresh-expiration-ms` | `604800000` (7 days) | Refresh token lifetime |
| `auth.rate-limit.max-attempts` | `5` | Failed logins allowed per window |
| `auth.rate-limit.window-ms` | `60000` | Rate-limit window |
| `auth.rate-limit.lockout-ms` | `300000` (5 min) | Lockout duration after the limit is reached |
| `attendance.auto-absent.enabled` | `true` | Turn the nightly absence marking on or off (`ATTENDANCE_AUTO_ABSENT_ENABLED`) |
| `attendance.auto-absent.cron` | `0 30 0 * * *` | When it runs, in Spring cron format (`ATTENDANCE_AUTO_ABSENT_CRON`) |
| `attendance.auto-absent.zone` | server time zone | Time zone for the schedule, for example `Asia/Dhaka` (`ATTENDANCE_AUTO_ABSENT_ZONE`) |
| `attendance.auto-absent.catch-up-days` | `7` | Days re-checked at startup (`ATTENDANCE_AUTO_ABSENT_CATCH_UP_DAYS`) |
| `auth.invitation.expiration-ms` | `172800000` (48 h) | How long the "choose your password" link in an account invitation works |
| `auth.trusted-proxy-ips` | empty | Extra proxy IPs allowed to set `X-Forwarded-For`. Normally left empty: `server.forward-headers-strategy=native` already takes the client address and scheme from proxies on a private network, such as the bundled nginx. |
| `spring.jpa.hibernate.ddl-auto` | `update` (dev), `validate` (prod) | Production never changes the schema automatically. Flyway applies migrations from `db/migration`. |
| `payroll.rates.house-rent-allowance` | `0.40` | Fraction of basic salary |
| `payroll.rates.transport-allowance` | `0.10` | Fraction of basic salary |
| `payroll.rates.medical-allowance` | `0.05` | Fraction of basic salary |
| `payroll.rates.provident-fund` | `0.12` | Employee contribution, fraction of basic salary |
| `payroll.rates.income-tax` | `0.05` | Simplified flat rate, fraction of gross salary |
| `payroll.rates.professional-tax-flat` | `200.00` | Flat monthly amount |
| `leave.weekend-days` | `SATURDAY,SUNDAY` | Days that are not working days |
| `leave.holidays` | empty | Public holidays, ISO dates such as `2026-12-16,2026-12-25` |

The weekend and holidays form the working calendar. Leave balance counts only working days, unpaid leave deducts only working days, and the payroll per-day divisor is the number of working days in the month, so all three always agree. Set them with `LEAVE_WEEKEND_DAYS` and `LEAVE_HOLIDAYS`, or in `application.properties`. A change needs a restart and applies only to leave requested and payroll generated afterwards; leave that is already approved is never recounted. The application refuses to start if every day of the week is a weekend.

**Absent days are deducted.** Every working day that attendance marks `ABSENT` costs one per-day share (basic salary divided by the month's working days). A day with no attendance record is not treated as absent, so a forgotten entry never cuts pay by accident. Absent marks on weekends or holidays, and on days already covered by approved unpaid leave, are not deducted again. The combined cut can never exceed the basic salary. `HALF_DAY` and `ON_LEAVE` are not deducted here. Payrolls generated before this rule keep `absentDays` and `absentDeduction` at 0, so their stored totals stay valid.

Payroll rates can also be set with environment variables, for example `PAYROLL_RATES_PROVIDENT_FUND=0.10`. Rates must be between 0 and 1 (the flat tax must not be negative). The application refuses to start on an invalid value. A changed rate applies only to payroll generated afterwards, and stored payroll is never recalculated.

### Profiles

| Profile | Database | Redis | Schema | Extras |
|---|---|---|---|---|
| `dev` | Local PostgreSQL | localhost | `update` | Demo employee seed |
| `prod` | `hrm-db` container | `redis` container | Flyway migrates, then `validate` | Secure cookies by default |
| `demo` | used with another profile | | | Invented data and read-only accounts, see Public demo |

---

## Running with Docker

```bash
# Create .env first (see Configuration)
docker compose up -d --build
```

This starts:

- PostgreSQL 16 (`hrm-db`), with a health check and a named volume
- Redis 7
- The backend on the internal network, running the `prod` profile
- The frontend on port **80**, with nginx proxying `/api` to the backend

The backend is not published to the host; it is reached only through nginx. PostgreSQL and Redis are not published to the host in this file. The development compose file does publish them for local use.

### Public demo

A visitor can look around with one click and cannot change anything. Use it only on an installation that holds **no real data**. Add to `.env`:

```bash
SPRING_PROFILES_ACTIVE=prod,demo
DEMO_PASSWORD=choose-at-least-8-characters
VITE_DEMO_MODE=true
VITE_DEMO_PASSWORD=the-same-value-as-DEMO_PASSWORD
```

Then `docker compose up -d --build`.

- On first start five invented employees are created with attendance, leave and payslips, plus the accounts `demo.hr` (HR manager) and `demo.employee`.
- The login page shows **Try as HR** and **Try as Employee**, with a notice that the data is fictional and a real password must not be entered.
- Last month's payslips are marked paid, so the demo employee has one to download. The current month stays a draft.
- The backend rejects every `POST`, `PUT`, `PATCH` and `DELETE` from these accounts with `403` (signing in and out still work), and "forgot password" sends nothing for them. An administrator account listed as a demo account stops the application at startup.
- The demo password is visible in the built website. That is intended, because the accounts cannot write. Never reuse it anywhere else.
- The nightly auto-absent job is switched off. Instead, attendance and payslips for the invented employees are topped up at startup and every night.

---

### My profile

Every signed-in user has a **My Profile** page (`GET /api/profile`): their account and, when one is linked, their employee record. Anyone can add or remove their own picture (`GET`, `PUT`, `DELETE /api/profile/photo`; JPEG or PNG, stored as a 256-pixel JPEG without the original's metadata), and initials show until they do. Employees can change their own phone, address and emergency contact (`PUT /api/profile/contact`) and nothing else; name, department, salary and the rest stay with HR. A change is written to the audit log without the details themselves.

### Messages and calls

Signed-in users can message each other one to one or in groups, send files up to 5 MB, and make audio and video calls with screen sharing. Messages, files and calls are end-to-end encrypted.

**How the encryption works**

- Each user's browser creates an ECDH P-256 key pair when they first sign in. The server keeps the private key only after the browser has encrypted it with a key derived from the user's sign-in password (PBKDF2-SHA256, 600,000 rounds), so signing in on any browser opens the messages with no extra passphrase. Changing the password re-locks the key with the new one automatically. If an administrator or "forgot password" resets the password, the old key can no longer be opened: the user starts again with new keys and earlier messages are lost.
- Because the server also receives the password at sign-in, a malicious or compromised server could open the stored key. This design protects messages against a stolen database or backup, not against the server operator.
- Each conversation has an AES-256-GCM key, wrapped separately for every member. It is replaced when someone joins, leaves or resets their keys. People added later cannot read earlier messages.
- Calls use LiveKit frame encryption with a key derived from the conversation key. A browser that cannot encrypt is not allowed into a call.
- Signing out removes the private key and the push subscription from that browser. Signing in puts the key back.

**What it does not protect**

- The server knows who talks to whom, when and for how long, and the sizes of messages and files.
- Public keys are handed out by the server. Compare safety numbers (Info in a conversation) to rule out a substituted key.
- The web application itself is served by the same server, so whoever controls the server could serve altered code.
- It has not had an independent security audit.

**Turning on calls** (messaging works without this). Add to `.env`:

```
COMPOSE_PROFILES=calls
LIVEKIT_API_KEY=choose-a-name
LIVEKIT_API_SECRET=at-least-32-random-characters
```

Open these ports to the internet, in the cloud firewall and on the host: **7881/tcp**, **7882/udp** and **3478/udp**. The site must be served over HTTPS. Browsers reach LiveKit at `/livekit/` on the site's own address; a proxy in front of the bundled nginx must forward WebSocket upgrades. For a test on one machine also set `LIVEKIT_USE_EXTERNAL_IP=false`.

**Notifications while the app is closed** (optional). Create keys with `npx web-push generate-vapid-keys` and set `PUSH_PUBLIC_KEY`, `PUSH_PRIVATE_KEY` and `PUSH_SUBJECT` (a `mailto:` address). The notification never contains message text. A closed app shows a notification but does not ring like a phone; on iPhone the site must first be added to the Home Screen.

**Local development:** `docker compose -f docker-compose.dev.yml up -d` also starts LiveKit, and the `dev` profile is already configured for it.

One backend instance is assumed: live updates are held in memory.

### AI payslip explanation

A finalised or paid payslip has an **Explain this payslip** button (`GET /api/payroll/{id}/explanation`, same access rules as the payslip). Java calculates every figure, including the change since last month. Without AI it shows that text as it is; with AI, Google Gemini rewords it.

To turn AI on, create a key in [Google AI Studio](https://aistudio.google.com/) and add to `.env`:

```
AI_ENABLED=true
GEMINI_API_KEY=your-key
# AI_MODEL=gemini-3.5-flash-lite
```

- Only amounts, day counts and month names are sent: no names, IDs, emails or remarks.
- Answers are cached in Redis for 30 days. New calls are limited to 20 per user per hour and 200 per day.
- An answer that states an amount the payslip does not contain is discarded, and the standard text is shown instead.
- **Free tier:** Google may use what is sent to improve its products and people may review it, so do not use it for real salary data. Its terms also require a paid plan when the app is offered to users in the EEA, Switzerland or the UK. Check the [current terms](https://ai.google.dev/gemini-api/terms).

### AI chat search

With AI on, **Ask PayCore** (its own page, and a box in the header, Ctrl + K) answers questions such as "How many leave days do I have left?" (`POST /api/chat`). Gemini only says which of a fixed list of questions was asked; the answer is read from the database by the same services as the rest of the app, so the same access rules apply and no records are sent to Gemini. The question itself is sent, including any name typed in it. It reads only: nothing can be created, changed or approved from it.

- Everyone: own leave balance, own leave requests, own released payslip
- HR_MANAGER+: leave waiting for approval, draft payrolls, find an employee

### AI leave form filling

With AI on (same settings as above), **Apply Leave** has a box where an employee can write, for example, "I need next Sunday and Monday off". `POST /api/leaves/draft` returns the type and dates to fill the form with, and saves nothing; the employee checks and submits as usual, under the usual rules. Java rejects past, reversed or unreadable dates. Without AI the box is hidden.

Unlike the payslip explanation, this sends **the employee's own words** to Google. Use a paid key for real employees.

## API Reference

All endpoints are under `/api`. Unless marked as public, a request needs `Authorization: Bearer <access-token>`.

Access labels show the minimum role. Some endpoints also apply extra checks in the service layer.

### Auth (`/api/auth`)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/login` | Public | Returns an access token and sets the refresh cookie |
| POST | `/refresh` | Public (cookie) | Rotates the refresh token and returns a new access token |
| POST | `/logout` | Public | Blacklists the access token and revokes the refresh token |
| POST | `/register` | HR_MANAGER+ | Creates an account. The role must be below the caller's role. |
| POST | `/forgot-password` | Public | Sends a password-reset email |
| POST | `/reset-password` | Public | Sets a new password using a reset token |
| POST | `/change-password` | Authenticated | Changes the password and revokes all sessions |

### User administration (`/api/admin/users`)

| Method | Path | Access | Description |
|---|---|---|---|
| PATCH | `/{id}/role` | ADMIN+ | Change a user's role. The caller must outrank the target and can only assign a lower role than their own. |
| PATCH | `/{id}/status` | ADMIN+ | Activate or deactivate a user. Deactivation revokes refresh tokens. |

| PATCH | `/{id}/employee` | ADMIN+ | Link an existing account to an existing employee record (`{"employeeId": 7}`). For accounts created before onboarding existed. Both must be unlinked, and the caller must outrank the account. |

Nobody can change their own role or status. Role and status changes apply on the next request.

### Audit trail (`/api/admin/audit-logs`)

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/` | SUPER_ADMIN | Newest first. Optional filters: `action`, `actor`, `from`, `to` (ISO-8601 date-time), plus `page` and `size` (max 100). |

The trail is read-only through the API. There is no endpoint to change or delete entries. ADMIN cannot read it, because it records what ADMIN users do.

### Employees (`/api/employees`)

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/` | HR_MANAGER+ | Paginated list; `search` matches name, email or department |
| GET | `/{id}` | HR_MANAGER+, or the employee's own record | Get one employee |
| POST | `/` | HR_MANAGER+ | Create an employee only (no login account) |
| POST | `/onboard` | HR_MANAGER+ | Create an employee and, with `createAccount: true`, a login account. The username is the employee's email. The account has no usable password until the employee follows the emailed link. The role defaults to `EMPLOYEE` and must be below the caller's. If the email cannot be sent the employee and account are kept and the response has `invitationSent: false`. |
| POST | `/{id}/account` | HR_MANAGER+ | Create a login account for an existing employee who has none (for example one added before onboarding). Optional body `{"role": "EMPLOYEE"}`. The username is the employee's email and an invitation is emailed. Refused if the employee already has an account or the email is used by another account. |
| POST | `/{id}/invitation` | HR_MANAGER+ | Send a new invitation link (the old one stops working). Only for accounts whose password is not set yet. |
| PUT | `/{id}` | HR_MANAGER+ | Update an employee |
| DELETE | `/{id}` | ADMIN+ | Delete an employee |

### Attendance (`/api/attendance`)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/check-in` | Authenticated | Check in for today |
| PUT | `/check-out` | Authenticated | Check out for today |
| GET | `/my` | Authenticated | Own records |
| GET | `/my/summary` | Authenticated | Own summary |
| GET | `/` | HR_MANAGER+ | All records |
| GET | `/employee/{employeeId}` | HR_MANAGER+ | Records for one employee |
| GET | `/employee/{employeeId}/summary` | HR_MANAGER+ | Summary for one employee |
| POST | `/employee/{employeeId}/override` | HR_MANAGER+ | Manual HR correction |
| PUT | `/{id}` | HR_MANAGER+ | Update a record |
| GET | `/today/count` | HR_MANAGER+ | Number of employees present today |
| POST | `/mark-absent?date=YYYY-MM-DD` | HR_MANAGER+ | Record ABSENT (or ON_LEAVE for approved leave) for everyone with no record on a finished working day. The same job runs every night; use this for a day it missed. Safe to repeat. |

**Automatic absence.** Without a record a day is neither present nor absent, so a person who never showed up would be missing from absence lists and payroll. Every night (default 00:30) the application records the previous working day: `ABSENT` for employees with no record, `ON_LEAVE` for those on approved leave. Weekends, holidays (`leave.*`) and days before an employee's joining date are skipped, existing records are never changed, and HR can correct an auto-marked day with the normal override. At startup the last 7 days are checked too, so a night the application was down is made up for. Run one application instance, or add a distributed lock, if you scale out.

### Leave (`/api/leaves`)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/` | Authenticated | Apply for leave |
| GET | `/my` | Authenticated | Own leave requests |
| GET | `/` | HR_MANAGER+ | All leave requests |
| GET | `/{id}` | Authenticated | Request details |
| PUT | `/{id}/approve` | HR_MANAGER+ | Approve |
| PUT | `/{id}/reject` | HR_MANAGER+ | Reject |
| PUT | `/{id}/cancel` | Owner, or HR_MANAGER+ | The owner can cancel a pending request, or an approved one that has not started. HR_MANAGER+ can cancel anyone else's pending or approved leave. Every cancellation is audited and returns the days to the balance. |
| GET | `/draft` | Authenticated | Whether AI form filling is available |
| POST | `/draft` | Authenticated | Read a sentence into leave type and dates; saves nothing |

### Dashboard (`/api/dashboard`)

| Method | Path | Access | Purpose |
|---|---|---|---|
| GET | `/summary` | HR Manager and above | Attendance for 7 days and net payroll for 6 months |

### Payroll (`/api/payroll`)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/generate` | HR_MANAGER+ | Generate a payslip for one employee |
| POST | `/generate/bulk` | HR_MANAGER+ | Generate payslips in bulk |
| GET | `/my` | Authenticated | Own finalised and paid payslips |
| GET | `/` | HR_MANAGER+ | All payslips |
| GET | `/employee/{employeeId}` | HR_MANAGER+ | Payslips for one employee |
| GET | `/{id}` | Authenticated | Payslip details (employees: own, finalised or paid) |
| GET | `/{id}/pdf` | Authenticated | Payslip as PDF, same rules; a draft previewed by HR is watermarked |
| GET | `/{id}/explanation` | Authenticated | Payslip in plain language, same rules; finalised or paid only |
| GET | `/review?month&year` | HR_MANAGER+ | Drafts of a month worth checking: net pay changed by 20% or more, basic salary changed, more than 3 unpaid days, no attendance, or zero pay |
| GET | `/review/summary?month&year` | HR_MANAGER+ | The review in a few AI-written sentences; no names or amounts are sent to the AI |
| PATCH | `/{id}/status` | HR_MANAGER+ | Update payslip status |
| DELETE | `/{id}` | ADMIN+ | Delete a payslip |

Errors use one JSON shape from the global handler, and the security layer uses the same shape for 401 and 403 responses.

---

### Messages and calls

| Method | Path | Purpose |
|---|---|---|
| GET/PUT | `/api/messaging/keys/me` | Own key backup |
| GET | `/api/messaging/contacts` | People who can be contacted |
| GET/POST | `/api/messaging/conversations` | List and create conversations |
| POST | `/api/messaging/conversations/{id}/keys` | Store a new wrapped conversation key |
| GET/POST | `/api/messaging/conversations/{id}/messages` | Read and send encrypted messages |
| PUT/DELETE | `/api/messaging/messages/{id}` | Edit or delete an own message |
| POST | `/api/calls`, `/api/calls/{id}/join\|decline\|leave` | Calls |
| GET | `/api/calls`, `/api/calls/live` | History and running calls |
| GET | `/api/events` | Server-sent events |
| GET/POST | `/api/push/config\|subscribe\|unsubscribe` | Web Push |

## Security

- **Passwords:** BCrypt hashes. Password fields are never serialised (`@JsonIgnore`).
- **Access tokens:** Signed JWTs with a `role` claim, a `jti` and a 15-minute default lifetime. Each request is validated for signature, expiry and blacklist status. The user's role and active flag are then read from the database, so demotions and deactivations apply on the next request.
- **Refresh tokens:** Stored server-side, rotated on each use, delivered in an HttpOnly cookie. Presenting a token that was already used revokes the whole token family (every token from that login) and is audited, so a stolen token stops working along with its replacements.
- **Audit trail:** An append-only `audit_logs` table records failed and rate-limited logins, refresh-token reuse, password changes, user registration, role and status changes, employee deletion, and payroll generation, status changes and deletion. Each entry has the actor, the action, the affected record and a short detail. Entries never hold passwords or tokens. State changes are written in the same transaction as the change, so they commit or fail together. Security events are written in their own transaction so a failed login is still recorded. **Sensitive reads** are recorded too: an HR manager or above viewing someone else's payslip, a payroll list, an employee or the employee list (which includes salaries), and anyone opening the audit trail. One entry is written per request, and reading your own record is not logged. Read entries are written in their own transaction, and a failed write is logged as an error but does not break the read. SUPER_ADMIN can browse and filter the trail on the **Audit Log** page, or through `GET /api/admin/audit-logs`.
- **Logout and password change:** The current access token's `jti` goes into the Redis blacklist for its remaining lifetime.
- **Brute force:** Login attempts are counted per window in Redis. Exceeding the limit triggers a temporary lockout.
- **CORS:** Allowed origins come from `cors.allowed-origins`. Credentials are enabled only for those origins.
- **CSRF:** Disabled, because the API is stateless and uses Bearer tokens. The refresh cookie is the only cookie-based credential, so keep `SERVER_COOKIE_SECURE=true` over HTTPS.
- **Sensitive data:** Secrets belong in `.env` or the deployment environment. They must never be committed.

- **Secrets in git history:** An early commit (`45d9cb2`) contained a `.env` with database credentials, and early commits of `application.properties` contained a weak JWT secret. Anyone who cloned the repository has them. Rotate `DB_PASS`, `JWT_SECRET` and the seeded `SUPER_ADMIN_PASSWORD` and `ADMIN_PASSWORD` in every environment that ever used those values. Rewriting history does not help once the repository has been cloned. The development stack's database and seeded admin passwords were rotated on 2026-12-01. Repeat the rotation in every other environment.

To report a vulnerability, please contact the maintainer privately rather than opening a public issue.

---

## Testing

```bash
cd backend
./mvnw test
```

Current tests:

- `RoleTest`: role rank rules and the role lists used in authorisation
- `AuthServiceImplTest`: authentication service logic, including the role-creation check and login auditing
- `UserAdminServiceTest`: role and status rules, session revocation and auditing
- `RefreshTokenServiceImplTest`: rotation, expiry, and family revocation on token reuse
- `AuditServiceImplTest`: actor resolution, truncation, fail-closed state changes, and fail-safe security events
- `LeaveServiceImplTest`, `LeaveRequestValidationTest`: leave balance, working-day counting, self-review, cancel rules and date rules
- `LeaveDayCalculatorTest`, `LeaveRulesTest`: the working calendar and its configuration and validation
- `GlobalExceptionHandlerTest`: client errors map to 400, 404, 405 and 415, not 500
- `PayrollServiceImplTest`, `PayrollRatesTest`: salary calculation, absent and unpaid-leave deductions, configurable rates and their validation, and read auditing
- `EmployeeOnboardingServiceImplTest`, `EmployeeOnboardingIntegrationTest`: account creation, invitation expiry, mail failure, role limits, and the whole journey over HTTP (HR adds an employee, the employee sets a password from the link, logs in and uses a self-service endpoint)
- `AttendanceAutoMarkServiceImplTest`, `AttendanceAutoMarkIntegrationTest`: absent and on-leave marking, joining date, weekends and holidays, repeat runs, and the effect on payroll on real PostgreSQL
- `DemoModeIntegrationTest`: the read-only demo, who may download which payslip PDF, the dashboard summary and employee search
- `HrmPayrollApplicationTests`: boots the whole application against real PostgreSQL 16 and Redis containers, applies every Flyway migration and validates the schema
- `LeaveConcurrencyIntegrationTest`: two simultaneous applications cannot overspend the yearly balance (needs real PostgreSQL row locking)
- `QueryIntegrationTest`: repository queries on real PostgreSQL (attendance filters, audit search, token-family revocation)
- `SecurityAuditIntegrationTest`: end-to-end security flows through the HTTP stack (audit access rules, failed-login auditing, token reuse, change-password, privileged-read auditing)

The integration tests use [Testcontainers](https://testcontainers.com), so **Docker must be running**. They start their own PostgreSQL and Redis, never read your `.env`, and need no manual database. Without Docker they are skipped, not failed. The first run downloads the container images. In CI the GitHub runner provides Docker, so they run there on every push and pull request.

### Frontend tests

```bash
cd frontend
npm test            # one run, as CI does
npm run test:watch  # re-runs on every save
```

The frontend uses [Vitest](https://vitest.dev) and React Testing Library. The tests run in a simulated browser and never call the real backend: the API client is replaced by a stand-in.

- `utils/format.test.ts`, `views/payroll/PayslipDownloadButton.test.tsx`: money and date formats, and the PDF download button
- `api/errors.test.ts`: the server's own message is shown, an unreachable server and gateway errors (502, 503, 504) are reported as such, other errors use the page's wording
- `auth/authStorage.test.ts`: the access token stays in memory and never reaches localStorage, only non-sensitive session details are stored, expired or corrupted sessions are dropped, logout clears everything
- `routes/ProtectedRoute.test.tsx`: signed-out visitors go to the login page, users without the required role go to the dashboard
- `views/auth/LoginPage.test.tsx`: form validation, trimmed credentials, return to the page the user wanted, wrong password, unreachable server and timeout messages
- `views/employees/EmployeePage.test.tsx`: login badges, Create account and resend buttons only where they apply, role choices for each signed-in role, add, edit and delete flows, and the server's error messages

Coverage is still low. Attendance and the security filters need more tests (see the roadmap).

---

## Known Limitations

These are known gaps in the current code. They are listed here so that deployers can make an informed decision.

1. **Baseline migration was hand-derived.** The schema lives in `backend/src/main/resources/db/migration` (Flyway, `V1__baseline_schema.sql`), written from the entity mappings. The integration tests apply every migration to an empty PostgreSQL 16 and validate it against the entities. CI runs them on every push and pull request, and a push to `main` deploys only after they pass. Locally they need Docker and are skipped without it. Every later schema change needs a new `V<n>__` file.
2. **The development compose file uses a default password.** `docker-compose.dev.yml` is for local use only. It publishes PostgreSQL and Redis on `127.0.0.1` only. Production compose does not publish them.
3. **The audit trail has no retention or export policy.** Entries are kept forever and can be browsed or filtered, but not exported. Reads by ordinary employees of their own data are intentionally not logged.
4. **The working calendar is global and static.** One weekend and one holiday list (from configuration, needing a restart) apply to everyone. Holidays per branch or employee, and a screen for HR to maintain holidays, are not supported. Half-day leave is not supported either.
5. **Payroll rates are global.** One set of rates applies to every employee. Per-employee or per-grade rates, and a history of rate changes, are not supported.
6. **No Swagger or OpenAPI document** yet.
7. **Invitations need working SMTP.** Without it the employee and account are still created, but HR must fix the mail settings and press the resend button. The login name is the email address at creation time, and there is no endpoint to change a user's email yet.

---

## Roadmap

**Security hardening (next)**
- [x] Re-check user status and role on each request
- [x] Record-level access for `EMPLOYEE` on employee reads
- [x] Role change and user deactivation endpoints
- [x] Rotate credentials that appear in git history (done for the development stack; repeat in every other environment, see Security)
- [x] Refresh-token reuse detection with token-family revocation
- [x] Audit logging for role, payroll and access changes
- [x] Remove the development-only test endpoints from the codebase

**Quality and operations**
- [x] Flyway migrations, with `validate` against the migrated schema
- [x] Verify the V1 baseline against a live PostgreSQL 16 (integration tests with Testcontainers, run in CI)
- [ ] Tests for attendance, leave, payroll and security filters
- [ ] OpenAPI / Swagger documentation
- [x] CI pipeline with GitHub Actions (build, test, container image). Branch protection on `main` must still be switched on in GitHub, see Continuous integration
- [ ] Health and metrics endpoints for monitoring

**Features**
- [x] Payslip PDF generation (English only)
- [x] Payroll rates in configuration instead of code
- [ ] Email notifications for leave decisions and payslips
- [ ] Reporting and analytics dashboard
- [ ] Multi-tenancy (`tenant_id` on all tables)
- [ ] Biometric-ready attendance design
- [ ] AI features: CV screening and payroll anomaly detection

---

## Contributing and Branching

- Work on a feature branch and open a pull request into `main`.
- Keep commits focused. Use present-tense messages, for example `Add leave cancellation endpoint`.
- New endpoints need an access rule in `SecurityConfig` or a `@PreAuthorize` annotation, plus a test.
- Run `./mvnw test` before opening a pull request. CI repeats the check, but a local run is faster feedback.

### Continuous integration

GitHub Actions (`.github/workflows/ci.yml`) checks every push to `dev` and `main` and every pull request into either branch. The checks run on GitHub's servers, on a clean temporary machine, and need no secrets. Only a push to `main` goes on to update the live server, see Continuous deployment.

| Job | What it runs |
|---|---|
| Backend tests | `./mvnw verify` on Java 21: all unit tests and the Testcontainers integration tests (real PostgreSQL 16 and Redis) |
| Frontend checks | `npm ci`, `npm run lint` (fails on errors), `npm test` (unit tests), `npm run build` (type-check and bundle) on Node 20 |
| Docker build | Builds both production images without pushing them |
| CI gate | Passes only if the three jobs above all passed |

A newer push to the same branch cancels the older run, except on `main`. Dependabot (`.github/dependabot.yml`) opens one grouped dependency update pull request per ecosystem each week, against `dev`.

To run the same checks locally:

```bash
cd backend && ./mvnw verify                       # needs Docker running
cd frontend && npm ci && npm run lint && npm test && npm run build
```

**Make CI block bad changes.** A workflow only reports. To stop a failing change reaching `main`, turn on branch protection in GitHub (Settings, then Rules, then Rulesets, or Branches): require a pull request before merging, require the status check **CI gate** to pass, and require the branch to be up to date. Without this, CI still runs but cannot stop a merge.

### Continuous deployment

Merging into `main` releases to the live server. After **CI gate** passes on a push to `main`, the **Deploy to server** job connects over SSH and runs `deploy.sh` on the server. The script fast-forwards the server's clone to `origin/main`, rebuilds the containers with `docker compose up -d --build`, and waits up to about five minutes for the API to answer. If it never does, the job fails.

The server needs a one-time setup that is not part of this repository:

- A clone of the repository with its own `.env` file (see Running with Docker).
- A `deploy.sh` script in the deploy user's home directory.
- A dedicated SSH key pair for GitHub. Its public half goes in the server's `authorized_keys` with `restrict,command="..."`, so the key can run that script and nothing else.
- Two secrets in the GitHub `production` environment: `DEPLOY_SSH_KEY` (the private half) and `DEPLOY_KNOWN_HOSTS` (the server's host key).

The server address, port and user name are set in the job in `ci.yml`, so change them there if you deploy elsewhere. There is no automatic rollback: to undo a release, revert the commit on `main`.

---

## Contact

**Biprojit Mondal**, Full-Stack Developer
bipro77@gmail.com · [LinkedIn](https://www.linkedin.com/in/biprojitmondal) · [Portfolio](https://bipro77.dev)

Available for freelance projects and full-time roles.
