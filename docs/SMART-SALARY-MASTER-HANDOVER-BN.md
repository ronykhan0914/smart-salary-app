> **ঐতিহাসিক নথি — বর্তমান অবস্থা নয়।** এই ফাইলে থাকা release/version/branch/deploy/test তথ্য পুরোনো snapshot এবং বর্তমান নির্দেশনা হিসেবে ব্যবহারযোগ্য নয়। একমাত্র বর্তমান Source of Truth: [docs/MASTER-HANDOVER-FINAL-BN.md](docs/MASTER-HANDOVER-FINAL-BN.md)। এই নথিটি ইতিহাস ও পুরোনো requirement reference হিসেবে রাখা হয়েছে।

# SMART SALARY APP — MASTER PROJECT HANDOVER
Last verified: 2026-11-25 — release v1.0.182
Language: Bengali-first
Status: Living project record; update this file whenever source, release, infrastructure, or requirements change.

## 1. Canonical identity and working rules
- Project: Smart Salary App.
- Canonical source repository: https://github.com/ronykhan0914/smart-salary-app
- Canonical branch: main only. The owner explicitly requires all future source changes on main; do not create feature branches.
- Public APK distribution repository: https://github.com/ronykhan0914/smart-salary-app-download
- Android application ID/package: com.ronykhan.smart.salary
- Display name: Smart Salary
- Frontend language: Bengali; currency: BDT (৳).
- Android shell: Capacitor 8; frontend HTML/CSS/JavaScript; backend Node.js + Express; database PostgreSQL; hosting/build via Render and GitHub Actions.
- The user's currently installed app is the accepted visual and functional baseline. Preserve its design exactly unless the owner explicitly requests a design change: layout, colors, fonts, icons, menus, startup flow, screen order, spacing, animations, and navigation.
- Add functionality narrowly; do not redesign or replace screens wholesale.
- Preserve existing user accounts, salary entries, history, and local/cloud data. Never reset production data or alter schema destructively without explicit approval and verified backup.
- Do not claim a feature, notification, APK, update path, backup, or test succeeded unless there is evidence.
- Never publish a release signed with a different key without confirming the installed app's signing identity and a safe migration plan.
- Keep package ID and release signing key stable; increment Android versionCode monotonically. Do not ask the owner to uninstall the working app as a casual workaround.
- The owner wants durable source changes and downloadable release artifacts, not plans or promises.

## 2. Latest verified release (2026-11-25)
- Latest release version/tag: 1.0.182 / v1.0.182.
- GitHub Actions run: 45600914015 (run number 182); job 139159466032; conclusion success.
- Source commit: f66c7310dbdc6c4ae89d9839f373672efacd6853 on main.
- Build: BUILD SUCCESSFUL in 3m 29s; 329 Gradle tasks executed.
- Inline JavaScript validation passed for all app pages.
- Package: com.ronykhan.smart.salary.
- Version name: 1.0.182. Version code: 183 (workflow rule = run number + 1).
- APK signature verification: v2 passed.
- Signer DN: CN=Smart Salary Release, O=Smart Salary.
- Signer SHA-256: 2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b (same as v1.0.180).
- APK direct download: https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.182/Smart-Salary.apk
- Public APK release page: https://github.com/ronykhan0914/smart-salary-app-download/releases/tag/v1.0.182
- Private source archive: https://github.com/ronykhan0914/smart-salary-app/releases/download/v1.0.182/Smart-Salary-Source.zip
- Private source release page: https://github.com/ronykhan0914/smart-salary-app/releases/tag/v1.0.182
- APK size: 6,330,544 bytes; SHA-256: 364b36bb019df60b9714efd6d4481106d3f11969f807bc9d5eedecadf87f5a98.
- Source ZIP SHA-256: 96c0315cd6ead5ec7e07c53e0da19ef235211d16b1bfe82e637bce0bca7085ea.
- The owner confirmed successful installation and preserved design for v1.0.180. v1.0.182 has been built and published, but owner-device installation and live payslip PDF visual QA have not yet been confirmed.
- This is the current release baseline. Preserve package ID, signing key, and automated versioning for every subsequent update.

## 3. Automatic versioning — canonical rule
- Workflow file: .github/workflows/build-android-apk.yml
- APP_VERSION is generated as 1.0.${GITHUB_RUN_NUMBER}.
- APP_RELEASE_TAG is v${APP_VERSION}.
- Android versionCode is GITHUB_RUN_NUMBER + 1.
- Android versionName is APP_VERSION.
- android-wrapper/build-local-web.mjs accepts APP_VERSION from the environment and otherwise reads VERSION.
- Do not hardcode a release version in the UI or APK build configuration.
- Keep the workflow's concurrency protection and signing configuration.
- For each code release, verify generated versionName, versionCode, package ID, signer fingerprint, APK signature, APK artifact, and release URL.
- User-visible version numbering is confirmed at 1.0.182 for Actions run 182. The workflow sets versionCode to 183. Always verify actual Actions run number rather than guessing.

## 4. Existing in-app update mechanism and remaining notification gap
- Current index.html contains a native APK update checker for Capacitor Android.
- It checks GitHub's latest release metadata, compares the installed app-release-tag meta value, and shows an in-app update notice when a newer APK asset is present.
- The update action opens the APK download URL through Android browser handling; Android package installer confirmation is still required. A website cannot silently install an APK.
- PWA/browser service-worker update notice exists separately for non-native use.
- Build workflow also attempts a server push-dispatch call after publishing. The v1.0.180 response was: {"ok":true,"kind":"update","release":"v1.0.180","sent":0,"failed":0,"expired":0,"total":0}. This means no eligible registered devices received a push in that dispatch.
- Therefore do not claim external Android system push notifications for app updates are operational yet.
- Android native FCM registration is currently initiated from the app's notification-enable flow (Settings/notification controls via enableDailyNotifications); the app requests Android notification permission, registers the Capacitor PushNotifications listener/token, then POSTs it to /api/push/native-subscribe. The user must enable notifications while logged in for the device token to be stored. Web Push browsers register separately through /api/push/subscribe.
- Required next work: confirm the owner's phone completes this registration flow, check /api/push/native-status reports configured=true, verify token persistence in push_subscriptions, Android 13+ permission, notification channel, background delivery, notification tap/deep-link routing, and test with a real registered device. Keep in-app update notice and external OS notification as separate acceptance tests.
- The v1.0.182 release push dispatch also returned {"ok":true,"kind":"update","release":"v1.0.182","sent":0,"failed":0,"expired":0,"total":0}; no registered eligible device received it. A successful dispatch call with total=0 is not proof of external notification delivery.
- v1.0.182 APK is available for in-app update detection and manual download/Android installer confirmation; no device has yet been confirmed as receiving an external update push.

## 5. Ten selectable payslip designs — implemented in v1.0.182
- Source commit b1835ba44262aa7bfa70d70a8230b6b92b6cc15c added ten theme style variants to the existing slip-v2 renderer.
- Follow-up source commit f66c7310dbdc6c4ae89d9839f373672efacd6853 added the missing visible selector to the payslip screen. This selector omission was caught during code review and corrected before the APK build.
- The ten selectable theme keys and labels are: 1) classic — ক্লাসিক; 2) modern — কর্পোরেট ব্লু; 3) minimal — মিনিমাল; 4) dark — ডার্ক গোল্ড; 5) emerald — এমেরাল্ড; 6) purple — রয়্যাল পার্পল; 7) orange — অরেঞ্জ প্রিমিয়াম; 8) navy — নেভি প্রিমিয়াম; 9) rose — রোজ গোল্ড; 10) teal — টিল এলিগ্যান্ট.
- The themes reuse the same payslip data, salary calculations, profile fields, earnings, additions, deductions, and net payable amount. They change presentation only; they do not alter salary records or formulas.
- User selects the design using the “পে স্লিপ ডিজাইন নির্বাচন” dropdown on the payslip screen. The selected theme is stored in localStorage under slip_theme_<account-key> and is restored when that account enters the app.
- The current selected theme defaults to classic for accounts without a saved choice.
- All ten themes are CSS variants of the same slip-v2 renderer, not ten separate calculation engines.
- Print/PDF export continues through the existing Android/browser print flow. Actual device print rendering, page breaks, dark-theme ink handling, and all 10 designs with real salary data still require visual QA on the owner's phone.
- Main app UI outside the payslip selector was not redesigned. The change is confined to the payslip page and its template styles.
- APK v1.0.182 was successfully built, signed with the same release certificate as v1.0.180, and published. Owner should install it and confirm payslip selection/PDF output before marking device QA complete.

## 6. User-confirmed salary rules to preserve and regression-test
- Leave, holiday, and Friday are paid as full-day according to the agreed app rules.
- Exactly one Leave in a month => Attendance Bonus ৳500.
- Two Leaves => Attendance Bonus ৳0.
- General duty: exactly 5 hours overtime => Tiffin Bill ৳22.
- General duty: exactly 7 hours overtime => Night Bill ৳100 and no ৳22 Tiffin Bill.
- A Shift: exactly 5 hours overtime => ৳0 allowance (latest correction in saved handover; confirm if business rule changes).
- B Shift: overtime 3, 5, or 5.5 hours => Night Bill ৳45.
- Preserve other existing formula behavior unless explicitly changed by the owner. Test boundary values and historical records; do not infer rules for unspecified hours.

## 7. Existing features and project architecture
- Android APK is a Capacitor shell with local bundled web assets; online backend features still require connectivity.
- Frontend pages include index.html, admin.html, daily.html, service worker, manifest, and static assets.
- Backend is Node.js + Express; PostgreSQL stores accounts/admins/notification and synchronized data.
- Render backend health endpoint previously reported healthy: https://smart-salary-app.onrender.com/api/health
- Frontend URL previously used: https://smart-salary-frontend-914.onrender.com
- Share URL currently used in app: https://smart-salary-app.onrender.com/d
- Do not call the app fully offline unless offline auth, local database, queued sync, conflict resolution, and offline notification/content behavior are implemented and device-tested.

## 8. Functional requirements and backlog
### Accounts and security
- Login and registration.
- Employee account creation and server/database integration.
- Change username/password inside app; password-change UI under Settings.
- Preserve account data and login/session behavior.

### Main screens and design
- Preserve currently installed design and navigation.
- Preserve startup screen, start/play control, Salam/Bismillah text and required circular portrait; do not reintroduce the unwanted extra opening image or duplicate start button.
- Maintain responsive behavior without clipped text, overlap, broken controls, or navigation regressions.
- Exit dialog requested text: “আপনি কি অ্যাপ থেকে বের হতে চান” with “হ্যাঁ” and “না”.
- Settings area for app configuration, notification permission, and user information.

### Admin panel (user-reported incomplete)
- Admin login should open a separate admin page/route rather than mixing admin content into the employee page.
- Show user list.
- Admin password change.
- Add new admin with proper authorization and audit/security checks.
- Complete necessary admin functions while matching existing app visual language.

### Daily Quran and Hadith
- Quran ayah notification daily at 09:00 Bangladesh time, Arabic plus Bangla meaning.
- Hadith notification daily at 21:00 Bangladesh time.
- Hadith sources restricted to Sahih Bukhari and Sahih Muslim.
- Tapping notification should open the corresponding detail page inside the app.
- Verify Android notification permission, timezone, battery restrictions, scheduling, native delivery, and tap behavior on a real device.
- Do not claim notification delivery based only on a successful workflow.

### Backup
- Google Drive backup was previously requested; owner reported OAuth permission was not granted.
- Verify client ID, OAuth consent, redirect URI, scopes, and real backup/restore before claiming the feature works.
- Provide export/import fallback and verify restored data.

### App update
- Check for a new release on app launch/resume/reconnect and show an in-app update prompt.
- Also send a real Android system notification for new releases after FCM device registration is proven.
- The user wants to download the APK from inside the app and complete installation via Android's installer.

## 9. Release and testing checklist
Before every release:
1. Confirm source changes are on main.
2. Confirm no broad visual redesign; compare key screens against v1.0.180 baseline.
3. Run HTML/inline JavaScript syntax checks and relevant unit tests.
4. Test salary rules and history calculations with representative data.
5. Test login, registration, session restore, profile, monthly input, history edit/save, dashboard, payslip PDF, share, backup/restore, admin, daily content, and notifications.
6. Build APK through the canonical GitHub Actions workflow.
7. Verify package ID, versionName, versionCode, signing certificate fingerprint, APK signature, and checksum.
8. Confirm release asset and private source archive are published.
9. Confirm in-app updater finds the release.
10. Test external push on a registered physical device; record delivery and tap behavior.
11. Deliver APK link, source archive link, commit SHA, changelog, and actual test results. Clearly list anything not tested.

## 10. Permanent source and handover preservation
- This document is the master handover record and must be updated when requirements, source structure, signing configuration, infrastructure, releases, or tests change.
- Every release workflow should archive the exact Git source snapshot as Smart-Salary-Source.zip.
- Keep all documentation, setup instructions, environment variable names (never secret values), schema/migration notes, API routes, test cases, and release records in the private repository.
- Preserve Git commit history and release assets. Do not store private signing passwords, tokens, OAuth secrets, or personal salary data in source or documentation.
- A source archive preserves the repository snapshot, not uncommitted changes, remote service state, private credentials, or a user's device data. Back those up separately and securely.
- This handover summarizes the known project state and requirements; it is not a literal transcript of every past chat message. For exact historical text, preserve the original conversation export separately.

## 11. Known release signing facts and safety
- v1.0.180 signer SHA-256: 2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b.
- Historical diagnostics in saved records report other signer fingerprints for other app files. Those records are not proof of the signer on the currently installed v1.0.180 app.
- The owner has confirmed successful installation of v1.0.180, so use its signing key for subsequent releases.
- Keep keystore and passwords in GitHub Actions Secrets only. Never print or commit them.
