# Holiday Support Roster — Daily Quick Start (Windows)

> **Quick Reference Card:** For daily use on your Windows office laptop after completing the one-time initial setup from [docs/OFFICE_LAPTOP_SETUP_GUIDE_WINDOWS.md](file:///Users/nitheeshvellaiyan/Downloads/Final_Roster/docs/OFFICE_LAPTOP_SETUP_GUIDE_WINDOWS.md).

---

## 1. Verify MySQL Service Is Running
Open PowerShell and verify:
```powershell
Get-Service -Name MySQL*
```
If the status is `Stopped`, start it:
```powershell
Start-Service -Name MySQL80
```

---

## 2. Start the Backend (Terminal 1)
Open a PowerShell window:
```powershell
cd C:\Projects\holiday-support-roster

# 1. Load .env variables into the current session
Get-Content .env | Where-Object { $_ -match '^[^#=]+=.+$' } | ForEach-Object {
    $p = $_.Split('=', 2)
    [System.Environment]::SetEnvironmentVariable($p[0].Trim(), $p[1].Trim(), 'Process')
}

# 2. Run Spring Boot with local profile and Java 21 compiler override
mvn spring-boot:run -Dspring-boot.run.profiles=local -Dmaven.compiler.release=21 -Djava.version=21
```
*Wait for: `Started RosterApplication in X.XXX seconds (process running on port 8080)`*

---

## 3. Start the Frontend (Terminal 2)
Open a second PowerShell window:
```powershell
cd C:\Projects\holiday-support-roster
$env:PORT = "4174"
$env:BACKEND_URL = "http://127.0.0.1:8080"
node frontend/dev-preview.mjs
```
*Wait for: `Holiday Support Roster frontend preview server listening on port 4174`*

---

## 4. Open the Application
Open Google Chrome or Microsoft Edge and navigate to:
```text
http://localhost:4174/login
```

- **Username / Email:** `admin` (or your configured administrator email)
- **Password:** `AdminRoster#2026` (or your configured password)

---

## 5. Stop the Application
When finished:
1. In Terminal 2 (Frontend): Press `Ctrl + C`.
2. In Terminal 1 (Backend): Press `Ctrl + C`.
3. (Optional) Stop MySQL service if desired:
   ```powershell
   Stop-Service -Name MySQL80
   ```

---

## Summary of URLs and Ports
| Service | Local Address | Description |
|---|---|---|
| **Frontend Application** | `http://localhost:4174` | Main User Interface (Proxy to backend) |
| **Backend REST API** | `http://127.0.0.1:8080/api/v2` | Spring Boot Application |
| **Backend Health Check** | `http://127.0.0.1:8080/actuator/health` | System Health (`{"status":"UP"}`) |
| **MySQL Server** | `127.0.0.1:3306` | Database `holiday_roster_dev` |
