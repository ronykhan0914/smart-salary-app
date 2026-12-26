# Smart Salary — Native Migration Execution Tracker

Baseline: main commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5 (2026-12-24).
Working branch: migration/native-android-kotlin-20261224.
Production app remains the Capacitor/WebView release until all release gates pass.

Status legend: NOT STARTED / IN PROGRESS / PASS / BLOCKED / NOT TESTED.

## Gate 0 — identity and repository safety
- [x] Confirm current production package ID: com.ronykhan.smart.salary.
- [x] Record pinned signer SHA-256: 2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b.
- [x] Record latest known installed version: 1.0.2296 / versionCode 2297.
- [x] Keep migration preview isolated from production package identity.
- [ ] Verify signer against owner phone APK/install state.

## Gate 1 — native foundation
- [x] Create isolated Kotlin + Compose Gradle project.
- [x] Add Android 35 / Java 17 / Kotlin 2.1.20 / Compose build configuration.
- [x] Establish isolated preview build workflow.
- [ ] Add production-grade navigation, app theme, dependency injection, logging and error boundary.
- [ ] Add unit, instrumentation, Compose UI and screenshot test infrastructure.
- [ ] Integrate native build into a separately validated production release pipeline.

## Gate 2 — source and behavior inventory
- [x] Identify canonical frontend entry point: index.html.
- [x] Identify prayer module: namaz-module.js.
- [x] Identify backend/API implementation: server.js; PostgreSQL schema: schema.sql.
- [x] Identify existing Android bridge generator: android-wrapper/setup-native-plugins.mjs.
- [x] Identify existing wrapper config: android-wrapper/capacitor.config.json.
- [x] Inventory legacy localStorage key families, account-scoped data categories and server route names in docs/LEGACY-WEBVIEW-DATA-CONTRACT-BN.md; full screen/control and request/response audit remains.
- [x] Audit core user auth/profile/full-sync/restore/operation-sync request and response contracts in docs/NATIVE-BACKEND-API-CONTRACT-BN.md; Admin, push and notification DTO audit remains.
- [ ] Extract complete salary calculation logic into deterministic golden fixtures.
- [ ] Capture reference screenshots for every production screen and all approved themes.

## Gate 3 — Kotlin domain and service layer
- [x] Port production ratesOf() and dayCalc() core daily rate/wage/OT/allowance formulas into Kotlin; add focused unit tests. Full JS-vs-Kotlin fixture parity is still pending.
- [x] Port monthly/annual report aggregation, attendance status counts, shift summaries and saved-salary report totals; focused JUnit tests added.
- [x] Port production histAutoTotal() net-pay arithmetic (base + attendance/shift/festival bonuses + recorded tiffin/night + OT − fund/transport deductions) with JUnit fixtures.
- [x] Port monthlyAutoBonuses()/monthWorkCalendar() working-day, Friday-OT, holiday and bonus-eligibility rules; focused regression tests added. Exact-head CI and complete JS-vs-Kotlin payroll fixtures remain pending.
- [ ] Port attendance, overtime, leave, holiday, allowance, bonus and deduction rules. Monthly bonus eligibility and month-end finalization calculations are implemented; daily CRUD and repository persistence remain.
- [ ] Implement typed API client against existing endpoints without changing server contracts.
- [ ] Implement repository/use-case layer and structured error handling.
- [ ] Verify account isolation, authorization, pagination and sync semantics.

## Gate 4 — Room and safe legacy data migration
- [x] Inventory legacy localStorage key families and account-scoped data categories; IndexedDB/cache/native preference audit remains.
- [x] Add versioned Room staging schema (v1→v2) for encrypted legacy key/value snapshots; typed business tables remain pending.
- [x] Add AES-256-GCM Android Keystore encryption for legacy raw staging values; encrypted token/preferences integration remains pending.
- [ ] Verify the installed Capacitor WebView exporter and Native reader on a signed same-package staged upgrade; source exporter, encrypted file writer and Native reader are now coded, but await CI and physical-device round-trip.
- [ ] Prove data round-trip for login/session, employee records, attendance, salary history, settings and payslip preferences.
- [ ] Verify rollback/recovery; never clear existing app data as a migration shortcut.

## Gate 5 — native screen parity
- [x] Native Compose login and registration screen wired to the existing AuthRepository; encrypted session restoration and expired-token cleanup added with focused repository tests. Exact-head CI pending.
- [ ] Forgot-password UI/flow, authenticated navigation and post-login dashboard.
- [ ] Main dashboard and navigation.
- [ ] Daily attendance and shift entry.
- [ ] Salary structure, allowances and deductions.
- [ ] Monthly salary calculation and history.
- [ ] Overtime and shift-specific allowances.
- [ ] Leave, holidays and calendar.
- [ ] Payslip, ten themes, PDF/print and sharing.
- [ ] Profile, password/settings and admin workflows.
- [ ] Backup/export/import and restore.
- [ ] Prayer dashboard, timetable, forbidden times and Islamic calendar.
- [ ] Ramadan, Sehri/Iftar and live countdown.
- [ ] GPS village/mosque selection and compass.
- [ ] Five prayer-specific alarm screens, ringtone and swipe-to-stop.
- [ ] Daily Quran/Hadith content and notification deep links.
- [ ] Remove weather animation from every native screen.

## Gate 6 — Android platform behavior
- [ ] Notification channels and Android 13+ runtime permission.
- [ ] Exact alarm permission, scheduling, reboot/timezone/time-change rescheduling.
- [ ] Lock-screen/full-screen alarm behavior and notification fallback.
- [ ] Background location permission, battery restrictions and mosque-mode lifecycle.
- [ ] GPS accuracy, compass sensor calibration and location fallback.
- [ ] FCM token lifecycle and real push delivery.
- [ ] File export, SAF, PDF, native share and backup/restore.

## Gate 7 — quality and performance
- [x] Add focused JUnit tests for daily rates, absent weekday, Friday wage, allowance integration, invalid date, monthly/annual report filters, attendance status counts and saved salary totals.
- [ ] Unit tests for all remaining business rules. Monthly bonus/calendar focused tests are implemented; exact-head CI is pending.
- [ ] API contract and repository tests.
- [ ] Room migration and data-integrity tests.
- [ ] Compose navigation and end-to-end UI tests.
- [ ] Screenshot comparison for every screen and theme.
- [ ] Low-end Android profiling: cold/warm startup, memory, CPU, jank and battery.
- [ ] Offline/online, network failure, permission denial and process-death tests.
- [ ] Physical-device GPS, compass, alarm, notification and backup tests.

## Gate 8 — production update and release
- [ ] Build production applicationId com.ronykhan.smart.salary.
- [ ] Sign with the existing pinned release key; compare actual signer SHA-256.
- [ ] Set versionCode greater than 2297 and inspect actual APK metadata.
- [ ] Verify APK/AAB checksum, size, source commit and artifact provenance.
- [ ] Install over the existing app without uninstalling; prove local and cloud data preserved.
- [ ] Owner reviews parity and explicitly approves production merge/release.

## Current verified status
- The current Compose app contains server-backed authentication/account management and a connected daily-salary calculator; it is not the production dashboard and remains incomplete. Daily attendance UI is now connected to the encrypted Room repository (local-only; no server sync yet).
- No production code, backend schema, live database or production release has been changed by this migration branch.
- No physical Android device test has been run by this migration work.
- The daily calculation slice is implemented but its latest CI run has not yet been verified. All other unchecked items remain NOT STARTED or NOT TESTED; they are not implicitly passed.

## Latest 80/20 slice — 2026-12-25
- [x] Implement `MonthlyBonusCalculator` for source `monthWorkCalendar()` and `monthlyAutoBonuses()` rules.
- [x] Connect monthly bonus calculation to `MonthlyPayrollCalculator.calculateForMonth()`.
- [x] Add focused regression tests for incomplete/complete month, attendance bonus, absence penalty, Friday overtime, Bengali festival months and integrated net-pay calculation.
- [x] Guard unknown shift values so they do not receive General-shift allowances.
- [ ] Exact-head Native Android Preview Build and JUnit result: queued as run #68; do not mark PASS until completed.

- [x] Port pure month-end automatic payroll finalization calculations, including month-complete gate and manual-history overwrite protection; repository persistence/upsert remains pending.
- [ ] Verify exact-head JUnit/Native preview CI. Run #68 was queued for an earlier commit; later changes are not covered by that run.


## Gate 4 — first safe-migration implementation slice (2026-12-25)
- [x] Add `docs/LEGACY-WEBVIEW-DATA-CONTRACT-BN.md` from main `index.html` and `server.js` source. Includes account-scoped key families, profile fields, backup payload entities, API route names and no-data-loss constraints.
- [ ] Implement same-origin WebView extraction bridge or a verified staged export from the currently installed Capacitor app.
- [ ] Add encrypted raw key/value staging in Room with idempotent import and per-key SHA-256 verification.
- [ ] Add typed Room tables and non-destructive schema migrations after source DTO validation.
- [ ] Prove restore and round-trip against a sanitized production-format fixture; no real user data is available in CI.


## Step 1 — salary-domain regression gate (2026-12-25)
- [x] Fixed two incorrect test fixtures to match main-branch `monthWorkCalendar()` behavior (four Fridays in December 2026; leave rows are excluded from working-day eligibility).
- [x] Exact code commit `6fc3c3cb3e79034249af9dcd876c413448250b81`: `:app:testDebugUnitTest` PASS (32 tests) and `:app:assembleDebug` PASS; Native preview artifact `17836016442` uploaded (17,988,010 bytes). This artifact is isolated preview only, not production-updatable.
- [ ] Later legacy-storage staging commits are not covered by that 32-test run; latest Native Preview Build #102 is queued to compile/test the current branch head.

## Step 2 — encrypted legacy storage staging (2026-12-25)
- [x] Add Room `legacy_storage_entries` table and explicit non-destructive migration 1→2.
- [x] Add centralized Room provider that registers the migration.
- [x] Add AES-256-GCM Android Keystore cipher for staging values.
- [x] Add deterministic snapshot validation/checksum policy, duplicate/empty-key rejection and bounded import size.
- [x] Add importer that writes STARTED first, replaces the staging snapshot in a Room transaction, decrypts/read-backs every value, verifies per-value and full-snapshot SHA-256, and only then commits VERIFIED.
- [ ] Exact-head build/unit test for this slice: queued as Native Preview Build #102.
- [ ] Capacitor/WebView extraction/export bridge and production staged rollout remain unimplemented. No real user data has been imported.


## Step 2 — source extraction bridge added (2026-12-25)
- [x] Add silent debounced export of all origin-scoped localStorage entries from the Capacitor WebView after startup, storage mutations and app backgrounding.
- [x] Add NativeBackup plugin method that encrypts the complete snapshot with AES-256-GCM / Android Keystore and atomically writes it into app-private files.
- [x] Add Native reader that decrypts the same-package snapshot, checks schema version/origin and validates all key/value entries before Room import.
- [ ] CI validation for current bridge: Native Preview Build #108 is in progress; Browser UI #830, Emulator #852 and signed APK build #2361 are queued/pending.
- [ ] Physical upgrade test on the existing production package/signing identity; not performed.


## Step 3 — backend contract audit (2026-12-25)
- [x] Record exact existing user auth, registration, password-change, profile, full backup/restore and incremental operation-sync contracts.
- [x] Record 1.5 MB payload limit, max 12 operations/request, idempotent operation UUID requirements and entity allowlist.
- [x] Add Retrofit API interface/DTOs for user auth, profile, full sync/restore and operation sync; add AES-GCM encrypted access-token store with a separate Keystore alias and AuthRepository. Exact-head CI remains pending.
- [ ] Add API contract tests for 401/403, registration retry recovery, full-sync replacement warning and operation replay/idempotency.
- [ ] Audit remaining Admin, push/FCM, notification preference/inbox and Drive backup contracts.


## Step 3 — Native API client implementation slice (2026-12-25)
- [x] Add Retrofit contracts for login, register, password change, current user, profile update, full sync/restore and incremental operation sync.
- [x] Add Gson DTOs matching server camelCase/snake_case fields, including nullable photo/ID-card operation payloads.
- [x] Add OkHttp Bearer-token interceptor without request/body logging.
- [x] Add AES-GCM encrypted JWT storage under a dedicated Android Keystore alias; token disk writes run on Dispatchers.IO.
- [x] Add AuthRepository for login/register token persistence, server error parsing, password change, current profile and logout.
- [x] Add DTO and AuthRepository unit tests for terms acceptance, login 401 handling, registration retry recovery, nullable deletion payloads and snake_case mappings.
- [ ] Exact-head Native Build #123 / APK build #2369 / browser #837 / emulator #859 results pending.
- [ ] Offline PBKDF2 credential enrollment/verification integration and full server conflict/replay integration tests remain. Durable encrypted operation outbox and WorkManager retry scheduling are now coded; exact-head CI remains pending.


## Step 3 extension — durable offline operation sync (2026-12-25)
- [x] Add Room v2→v3 migration for per-account sync outbox with operation UUID, entity, encrypted payload, retry count, next-attempt time and last error.
- [x] Encrypt queued business payloads at rest with a separate Android Keystore AES-GCM alias.
- [x] Match server's 9-entity allowlist, object/array/string payload types, null-only photo/ID-card deletion, and max 12 operations per batch.
- [x] Add idempotent batch submit: delete local rows only after server confirms; reuse the same operation UUID on retry.
- [x] Add exponential retry schedule (30 seconds up to 6 hours), WorkManager network constraints and 15-minute periodic retry.
- [x] Schedule sync at app launch and after successful authentication.
- [ ] Exact-head tests/build and server-side test-account replay/conflict verification remain pending.


## Step 4 — typed daily attendance migration (2026-12-25)
- [x] Add Room v3→v4 `daily_attendance` table with account/date/row ordinal composite key; duplicate same-date rows are retained instead of silently discarded.
- [x] Port the exact legacy daily row fields (`d`, `st`, `sh`, `ot`, `oh`, `ti`, `ni`) and preserve unknown row properties in an encrypted raw JSON column.
- [x] Add a typed projector with per-account transactional replacement, read-back decryption and SHA-256 verification; raw encrypted snapshot remains intact.
- [x] Connect the projector to the startup migration runner with an independent checkpoint, so a verified raw snapshot cannot block retry of a failed typed projection.
- [ ] Exact-head CI, Room schema validation and sanitized fixture round-trip remain pending.
- [ ] Salary history, profile, leave, fund, calendar, prayer, ID-card/photo typed projections remain unimplemented.


## Step 5 — typed salary history migration (2026-12-25)
- [x] Add Room v4→v5 `salary_history` table with account/year/month/type/ordinal key; saved, legacy Excel and payslip-detail variants remain distinct.
- [x] Map `rec_<account>` saved records plus `accts.<account>.hist` and `accts.<account>.detail` legacy records.
- [x] Preserve manual/auto-finalized fields and unknown properties in encrypted raw JSON; prefer explicit `manualPay` when present without inventing a formula.
- [x] Add account/type-scoped transactional projection, read-back SHA-256 verification and independent checkpoint; raw source snapshot is retained.
- [x] Connect salary-history projection to startup migration runner.
- [ ] Exact-head CI, Room schema validation and sanitized fixture round-trip remain pending.
- [ ] Salary profile/settings, leave/fund/calendar/prayer/ID-card/photo typed projections and full payroll formula parity remain.


## Current exact-head gate — 2026-12-25
- PR #85 current head at audit: `9ae6a29e27e869a6e524bb0229ee7ca32f2d8fde`; base remains production main `a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5`.
- Exact-head workflows: Native Preview Build #213, Browser UI #879, Emulator Smoke #901 and Android APK Build #2411 are queued. No result is inferred from queued status.
- An earlier Native Preview Build #81 failed 2 of 32 JUnit tests on monthly bonus/Friday calendar fixtures. The current branch test fixtures have been corrected against the production `monthWorkCalendar()` source; current exact-head run #213 is the verification gate.
- Current Native Compose `MainActivity` remains a static migration preview, not a functional production screen. Room staging, auth and sync foundations are partial; typed data coverage and all Compose feature screens remain incomplete.
- Step 1 remains IN PROGRESS until exact-head JUnit/build passes. Main is unchanged; no production merge or release.


## Step 6 — Native authentication entry UI (2026-12-25)
- [x] Add Compose login and registration UI and wire it as the Native app entry screen.
- [x] Connect login/register actions to the existing Retrofit AuthRepository; server remains the authentication authority.
- [x] Require terms acceptance before registration and enforce the server's 8–72 UTF-8 byte password limit in the UI.
- [x] Restore an existing encrypted session by validating it against GET /api/me; clear only an explicitly expired/unauthorized (401/403) session.
- [x] Preserve the encrypted token on temporary server errors; do not silently log the user out on network failure.
- [x] Add repository tests for successful session restoration, expired token cleanup and temporary server failure retention.
- [ ] Exact-head Native Build/JUnit and Android Emulator verification: run is queued/in progress; no PASS claim yet.
- [ ] Forgot-password, account profile, authenticated navigation and real dashboard are not implemented.
- [ ] This screen is a first functional Native authentication slice, not complete UI parity and not a production-updatable APK.

## Step 6 — authenticated account management and exact-head verification (2026-12-25)
- [x] Add Compose account dashboard using server-sourced GET /api/me identity and employee metadata.
- [x] Add profile edit UI wired to PATCH /api/profile with required-field validation.
- [x] Add password change UI wired to POST /api/auth/change-password with confirmation and length checks.
- [x] Add AuthRepository regression tests for complete profile updates, incomplete profile rejection and invalid password length.
- [x] Exact-head Native Preview Build #248 on `6952a15c1c5ff2ef96c1e219bcd987f57f56eccc`: workflow conclusion SUCCESS; unit-test and Compose preview APK build/upload steps all completed successfully.
- [x] Exact-head Android Emulator Smoke Test #920: SUCCESS. Important scope: this workflow builds and launches the current main-branch Capacitor app; it does not prove the Native preview app's production behavior or install-over compatibility.
- [x] Exact-head Browser UI Smoke Test #898: SUCCESS. This validates the existing browser app, not complete Native screen parity.
- [ ] Exact-head production-wrapper Build Android APK #2430 remains IN_PROGRESS at this audit; it is the existing Capacitor/WebView build, not the new Native Compose replacement.
- [ ] Native app still has no salary/attendance/payslip/prayer feature screens, no complete typed Room business model, no production applicationId/signing integration, and no physical-device migration/install-over test.
- [ ] PR #85 remains Draft and unmerged; main branch unchanged. No production release is authorized by these preview checks.


## Authoritative CI and UI correction — 2026-12-25
PR #85 head before this documentation-only correction: b5bff843c1eb503fab2fcf6a5e3e075414e7057b.
- [x] Native Preview Build #51760622163: SUCCESS; Native unit-test task and preview APK build/upload completed.
- [x] Browser UI Smoke Test #51760622136: SUCCESS; validates the existing browser app only.
- [x] Android APK Build #51760622161: SUCCESS; this is the existing Capacitor/WebView wrapper build, not a Native Compose production APK.
- [ ] Android Emulator Smoke Test #51760622134: IN_PROGRESS at audit time; emulator boot/launch had not completed.
- [x] Compose login and registration UI, authenticated account identity, profile edit and password-change forms are present in the Native preview branch.
- [ ] Production Smart Salary dashboard and all business feature screens remain unported.
- [ ] Room schema v5 currently stages legacy raw values, daily attendance and salary-history projections. Typed write repositories/use cases for new native edits and complete business workflows remain.
- [ ] Same-package/same-signer production migration, real-device local-data round-trip, physical install-over test and low-end device performance validation remain NOT TESTED.
- PR #85 remains Draft and unmerged; main remains unchanged. No production-ready Native APK is available.


## 2026-12-26 — exact-head verification and attendance UI slice
- [x] Verified the immediately preceding code head `192c7eebebaedfa053bd87836d4a6f938f99c261`: Native Preview Build #265 PASS; Android APK Build #2442 PASS; Browser UI Smoke Test #909 PASS; Android Emulator Smoke Test #931 PASS. These validate that commit only, not later commits.
- [x] Added Compose daily attendance UI: date, status (present/absent/leave), shift (General/A/B), overtime hours, save, date-filtered read and row delete.
- [x] Wired the UI to account-scoped `DailyAttendanceRepository`, Room `daily_attendance` and a dedicated Android Keystore AES-GCM alias.
- [x] Added the screen to the authenticated account dashboard without changing the production WebView app or Main branch.
- [ ] New attendance UI exact-head CI: pending after commit `78df2102dc2efb2d93efbbc66914b1547b7d2476`.
- [ ] Attendance server sync, attendance CRUD regression tests, calendar/leave/fund/holiday workflows and complete salary persistence remain pending.
- [ ] No physical device data round-trip, same-package upgrade, production signing, or production APK verification has been performed.

- [x] Added `DailyAttendanceRepositoryTest` for account isolation, duplicate-date row retention, row-specific deletion, invalid shift rejection and negative-overtime rejection.
- [ ] Exact-head CI for attendance UI + repository tests at `1f923eeb0da3df18b7e1cbf9c94ce956fd230650`: runs #277/#953/#946/#2479 queued; results pending.
