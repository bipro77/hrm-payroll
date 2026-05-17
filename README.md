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

**Auth** ✅
```
POST   /api/auth/register      Register new employee account
POST   /api/auth/login         Login (JWT access + refresh token)
POST   /api/auth/refresh       Refresh access token
POST   /api/auth/logout        Logout (blacklist token)
```

**Employees** ✅ Fully Implemented
```
GET    /api/employees          List all employees (paginated)
POST   /api/employees          Create new employee
GET    /api/employees/{id}     Get employee by ID
PUT    /api/employees/{id}     Update employee
DELETE /api/employees/{id}     Delete employee
```

**Leave** 🟨 In Progress (Entity, Enum, Repository done)
```
GET    /api/leaves/employee/{id}    Get employee's leave history
POST   /api/leaves                  Apply for leave
PUT    /api/leaves/{id}/approve     Approve leave (HR only)
PUT    /api/leaves/{id}/reject      Reject leave (HR only)
GET    /api/leaves/pending          Get all pending leaves (HR dashboard)
GET    /api/leaves/balance/{id}     Get leave balance for employee
```

**Attendance** ⬜ Not Started
```
POST   /api/attendance              Mark attendance (check-in)
GET    /api/attendance/{employeeId} Get employee's attendance history
```

**Payroll** ⬜ Not Started
```
POST   /api/payroll/generate/{id}   Generate monthly payslip
GET    /api/payroll/{id}            Get payslip details
GET    /api/payroll/{id}/download   Download payslip (PDF)
```

---

## Project Status — 15% Complete

**Completed ✅**
- [x] Foundation: Spring Boot 3, PostgreSQL, Redis, Docker
- [x] JWT authentication + refresh token rotation
- [x] Redis token blacklist for instant logout
- [x] Role-Based Access Control (RBAC) with hierarchy
- [x] Login security and rate limiting
- [x] Employee Management (CRUD, pagination)
- [x] Global exception handling
- [x] Production-grade architecture & security
- [x] Docker Compose (both production and dev modes)

**In Progress 🟨**
- [ ] Leave Management (entity ✅, enum ✅, repository ✅; DTO/Service/Controller/UI pending)
- [ ] Attendance Module (0%)
- [ ] Payroll Module (0%, depends on Leave + Attendance)

**Future 📋**
- [ ] PDF payslip generation
- [ ] Swagger / OpenAPI docs
- [ ] Advanced reporting & analytics
- [ ] Multi-tenancy support
- [ ] Stripe billing integration (SaaS)
- [ ] CI/CD pipeline (GitHub Actions)
- [ ] Email notifications (leave approvals, payslips)

---

## Contact

**Biprojit Mondal** — Full Stack Developer  
bipro77@gmail.com &nbsp;|&nbsp; [LinkedIn](https://linkedin.com/in/bipro77) &nbsp;|&nbsp; [Portfolio](https://bipro77.dev)

> Available for freelance projects and full-time opportunities.
