# Smart Salary — পূর্ণ Native Android রূপান্তর: মালিকের অনুমোদিত লক্ষ্য

তারিখ: 2026-12-24

## সিদ্ধান্ত
মালিকের সর্বশেষ নির্দেশ অনুযায়ী Android production app-কে ধাপে ধাপে সম্পূর্ণ Kotlin + Jetpack Compose Native Android application-এ রূপান্তর করতে হবে। Android runtime-এ HTML/CSS/JavaScript WebView আর মূল UI বা business-logic host হবে না। বিদ্যমান ওয়েবসাইট আলাদা web product হিসেবে চলবে; বর্তমান backend/API contract যতদূর সম্ভব অভিন্ন থাকবে।

এটি আগের “Capacitor/WebView production shell অক্ষত রাখুন” সিদ্ধান্তের পরিবর্তে নতুন নির্দেশ। পুরোনো website UI-কে Android-এ WebView হিসেবে রেখে Native বলা যাবে না। একইভাবে Compose-এর placeholder preview-কে সম্পূর্ণ অ্যাপ বলা যাবে না।

## অক্ষুণ্ণ রাখার বিষয়
- Production applicationId: `com.ronykhan.smart.salary`
- App name: `Smart Salary`
- বিদ্যমান release signing identity: SHA-256 `2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b`
- ইনস্টল করা release-এর চেয়ে বেশি versionCode; সর্বশেষ জানা installed version 1.0.2296 / code 2297।
- Node.js/Express + PostgreSQL (Neon) backend ও API contract; পৃথক অনুমোদন ছাড়া backend/schema পরিবর্তন নয়।
- বিদ্যমান account, salary history, attendance, payslip, settings, prayer data ও local records। কোনো uninstall/data clear/destructive migration নয়।
- বর্তমান Smart Salary-এর visual design ও approved Prayer baseline PRAYER-05-GOLD-03। Compose UI-তে একই visual hierarchy, typography, colors, assets, spacing, navigation ও behavior পুনর্নির্মাণ; প্রয়োজনীয় visual comparison ছাড়া design parity দাবি নয়।
- Website-এর নিজস্ব HTML/CSS/JS implementation ও deployment আলাদা product হিসেবে অক্ষত থাকবে।

## Target production architecture
- Kotlin + Jetpack Compose; Android production screens-এ WebView নয়।
- MVVM, UI/domain/data layer separation, Navigation Compose, lifecycle-aware state.
- Existing backend-এর জন্য typed HTTPS API client, repository/use-case layer, session/auth handling।
- Room/SQLite local storage কেবল entity ownership, migration, encryption, sync conflict ও rollback design পর্যালোচনার পর।
- Android platform APIs: notifications, exact alarms, full-screen alarm eligibility, reboot rescheduling, ringtone selection, GPS/background location, compass sensors, file access, share, backup/restore।
- WorkManager কেবল deferrable background work; সময়-নির্ভর নামাজ অ্যালার্মের বিকল্প নয়।
- Offline/online sync idempotent operation IDs, retry/backoff, account isolation ও conflict resolution-সহ।
- Production build-এ বিদ্যমান package ID ও release signer অপরিবর্তিত।

## Feature parity inventory — বাধ্যতামূলক
1. Startup/intro, login, registration, password/account recovery, profile, role/admin access।
2. Home/dashboard, navigation/menu, themes, preferences।
3. Daily attendance, shift, leave, holiday/calendar, overtime, allowances, bonuses, deductions।
4. Salary structure, monthly calculation, history, summaries, payslip-এর সব theme, PDF/print/share।
5. Backup/restore, local data, account isolation, offline edits, sync/retry/conflict handling।
6. Push/local notifications, daily Quran/Hadith, notification preferences।
7. Prayer/Taqwa: calculation settings, timetable, waqt start/end, Ramadan/sehri/iftar, GPS/village selection, mosque mode, compass, নিষিদ্ধ সময়, prayer alarms, ringtone, lock-screen/full-screen behavior।
8. Accessibility, responsive layout, low-end device performance, lifecycle/process death/reboot handling।
9. Website ও Android backend contract-এর compatibility।

প্রতিটি feature-এর জন্য source-of-truth behavior, input/output, API endpoint, data fields, permission, edge cases, golden UI reference এবং automated regression fixture নথিভুক্ত না করে implementation complete ধরা যাবে না।

## Migration gates
A. Source audit: root AGENTS.md ও STRICT_DEVELOPER_POLICY.md; main-এর সব feature/module/API/storage/permissions; open PR #77 ও #85-এর impact; exact production baseline।
B. Native foundation: persistent Gradle project, production namespace/applicationId, Compose navigation/theme, DI, typed API, test harness; এখনও কোনো legacy production release বদল নয়।
C. Data compatibility: old WebView data export/read-only bridge, mapping, checksums/counts, staged import, rollback; no deletion of old data.
D. Module-by-module port: domain logic প্রথমে shared golden fixtures দিয়ে যাচাই; তারপর screen/UI ও interactions port; screenshot comparison।
E. Native capability parity: alarms, notifications, GPS, compass, downloads/share/backup, reboot/lifecycle; supported Android versions ও physical devices-এ পরীক্ষা।
F. Performance/security: cold/warm startup, frame jank, memory, battery, network, secure storage, auth/session, role isolation।
G. Release: signed APK/AAB, exact package/signature/version metadata, CI and regression PASS, install-over test on existing installation, data-preservation audit।

## Release prohibition / acceptance
- কোনো placeholder, mock screen, static preview বা অসম্পূর্ণ feature-কে completed বলা যাবে না।
- Compose preview package ID `com.ronykhan.smart.salary.nativepreview` production app নয়; সেটি সরাসরি install-over release হিসেবে ব্যবহার করা যাবে না।
- Existing production main, backend, database, signing secrets বা release configuration-এ অনুমোদনহীন পরিবর্তন নয়।
- PR/merge/release/deploy আলাদা অনুমোদনের ধাপ। CI pass এবং source parity একা physical install-over/data preservation প্রমাণ করে না।
- Production cutover কেবল সব feature parity, regression, security, physical-device, signing/version এবং install-over/data-preservation gates PASS হলে; owner approval ছাড়া merge/release নয়।

## বর্তমান বাস্তব অবস্থা
এই নির্দেশনা migration branch-এ সংরক্ষিত। এটি নিজে Native conversion নয়। 2026-12-24 audit অনুযায়ী production app এখনো HTML/CSS/JavaScript + Capacitor 8 WebView। আগের Compose PR #85 কেবল isolated preview scaffold; পূর্ণ feature parity নেই।