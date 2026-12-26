# Smart Salary — Native Migration Feature Matrix

Baseline: production main commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5. Target: Kotlin + Jetpack Compose. Migration branch now contains partial salary-domain ports, encrypted WebView snapshot staging, typed attendance/salary-history Room projections, Retrofit auth/sync client and a durable offline outbox. The complete application UI and most production modules remain unported. No feature is marked COMPLETE without exact-head CI and required device evidence.

| Feature / contract | Native target | Current state |
|---|---|---|
| Startup / splash / version | Compose + Android splash / version provider | NOT PORTED |
| Login / registration / logout | Compose + typed API + secure session store | PARTIAL: Compose login/registration/logout UI is wired to AuthRepository; encrypted session restore, expired-token cleanup and temporary-network-failure retention implemented; offline PBKDF2 credential integration NOT PORTED |
| Password change / reset | Compose + existing API | PARTIAL: password-change UI and repository call implemented with confirmation/length validation; forgot-password/reset flow NOT PORTED |
| User profile / account isolation | Compose + repositories | PARTIAL: server-backed account identity and employee metadata displayed; profile edit UI calls existing PATCH endpoint; full account-scoped business repositories and authorization tests remain |
| Dashboard SS-HOME-01 | Compose dashboard | NOT PORTED: current account-management screen is not the production salary dashboard and has no salary/attendance/payslip modules |
| Daily income SS-DAILY-01 | Kotlin domain use case | PARTIAL: production daily rates/wage/OT/allowance, monthly bonus eligibility/calendar rules, monthly/annual report aggregation and saved-salary report totals ported with focused tests; full entry workflow and JS-vs-Kotlin fixture parity still pending |
| Month-end net salary SS-PAY-01 | Kotlin domain use case | PARTIAL: production histAutoTotal() arithmetic and monthlyAutoBonuses()/monthWorkCalendar() rules now ported and connected in calculateForMonth(); persisted month finalization/history editing and full JS-vs-Kotlin fixture parity remain NOT PORTED |
| Attendance / leave / Friday / holidays SS-HOLIDAY-01 | Kotlin domain use cases + Room + Compose | PARTIAL: calendar/Friday/holiday rules, encrypted legacy projection, account-scoped encrypted Room repository, and Compose date/status/shift/OT save/read/delete UI connected; server sync, leave/fund/holiday workflows and regression tests remain pending |
| Attendance bonus / shift bonus | Kotlin domain use cases | PARTIAL: monthlyAutoBonuses() attendance/shift/festival eligibility and penalties ported with tests; end-to-end salary-history persistence not ported |
| Overtime / tiffin / night bill | Kotlin domain + golden fixtures | PARTIAL: exact production daily allowance rules, daily integration and monthly payroll OT arithmetic ported; latest CI evidence pending |
| Salary history / edits / recalculation | Room + existing API sync | PARTIAL: encrypted typed projection of rec_ saved records plus accts.hist/detail variants implemented; edit/recalculation UI and full calcR() parity NOT PORTED |
| Payslip and 10 themes | Compose + PDF generation | NOT PORTED |
| Admin panel / authorization | Compose + existing API roles | NOT PORTED |
| Settings / theme preferences | Compose + DataStore | NOT PORTED |
| Backup / restore | SAF + encrypted export/import | NOT PORTED |
| Prayer timetable / calculation settings | Compose + verified calculation provider | NOT PORTED |
| Ramadan / Sehri / Iftar / countdown | Compose + offline data repository | NOT PORTED |
| Mosque GPS / location selection | Fused Location + Geocoder | NOT PORTED |
| Qibla compass | Android sensors | NOT PORTED |
| Five prayer alarms / lock screen | AlarmManager + notifications + native activity | NOT PORTED |
| Quran / Hadith notifications | WorkManager/FCM + notification channels | NOT PORTED |
| Backend / Neon PostgreSQL | Retrofit client, existing API contract | PARTIAL: Retrofit auth/profile/sync/restore DTOs, encrypted JWT store and encrypted Room operation outbox with WorkManager retries implemented; exact-head CI and server integration tests pending |
| Legacy WebView local data transfer | audited export + encrypted Room staging + checksum | PARTIAL: localStorage inventory, encrypted Capacitor export, Native file reader, Room v1→v5 migrations, startup runner and typed attendance/salary-history projections implemented; CI and same-package physical round-trip NOT TESTED |
| In-place signed upgrade | same app ID and signer; greater versionCode | NOT TESTED |
| Low-end device performance | Macrobenchmark / physical device | NOT TESTED |

## Exact salary golden cases carried into Kotlin tests
- General shift, 5h OT: Tiffin ৳22, Night ৳0.
- General shift, 7h OT: Tiffin ৳0, Night ৳100.
- A Shift, 5h and 7h OT: both allowances ৳0.
- B Shift, any OT from 1 hour: Night ৳45, Tiffin ৳0.
- General shift, all other hours: no allowance.
- A Shift, all OT hours: no allowance.
- B Shift below 1 hour: no allowance.
- Negative or non-finite OT hours are normalized to zero before applying the rules.

Source of truth: production `index.html` `dailyAllowances()` on `main` at baseline commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5. Kotlin port is committed on the migration branch; exact-head CI is tracked below.

## Completion rule
A row changes to PARTIAL or COMPLETE only with source implementation, automated tests, and where relevant screenshot/device evidence. Native preview build success alone does not establish feature parity.

## Latest verified implementation slice (2026-12-25)
- Added `MonthlyBonusCalculator.kt`, porting production `monthWorkCalendar()` and `monthlyAutoBonuses()` working-day, Friday overtime, holiday, attendance bonus, shift penalty and festival-month rules.
- Connected the monthly bonus result to `MonthlyPayrollCalculator.calculateForMonth()` so bonus eligibility feeds the existing net-pay calculation.
- Added regression tests for incomplete months, attendance qualification, absence penalty, Friday overtime, Bengali festival month parsing and integrated net payroll.
- Added a guard so unknown shift labels do not accidentally receive General-shift allowances.
- These source changes are implemented; the earlier salary-domain regression gate passed 32 unit tests, but this historical result does not validate later migration/API commits.

- Added `MonthEndPayrollFinalizer.kt`, a pure Kotlin port of production month-end completion checks, protection of manual saved history, OT/daily-bill totals, deductions and net-pay finalization; focused tests cover month boundary, incomplete months, manual-record protection and computed totals. Repository upsert remains pending.
- CI note: later formula corrections, Room projections and API/outbox additions require the current exact-head CI run; no PASS is claimed for those later changes.


## 2026-12-25 implementation status correction
- Room schema is now version 5: encrypted raw legacy snapshot staging, encrypted sync outbox, typed daily attendance and typed salary history.
- Existing API user routes are documented; Retrofit client and secure token/session layer are implemented on the migration branch.
- Native offline sync outbox is encrypted at rest and scheduled through WorkManager; server replay/conflict integration remains untested.
- Legacy WebView export is a staged bridge on this PR branch only. The preview package ID remains isolated and cannot read the production app's private files; same-package signed physical migration remains untested.
- Latest PR head: 71f3c70a872ce2f2350be14a3b40015ed3b8c141. Native Preview Build #211, Browser UI #877, Emulator #899 and APK #2409 are queued/pending. Do not mark current head PASS until those runs finish.
- Remaining major areas: profile/salary settings typed projection; leave/fund/calendar/prayer/ID-card/photo projection; complete payroll/calcR parity; all Compose screens; prayer GPS/compass/alarms; payslip/PDF/themes; admin; backup/restore; physical install-over/data-retention/performance tests.


## Exact-head verification update — 2026-12-25 (PR #85 head b5bff843c1eb503fab2fcf6a5e3e075414e7057b)
- [x] Native Preview Build workflow #51760622163: SUCCESS. Its Native JUnit task and Compose preview APK build/upload all completed successfully.
- [x] Browser UI Smoke Test #51760622136: SUCCESS. Scope is the existing browser application only.
- [x] Existing Android APK Build #51760622161: SUCCESS. This builds the existing Capacitor/WebView production wrapper; it is not the Native Compose replacement and does not establish Native production readiness.
- [ ] Android Emulator Smoke Test #51760622134: IN_PROGRESS at 2026-12-25 15:13 Bangladesh time. Current job is building the existing main-source app before emulator boot; no emulator result yet.
- [x] Compose login/registration and authenticated account-management UI are now present in the migration branch, including profile edit and password-change forms. This is still an account-entry/management slice, not the Smart Salary dashboard.
- [ ] Full salary/attendance/payslip screens, complete Room business repositories, prayer/GPS/compass/alarms, admin, backup, full UI parity, same-package signer migration and physical install-over test remain incomplete.
- [ ] PR #85 remains Draft and unmerged; main is unchanged. No production APK or production release has been generated by the Native preview workflow.


## Daily attendance persistence slice — 2026-12-25
- Added account/date/row-ordinal Room queries for reading a day, allocating the next row ordinal, upserting and deleting one attendance row. Duplicate rows for the same date remain supported.
- Added `DailyAttendanceRepository` with account scoping, ISO-date and numeric validation, AES-GCM encryption of raw attendance JSON, SHA-256 read-back integrity checks and explicit delete by account/date/row ordinal.
- This is a persistence layer only. It is not yet connected to the Compose attendance UI or the server outbox, and no physical-device or exact-head CI result is claimed.


## 2026-12-26 — daily attendance UI
- Added `AttendanceScreen.kt` and connected it to the authenticated account screen and encrypted Room repository.
- UI supports date, attendance status, shift, overtime hours, save, date-filtered read and row deletion.
- Data is account-scoped and encrypted at rest using a dedicated Android Keystore alias.
- This is currently local-only. No API/outbox sync is wired for new attendance edits; do not claim cloud synchronization or complete attendance feature parity.
- Prior exact-head CI at commit `192c7eebebaedfa053bd87836d4a6f938f99c261` passed Native Preview Build #265, APK Build #2442, Browser UI #909 and Android Emulator #931. New UI commits require fresh exact-head CI.
