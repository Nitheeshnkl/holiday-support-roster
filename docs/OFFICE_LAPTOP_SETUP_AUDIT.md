# Holiday Support Roster — Office Laptop Setup Audit Report

> **Document ID:** ROSTER-AUDIT-WINDOWS-001  
> **Target Environment:** Office Laptop (Windows 11 / Windows 10, PowerShell 5.1 / 7+, Java JDK 21, MySQL 8.x / 9.x, MySQL Workbench)  
> **Source Repository:** `https://github.com/Nitheeshnkl/holiday-support-roster.git`  
> **Audit Date:** 2026-11-30  
> **Auditor:** Autonomous Integration & Security Engineering  

---

## 1. Executive Summary & Audit Scope

This document presents a comprehensive, evidence-based technical audit of the Holiday Support Roster Management System codebase to determine its readiness for fresh installation, configuration, startup, and daily operation on an office Windows laptop.

The audit analyzed all repository files, Git tracking configuration, Maven build definitions, Spring Boot application profiles, database migration history, security permissions, frontend ES modules, Node.js preview servers, and environment templates.

### Primary Audit Findings:
1. **GitHub Synchronization:** The remote repository (`origin/main` at `https://github.com/Nitheeshnkl/holiday-support-roster.git`) contains the complete integrated source code: all Spring Boot Java classes, Flyway migrations `V1`–`V26`, frontend HTML/CSS/JS files, least-privilege SQL scripts, and configuration templates.
2. **Java Version Constraint (BLOCKER on JDK 21):** `pom.xml` explicitly defines `<java.version>25</java.version>` and `<maven.compiler.release>25</maven.compiler.release>`. On an office laptop with JDK 21 installed, standard `mvn compile` or `mvn spring-boot:run` will fail with `javac: release version 25 not supported` unless overridden with `-Dmaven.compiler.release=21 -Djava.version=21` or updated in `pom.xml`.
3. **No Maven Wrapper (HIGH PRIORITY):** The repository lacks `mvnw` and `mvnw.cmd`. The office laptop requires a system-level installation of Apache Maven (or generating the wrapper).
4. **Zero-Dependency Frontend (SIGNIFICANT ADVANTAGE):** The frontend consists of pure HTML5, CSS3, and Vanilla JavaScript ES Modules. The preview server (`frontend/dev-preview.mjs`) uses Node.js standard libraries (`node:http`, `node:fs`, `node:path`, `node:url`). There is no `package.json`, and **zero `npm install` packages are required** to run the frontend application.
5. **Two-User Database Security Architecture:** The backend strictly enforces a two-user separation of duties: `roster_migrator` (DDL schema owner for Flyway) and `roster_app` (least-privilege runtime DML owner with 21 mutable, 16 append-only, and 7 reference table grants, zero `DELETE` / `DDL`).
6. **One-Time Administrator Bootstrap:** The backend features a built-in `InitialAdminBootstrapRunner` restricted to the `local` profile, which automatically provisions the first administrator user atomically if the database contains zero user accounts.

---

## 2. Inventory of Documents and Files Examined

The following files were inspected directly from the repository:

### 2.1 Documentation
- `README.md`, `PRODUCT.md`
- `docs/02_DOMAIN_AND_BUSINESS_RULES.md`
- `docs/03_ROLES_PERMISSIONS_AND_WORKFLOWS.md`
- `docs/04_SYSTEM_ARCHITECTURE.md`
- `docs/05_DATABASE_DESIGN_AND_DATA_DICTIONARY.md`
- `docs/06_BACKEND_TECHNICAL_SPECIFICATION.md`
- `docs/07_API_CONTRACT_AND_OPENAPI_SPECIFICATION.md`
- `docs/08_FRONTEND_ARCHITECTURE_AND_UI_UX_SPECIFICATION.md`
- `docs/10_TESTING_AND_QA_STRATEGY.md`
- `docs/11_SECURITY_DEPLOYMENT_AND_OPERATIONS.md`
- `docs/ROSTER_CONFIRMED_BUSINESS_DECISIONS.md`
- `docs/openapi.yaml`
- `docs/LOCAL_INTEGRATION_PREFLIGHT_REPORT.md`
- `docs/LOCAL_INTEGRATION_EXECUTION_REPORT.md`
- `docs/LIVE_E2E_ACCEPTANCE_REPORT.md`
- `docs/API_OPERATION_COVERAGE_MATRIX.md`
- `docs/DATABASE_INTEGRITY_VERIFICATION.md`
- `docs/FINAL_ROSTER_ACCEPTANCE_REPORT.md`
- `docs/FINAL_ACCEPTANCE_EVIDENCE_AUDIT.md`

### 2.2 Backend Code and Configuration
- `pom.xml` (Maven project definition)
- `src/main/resources/application.yaml` (Base application configuration)
- `src/main/resources/application-local.yaml` (Local development profile override)
- `src/main/java/com/holidayroster/RosterApplication.java` (Application entrypoint)
- `src/main/java/com/holidayroster/account/bootstrap/InitialAdminBootstrapRunner.java` (Admin bootstrap)
- `src/main/java/com/holidayroster/shared/SecurityConfiguration.java` (Security filter chain, CSRF, Session)
- 19 REST Controllers across all business domains (`/src/main/java/com/holidayroster/*/web/`)
- 26 Flyway migration scripts (`src/main/resources/db/migration/V1__*.sql` to `V26__*.sql`)

### 2.3 Frontend and Scripts
- `frontend/index.html` (Single Page Application shell)
- `frontend/dev-preview.mjs` (Node.js reverse proxy & static file server)
- `frontend/js/config.js`, `frontend/js/app.js`, `frontend/js/router.js`
- `scripts/start-backend-local.sh` (Bash backend startup script)
- `scripts/grant-runtime-least-privilege.sql` (Least-privilege MySQL grant script v1.2.1)
- `.env.example` (Template environment configuration)
- `.gitignore` (Git ignore patterns)

---

## 3. System Architecture & Startup Mechanics

### 3.1 Integrated Application Topology
```mermaid
flowchart LR
    subgraph WindowsHost["Windows Office Laptop"]
        Browser["Web Browser (Edge / Chrome)"]
        
        subgraph FrontendLayer["Frontend Dev Preview (Node.js)"]
            DevProxy["dev-preview.mjs (Port 4174)"]
            StaticFiles["HTML5 / CSS / ES Modules"]
        end

        subgraph BackendLayer["Spring Boot 3.4.3 (Java 21)"]
            AppRunner["RosterApplication (Port 8080)"]
            SecurityFilterChain["Spring Security & CSRF"]
            FlywayEngine["Flyway Migration Engine"]
            AdminBootstrap["InitialAdminBootstrapRunner"]
        end

        subgraph DatabaseLayer["Local MySQL 8.x / 9.x (Port 3306)"]
            DB["Database: holiday_roster_dev"]
            MigratorUser["User: roster_migrator (DDL)"]
            AppUser["User: roster_app (Table DML)"]
        end
    end

    Browser -->|"HTTP http://localhost:4174"| DevProxy
    DevProxy -->|"Serves UI Assets"| StaticFiles
    DevProxy -->|"Proxies /api/* & /actuator/*"| AppRunner
    AppRunner --> SecurityFilterChain
    FlywayEngine -->|"Applies V1..V26 migrations"| MigratorUser
    MigratorUser --> DB
    AppRunner -->|"Runtime DML (21/16/7 tables)"| AppUser
    AppUser --> DB
```

### 3.2 Startup Sequence on a Fresh Machine
When starting the system for the first time on a fresh Windows laptop:
1. **MySQL Service:** Starts locally on port 3306.
2. **Database Provisioning:** Developer manually creates `holiday_roster_dev`, creates `roster_migrator` (with `ALL PRIVILEGES`), and creates `roster_app` (with permissions from `scripts/grant-runtime-least-privilege.sql`).
3. **Environment Setup:** Developer creates `.env` by copying `.env.example` and populating local database passwords and initial admin credentials.
4. **Backend Startup (`SPRING_PROFILES_ACTIVE=local`):**
   - Connects to MySQL using Flyway credentials (`roster_migrator`).
   - Checks `flyway_schema_history` (empty on fresh setup).
   - Executes all 26 migration scripts in order, creating all 44 tables, foreign keys, and indexes.
   - Initializes Spring Data JPA (`hibernate.ddl-auto: validate`), verifying entity mappings match the 44 tables.
   - Runs `InitialAdminBootstrapRunner`:
     - Checks `accounts.count() == 0`.
     - Validates password against policy (≥12 characters, ≤72 UTF-8 bytes).
     - Persists `Employee` record (`ADMIN01`).
     - Hashes password with BCrypt cost 12 and activates `UserAccount`.
     - Assigns `ADMIN` role in `user_role_assignment`.
     - Logs `ADMIN_BOOTSTRAP` event in `audit_event`.
   - Starts HTTP server on port 8080.
5. **Frontend Startup:**
   - Node.js executes `frontend/dev-preview.mjs` on port 4174.
   - Automatically reverse-proxies all `/api/` and `/actuator/` requests to `http://127.0.0.1:8080`.
6. **Browser Access:**
   - User navigates to `http://localhost:4174/login`.
   - Logs in using the provisioned initial administrator credentials.
   - Dynamic CSRF token and `JSESSIONID` session cookies are exchanged over the same origin (`localhost:4174`).

---

## 4. Setup Blockers, Risks, and Priority Findings

The audit identified the following specific findings, categorized by severity:

| Issue ID | Severity | Category | Description | Recommended Resolution |
|---|---|---|---|---|
| **ISSUE-01** | **BLOCKER** | Backend / Maven | `pom.xml` sets `<java.version>25</java.version>` and `<maven.compiler.release>25</maven.compiler.release>`. On JDK 21, Maven fails compilation immediately. | Run Maven with `-Dmaven.compiler.release=21 -Djava.version=21` or update `pom.xml` to `21`. |
| **ISSUE-02** | **HIGH** | Build Tooling | Repository lacks Maven Wrapper (`mvnw`, `mvnw.cmd`). Windows laptops without pre-installed Maven cannot build. | Provide step-by-step instructions to install Apache Maven on Windows and configure `PATH`. |
| **ISSUE-03** | **HIGH** | Windows Scripting | `scripts/start-backend-local.sh` is a Unix Bash script (`set -a; source .env`) and cannot run natively in PowerShell. | Provide copy-paste PowerShell commands to load `.env` into environment variables and launch Maven. |
| **ISSUE-04** | **MEDIUM** | E2E Testing | `frontend/tests/e2e/lib/harness.mjs` contains a hardcoded macOS path to Playwright (`/Users/nitheeshvellaiyan/...`). | Set `PLAYWRIGHT_PATH` environment variable if running E2E tests on Windows, or use mock browser tests. |
| **ISSUE-05** | **MEDIUM** | Configuration | `.env.example` has `APP_BOOTSTRAP_ADMIN_ENABLED=false` by default, but local bootstrap requires it to be `true`. | Explicitly instruct the user to set `APP_BOOTSTRAP_ADMIN_ENABLED=true` in `.env` for initial setup. |
| **ISSUE-06** | **LOW** | Git Ignore | Windows thumbs.db and desktop.ini are not yet in `.gitignore`. | Add standard Windows OS ignore entries to `.gitignore` when authorized. |

---

## 5. Detailed Verification of Technical Areas

### 5.1 Database Lifecycle & Schema Creation
- **Hibernate Schema Generation:** `spring.jpa.hibernate.ddl-auto: validate`. Hibernate is strictly configured as a validator; it does **not** create or alter tables.
- **Flyway Migrations:** `spring.flyway.locations: classpath:db/migration`. Flyway applies 26 forward-only SQL scripts.
- **Coexistence:** Hibernate and Flyway coexist safely because Flyway executes first during context initialization, creating all tables before Hibernate's validator checks them.
- **Table Count:** 44 distinct business and reference tables are created.

### 5.2 Database Privileges Architecture
The system utilizes two distinct MySQL accounts:
1. `roster_migrator`:
   - Host: `'roster_migrator'@'localhost'`
   - Privileges: `ALL PRIVILEGES ON holiday_roster_dev.*`
   - Purpose: Applies DDL migrations via Flyway.
2. `roster_app`:
   - Host: `'roster_app'@'localhost'`
   - Privileges: Assigned via `scripts/grant-runtime-least-privilege.sql`
   - Split: 21 mutable tables (`SELECT, INSERT, UPDATE`), 16 append-only tables (`SELECT, INSERT`), 7 reference tables (`SELECT`).
   - Forbidden: Zero `DELETE`, `DROP`, `ALTER`, `TRUNCATE`, or `GRANT OPTION`.

### 5.3 Authentication & CSRF
- **Session Cookie:** `JSESSIONID`, `HttpOnly`, `Path=/`, `SameSite=Lax`. In `application-local.yaml`, `server.servlet.session.cookie.secure: false` is properly configured for local HTTP development.
- **CSRF Defense:** Double-submit cookie pattern. Mutations require `X-XSRF-TOKEN` header matching the cookie.
- **Login Throttling:** Governed by `LOGIN_THROTTLE_HMAC_SECRET` in `.env` and tracked in MySQL table `login_throttle_bucket`.

### 5.4 Frontend & Node.js
- **Framework:** Vanilla JavaScript ES Modules (no React, Vue, Angular, or bundlers like Vite/Webpack).
- **Dependencies:** Zero `package.json` dependencies.
- **Preview Proxy:** `frontend/dev-preview.mjs` handles both static serving and HTTP proxying for `/api/` and `/actuator/` to `http://127.0.0.1:8080`.
- **Mode Isolation:** Real backend mode connects by default when served through the proxy (`apiBaseUrl: '/'`). Mock mode requires explicit opt-in (`?mock=1`).

---

## 6. Audit Conclusion & Readiness Verdict

The codebase is **technically sound, fully implemented, and architecturally verified**.
With the documented instructions for handling the Java 21 compiler property, installing Maven, and loading `.env` in PowerShell, the repository can be reliably cloned, configured, and run on a fresh Windows office laptop.
