# Smart Salary — একক Master Handover ও Source of Truth

**সর্বশেষ যাচাই:** ১৯ ডিসেম্বর ২০২৬ (বাংলাদেশ সময়)  
**Canonical repository:** https://github.com/ronykhan0914/smart-salary-app  
**Production branch:** `main`  
**সর্বশেষ চূড়ান্ত build/source commit:** সর্বশেষ Main-ভিত্তিক প্রকাশিত Release-এর source commit; নির্দিষ্ট SHA ওই Release-এর source tag-এ যাচাইযোগ্য।  
**Android app:** Smart Salary  
**Application ID:** `com.ronykhan.smart.salary`  
**Capacitor appName:** `Smart Salary`; **webDir:** `web`

> এই নথিই বর্তমান প্রকল্প-অবস্থা, versioning, source/release পার্থক্য, পরীক্ষা ও সীমাবদ্ধতার একমাত্র authoritative handover। অন্য handover ফাইলগুলো ঐতিহাসিক রেকর্ড; সেগুলোর পুরোনো version/build/status বর্তমান বলে ব্যবহার করা যাবে না।

## 1. Source, merge ও release — আলাদা বিষয়

| বিষয় | বর্তমান যাচাইকৃত তথ্য |
|---|---|
| Canonical source | `ronykhan0914/smart-salary-app` |
| Production branch | `main` |
| Main source baseline | সর্বশেষ প্রকাশিত Main-ভিত্তিক release tag-এর source commit |
| সর্বশেষ feature integration commit | `7ed38ebaf3c076fea27d8c20c955433338dca6e2` — Prayer reliability/Ramadan integration |
| সর্বশেষ নিশ্চিত public release | [Latest release](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest) |
| APK distribution repo | https://github.com/ronykhan0914/smart-salary-app-download |
| APK download | https://github.com/ronykhan0914/smart-salary-app-download/releases/latest/download/Smart-Salary.apk |
| Source archive | সর্বশেষ Main-ভিত্তিক release page-এর source ZIP asset |
| Source ZIP SHA-256 | সর্বশেষ release asset থেকে পুনরায় গণনা করতে হবে; পুরোনো checksum পুনর্ব্যবহার নয় |

এই handover-এর release তথ্য স্থির build number দিয়ে লেখা হয় না। একমাত্র বর্তমান release হলো [APK repository-এর Latest release](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest)। Main-এ merge হওয়া commit থেকে successful release workflow না চলা পর্যন্ত নতুন build-কে final বলা যাবে না। ওই release-এর tag, source commit, versionName, versionCode, APK SHA-256 ও source ZIP checksum একই release record থেকে যাচাই করতে হবে।

## 2. Versioning — এক নিয়ম, পৃথক অর্থ

| স্থান | বর্তমান মান | অর্থ |
|---|---:|---|
| Root `VERSION` | `1.0.672` | Canonical base version; major/minor অংশ Android release version তৈরিতে ব্যবহৃত |
| Root `package.json` | `1.0.672` | Backend package metadata; Android APK version নয় |
| `android-wrapper/package.json` | `1.0.672` | Android wrapper package metadata; APK version নয় |
| সর্বশেষ প্রকাশিত release label | [Latest APK release](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest)-এর versionName |
| Release tag | [Latest APK release](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest)-এর tag |

Canonical Android versioning rule: workflow `VERSION` থেকে major/minor নেয় এবং `GITHUB_RUN_NUMBER`-কে patch হিসেবে যোগ করে: `APP_VERSION=MAJOR.MINOR.GITHUB_RUN_NUMBER`; tag হয় `vAPP_VERSION-buildGITHUB_RUN_NUMBER`; Android `versionCode=GITHUB_RUN_NUMBER+1`। সর্বশেষ versionName ও versionCode কেবল Latest APK release-এর APK metadata থেকে পড়তে হবে; এই নথিতে কোনো পুরোনো build number-কে বর্তমান বলা হয় না।

কোনো জায়গায় পুরোনো package version `1.0.324` বা `1.0.326`-কে app release version বলা যাবে না। npm package metadata base version-এর সঙ্গে মিলিয়ে রাখা হয়েছে; APK-এর চূড়ান্ত version workflow নির্ধারণ করে। `VERSION`-এর patch অংশ workflow-generated APK patch number নয়।

## 3. বর্তমান app identity ও architecture

- একটিই production Android app: **Smart Salary**, package `com.ronykhan.smart.salary`।
- Android shell: Capacitor; configuration: `android-wrapper/capacitor.config.json`; local asset directory: `android-wrapper/web`।
- Main frontend: root `index.html`; backend: `server.js`; API configuration: `api-config.js`; PWA service worker: `sw.js`; Android local asset builder: `android-wrapper/build-local-web.mjs`।
- Android APK-তে web assets স্থানীয়ভাবে bundle হয়। তবে local shell থাকা মানেই offline login, offline database, safe multi-device sync বা সব notification offline-এ কাজ করে—এমন নয়।
- Taqwa/Prayer Calculation বর্তমান Smart Salary app-এর সমন্বিত module; আলাদা Android package বা production app নয়।
- PR #58 (two-app separation plan) এখনো open এবং documentation-only proposal। এটি main-এ merge হয়নি; তাই বর্তমান production identity একক Smart Salary app-ই। নতুন app/package/repository বাস্তবায়িত হয়েছে—এমন দাবি নয়।

## 4. Main-এ অন্তর্ভুক্ত Prayer/Taqwa পরিবর্তন

Prayer feature integration commit `7ed38ebaf3c076fea27d8c20c955433338dca6e2`-এ source/workflow assertions অনুযায়ী অন্তর্ভুক্ত বিষয়:
- Ramadan timetable/countdown ও Sehri/Iftar live updater wiring
- GPS mosque proximity detection, coordinate autofill ও nearby mosque selection
- Selectable mosque/background patterns
- Full-screen prayer alarm UI এবং swipe-dismiss interaction
- Native alarm scheduling/Default Clock bridge wiring
- Account terms/privacy acceptance
- Weather animation loop অপসারণের সংশ্লিষ্ট source assertion
- Prayer module-এর regression assertions এবং Android build/emulator workflow

Source presence বা emulator/browser smoke pass-কে real-device GPS, geofence, alarm delivery বা সব Ramadan schedule-এর বাস্তব সফলতা বলা যাবে না। GPS accuracy, mosque entry/exit, background location, exact alarm permission, Do Not Disturb/battery behavior এবং notification delivery-এর জন্য physical Android device test প্রয়োজন।

## 5. মূল design ও scope protection

- Approved Prayer design baseline: `PRAYER-05-GOLD-03`; পূর্ববর্তী `PRAYER-05-GOLD-01` marker/compatibility reference source-এ থাকতে পারে।
- Smart Salary-এর মূল Homepage, Salary Calculation, Payslip, existing payslip theme selector, unrelated database, Authentication, Notifications এবং অন্য Menu-এর approved design/behavior অক্ষত রাখতে হবে; কেবল স্পষ্ট অনুমোদিত scope-এ পরিবর্তন।
- Weather animation পুরো app থেকে অপসারণের অনুরোধটি Prayer integration commit-এর feature scope-এ রয়েছে; নতুন animation বা weather component পুনরায় যোগ করা যাবে না।
- User data, salary history, database schema/records, signing identity, package ID এবং production configuration রক্ষা করতে হবে।
- কোনো destructive DB operation, reset, data deletion বা signing-key replacement নয়।

## 6. Prayer 19 acceptance register

নিচের তালিকা requirement register; সবগুলো সম্পন্ন বা physical-device verified—এমন ঘোষণা নয়।

1. GPS permission grant/deny এবং Android Settings recovery
2. Background geofence এবং real mosque entry/exit
3. Islamic Foundation-এর official prayer schedule comparison
4. NOAA sunrise/sunset comparison
5. Bangladesh moon-sighting/Hijri override
6. District/union/village dataset coverage ও Bangla locality verification
7. Foreign timezone handling
8. Offline prayer timing cache; stale cache-কে live না বলা
9. Android Back navigation
10. Ramadan live countdown
11. Next-waqt countdown ও automatic advance
12. Five-waqt start/end timetable accuracy
13. Weekly/monthly/Qaza goals ও carry-forward
14. Ramadan preparation targets/history
15. Sunrise/sunset live timers
16. Islamic important dates
17. Source-attributed daily Quran/Hadith message
18. Native alarm/notification scheduling and delivery
19. Real-device GPS, geofence, alarm and notification acceptance

BBS village count বা candidate JSON row count Bangla village-name correctness-এর প্রমাণ নয়। Official GIS/BBS name validation ছাড়া locality names-কে verified বলা যাবে না। Islamic Foundation-এর Ramadan-only district schedule পূর্ণ বছরের পাঁচ ওয়াক্তের authoritative dataset নয়।

## 7. Automated verification snapshot

পূর্ববর্তী main commit-এর historical GitHub Actions run summary (বর্তমান release gate নয়):
- Android Emulator Smoke Test — run #455 — success
- Smart Salary Browser UI Smoke Test — run #425 — success
- Daily Quran and Hadith notifications — run #995 — success

এই তিনটি ফলাফল সংশ্লিষ্ট workflow-র সফলতা; এগুলো signed APK release build, physical phone acceptance, production DB backup/restore বা Render deploy verification নয়। Combined commit status endpoint কোনো পৃথক status entries ফেরত দেয়নি।

## 8. Offline, backup ও infrastructure — সঠিক অবস্থা

- Android local web shell/assets bundle হয়; সম্পূর্ণ offline-first data architecture প্রমাণিত নয়।
- Offline authentication, encrypted local database, operation-based sync queue, multi-device conflict resolution এবং airplane-mode end-to-end tests এখনো পূর্ণাঙ্গভাবে verified নয়।
- Backend-এর `PUT /api/sync` full snapshot replace behavior concurrent device edit-এর জন্য conflict-safe নয়; এটিকে naive offline queue হিসেবে ব্যবহার করা যাবে না।
- Google Drive backup/restore-এর পূর্ববর্তী `POST /api/backup/drive/run` HTTP 500 failure unresolved হিসেবে নথিভুক্ত; successful round-trip restore evidence ছাড়া Drive backup operational বলা যাবে না।
- GitHub source ZIP হলো source snapshot; এটি production database backup, Render state, signing key, user device data বা uncommitted files নয়।
- Render service health, selected DB provider/plan, deploy SHA, environment variables ও backup restore এই audit-এ live dashboard থেকে যাচাই হয়নি। পুরোনো service ID/URL-কে বর্তমান বলে ধরে নেওয়া যাবে না।

## 9. Repository governance

- Root `AGENTS.md` এবং `STRICT_DEVELOPER_POLICY.md` বাধ্যতামূলক; code/doc changes-এর আগে দুটোই পড়তে হবে।
- Default workflow: feature/fix branch → reviewable PR → required checks → explicit merge authorization।
- README-তে থাকা “সরাসরি main-এ commit” নির্দেশটি policy-র সঙ্গে বিরোধী ছিল; README-কে PR-only policy-র সঙ্গে সামঞ্জস্য করা হয়েছে।
- কোনো branch delete, force-push, history rewrite বা open PR close করা হয়নি।
- Open PR #58 two-app plan এবং অন্য unmerged PR-গুলো main-এ অন্তর্ভুক্ত বলে গণ্য নয়। PR open থাকা মানেই feature main-এ আছে—এমন নয়।
- PR #60-এর documentation ও release-source reconciliation পরিবর্তনগুলো সফলভাবে `main`-এ merge হয়েছে। এই handover-সহ সব বর্তমান project file-এর authoritative copy হলো `main` branch; পুরোনো feature branch বা PR snapshot নয়।

## 10. Release gate — প্রতিটি release-এ প্রমাণ লাগবে

- Main source commit ও release source commit-এর সম্পর্ক
- HTML/JavaScript syntax এবং browser regression
- Android release build সফলতা
- APK package ID, versionName, versionCode, APK signature ও signer fingerprint
- APK file SHA-256, size এবং exact release URL
- Existing installed app-এর signer compatibility ও in-place update test; uninstall/data clear workaround নয়
- Salary/attendance/OT/history/payslip regression
- Prayer GPS/compass/geofence/alarm/notification physical-device test
- Database backup ও actual restore test
- Render deploy SHA/health এবং rollback point
- যেসব পরীক্ষা চালানো হয়নি, সেগুলো স্পষ্টভাবে unverified হিসেবে লেখা

## 11. Canonical download links

- [Main source repository](https://github.com/ronykhan0914/smart-salary-app)
- [Main branch](https://github.com/ronykhan0914/smart-salary-app/tree/main)
- [Latest APK release — authoritative](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest)
- [APK direct download — always latest](https://github.com/ronykhan0914/smart-salary-app-download/releases/latest/download/Smart-Salary.apk)
- [Source archive releases](https://github.com/ronykhan0914/smart-salary-app/releases/latest)

**সতর্কতা:** কোনো secret, keystore, password, API token, database credential, OAuth secret, Firebase service-account private key বা বাস্তব salary/user data handover ZIP বা Git repository-তে রাখা যাবে না।
