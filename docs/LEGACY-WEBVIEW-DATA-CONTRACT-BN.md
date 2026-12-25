# Smart Salary — Legacy WebView Data Contract (Bangla)

Audit source: `main/index.html` (blob `97b165d537a44c0c3e15cc03c98c5f275651dcb4`), `main/server.js` (blob `a1d7f1422415ff2b6e74f95c1b44e5a280ae24ac`), and `android-wrapper/capacitor.config.json`.

এই নথি data migration-এর source inventory। এখানে কোনো live user value, password, token বা ব্যক্তিগত তথ্য রাখা হয়নি।

## 1. Legacy browser storage key families

| Key / prefix | Purpose | Native destination requirement |
|---|---|---|
| `accts` | locally cached/custom account profiles | Account/profile repository; account scope retained |
| `cred_<account>` | legacy account credential record | Never store plaintext in Room; migrate through secure credential re-enrolment/Keystore |
| `offline_credential_<account>` | PBKDF2 offline credential metadata | Secure credential store; verify format and salt/hash before acceptance |
| `api_token_<account>`, `api_user_id_<account>` | API session/token and server user mapping | Encrypted token store; server remains auth authority |
| `sess` | remembered session | Secure session store; never auto-authenticate from unverified legacy state |
| `sal_<account>` | salary/profile overrides | Room profile/settings tables |
| `day_<account>` | daily attendance, shift, OT and allowance rows | Room attendance table; preserve original date/status/shift/OT and amounts |
| `rec_<account>` | monthly saved salary history | Room salary-history table; preserve manual vs auto-finalized metadata |
| `leave_<account>` | leave records | Room leave table |
| `fund_hist_<account>` | fund/provident-fund history | Room fund-history table |
| `calendar_holidays_<account>` | calendar holiday configuration | Room calendar/settings table |
| `namaz_<account>` | prayer tracking, qada, goals and Ramadan plan | Room prayer tables; preserve nested maps and dates |
| `idcard_<account>`, `photo_<account>` | employee ID-card/photo references or data | Private app file storage; verify bytes and checksums |
| `slip_theme_<account>` | payslip theme/layout preference | DataStore/Room setting |
| `smart_salary_theme`, `ss-bg-design`, `ss_background_pattern_` | app theme/background choices | DataStore settings |
| `resume_<account>` | last screen and scroll position | Optional UI state; do not treat as business data |
| `lock_<account>` | app lock/security state | Security review before migration; no downgrade of protection |
| `rq_<account>` | queued sync/request operations | Room outbox with idempotency keys |
| `cloud_sync_snapshot_<account>`, `cloud_sync_revision_<account>`, `cloud_sync_pending_<account>`, `cloud_sync_attempts_<account>`, `cloud_sync_error_<account>`, `cloud_sync_at_<account>` | cloud sync state/snapshot/retry metadata | Rebuild or migrate only after server reconciliation; never replay blindly |
| `bk_at_<account>`, `local_auto_backup_at_<account>` | backup timestamps | Backup metadata |
| `native_push_token_<account>` | native push registration token | Refresh from FCM; do not trust stale token |
| `smart_salary_update_ack_<version>` | update acknowledgement | Optional preference |

The source also contains bundled/static `USERS` and custom-account data. Migration must distinguish bundled defaults from user-owned records and must not duplicate or overwrite a server account.

## 2. Legacy profile fields observed

The profile resolver normalizes employee profile fields including name/ename, user, email, employee ID, company, designation, department, joining date, earnings map `e`, adjustment `adj`, attendance bonus `attB`, shift bonus `shiftB`, festival bonus/months, fund deduction, transport deduction, payslip template/layout, history, days and present count.

Do not assume every account has every field. Missing optional fields must retain production defaults; unknown fields must not be discarded during the first import pass.

## 3. Business-data payloads observed

- Cloud/backup payload includes salary history (`rec`), daily rows (`day`), leave, fund history, calendar holidays, prayer state, sanitized profile, ID-card and photo references.
- Daily row shape includes date `d`, status `st`, shift `sh`, OT label `ot`, OT hours `oh`, tiffin `ti` and night `ni`.
- Prayer data is a nested object containing day records, qada, goals and Ramadan plan.
- Salary history contains multiple legacy variants (manual, compact, versioned and auto-finalized). The migration must preserve raw source values and type/version markers before normalization.

## 4. Backend API contract inventory

Existing `server.js` routes include:
- Auth/profile: `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/change-password`, `GET /api/me`, `PATCH /api/profile`.
- Sync/restore: `PUT /api/sync`, `GET /api/sync/operations`, `POST /api/sync/operations`, `GET /api/restore`.
- Admin: `POST /api/admin/login`, `GET /api/admin/me`, user/admin management, stats/activity and signup/salary calculator configuration routes.
- Push/notifications: public key, subscribe/unsubscribe, native status/subscription, dispatch, daily Quran/Hadith and notification preference/inbox routes.
- Drive backup: connect/status/callback and `POST /api/backup/drive/run`.

This is a route inventory, not yet a complete request/response schema. API DTOs, authorization and sync conflict semantics remain a separate audit gate.

## 5. Non-negotiable migration rules

1. Export the complete origin-scoped WebView storage from the installed production app before changing its runtime.
2. Keep a read-only source snapshot with per-key SHA-256 checksums.
3. Import idempotently into encrypted raw staging storage first; typed tables are populated only after schema validation.
4. Preserve unknown keys/fields. Do not silently drop unsupported legacy variants.
5. Reconcile cloud/server state before replaying queued sync operations.
6. Verify counts and checksums after import; only then mark the migration checkpoint VERIFIED.
7. Never clear WebView storage, app data, or the server database as a migration shortcut.
8. Same production applicationId and pinned signing identity are mandatory for the final in-place update; the isolated preview package is never a production upgrade.

## 6. Current implementation status

- Source key families and API route names are inventoried from main.
- A migration-branch Capacitor bridge exports the origin-scoped localStorage snapshot into app-private storage, encrypted with Android Keystore AES-256-GCM and committed through an atomic temporary-file rename. A debounced exporter refreshes the snapshot after storage changes and app backgrounding.
- Native startup reads/decrypts/validates the versioned snapshot, imports it into encrypted Room raw staging, and uses SHA-256 checkpoints for idempotent retries.
- Room schema v5 includes encrypted raw staging, an encrypted sync outbox, typed daily attendance projection (`day_<account>`) and typed salary-history projection (`rec_<account>`, `accts.hist`, `accts.detail`). Typed projections perform transactional replacement and read-back checksum verification while retaining the raw source snapshot.
- Retrofit auth/profile/sync/restore DTOs, encrypted JWT storage, and a WorkManager-backed encrypted operation outbox are present on the migration branch.
- Exact-head CI for the current bridge/projection/API code is still running or has failed on the latest AuthRepository compile error; that `Response.code()` invocation has been corrected in commit `56d41e063fb63ae30acf14d0bc9279232427fd9e`, and the new exact-head CI is in progress. No PASS is claimed yet.
- Not yet implemented/verified: profile/settings, leave/fund/holiday/prayer/ID-card/photo typed projections; actual Compose login and business screens; same-package production app-private snapshot extraction (the isolated preview ID cannot access production app files); physical-device migration round-trip; server conflict/replay integration; and production install-over.
- This document does not claim that any real user's data has been migrated.
