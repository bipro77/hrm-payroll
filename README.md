# HRM Payroll System

A production-level Human Resource Management (HRM) and Payroll Management System built using Spring Boot and React.

---

# Project Overview

This project is being developed following production-style layered architecture and modern frontend practices.

The system focuses on scalable backend design, secure authentication, and maintainable enterprise development practices.

---

# Current Features

## Authentication & Security
- Login System
- JWT Authentication
- Protected APIs
- Spring Security Integration

## Employee Management
- Employee CRUD Operations
- Employee Listing
- Employee Data Management

## Architecture
- Layered Backend Architecture
- REST API Communication
- Frontend & Backend Separation

---

# Planned Features

## HRM Modules
- Attendance Management
- Leave Management
- Department Management
- Role-Based Access Control (RBAC)

## Payroll Modules
- Salary Processing
- Payroll Calculation
- Payroll Reports
- Payslip Generation

## Advanced Features
- Docker Deployment
- CI/CD Pipeline
- Redis Caching
- Refresh Token Authentication
- Cloud Deployment (AWS/Azure)
- Microservices Migration

---

# Tech Stack

## Backend
- Java 21
- Spring Boot
- Spring Security
- JWT Authentication
- Maven
- Lombok

## Frontend
- React
- Vite
- Axios
- React Router

## Database
- PostgreSQL

---

# Architecture

The backend follows a production-style layered architecture:

Controller Layer  
↓  
Service Layer  
↓  
Repository Layer  
↓  
Database Layer

Frontend communicates with backend using REST APIs.

Authentication is handled using JWT tokens.

---

# Project Structure

```text
hrm-payroll/
│
├── backend/
│   ├── src/main/java/
│   ├── src/main/resources/
│   └── pom.xml
│
├── frontend/
│   ├── src/
│   └── package.json
│
└── README.md
```

---

# Backend Setup

## Clone Project

```bash
git clone <your-repository-url>
```

## Navigate Backend

```bash
cd backend
```

## Run Backend

```bash
mvn spring-boot:run
```

Backend runs on:

```text
http://localhost:8080
```

---

# Frontend Setup

## Navigate Frontend

```bash
cd frontend
```

## Install Dependencies

```bash
npm install
```

## Run Frontend

```bash
npm run dev
```

Frontend runs on:

```text
http://localhost:5173
```

---

# Configuration

Current configuration:

```text
application.properties
```

Planned configuration separation:

```text
application-dev.properties
application-prod.properties
```

---

# API Communication

Frontend communicates with backend using REST APIs and Axios.

Example APIs:

```text
POST /api/auth/login
GET /api/employees
POST /api/employees
```

---

# Development Goals

This project is being developed with focus on:

- Production-Level Architecture
- Scalability
- Maintainability
- Clean Code Principles
- Enterprise Development Practices

---

# Future Improvements

- API Documentation (Swagger/OpenAPI)
- Docker Compose Setup
- Unit & Integration Testing
- Centralized Exception Handling Improvements
- Logging & Monitoring
- Performance Optimization

---

# Author

Biprojit Mondal
