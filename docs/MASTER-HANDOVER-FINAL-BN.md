# Smart Salary — Master Handover Project (সর্বশেষ যাচাইকৃত snapshot)

**তারিখ:** ৯ ডিসেম্বর ২০২৬  
**প্রকল্প:** Smart Salary  
**মালিক/ডেভেলপার:** আব্দুর রহিম খান (রনি)  
**Canonical source:** https://github.com/ronykhan0914/smart-salary-app  
**Branch:** main  
**সর্বশেষ source commit:** `ca6db5ff97ce83814a3e3023a2c5c22e52c5383e`  
**সর্বশেষ প্রকাশিত Android APK:** `v1.0.796-build796` (Build #796)  
**Package:** `com.ronykhan.smart.salary`

> Source snapshot ও published APK একই জিনিস নয়। সর্বশেষ main commit-এ handover/video documentation update আছে; সর্বশেষ প্রকাশিত APK Build #796। এই snapshot-এ নতুন APK build বা বাস্তব ফোনে install test সম্পন্ন হয়েছে—এমন দাবি করা হচ্ছে না।

## 1. সর্বশেষ release তথ্য
- Release: https://github.com/ronykhan0914/smart-salary-app-download/releases/tag/v1.0.796-build796
- APK: https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.796-build796/Smart-Salary.apk
- APK size: 6,281,628 bytes
- SHA-256: `d5a3389a62f67b098863f4d216dade3127f214110f98d596855aec19951b4e6d`
- Release notes-এ Android update installer flow, dynamic update notice, low-RAM WebView fallback, automatic phone backup এবং encrypted Admin Google Drive backup work, এবং Design 06 Namaz/Prayer Tracker bundle অন্তর্ভুক্ত থাকার কথা উল্লেখ আছে।
- Android versionName/versionCode, signing fingerprint এবং installed-phone compatibility নতুন APK বা owner device-এ আলাদাভাবে যাচাই করতে হবে। Build #796-এর artifact hash-ই এখানে নিশ্চিত release evidence; এটিকে M Horse 16 Pro Max-এ tested বলা হচ্ছে না।

## 2. Versioning — গুরুত্বপূর্ণ পার্থক্য
- Root `VERSION` file: `1.0.672` (base/source version input)।
- Android workflow run number যোগ করে release version তৈরি করে; Build #796-এর release label `1.0.796`।
- তাই root VERSION-কে সরাসরি সর্বশেষ APK version বলা যাবে না। নতুন build হলে workflow-generated versionName, versionCode, package ID, signing certificate ও release tag মিলিয়ে নিতে হবে।
- পুরোনো version label hardcode করা যাবে না।

## 3. Project structure
- `index.html`: মূল app UI, salary logic, login/session, navigation.
- `admin.html`: Admin interface.
- `daily.html`: Quran/Hadith daily content.
- `server.js`: Node.js/Express API.
- `schema.sql` ও সংশ্লিষ্ট migration: PostgreSQL schema.
- `sw.js`, `manifest.webmanifest`: PWA cache/metadata.
- `android-wrapper/`: Capacitor Android shell/native bridge.
- `.github/workflows/`: Android build, browser/emulator smoke tests, scheduled backup ও notifications.
- `docs/`: handover, release, backup, regression ও intro video documentation.

## 4. Feature scope and owner requirements
- Employee account/login, daily attendance, shift, overtime, salary summary, history and profile.
- Salary structure: attendance bonus, shift bonus, festival bonus, PF deduction; preserve approved calculations.
- Leave/holiday calendar and working-day count.
- Payslip preview, existing theme selector/options, office-style content arrangement, profile-based dynamic company name, print/PDF and PNG save. Theme selector must never be removed.
- Quran/Hadith daily content and scheduled notifications.
- Namaz/Prayer Tracker (Design 06) integrated in the app bundle/navigation. Each prayer should support separate Sunnah/Fard/Nafl completion tracking where implemented; the current exact screen and sub-options must be captured from the actual app.
- Automatic local backup, cloud/Drive backup and restore need real end-to-end evidence; workflow/code presence alone is not proof of a successful restore.
- Preserve all existing user accounts, salary entries, history, payslip themes and app identity. No destructive DB changes without verified backup and explicit approval.

## 5. Approved salary regression cases
| Shift | OT | Tiffin | Night |
|---|---:|---:|---:|
| General | 5h | ৳22 | ৳0 |
| General | 7h | ৳0 | ৳100 |
| A Shift | 5h | ৳0 | ৳0 |
| A Shift | 7h | ৳0 | ৳0 |
| B Shift | 3h | ৳0 | ৳45 |
| B Shift | 5h | ৳0 | ৳45 |
| B Shift | 5.5h | ৳0 | ৳45 |

These are regression expectations, not proof that every production account/history record has been recalculated and reconciled.

## 6. Infrastructure and data protection
- Frontend reference: https://smart-salary-frontend-914.onrender.com
- Backend reference: https://smart-salary-app.onrender.com
- Health endpoint: https://smart-salary-app.onrender.com/api/health
- Current Render deploy, DB plan/expiry and backup state must be checked in the owner dashboard; historic references are not live verification.
- Never include `.env`, database URLs/passwords, JWT/VAPID/OAuth secrets, Firebase service-account JSON, signing keystore/password, or real user data in source ZIP/handover.
- GitHub source ZIP is not a database backup. Database export, encrypted storage and a successful restore test are separate requirements.
- Do not advise disabling Play Protect. Investigate the exact warning label, verify signature and artifact provenance, inspect permissions/dependencies, and use official Play distribution/signing where applicable.

## 7. Known testing status / open verification
- Browser UI smoke test and Android emulator smoke test previously showed failures. The emulator failure was boot/device availability timeout (ADB could not see emulator); this is not proof of app crash.
- Browser smoke reported splash transition assertions failing at some viewport sizes and holiday-calendar assertions requiring exact trace review. PageErrors were not reported in the summarized run.
- A new browser UI run for source commit `b346a687` was in progress when this snapshot was checked; no passing result is claimed.
- Real Android install/launch, update over an existing install, salary/payslip regression, notifications, backup/restore and M Horse 16 Pro Max acceptance remain device-side gates.
- Android normally requires user confirmation for sideload APK installation. A web app cannot silently bypass the Android installer prompt.

## 8. Release acceptance checklist
1. Review latest main commit and changed paths.
2. Run HTML/JS syntax and browser regression tests.
3. Verify salary, leave, calendar, payslip themes and Namaz tracker.
4. Build signed APK through canonical workflow.
5. Verify package ID, versionName, versionCode, signer fingerprint, APK signature, size and SHA-256.
6. Install/update on physical Android without uninstalling or clearing app data as a casual workaround.
7. Test M Horse 16 Pro Max separately; record Android version, WebView version, RAM, resolution and logcat.
8. Test local backup and Drive backup with an actual restore round trip.
9. Verify Render deploy and database backup independently.
10. Record exact pass/fail evidence and rollback point.

## 9. Screenshot and intro-video handoff
- Numbered screenshot list is maintained at `docs/SCREENSHOT-CAPTURE-LIST-BN.md`; it contains 12 exact filenames. Item 10 is the dedicated `10_Namaz-Tracker-New.png` capture.
- Scene-by-scene Bengali voice-over, durations and editing specifications are maintained at `docs/SMART-SALARY-INTRO-VIDEO-BN.md`.
- The owner will capture the actual screens and assemble the numbered PNGs into `Smart-Salary-Screenshots-v1.0.796.zip`. Do not create synthetic screenshots or claim the final video is rendered before receiving and reviewing them.

## 10. Intro video production
See `docs/SMART-SALARY-INTRO-VIDEO-BN.md` and `docs/SCREENSHOT-CAPTURE-LIST-BN.md`. The final video must use current real screenshots; the new Namaz Tracker screen is a dedicated capture. The Bangla voice-over script is prepared scene-by-scene. Actual final MP4/WAV/SRT rendering is not claimed until screenshots are supplied and reviewed.

## 11. Safe handover rules
- Continue on the existing `main` branch; do not create a parallel app/package/repository.
- Work in batches of no more than three changes, then review.
- Keep current UI and working features; preview major UI changes.
- Never overwrite/delete user data, credentials, signing identity or production settings without authorization and verified rollback.
- Every completion report lists changed files, commit, workflow result, deployment status, APK evidence and untested items.
