# LIFEVault architecture

## System boundaries

- **Browser client:** semantic HTML pages, a shared CSS design system, and vanilla JavaScript modules. It communicates with the API over HTTPS and never accesses the file store or database directly.
- **Spring Boot API:** Java 21, Spring MVC, Spring Security, Bean Validation, Spring Data JPA/Hibernate, Flyway, and REST DTOs. Controllers handle transport concerns; services enforce authorization and business rules; repositories scope queries to the authenticated principal.
- **MySQL 8+:** normalized relational records, foreign keys, indexes, and versioned Flyway migrations. Hibernate validates the schema; it does not create or mutate tables.
- **Private file store:** encrypted, randomized objects outside the static web root. The database stores opaque storage keys, wrapped per-object data keys, key-version identifiers, hashes, and metadata, never public file URLs. Extracted OCR text is encrypted before persistence.
- **Background processing:** scheduled expiry notifications, OCR/classification jobs, and backup work use persisted state and idempotent service operations.
- **External integrations:** SMTP for email and a locally installed Tesseract executable for OCR. Credentials and encryption keys are supplied by the deployment environment.

## Planned repository layout

```text
LIFEVault/
├── backend/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/lifevault/
│       │   ├── config/ security/ controller/ service/ repository/
│       │   ├── entity/ dto/ exception/ utility/ scheduler/
│       │   └── LifeVaultApplication.java
│       └── resources/
│           ├── application.yml
│           └── db/migration/
├── frontend/
│   ├── pages/ css/ js/ components/ assets/
│   └── index.html
├── database/
│   └── create-database.sql
├── docs/
│   ├── ARCHITECTURE.md
│   └── API.md
├── .env.example
├── DEVELOPMENT_PROGRESS.md
└── README.md
```

## Backend module boundaries

- `controller`: versioned REST endpoints, authentication principal extraction, and request/response mapping only.
- `service`: transactional use cases, ownership checks, sharing rules, and audit events.
- `repository`: Spring Data JPA persistence; sensitive lookups include the requesting user or an explicit grant in the query.
- `entity`: persistence mappings with explicit relationships and lifecycle rules.
- `dto`: validated request and response types; entities and file-store paths are never serialized to clients.
- `security`: BCrypt, JWT verification/issuance, authorization policies, and session revocation.
- `config`: security, storage, mail, and serialization configuration.
- `exception`: stable problem responses and domain exception mapping.
- `utility`: narrow helpers such as safe filenames, hashing, and file signature checks.
- `scheduler`: expiry reminders and other idempotent scheduled work.

## Data model and relationships

- `users` has one `user_profiles` row and owns documents, folders, tags, checklists, dates, warranty records, notifications, sessions, and backup records.
- `documents` belongs to one owner and optionally a category and folder. It has many tags through `document_tags`, immutable file snapshots in `document_versions`, reminder settings, checklist/date/warranty references, and directed relationships through `document_relationships`.
- Categories can be user-owned or system-defined. Tags are private to one owner. Family groups contain memberships; document sharing is represented by explicit, revocable `sharing_permissions`, not implicit access from group membership.
- Secure links persist only token hashes and have expiry, revocation, and optional use limits. Emergency access has a separate consent/state record.
- Audit events and notifications are separate appendable/readable records. Backup metadata is separate from document metadata and file payloads.

The initial Flyway migration is the canonical schema definition. The separate database setup script only creates the schema and is safe to rerun; it does not drop or reset data.

## Security and file lifecycle

1. Authenticate a request, resolve its principal, then authorize the document owner or an unexpired, non-revoked explicit grant in the service layer.
2. Validate extension, detected MIME type, magic bytes, and configured size limits before accepting uploads. Do not trust client filenames or MIME headers.
3. Generate an opaque random storage key. Keep payloads outside the public directory, encrypt them with envelope encryption before persistence, and decrypt only after authorization for previews/downloads. Persist OCR output encrypted as well; do not expose plaintext OCR in database full-text indexes.
4. Persist metadata and file lifecycle changes transactionally where possible; use cleanup/reconciliation for failures between database and filesystem operations.
5. Store only hashes of refresh/share tokens; BCrypt-hash account passwords. Keep signing and encryption keys outside source control. Refresh credentials are issued as `HttpOnly`, `SameSite=Strict` cookies; access tokens are short-lived JWTs and each request also checks the persisted session for revocation.
6. Add rate limits and review CSRF/CORS policy before internet-facing deployment; use HTTPS in deployment.

The authentication/session foundation, owner-scoped encrypted document APIs, tag management, and browser vault interface are implemented. Files use AES-256-GCM envelope encryption and randomized opaque keys outside the static web root; upload MIME is detected with Tika. MySQL migration/runtime verification, email verification, password reset, 2FA, login abuse controls, categories, and folders remain pending.

## Frontend architecture

Use plain HTML pages and accessible reusable components with CSS custom properties for light/dark themes, responsive layouts, and motion preferences. Vanilla JavaScript modules call a shared API client; feature modules own page behavior. Keep authentication, loading/error states, keyboard navigation, and user feedback consistent. Chart.js is reserved for analytics views, not core data logic.

## Dependency and installation plan

- **Phase 1 baseline:** JDK 21, Maven 3.9+, MySQL 8+, Spring Boot Web/Security/Data JPA/Validation, MySQL Connector/J, Flyway, and Spring test/security-test.
- **Authentication:** Spring Security BCrypt plus a maintained JWT library (JWT signing keys supplied through deployment secrets); add mail support for verification and password-reset flows.
- **Documents and intelligence:** Apache Tika for content/MIME detection, PDFBox for PDF processing, and Tesseract OCR installed as a system executable with a Java integration. OCR must be queued and resource-limited.
- **Scheduling and notifications:** Spring's scheduler and Spring Mail; external SMTP credentials are environment configuration, not source files.
- **Frontend analytics:** Chart.js in the static frontend; HTML/CSS/vanilla JavaScript remain the client stack.
- **Local developer setup:** install JDK 21, Maven, MySQL Server 8+, and MySQL Workbench. Install Tesseract when beginning OCR. Use VS Code Java/Spring extensions if desired; they are optional and do not replace the build toolchain.

## Runtime configuration

`backend/src/main/resources/application.yml` reads database credentials and the private storage root from environment variables. `backend/src/main/resources/db/migration/` owns schema evolution. Use a dedicated least-privilege MySQL account in each environment; do not use root in the application.
