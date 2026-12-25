# Smart Salary — Native Migration Feature Matrix

Baseline: production main commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5. Target: Kotlin + Jetpack Compose. Current migration branch contains a preview scaffold, Room migration-checkpoint foundation, dependency setup, and initial golden-case overtime logic only. No production feature is marked migrated until implementation and regression evidence exist.

| Feature / contract | Native target | Current state |
|---|---|---|
| Startup / splash / version | Compose + Android splash / version provider | NOT PORTED |
| Login / registration / logout | Compose + typed API + secure session store | NOT PORTED |
| Password change / reset | Compose + existing API | NOT PORTED |
| User profile / account isolation | Compose + repositories | NOT PORTED |
| Dashboard SS-HOME-01 | Compose dashboard | NOT PORTED |
| Daily income SS-DAILY-01 | Kotlin domain use case | PARTIAL: production daily rates/wage/OT/allowance, monthly bonus eligibility/calendar rules, monthly/annual report aggregation and saved-salary report totals ported with focused tests; full entry workflow and JS-vs-Kotlin fixture parity still pending |
| Month-end net salary SS-PAY-01 | Kotlin domain use case | PARTIAL: production histAutoTotal() arithmetic and monthlyAutoBonuses()/monthWorkCalendar() rules now ported and connected in calculateForMonth(); persisted month finalization/history editing and full JS-vs-Kotlin fixture parity remain NOT PORTED |
| Attendance / leave / Friday / holidays SS-HOLIDAY-01 | Kotlin domain use cases | PARTIAL: monthWorkCalendar() working-day, Friday-OT and holiday eligibility rules ported; daily attendance CRUD, leave workflow and holiday management UI NOT PORTED |
| Attendance bonus / shift bonus | Kotlin domain use cases | PARTIAL: monthlyAutoBonuses() attendance/shift/festival eligibility and penalties ported with tests; end-to-end salary-history persistence not ported |
| Overtime / tiffin / night bill | Kotlin domain + golden fixtures | PARTIAL: exact production daily allowance rules, daily integration and monthly payroll OT arithmetic ported; latest CI evidence pending |
| Salary history / edits / recalculation | Room + existing API sync | NOT PORTED |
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
| Backend / Neon PostgreSQL | Retrofit client, existing API contract | NOT PORTED |
| Legacy WebView local data transfer | audited export + Room import + checksum | NOT PORTED |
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

Source of truth: production `index.html` `dailyAllowances()` on `main` at baseline commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5. Kotlin port is committed on the migration branch; latest CI run 51631720535 was queued at the time of this update.

## Completion rule
A row changes to PARTIAL or COMPLETE only with source implementation, automated tests, and where relevant screenshot/device evidence. Native preview build success alone does not establish feature parity.

## Latest verified implementation slice (2026-12-25)
- Added `MonthlyBonusCalculator.kt`, porting production `monthWorkCalendar()` and `monthlyAutoBonuses()` working-day, Friday overtime, holiday, attendance bonus, shift penalty and festival-month rules.
- Connected the monthly bonus result to `MonthlyPayrollCalculator.calculateForMonth()` so bonus eligibility feeds the existing net-pay calculation.
- Added regression tests for incomplete months, attendance qualification, absence penalty, Friday overtime, Bengali festival month parsing and integrated net payroll.
- Added a guard so unknown shift labels do not accidentally receive General-shift allowances.
- These source changes are implemented; Native Android Preview Build run #68 is queued. They are NOT marked PASS until the exact-head CI completes.

- Added `MonthEndPayrollFinalizer.kt`, a pure Kotlin port of production month-end completion checks, protection of manual saved history, OT/daily-bill totals, deductions and net-pay finalization; focused tests cover month boundary, incomplete months, manual-record protection and computed totals. Repository upsert remains pending.
- CI note: Native Preview Build run #68 was queued for the earlier implementation commit; later formula corrections and finalizer commits have no exact-head CI result yet. No test PASS is claimed.
