# Smart Salary — Native Backend API Contract

Audit source: `main/server.js`, blob `a1d7f1422415ff2b6e74f95c1b44e5a280ae24ac`.
This contract is based on existing server routes. The Native client must not change server behavior or PostgreSQL schema.

## Base URL
`https://smart-salary-app.onrender.com/`

## Authentication

### POST `/api/auth/login`
Request:
```json
{"username":"lowercase-user","password":"user-password"}
```
Success response:
```json
{"token":"JWT","user":{"id":123,"username":"user","employeeCode":"employee-code","profile":{}}}
```
Server returns 401 for incorrect password or disabled/missing user. Native offline login must never override a server 401/403.

### POST `/api/auth/register`
Request fields: `username`, `employeeCode`, `password`, optional `email`, `profile`, and mandatory `termsAccepted: true`.
Success: `201` or an idempotent retry recovery `200`, both return `token` and `user` with the same shape as login. Username is normalized lowercase; password must be 8–72 UTF-8 bytes (and no more than 200 characters); username 3–80 chars; employee code max 80 chars. Email is optional but validated when supplied.

### POST `/api/auth/change-password`
Bearer token required. Body: `{currentPassword,newPassword}`. New password 8–72 UTF-8 bytes. A successful response is `{ok:true,message}`.

## Profile

### GET `/api/me`
Bearer token required. Returns server user row: `id`, `username`, `employee_code`, `profile`, `email`, `created_at`.

### PATCH `/api/profile`
Bearer token required. Body: `{profile:{email,name,ename,desig,employeeCode}}`. Only those five profile keys are accepted; all values must be strings. Email is required and valid; employeeCode max 80. Success: `{ok:true}`.

## Full payload sync

### PUT `/api/sync`
Bearer token required. Body: `{payload:{...}}`. Payload must be a JSON object, not an array, and serialized size must not exceed 1,500,000 UTF-8 bytes. Success: `{ok:true,updatedAt}`. This endpoint replaces the full user_data payload; use only when the client has a complete reconciled snapshot.

### GET `/api/restore`
Bearer token required. Returns `{payload,updated_at}`, or `{payload:{}}` when no backup row exists.

## Operation-based sync (preferred for incremental offline sync)

### POST `/api/sync/operations`
Bearer token required. Body: `{operations:[...]}`, 1–12 operations per request. Each operation has:
- `operationId`: UUID (unique per user for idempotent replay)
- `entity`: one of `rec`, `day`, `leave`, `fund`, `calendarHolidays`, `namaz`, `profile`, `idCard`, `photo`
- `payload`: JSON object/string; null is allowed only for `idCard` and `photo`

Each serialized payload is limited to 1.5 MB. Server stores operation IDs to avoid duplicate replay, locks per user, merges rows/maps and applies explicit deleted-key markers. Success: `{ok:true,state,revision,updatedAt}`.

### GET `/api/sync/operations`
Bearer token required. Returns `{ok:true,state,revision,updatedAt}`; each state row contains `storage_key`, `payload`, `revision`, `updated_at`.

## Sync invariants

1. Always send `Authorization: Bearer <token>`; never place tokens in URLs or logs.
2. Server user identity is the authority. Never trust an account ID supplied by the client as authorization.
3. Persist each operation UUID before sending and reuse the same UUID on retry.
4. Do not replay a completed operation with a new UUID.
5. Preserve the server's entity names and deletion markers, especially nested `namaz` data.
6. Do not use full-payload `PUT /api/sync` until the complete local snapshot has been reconciled; it replaces the stored payload.
7. Do not change Render/Neon schema or API behavior as part of the client migration.

## Native implementation status

- Server route names and core request/response contracts are audited.
- No Retrofit service, encrypted JWT store, sync outbox repository, or API contract tests are implemented yet.
- API contract testing against a test account and server-side sync conflict fixtures remain required.
