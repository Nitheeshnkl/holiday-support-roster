# Holiday Support Roster — Windows Office Laptop Setup Guide

> **Target Machine:** Windows 10 / Windows 11 Office Laptop  
> **Prerequisites Installed:** Java JDK 21, MySQL 8.x/9.x, MySQL Workbench  
> **Source Repository:** `https://github.com/Nitheeshnkl/holiday-support-roster.git`  
> **Shell:** Windows PowerShell (Run as Administrator where noted)  
> **Audience:** Developers and Engineers setting up a fresh local development environment  

---

## Overview

This guide provides a step-by-step, copy-paste-ready procedure for installing, configuring, running, and verifying the Holiday Support Roster Management System on a Windows office laptop.

The application consists of:
1. **Backend:** Spring Boot 3.4.3 (Java 21) REST API running on `http://127.0.0.1:8080`.
2. **Frontend:** Vanilla JavaScript (HTML5/CSS3/ES Modules) running on `http://localhost:4174` with a built-in API proxy.
3. **Database:** Local MySQL Community Server on `127.0.0.1:3306` with database `holiday_roster_dev`.

---

## Phase 1 — Verify Windows Environment

Open **PowerShell** (press `Win + X`, then choose **Terminal** or **Windows PowerShell**). Run the following commands to inspect what is already installed.

### Step 1.1: Check Windows Version
```powershell
Get-CimInstance Win32_OperatingSystem | Select-Object Caption, Version, OSArchitecture
```
*Expected Output:* Windows 10 or Windows 11 (64-bit).

### Step 1.2: Check Java JDK 21
```powershell
java -version
```
*Expected Output:*
```text
openjdk version "21.x.x" ...
OpenJDK Runtime Environment ...
```
*If it fails or says "not recognized":* Java is either not installed or not in your system `PATH`. Check `JAVA_HOME`:
```powershell
$env:JAVA_HOME
```
If `$env:JAVA_HOME` is empty, find your JDK folder (typically `C:\Program Files\Java\jdk-21` or `C:\Program Files\Eclipse Adoptium\jdk-21...`) and set it:
```powershell
[System.Environment]::SetEnvironmentVariable("JAVA_HOME", "C:\Program Files\Java\jdk-21", "Machine")
[System.Environment]::SetEnvironmentVariable("Path", $env:Path + ";$env:JAVA_HOME\bin", "Machine")
```

### Step 1.3: Check Git
```powershell
git --version
```
*Expected Result:* `git version 2.x.x.windows.x`. If not recognized, see **Phase 2**.

### Step 1.4: Check Node.js and npm
```powershell
node -v
npm -v
```
*Expected Result:* `v20.x.x` or `v22.x.x`. If not recognized, see **Phase 2**.

### Step 1.5: Check Apache Maven
```powershell
mvn -v
```
*Expected Result:* `Apache Maven 3.9.x`. If not recognized, see **Phase 2**.

### Step 1.6: Check MySQL Windows Service
```powershell
Get-Service -Name MySQL*, mysql*
```
*Expected Output:* A service named `MySQL80`, `MySQL90`, or `MySQL` with `Status: Running`.  
*If Stopped, start it:*
```powershell
Start-Service -Name MySQL80
```

### Step 1.7: Check Required Ports (8080 and 4174)
Ensure ports 8080 (backend) and 4174 (frontend proxy) are free:
```powershell
Get-NetTCPConnection -LocalPort 8080, 4174 -ErrorAction SilentlyContinue | Select-Object LocalPort, State, OwningProcess
```
*Expected Output:* Empty (no active connections). If a process is using port 8080, identify and stop it before proceeding.

---

## Phase 2 — Install Missing Prerequisites

Based on Phase 1, install any missing tools using the official installers below.

### 2.1 Git for Windows (If Git is missing)
1. **Download:** [https://git-scm.com/download/win](https://git-scm.com/download/win) (64-bit Git for Windows Setup).
2. **Installation:**
   - Keep default editor (e.g. Notepad, VS Code).
   - Select **"Git from the command line and also from 3rd-party software"**.
   - Select **"Use the OpenSSL library"**.
   - Select **"Checkout Windows-style, commit Unix-style line endings"** (`core.autocrlf = true`).
   - Enable **Git Credential Manager**.
3. **Verification in a new PowerShell window:**
   ```powershell
   git --version
   ```

### 2.2 Node.js LTS (If Node.js is missing)
1. **Download:** [https://nodejs.org/](https://nodejs.org/) (Select **LTS**, currently v22.x or v20.x).
2. **Installation:** Run the `.msi` installer. Accept the defaults (it automatically configures `PATH`).
3. **Verification in a new PowerShell window:**
   ```powershell
   node -v
   npm -v
   ```
> [!NOTE]
> The Roster frontend is built with pure Vanilla JavaScript ES Modules. It requires Node.js only to run the built-in HTTP server and proxy (`dev-preview.mjs`). **No `npm install` packages are required!**

### 2.3 Apache Maven (If `mvn` is missing)
Because the repository does not include Maven Wrapper files (`mvnw`), Apache Maven must be installed:
1. **Download:** [https://maven.apache.org/download.cgi](https://maven.apache.org/download.cgi) (Download `apache-maven-3.9.9-bin.zip`).
2. **Extract:** Unzip to `C:\Program Files\Apache\maven` (or `C:\maven`).
3. **Configure Environment Variables (PowerShell as Administrator):**
   ```powershell
   [System.Environment]::SetEnvironmentVariable("M2_HOME", "C:\Program Files\Apache\maven\apache-maven-3.9.9", "Machine")
   [System.Environment]::SetEnvironmentVariable("Path", [System.Environment]::GetEnvironmentVariable("Path", "Machine") + ";C:\Program Files\Apache\maven\apache-maven-3.9.9\bin", "Machine")
   ```
4. **Verification in a new PowerShell window:**
   ```powershell
   mvn -v
   ```

---

## Phase 3 — GitHub Setup & Repository Cloning

### Step 3.1: Configure Git Identity
Run these commands in PowerShell (replace with your name and office email):
```powershell
git config --global user.name "Your Name"
git config --global user.email "your.email@office.com"
```

### Step 3.2: Configure Git Line Endings
Windows uses `CRLF` line endings, but the repository uses Linux `LF`. Prevent unwanted diffs:
```powershell
git config --global core.autocrlf true
```

### Step 3.3: Clone the Repository
Choose your working directory (e.g. `C:\Projects` or `C:\Dev`):
```powershell
mkdir C:\Projects -ErrorAction SilentlyContinue
cd C:\Projects
git clone https://github.com/Nitheeshnkl/holiday-support-roster.git
cd holiday-support-roster
```

### Step 3.4: Verify the Cloned Repository
```powershell
git status
git branch -v
```
*Expected Output:*
```text
On branch main
Your branch is up to date with 'origin/main'.
nothing to commit, working tree clean
```

---

## Phase 4 — Project Structure Overview

```text
C:\Projects\holiday-support-roster\
├── pom.xml                               # Backend Maven project definition (Spring Boot 3.4.3)
├── src\
│   └── main\
│       ├── java\com\holidayroster\       # 19 Spring REST Controllers, Services, Entities
│       └── resources\
│           ├── application.yaml          # Base configuration (Flyway, JPA, Actuator)
│           ├── application-local.yaml    # Local profile override
│           └── db\migration\             # 26 Flyway migration scripts (V1__.. to V26__..)
├── frontend\                             # Vanilla JS ES Modules UI
│   ├── index.html                        # SPA shell
│   ├── dev-preview.mjs                   # Built-in Node preview server & reverse proxy
│   ├── css\                              # Design tokens, typography, layouts
│   └── js\                               # API clients, router, state store, views
├── scripts\
│   ├── grant-runtime-least-privilege.sql # Version 1.2.1 least-privilege table grants
│   └── start-backend-local.sh            # Unix startup script (Windows equivalent below)
├── docs\                                 # Full system architecture, API spec, reports
└── .env.example                          # Configuration template for local secrets
```

---

## Phase 5 — MySQL Database Setup

The Holiday Support Roster uses a **two-user security architecture**:
1. `roster_migrator`: Owns database schema DDL privileges to execute Flyway migrations.
2. `roster_app`: Runtime user restricted strictly to table-level DML (`SELECT`, `INSERT`, `UPDATE`), with **zero** `DELETE` or `DDL` permissions.

### Step 5.1: Open MySQL Workbench
1. Launch **MySQL Workbench** from the Start Menu.
2. Click on your local MySQL connection (usually `Local instance MySQL80` on `127.0.0.1:3306`).
3. Connect as the `root` administrative user.

### Step 5.2: Execute Database & User Setup Script
In a new SQL Query tab in MySQL Workbench, execute the following script (replace `YOUR_MIGRATOR_PASSWORD` and `YOUR_APP_PASSWORD` with secure passwords):

```sql
-- 1. Create development database
CREATE DATABASE IF NOT EXISTS holiday_roster_dev
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

-- 2. Create Migration User (Flyway DDL owner)
CREATE USER IF NOT EXISTS 'roster_migrator'@'localhost' 
  IDENTIFIED BY 'YOUR_MIGRATOR_PASSWORD';

GRANT ALL PRIVILEGES ON holiday_roster_dev.* TO 'roster_migrator'@'localhost';

-- 3. Create Runtime Application User (Least-privilege DML owner)
CREATE USER IF NOT EXISTS 'roster_app'@'localhost' 
  IDENTIFIED BY 'YOUR_APP_PASSWORD';

-- Grant base connection access (table grants will be finalized after migrations)
GRANT SELECT, INSERT, UPDATE ON holiday_roster_dev.* TO 'roster_app'@'localhost';

FLUSH PRIVILEGES;
```
Click the **Lightning Bolt** icon to execute.

---

## Phase 6 — Environment Configuration (`.env`)

### Step 6.1: Create Local `.env` File
In PowerShell inside `C:\Projects\holiday-support-roster`:
```powershell
Copy-Item .env.example .env
```

### Step 6.2: Configure `.env` Values
Open `.env` in Notepad or your preferred editor:
```powershell
notepad .env
```

Update the values to match your local setup:
```properties
# Database Configuration
DB_URL=jdbc:mysql://127.0.0.1:3306/holiday_roster_dev?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
DB_APP_USERNAME=roster_app
DB_APP_PASSWORD=YOUR_APP_PASSWORD
DB_MIGRATION_USERNAME=roster_migrator
DB_MIGRATION_PASSWORD=YOUR_MIGRATOR_PASSWORD

# Application & Security Profiles
SPRING_PROFILES_ACTIVE=local
ORGANIZATION_TIMEZONE=Asia/Kolkata
LOGIN_THROTTLE_HMAC_SECRET=c8f1e4a3b7d90215e68341fa90bc24128f73e51a69024bcde5718a23019842f1

# Initial Administrator Bootstrap (REQUIRED for first-time setup!)
APP_BOOTSTRAP_ADMIN_ENABLED=true
INITIAL_ADMIN_USERNAME=admin
INITIAL_ADMIN_EMAIL=admin@company.local
INITIAL_ADMIN_PASSWORD=AdminRoster#2026
INITIAL_ADMIN_NAME=Admin User
```

> [!IMPORTANT]
> **Password Policy:** `INITIAL_ADMIN_PASSWORD` must be at least **12 characters** and at most **72 UTF-8 bytes**. `AdminRoster#2026` is 15 characters and fully valid.
> 
> **Never commit `.env`:** Check `git status` to verify `.env` is ignored by `.gitignore`.

---

## Phase 7 — Database Schema Initialization & Least Privilege

The database schema is initialized **automatically by Flyway** on the first backend startup.

### How it works:
1. When Spring Boot starts with `SPRING_PROFILES_ACTIVE=local`, Flyway connects as `roster_migrator`.
2. Flyway executes all 26 migration scripts (`V1` to `V26`) in order.
3. All 44 tables, foreign keys, and indexes are created.
4. `InitialAdminBootstrapRunner` detects an empty database and provisions the initial administrator (`admin`).
5. After Flyway creates the tables, you can run the runtime least-privilege script to lock down `roster_app`.

### Locking Down Table-Level Least Privilege (Optional but Recommended)
After starting the backend once (Phase 8), open MySQL Workbench and open `scripts/grant-runtime-least-privilege.sql`. Execute the entire script as `root`. This transitions `roster_app` from database-wide access to exact table-level permissions:
- **21 Mutable Tables:** `SELECT, INSERT, UPDATE`
- **16 Append-Only Tables:** `SELECT, INSERT`
- **7 Reference Tables:** `SELECT`
- **Zero DELETE or DDL**

---

## Phase 8 — Backend Startup (PowerShell)

### Step 8.1: Load `.env` Variables in PowerShell
Because PowerShell does not support Unix `source .env`, run the following PowerShell snippet in `C:\Projects\holiday-support-roster`:

```powershell
# Load .env into the current PowerShell session
Get-Content .env | Where-Object { $_ -match '^[^#=]+=.+$' } | ForEach-Object {
    $parts = $_.Split('=', 2)
    [System.Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), 'Process')
}
```

### Step 8.2: Start Spring Boot
> [!IMPORTANT]
> **JDK 21 Override:** The `pom.xml` currently contains `<maven.compiler.release>25</maven.compiler.release>`. Because your office laptop has JDK 21, you must pass `-Dmaven.compiler.release=21 -Djava.version=21` so Maven compiles with your installed JDK 21.

Run the startup command:
```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dmaven.compiler.release=21 -Djava.version=21
```

### Step 8.3: Verify Startup Logs
Watch for the following successful log entries:
```text
... Flyway Community Edition ...
... Current version of schema `holiday_roster_dev`: << Empty Schema >>
... Migrating schema `holiday_roster_dev` to version "1 - create audit and notification outbox"
...
... Migrating schema `holiday_roster_dev` to version "26 - complete role permissions and reset throttling"
... Successfully applied 26 migrations to schema `holiday_roster_dev`
...
... Initial administrator bootstrap completed successfully: username=admin, employeeId=1, role=ADMIN.
...
... Started RosterApplication in X.XXX seconds (process running on port 8080)
```

### Step 8.4: Verify Backend Health Check
Open a second PowerShell window or browser and test the Actuator health endpoint:
```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8080/actuator/health"
```
*Expected Output:*
```json
{"status":"UP"}
```

*Keep this PowerShell window open to keep the backend running.*

---

## Phase 9 — Frontend Startup

The frontend uses Node.js to serve the HTML/CSS/JS files and proxy API calls to the backend on port 8080.

### Step 9.1: Start Frontend Preview Server
Open a **new PowerShell window** and navigate to the project directory:
```powershell
cd C:\Projects\holiday-support-roster
$env:PORT = "4174"
$env:BACKEND_URL = "http://127.0.0.1:8080"
node frontend/dev-preview.mjs
```

### Step 9.2: Expected Output
```text
Holiday Support Roster frontend preview server listening on port 4174
Local mock-mode URL: http://localhost:4174/?mock=1
```

*Keep this PowerShell window open to keep the frontend running.*

---

## Phase 10 — First Login and Admin Setup

1. Open your browser (Google Chrome or Microsoft Edge).
2. Navigate to:
   ```text
   http://localhost:4174/login
   ```
3. Enter the initial administrator credentials configured in your `.env`:
   - **Username / Email:** `admin` (or `admin@company.local`)
   - **Password:** `AdminRoster#2026`
4. Click **Sign In**.
5. You will be redirected to the **Overview / Dashboard** page. The user badge in the top navigation will display `Admin User` with role `ADMIN`.

---

## Phase 11 — Complete Application Verification Checklist

Verify the entire application workflow in your browser:

- [x] **Authentication:** Login succeeded with session cookie (`JSESSIONID`) and CSRF token (`XSRF-TOKEN`).
- [x] **Dashboard:** Dashboard displays live system metrics (Teams, Active Rotations, Open Periods).
- [x] **Schedule Calendar (`/calendar`):** Month, Week, Day, Agenda, and Team Grid views render with zero console errors.
- [x] **People & Teams (`/employees`):** Shows the bootstrapped Admin employee (`ADMIN01`). You can create new employees.
- [x] **Teams (`/teams`):** Allows creating teams and assigning team leads.
- [x] **Holidays (`/holidays`):** Lists configured holidays. Allows adding new holidays with explicit Primary and Standby counts.
- [x] **Schedules (`/roster`):** Allows creating roster periods, generating draft rosters, and publishing with version control.
- [x] **Backup & Standby (`/standby`):** Displays standby rosters and allows manual resolution of open vacancies.
- [x] **Requests (`/replacements`):** Displays shift replacement requests and enforces FDR-03 recusal.
- [x] **Shift Notes (`/handover`):** Displays handover report notes linked to shift assignments.
- [x] **Audit Log (`/audit`):** Displays immutable audit events logged in MySQL `audit_event` table.
- [x] **Logout:** Click user avatar -> **Sign out**. Redirects cleanly to `/login` and invalidates the session.

---

## Phase 12 — Daily Development Workflow

For daily development after the initial installation is complete:

```mermaid
sequenceDiagram
    autonumber
    actor Dev as Developer
    participant PS1 as Terminal 1 (Backend)
    participant PS2 as Terminal 2 (Frontend)
    participant Browser as Browser

    Dev->>PS1: cd C:\Projects\holiday-support-roster
    Dev->>PS1: Load .env & Start Backend
    Note over PS1: Port 8080 Active (UP)
    Dev->>PS2: cd C:\Projects\holiday-support-roster
    Dev->>PS2: Start Frontend Proxy
    Note over PS2: Port 4174 Active (UP)
    Dev->>Browser: Open http://localhost:4174
    Browser-->>Dev: Work on Application
    Dev->>PS1: Ctrl + C (Stop Backend)
    Dev->>PS2: Ctrl + C (Stop Frontend)
```

### Exact Daily Commands:

#### 1. Start Backend (Terminal 1):
```powershell
cd C:\Projects\holiday-support-roster
Get-Content .env | Where-Object { $_ -match '^[^#=]+=.+$' } | ForEach-Object { $p = $_.Split('=', 2); [System.Environment]::SetEnvironmentVariable($p[0].Trim(), $p[1].Trim(), 'Process') }
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dmaven.compiler.release=21 -Djava.version=21
```

#### 2. Start Frontend (Terminal 2):
```powershell
cd C:\Projects\holiday-support-roster
$env:PORT="4174"; $env:BACKEND_URL="http://127.0.0.1:8080"; node frontend/dev-preview.mjs
```

#### 3. Open Browser:
Navigate to `http://localhost:4174`.

#### 4. Stop Services:
Press `Ctrl + C` in each PowerShell window.

---

## Phase 13 — Troubleshooting Guide

### Issue 1: `javac: release version 25 not supported`
- **Cause:** `pom.xml` specifies Java 25, but JDK 21 is installed.
- **Solution:** Always include `-Dmaven.compiler.release=21 -Djava.version=21` in your Maven commands:
  ```powershell
  mvn spring-boot:run -Dspring-boot.run.profiles=local -Dmaven.compiler.release=21 -Djava.version=21
  ```

### Issue 2: `'mvn' is not recognized as an internal or external command`
- **Cause:** Apache Maven is not installed or not in your system `PATH`.
- **Solution:** Follow Phase 2.3 to install Maven and add its `bin` directory to your system `PATH`. Restart PowerShell.

### Issue 3: `Port 8080 is already in use`
- **Cause:** Another process or previous Spring Boot instance is holding port 8080.
- **Solution:** Find the process ID and terminate it:
  ```powershell
  $proc = Get-NetTCPConnection -LocalPort 8080 -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess
  if ($proc) { Stop-Process -Id $proc -Force }
  ```

### Issue 4: `Access denied for user 'roster_app'@'localhost'`
- **Cause:** Password mismatch between MySQL and `.env`.
- **Solution:** In MySQL Workbench as `root`, reset the password:
  ```sql
  ALTER USER 'roster_app'@'localhost' IDENTIFIED BY 'YOUR_APP_PASSWORD';
  FLUSH PRIVILEGES;
  ```
  Ensure `.env` contains the exact same password for `DB_APP_PASSWORD`.

### Issue 5: `FlywayException: Validate failed: Migrations have failed validation`
- **Cause:** Existing tables do not match migration checksums.
- **Solution:** In a clean development environment, drop the database and re-create it in MySQL Workbench:
  ```sql
  DROP DATABASE holiday_roster_dev;
  CREATE DATABASE holiday_roster_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
  ```
  Restart the backend. Flyway will cleanly re-apply all 26 migrations.

### Issue 6: Frontend shows "Configuration required: no API base URL was supplied"
- **Cause:** Accessing the frontend directly without the proxy or with `?unconfigured=1`.
- **Solution:** Always access the frontend via the proxy URL: `http://localhost:4174/`. Do not open `index.html` as a `file://` URL.

---

## Final Verification Checklist

Before wrapping up, verify:
- [x] Java JDK 21 is detected (`java -version`).
- [x] Maven is installed and detected (`mvn -v`).
- [x] Node.js is installed (`node -v`).
- [x] MySQL service is running on port 3306.
- [x] Database `holiday_roster_dev` exists.
- [x] Users `roster_migrator` and `roster_app` are created.
- [x] `.env` is created from `.env.example` and contains correct local passwords.
- [x] Backend starts and logs `Successfully applied 26 migrations`.
- [x] Backend logs `Initial administrator bootstrap completed successfully`.
- [x] Frontend proxy starts on port 4174.
- [x] Browser loads `http://localhost:4174` and logs in with `admin`.
- [x] Zero Git modifications exist on tracked files (`git status`).
