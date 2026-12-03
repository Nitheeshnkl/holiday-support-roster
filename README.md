# holiday-support-roster
Holiday Support Roster Management System — internal application for automated holiday duty allocation, fairness management, approvals and roster administration.

## Local startup

1. Copy `.env.example` to `.env` and configure the local MySQL users, database URL, HMAC secret, initial-admin credentials, and demo-account password.
2. Start MySQL on `127.0.0.1:3306` and create the configured database and migration/runtime users.
3. Start the backend:
   ```bash
   ./scripts/start-backend-local.sh
   ```
4. Start the frontend proxy in another terminal:
   ```bash
   PORT=4174 BACKEND_URL=http://127.0.0.1:8080 node frontend/dev-preview.mjs
   ```
5. Open `http://localhost:4174/login`.

- Backend: `http://127.0.0.1:8080`
- Health: `http://127.0.0.1:8080/actuator/health`
- Frontend: `http://localhost:4174`

The initial administrator is configured by `INITIAL_ADMIN_*` variables and is created only when the local database has no accounts. Demo accounts are configured by `DEV_TEST_ACCOUNTS_PASSWORD` and are idempotently repaired or created on local startup. Never commit `.env` or its credential values.
