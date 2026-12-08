# LIFEVault

LIFEVault is a personal document vault built with a Java 21 / Spring Boot REST API, MySQL, and an HTML/CSS/vanilla JavaScript client.

## Prerequisites

- JDK 21
- Maven 3.9+
- MySQL 8+

## Local database setup

1. Start MySQL and run `database/create-database.sql` using an administrative account.
2. Create a dedicated application user and grant it schema-scoped privileges. For a local-only setup, replace the example password with a unique secret and run:

   ```sql
   CREATE USER 'lifevault_app'@'localhost' IDENTIFIED BY 'REPLACE_WITH_A_UNIQUE_PASSWORD';
   GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
       ON lifevault.* TO 'lifevault_app'@'localhost';
   ```

   Do not run the application as MySQL root or grant it global privileges.
3. From the project root, launch the guided local setup:

   ```powershell
   .\scripts\start-local.ps1
   ```

   Enter the MySQL **application-account** password when prompted (input is hidden). By default, the launcher uses `lifevault_app` and the `lifevault` database; update `DB_USERNAME` and `DB_URL` in the local `.env` if you chose different names. The script tests the configured account and database, creates missing signing/encryption keys in the ignored `.env`, then starts Spring Boot. It never writes the database password to `.env` or prints it. On first run, it downloads checksum-verified portable Maven if Maven is not installed.
   If a previous MySQL run left only Flyway V1 marked failed, the launcher reports that and asks you to type `REPAIR` before proceeding. The retryable V1 migration uses `CREATE TABLE IF NOT EXISTS`; this recovery removes only the failed migration-history row and creates missing tables, without dropping existing tables or their data. Leave the confirmation blank to cancel without changing the database.
4. Open `http://localhost:8081` after Spring Boot starts. Flyway applies the versioned schema; Hibernate validates it and does not create or drop tables.

### Open the UI with VS Code Live Server

The workspace includes Live Server settings for port `5500` and the `frontend` folder. Start the backend first with `.\scripts\start-local.ps1` and leave that terminal running; enter the MySQL application-account password when prompted. Then open `frontend/index.html` in VS Code, choose **Open with Live Server**, and use `http://localhost:5500`. The UI loads its assets relative to `index.html` and sends API requests to the local Spring Boot service on port `8081` (chosen to avoid the existing application on port `8080`). Use `localhost` consistently (not `127.0.0.1`) so the refresh cookie works with the same host. If Live Server chooses another port, add that exact origin to `LIFEVAULT_CORS_ALLOWED_ORIGINS` in `.env`, then restart the backend. Live Server only serves the frontend; it does not replace Spring Boot or MySQL.

### Desktop shortcut

A `LIFEVault App` shortcut is installed on the Windows desktop. Double-click it to start the backend and open the UI in a maximized Microsoft Edge window; Chrome is used if Edge is unavailable, with the default browser as a final fallback. The launcher uses a system-wide startup lock so repeat clicks wait for the same backend instead of starting competing servers, and waits for the page, styles, and application script before opening a normal browser window. The first launch asks for the MySQL application-account password once and protects it with Windows DPAPI for the current Windows user. The encrypted credential is stored under `%LOCALAPPDATA%\LIFEVault\credentials`; it is not written to the project or `.env`. Startup logs are under `%LOCALAPPDATA%\LIFEVault\logs`.

The `.env` file is local-only and excluded from source control. The checked-in `.env.example` contains variable names and safe local defaults. Starting directly with `.\scripts\start-local.ps1` prompts for the database password each time; the desktop shortcut reuses the password protected with Windows DPAPI. The launcher stores generated JWT/encryption keys in `.env` so encrypted files remain readable on later runs. Keep `.env` backed up securely, especially `LIFEVAULT_ENCRYPTION_MASTER_KEY`; losing it makes encrypted files unrecoverable.
The checked-in JDBC URL is for local development only; set a TLS-verified URL and secrets through the environment for deployment.

On PowerShell, create a per-environment signing key in the current process without printing it:

```powershell
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$bytes = New-Object byte[] 32
$rng.GetBytes($bytes)
$env:LIFEVAULT_JWT_SECRET = [Convert]::ToBase64String($bytes)
$rng.Dispose()
```

## Current implementation boundary

The current implementation includes the build/schema foundation, core registration/login/JWT/session endpoints, encrypted document APIs, owner-scoped tags/categories/nested folders and filters, expiry reminders with once-per-minute scheduled checks and in-app notification refresh, profile display-name updates, and a responsive vault with account settings, guided identity/health/finance/home uploads, and a warm paper-and-sage visual theme. Configured reminders are sent on or after their calculated due date; active documents expiring today or already expired also receive a single alert without requiring a manually configured reminder. Local MySQL migration, Hibernate schema validation, and registration/login API flows have been verified; full document upload/preview integration, email delivery, email verification, 2FA, password reset, and many family/intelligence modules remain pending. See [DEVELOPMENT_PROGRESS.md](./DEVELOPMENT_PROGRESS.md) for verified status and blockers.

The implemented authentication routes are `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `POST /api/v1/auth/logout-all`, `GET /api/v1/auth/me`, `PATCH /api/v1/account/profile`, and `GET/DELETE /api/v1/account/sessions`. Refresh uses the HttpOnly cookie; browser requests to that endpoint must include credentials. Email verification, password reset, two-factor authentication, and login rate limits are still pending.

Tags can be listed/created/deleted through `/api/v1/tags`; assign up to 20 comma-separated names to an owned document with `PUT /api/v1/documents/{id}/tags`.
