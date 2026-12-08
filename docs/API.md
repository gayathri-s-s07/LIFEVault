# REST API design

## Conventions

- Base path: `/api/v1`; JSON request/response bodies unless a route explicitly handles a file stream.
- Authentication: short-lived signed access JWTs and revocable refresh sessions. Never put document bytes, passwords, or bearer tokens in URLs.
- Errors: Spring `ProblemDetail` shape with a stable `code`, safe `detail`, and optional field validation errors.
- Lists: `page` (zero-based), `size` (bounded), `sort` (allowlisted fields), and explicit filters. Return `items`, `page`, `size`, and `totalElements`.
- Authorization: every document operation checks ownership or an explicit valid permission; family membership alone does not grant document access.

The current auth implementation returns the short-lived access token in the response body and places the rotating refresh token in an `HttpOnly`, `SameSite=Strict` cookie. Browser clients must send credentials for refresh requests. Set the secure-cookie environment flag to `true` behind HTTPS.

## Authentication and account

| Method | Route | Purpose |
|---|---|---|
| POST | `/auth/register` | Create account and profile |
| POST | `/auth/login` | Authenticate and create a session |
| POST | `/auth/refresh` | Rotate refresh token |
| POST | `/auth/logout` | Revoke current session |
| POST | `/auth/logout-all` | Revoke all sessions |
| GET | `/auth/me` | Read the authenticated account summary |
| POST | `/auth/password/forgot` | Start password reset |
| POST | `/auth/password/reset` | Complete single-use reset |
| POST | `/auth/2fa/enroll` | Begin second-factor enrollment |
| POST | `/auth/2fa/verify` | Verify enrollment or login challenge |
| GET/DELETE | `/account/sessions[/{sessionId}]` | List or revoke active sessions |
| GET/PATCH | `/account/profile` | Read or update profile/privacy settings |

## Vault and documents

| Method | Route | Purpose |
|---|---|---|
| GET/POST | `/documents` | Owner-scoped filtered search/list or upload up to 20 PDF/JPG/PNG/DOCX files |
| GET/PATCH/DELETE | `/documents/{id}` | Read owner-scoped metadata, rename, or move to recycle bin |
| POST | `/documents/{id}/restore` | Restore from recycle bin |
| POST | `/documents/{id}/archive` | Archive |
| POST | `/documents/{id}/unarchive` | Return an archived document to the active vault |
| PUT | `/documents/{id}/favorite` | Set favorite state |
| PUT | `/documents/{id}/tags` | Replace tags on an owned document; names are created in the owner's tag space as needed |
| PUT | `/documents/{id}/organization` | Set/clear owner-owned category, folder, and expiry date |
| GET | `/expiry-reminders?documentId={id}` | List current user's reminders, optionally for an owned document |
| POST | `/expiry-reminders/documents/{id}` | Add a reminder interval in days (1–3650) |
| PATCH/DELETE | `/expiry-reminders/{id}` | Enable/disable or remove an owned reminder |
| GET | `/notifications` | List up to 100 newest notifications for the current user |
| GET | `/notifications/unread-count` | Count unread notifications for the current user |
| PATCH | `/notifications/{id}/read` | Mark an owned notification as read |
| GET | `/documents/{id}/content` | Authorized decrypted preview/download stream |
| GET/POST | `/documents/{id}/versions` | List history or create a new version |
| POST | `/documents/{id}/versions/{versionId}/restore` | Restore a prior version |
| GET | `/documents/{id}/shares` | List explicit grants and links |
| POST/DELETE | `/documents/{id}/shares/{userId}` | Grant/update or revoke a user permission |
| POST | `/documents/{id}/share-links` | Create a time-limited, optionally use-limited link |
| DELETE | `/share-links/{id}` | Revoke a link |
| GET | `/documents/{id}/relationships` | List related documents |
| POST/DELETE | `/documents/{id}/relationships` | Add/remove a relationship |

`GET /documents` supports `q`, `status`, `categoryId`, `folderId`, `tag`, `favorite`, `expiryFrom`, `expiryTo`, `page`, `size`, `sortBy`, and `direction`. Results are always owner-scoped; filters are not an authorization mechanism. MIME-type filtering remains planned.

## Organization and intelligence

| Method | Route | Purpose |
|---|---|---|
| GET/POST/PATCH/DELETE | `/categories[/{id}]` | Manage categories |
| GET/POST/PATCH/DELETE | `/folders[/{id}]` | Manage folders |
| GET/POST/DELETE | `/tags[/{id}]` | Manage tags |
| GET | `/timeline` | Retrieve important dates and document events |
| GET | `/analytics/vault-health` | Compute completeness/health metrics from stored records |
| GET | `/analytics/storage` | Return storage aggregates for the current user |
| GET | `/documents/{id}/suggestions` | Return OCR/classification suggestions for review |

## Family, emergency access, and facilities

| Method | Route | Purpose |
|---|---|---|
| GET/POST | `/families` | List/create family groups |
| GET/PATCH/DELETE | `/families/{id}/members[/{memberId}]` | Invite, update role, list, or revoke membership |
| GET/POST | `/emergency-access` | Configure trusted contacts/access requests |
| POST | `/emergency-access/{id}/decision` | Approve or deny an eligible request |
| GET/POST/PATCH/DELETE | `/checklists[/{id}]` | Manage document checklists |
| GET/POST/PATCH/DELETE | `/important-dates[/{id}]` | Manage life events |
| GET/POST/PATCH/DELETE | `/warranties[/{id}]` | Manage warranty records |
| GET/POST/PATCH/DELETE | `/templates[/{id}]` | Manage reusable document templates |
| GET | `/audit-logs` | Read the authenticated user's permitted audit history |
| POST | `/backups` | Start a backup |
| GET | `/backups` | List backup status |
| POST | `/backups/{id}/restore` | Restore an authorized backup |
| GET | `/exports/documents.csv` | Export authorized metadata |
| GET | `/exports/documents.pdf` | Generate an authorized PDF report |
| GET/PATCH | `/dashboard/preferences` | Read or update dashboard layout/preferences |
| GET | `/dashboard/activity` | Read recent activity for the current user |
| GET/PUT | `/dashboard/quick-access` | Read or configure pinned vault items |
| GET | `/search/commands` | Search authorized vault items and available commands |
| GET | `/planner/renewals` | Return expiring/expired records and renewal actions |
| GET | `/documents/completeness` | Check required documents against user-selected checklists |
| GET/POST/DELETE | `/emergency-access/{id}/documents[/{documentId}]` | Configure the explicit emergency document collection |
| GET | `/analytics/vault-health` | Compute completeness/health metrics from stored records |
| GET | `/analytics/storage` | Return storage aggregates for the current user |
| GET | `/documents/{id}/suggestions` | Return OCR/classification suggestions for review |

This is the target API contract; routes not explicitly marked as implemented remain planned.

Implemented organization routes: `GET/POST /categories`, `PATCH/DELETE /categories/{categoryId}`, `GET/POST /folders`, and `PATCH/DELETE /folders/{folderId}`. Folder creation accepts an optional owned `parentFolderId`; deleting a folder deletes its subfolders and leaves documents intact (their folder reference is cleared by the database foreign key). `GET /tags`, `POST /tags`, `DELETE /tags/{tagId}`, `PUT /documents/{documentId}/tags`, and `PUT /documents/{documentId}/organization` are also implemented. Expiry reminders are restricted to active, owned documents with an expiry date; the daily UTC scheduler creates in-app notifications at configured intervals. All notification reads and updates are user-scoped. Tag/category/folder lookup and assignment are scoped to the authenticated owner; system categories, if present, are selectable but not modifiable.
