# PayCore — HR & Payroll Management SaaS

> A production-grade Human Resource and Payroll management system built for small to mid-size businesses.  
> **[Live Demo →](https://paycore.app)** &nbsp;|&nbsp; **[Case Study →](https://notion.so/yourlink)**

---

## What It Solves

Most small businesses manage payroll and HR in Excel spreadsheets — error-prone, insecure, and unscalable.  
PayCore replaces that with a secure, multi-role web application that handles employees, attendance, leave, and payroll in one place.

---

## Key Features

| Feature | Details |
|---|---|
| **Secure Authentication** | JWT access tokens + refresh token rotation via HttpOnly cookies |
| **Redis Token Blacklist** | Instant logout invalidation — no waiting for token expiry |
| **Role-Based Access Control** | Hierarchical RBAC: `SUPER_ADMIN → ADMIN → MANAGER → HR → EMPLOYEE` |
| **Login Rate Limiting** | Brute-force protection on the login endpoint |
| **Employee Management** | Full CRUD with paginated responses |
| **Payroll Module** | Salary calculation, payslip generation |
| **Attendance Tracking** | Daily check-in/out records per employee |
| **Leave Management** | Leave requests, approvals, balance tracking |
| **Global Exception Handling** | Consistent, typed API error responses |

---

## Architecture

```
┌─────────────────────────────────────────────┐
│                  Frontend                    │
│           React + TypeScript + Vite          │
└─────────────────┬───────────────────────────┘
                  │ REST API
┌─────────────────▼───────────────────────────┐
│                 Backend                      │
│         Spring Boot 3 + Spring Security      │
│                                              │
│  ┌──────────┐  ┌──────────┐  ┌───────────┐  │
│  │   Auth   │  │Employee  │  │  Payroll  │  │
│  │  Module  │  │  Module  │  │  Module   │  │
│  └────┬─────┘  └──────────┘  └───────────┘  │
│       │                                      │
│  ┌────▼──────────────────────────────────┐   │
│  │        JWT Filter Chain               │   │
│  │   JwtAuthFilter → SecurityConfig      │   │
│  └───────────────────────────────────────┘   │
└──────────┬──────────────────┬───────────────┘
           │                  │
    ┌──────▼──────┐    ┌──────▼──────┐
    │  PostgreSQL  │    │    Redis    │
    │  (primary)   │    │ (blacklist) │
    └─────────────┘    └─────────────┘
```

---

## Tech Stack

**Backend**
- Java 21, Spring Boot 3, Spring Security
- JWT (access + refresh tokens), Redis, PostgreSQL
- Maven, Docker, Docker Compose

**Frontend**
- React 18, TypeScript, Vite
- Tailwind CSS

---

## Interesting Technical Decisions

### 1. Redis for Token Blacklist
Instead of waiting for JWT expiry on logout, every invalidated token is stored in Redis with a TTL matching the token's remaining lifetime. Instant, scalable, stateless.

### 2. Refresh Token Rotation
Each refresh generates a new refresh token and invalidates the old one. Prevents refresh token reuse attacks while keeping the user logged in seamlessly.

### 3. Hierarchical RBAC
Roles are ordered in a hierarchy — a `MANAGER` automatically has all permissions of `HR` and `EMPLOYEE` below them. No duplicate permission entries needed.

---

## Running Locally

**Prerequisites:** Java 21, Docker, Node.js 18+

```bash
# Clone the repo
git clone https://github.com/bipro77/hrm-payroll.git
cd hrm-payroll

# Start infrastructure (PostgreSQL + Redis)
docker-compose up -d

# Run backend
cd backend
./mvnw spring-boot:run

# Run frontend
cd frontend
npm install
npm run dev
```

App runs at `http://localhost:5173`

**Demo credentials:**

| Role | Email | Password |
|---|---|---|
| Super Admin | admin@paycore.app | Admin@123 |
| HR Manager | hr@paycore.app | Hr@123 |
| Employee | employee@paycore.app | Emp@123 |

---

## Project Structure

```
hrm-payroll/
├── backend/
│   └── src/main/java/com/hrm/payroll/
│       ├── controller/       # REST endpoints
│       ├── service/          # Business logic
│       ├── entity/           # JPA entities
│       ├── repository/       # Spring Data repos
│       ├── security/         # JWT filter, rate limiter, cookies
│       ├── config/           # Security config, data seeder
│       ├── dto/              # Request/Response objects
│       └── exception/        # Global error handling
└── frontend/
    └── src/
        ├── pages/
        ├── components/
        └── services/         # API calls
```

---

## API Endpoints

```
POST   /api/auth/register
POST   /api/auth/login
POST   /api/auth/refresh
POST   /api/auth/logout

GET    /api/employees
POST   /api/employees
GET    /api/employees/{id}
PUT    /api/employees/{id}
DELETE /api/employees/{id}

GET    /api/attendance
POST   /api/attendance/check-in
POST   /api/attendance/check-out

GET    /api/leave
POST   /api/leave/apply
PUT    /api/leave/{id}/approve
PUT    /api/leave/{id}/reject

GET    /api/payroll
POST   /api/payroll/generate
GET    /api/payroll/{id}/payslip
```

---

## Roadmap

- [x] JWT authentication with refresh token rotation
- [x] Redis token blacklist
- [x] RBAC with role hierarchy
- [x] Login rate limiting
- [x] Employee management
- [ ] Payroll calculation engine
- [ ] Attendance tracking
- [ ] Leave management & approvals
- [ ] PDF payslip generation
- [ ] Swagger / OpenAPI docs
- [ ] Multi-tenancy support
- [ ] Stripe billing integration
- [ ] Docker Compose full setup
- [ ] CI/CD pipeline

---

## Contact

**Biprojit Mondal** — Full Stack Developer  
bipro77@gmail.com &nbsp;|&nbsp; [LinkedIn](https://linkedin.com/in/bipro77) &nbsp;|&nbsp; [Portfolio](https://bipro77.dev)

> Available for freelance projects and full-time opportunities.
