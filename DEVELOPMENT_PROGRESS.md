# Development progress

The workspace began empty. This file tracks implemented work separately from planned functionality; a feature is not complete until its backend, frontend, and relevant tests are integrated.

## Phase status

| Phase | Scope | Status |
|---|---|---|
| 1 | Workspace, architecture, project structure, Spring Boot configuration, MySQL setup/schema | Core setup verified against local MySQL; deployment preparation remains |
| 2 | Registration, login, JWT, BCrypt, authorization, account/session management | Core auth and MySQL registration/login verified |
| 3 | Responsive design system, light/dark themes, dashboard | In progress (auth/vault interface implemented) |
| 4 | Upload, private encrypted storage, preview, download, document lifecycle | In progress (backend core implemented) |
| 5 | Categories, folders, tags, search, filters, sorting, pagination | In progress (category/folder APIs, assignment, expiry metadata, and filter UI implemented; live DB verification pending) |
| 6 | Expiry tracking, reminders, notifications, scheduler and mail | In progress (configurable in-app reminders and scheduled notifications implemented; email delivery pending) |
| 7 | OCR, content search, classification suggestions, duplicate detection | Pending |
| 8 | Family vault, invitations, sharing, secure links, emergency access | Pending |
| 9 | Timeline, health score, renewal/completeness insights, analytics | Pending |
| 10 | Versioning, backups, audit, recycle bin, templates, exports, remaining facilities | Pending |
| 11 | Integration/security testing, bug fixes, deployment preparation | Pending |

## Phase 1 checklist

- [x] Confirm workspace contents and inspect available development tools.
- [x] Define backend, frontend, persistence, file-storage, and integration boundaries.
- [x] Create Java 21 / Spring Boot Maven project foundation.
- [x] Configure environment-based MySQL settings, Flyway, schema validation, and upload request limits.
- [x] Define normalized initial schema and non-destructive database bootstrap script.
- [x] Document the target REST API, repository layout, and complete development roadmap.
- [x] Compile the backend and run focused unit tests with a portable Maven distribution.
- [x] Add a local launcher that prompts for the database password without echoing or persisting it, checks MySQL connectivity, generates stable local cryptographic keys, and starts Spring Boot with portable Maven when necessary.
- [x] Verify the local MySQL application-account credentials and connectivity.
- [x] Run Flyway V1 against the existing MySQL schema and validate mapped columns with Hibernate.
- [x] Start the backend on port 8081 and verify it remains reachable with MySQL connected.

## Phase 3 checklist

- [x] Build responsive vanilla HTML/CSS/JavaScript sign-in and registration screens connected to the auth API.
- [x] Add dark/light theme switching, keyboard search/upload shortcuts, mobile navigation, accessible labels, and reduced-motion styling.
- [x] Add a locally hosted vault illustration and subtle, reduced-motion-aware entrance/float animations.
- [x] Check the auth layout at desktop and mobile widths and verify reduced-motion behavior.
- [x] Build an authenticated document explorer with drag-and-drop upload, metadata search, sorting, pagination, preview/download, rename, favorites, archive, and recycle/restore actions.
- [x] Add document tag management and display through owner-scoped APIs.
- [x] Exercise authentication and tag-dialog UI flows in the browser with mocked API responses.
- [ ] Verify login-to-upload-to-preview flows against the configured MySQL database.

## Requested feature inventory

Everything below is pending unless marked otherwise; database/API foundations do not count as a working feature.

- **Document management (1–12):** authenticated owner-scoped upload, metadata search, preview/download, rename, favorite, archive/unarchive, recycle/restore, tags, categories, nested folders, category/folder assignment, expiry-date assignment, and category/folder/tag/favorite/expiry filters have APIs and UI. Database end-to-end verification pending; MIME filters and complete lifecycle integration remain pending.
- **Intelligence (13–24):** expiry dates and configurable in-app reminder intervals are implemented; daily scheduler persists owner-scoped notifications; notification list/unread count/read endpoints and UI are implemented. Email reminders, overdue-alert strategy, OCR and content search, classification suggestions, hash-based duplicate detection, life timeline, vault health, renewal planner, completeness checker, document relationships — pending.
- **Family (25–33):** individual accounts; family vault/invitations/roles; viewer/editor grants and revocation; time-limited links; emergency document collection; trusted contacts — pending.
- **Security (34–43):** registration/login with BCrypt/JWT and revocable sessions implemented and unit-tested; AES-256-GCM envelope encryption/private random-key file storage implemented. 2FA; password reset; email verification; audit logs; version history; privacy controls; secure backup/restore — pending.
- **Facilities (44–55):** in-app expiry notification center is implemented. Templates, checklists, important dates, warranty and financial organization, storage analytics, activity dashboard, PDF/CSV export, dashboard customization, quick access, global command search — pending.

## Environment notes

- Java: OpenJDK 21 available.
- Maven: not installed or not on PATH; a checksum-verified portable Maven 3.10.2 distribution was used for successful test runs.
- MySQL: MySQL Server 8.4 service is running on localhost:3306 and the client is installed under `C:\Program Files\MySQL\MySQL Server 8.4\bin`. The local root account requires a password. A root `.env` exists with database URL/user but without the application account password or runtime keys; the launcher prompts for the password and creates missing keys without displaying them. MySQL Workbench is not installed.
- VS Code: CLI version 1.148.0. Java, Maven, and Spring-related extensions are present in the local extension directory.
- Tesseract: not installed or not on PATH at inspection.
- No credentials, real documents, or production secrets are configured.

## Phase 1 validation

The backend starts against the local MySQL 8.4 database, Flyway reports schema version 1 current, and Hibernate validates the entity mappings. MySQL-backed registration, authenticated account lookup, and login were exercised successfully; full document upload/preview integration remains pending.

## Phase 2 checklist

- [x] Add validated account registration/login requests and BCrypt password hashing.
- [x] Issue short-lived signed access tokens and store only hashed, rotating refresh tokens.
- [x] Set refresh tokens in HttpOnly, SameSite cookies; support configurable Secure cookies for HTTPS deployments.
- [x] Protect API routes with stateless JWT authentication and reject revoked/expired sessions.
- [x] Add current-account, list-session, revoke-session, logout, and logout-all endpoints.
- [x] Add focused unit tests for registration, duplicate accounts, successful/failed login, suspended accounts, refresh rotation, and JWT tampering.
- [x] Keep the refresh credential in an HttpOnly, SameSite cookie and the raw value out of the database.
- [x] Compile the backend and run the focused test suite (7 tests passed).
- [x] Verify account registration, authenticated account lookup, and login against MySQL through the running API.
- [ ] Verify session listing and revocation flows against MySQL.
- [ ] Implement email verification, password reset, two-factor authentication, and login abuse controls.

## Phase 4 checklist

- [x] Add an owner-scoped document entity/repository and paginated metadata search.
- [x] Validate supported extensions against Apache Tika-detected MIME types and enforce file/batch size limits.
- [x] Store uploads under opaque randomized filenames and encrypt file payloads with AES-256-GCM envelope encryption.
- [x] Add owner-scoped upload, metadata, rename, favorite, archive/unarchive, recycle/restore, preview, and download endpoints.
- [x] Add rollback cleanup for stored files if the corresponding database transaction fails.
- [x] Add encryption round-trip, tamper detection, and path traversal tests.
- [x] Run document storage and owner-scope tests (12 tests pass in the backend suite before tag support).
- [x] Verify Flyway migration and Hibernate schema validation against the running MySQL service.
- [x] Implement the responsive upload/explorer UI.
- [ ] Verify upload-to-preview end-to-end flows against MySQL.

## Phase 5 checklist

- [x] Add private tag creation, listing, deletion, and document assignment APIs.
- [x] Show and edit tags from the authenticated document explorer.
- [x] Enforce owner scoping for tag reads and document assignments; add focused tests.
- [x] Add owner-scoped category CRUD and nested-folder CRUD APIs.
- [x] Enforce owner-scoped category/folder assignment and prevent assigning foreign records.
- [x] Add document organization UI for category, folder, and expiry date.
- [x] Add category, folder, tag, favorite, and expiry-range filters to paginated search.
- [x] Add category/folder creation and deletion controls in the vault UI.
- [ ] Verify category/folder migrations and search queries against the configured MySQL database.

## Phase 6 checklist

- [x] Add owner-scoped expiry reminder CRUD with bounded intervals and duplicate prevention.
- [x] Require active owned documents with expiry dates before creating reminders.
- [x] Add a daily UTC scheduled job that persists due reminders as in-app notifications.
- [x] Add owner-scoped notification list, unread count, and mark-read APIs.
- [x] Integrate reminder management and notification center controls in the vault UI.
- [x] Add regression tests for ownership, required expiry dates, interval bounds, duplicate reminders, and notification dispatch.
- [ ] Verify reminder/notification persistence and scheduled execution against MySQL.
- [ ] Add configurable email delivery and reminder channels.

## Latest validation

- Backend Maven test suite: 26 tests passed, 0 failures, 0 errors after MySQL mapping fixes.
- Frontend `app.js`: `node --check` passed; all 85 literal DOM selectors match existing HTML IDs.
- Local SVG illustration and frontend resources returned HTTP 200. Browser checks confirmed responsive auth layout at 390px/1440px and reduced-motion behavior; login/tag interactions used mocked APIs.
- Browser smoke tests exercised expiry reminder and notification dialogs, including adding a reminder, against mocked API responses.
- Live Server launch setup now serves `/frontend` on port 5500, resolves assets relatively, targets the local Spring API on port 8081, and allows configured credentialed CORS from the two loopback origins. Port 8080 was found occupied by an unrelated application and was left untouched.
- Live Server-style browser smoke test loaded the page, stylesheet, illustration, and JavaScript successfully; the refresh request targeted `http://127.0.0.1:8081/api/v1/auth/refresh`.
- First MySQL startup diagnosis: credentials/connectivity succeed, but `flyway_schema_history` contains a failed V1 record and 15 application tables already exist. V1 is now retryable with `CREATE TABLE IF NOT EXISTS`; the launcher offers a narrowly scoped, explicitly confirmed recovery that removes only the failed V1 history row. User still needs to confirm `REPAIR` and verify startup/Hibernate validation.
- Follow-up MySQL failure pinpointed an incompatible CHECK constraint on `emergency_access.trusted_user_id` (also configured with `ON DELETE SET NULL`); removed that incompatible constraint from V1.
- Confirmed Flyway V1 is applied and Hibernate validates the existing MySQL schema. Aligned all mapped UUID string columns to MySQL `CHAR(36)`, and fixed Spring constructor injection in the notification service. Live integration checks passed: Live Server-origin CORS preflight, account registration (201), authenticated `/auth/me` (200), and login (200). The temporary verification account was deleted; the backend remains running on port 8081.
- Added an authenticated profile display-name update endpoint and expanded the vault UI with account settings, favorites navigation, an expiry planner, and guided identity/health/finance/home upload collections. Backend tests pass 28/28.
- Refreshed the default visual direction to warm paper, sage, and terracotta, with a local identity-document illustration and reduced-motion-aware movement. Frontend JS, HTML IDs, illustration SVG, and local Live Server static resources validate successfully.
- Local launcher parsed successfully; environment read/update helpers and 32-byte random key generation passed focused PowerShell checks.
