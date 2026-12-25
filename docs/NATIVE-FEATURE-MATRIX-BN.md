# Smart Salary — Native Migration Feature Matrix

Baseline: production main commit a8d9bbc4f4391232f55dc1d5b5bde5a7588d51f5. Target: Kotlin + Jetpack Compose. Current migration branch contains a preview scaffold, Room migration-checkpoint foundation, dependency setup, and initial golden-case overtime logic only. No production feature is marked migrated until implementation and regression evidence exist.

| Feature / contract | Native target | Current state |
|---|---|---|
| Startup / splash / version | Compose + Android splash / version provider | NOT PORTED |
| Login / registration / logout | Compose + typed API + secure session store | NOT PORTED |
| Password change / reset | Compose + existing API | NOT PORTED |
| User profile / account isolation | Compose + repositories | NOT PORTED |
| Dashboard SS-HOME-01 | Compose dashboard | NOT PORTED |
| Daily income SS-DAILY-01 | Kotlin domain use case | PARTIAL: daily rates/wage/OT/allowance plus monthly/annual report aggregation, attendance counters, shift summaries and saved-salary report totals ported with focused unit tests; month-end net-pay aggregation, deductions/bonus and complete salary engine not ported |
| Month-end net salary SS-PAY-01 | Kotlin domain use case | PARTIAL: production histAutoTotal() arithmetic ported with tests; calendar-based bonus eligibility and end-to-end saved payroll flow remain NOT PORTED |
| Attendance / leave / Friday / holidays SS-HOLIDAY-01 | Kotlin domain use cases | NOT PORTED |
| Attendance bonus / shift bonus | Kotlin domain use cases | NOT PORTED |
| Overtime / tiffin / night bill | Kotlin domain + golden fixtures | PARTIAL: exact daily allowance rules and daily calculation integration ported; latest commit CI evidence pending |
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