> **ঐতিহাসিক নথি — বর্তমান অবস্থা নয়।** এই ফাইলে থাকা release/version/branch/deploy/test তথ্য পুরোনো snapshot এবং বর্তমান নির্দেশনা হিসেবে ব্যবহারযোগ্য নয়। একমাত্র বর্তমান Source of Truth: [docs/MASTER-HANDOVER-FINAL-BN.md](docs/MASTER-HANDOVER-FINAL-BN.md)। এই নথিটি ইতিহাস ও পুরোনো requirement reference হিসেবে রাখা হয়েছে।

# Smart Salary — Project Handover (৫ ডিসেম্বর ২০২৬)

## Canonical source
- Repository: https://github.com/ronykhan0914/smart-salary-app
- Branch: main
- Latest main commit: 572072ddb116fe088b3e992fcf69e16e5920cc43
- Latest UI/code fix commit: a870d7d74eaaade2b3d468685a6a6f9b81ed2175
- Current source ZIP: https://github.com/ronykhan0914/smart-salary-app/archive/refs/heads/main.zip
- Use latest main, not an older release ZIP.

## Main project files
- index.html — main frontend and app logic
- admin.html — admin interface
- daily.html — Quran/Hadith daily page
- server.js — backend API
- schema.sql — database schema
- sw.js — PWA service worker/cache
- android-wrapper/ — Capacitor/Android wrapper and native plugin setup
- build-frontend.mjs and package.json — frontend build/dependencies
- .github/workflows/ — Android release build, emulator smoke test and notification workflows
- docs/, MASTER_HANDOVER.md and README.md — project documentation

## Latest source changes
Commit a870d7d74eaaade2b3d468685a6a6f9b81ed2175: Fix splash overflow, centered solar scene, and app entry transition.
Includes splash layout/overflow, solar scene centering and entry transition code. The following main commit 572072d only adds a workflow comment to retrigger the build. These changes are committed, but a full real-device regression test is not confirmed.

## Android identity and signing
- Display name: Smart Salary
- Package/application ID: com.ronykhan.smart.salary
- Release signing key remains in GitHub Actions repository secrets; it is not part of the source ZIP.
- Verified release certificate SHA-256: 2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b
- Keep package ID, signing certificate and monotonically increasing versionCode consistent for in-place updates.
- Never commit or share keystore/password, tokens, database credentials or .env files. The separately uploaded old keystore-base64 file is not the release key and must not be used.

## Android build status
- Build #644, run ID 47492324455, commit 331de0575100425d82449cba01b8019c7a890d72: signed APK succeeded, but it predates latest splash/entry fix commit a870d7d.
- Build #644 APK size: 6,268,053 bytes. It is not the latest build.
- Build #644 source ZIP also belongs to that older commit. Use the current main ZIP link above for the latest source.
- Build #646 and #647 failed during runner/job initialization before build steps; no latest APK artifact was created.
- Therefore latest main source exists, but a new signed APK from that source has not been verified as built. Do not distribute Build #644 as the latest APK.

## Build requirements
1. Download latest main ZIP or clone the repository.
2. Workflow: .github/workflows/build-android-apk.yml
3. Build environment requires Node 22, Java 21, Android SDK and Android build tools.
4. Signing secrets are already configured in GitHub Actions; do not extract or send secret values in chat.
5. Verify signer fingerprint, package ID, versionCode, artifact and install/update test before declaring a release complete.

## Deployment and data
- Frontend: https://smart-salary-frontend-914.onrender.com
- Backend: https://smart-salary-app.onrender.com
- Health endpoint: https://smart-salary-app.onrender.com/api/health
- Recheck current Render deploy/database status in the owner Dashboard; no new deploy or DB restore test was performed for this handover.
- Source ZIP is not a backup of salary/attendance records. Back up and test restore of production database separately.

## Safety and continuation rules
- Preserve user salary, attendance and account data.
- Back up before database migrations; no destructive DROP/TRUNCATE/reset.
- Never commit .env, API keys, JWT secrets, database URLs/passwords, OAuth secrets, VAPID private keys, keystores or passwords.
- Preserve existing payslip theme selector/options, salary logic, app identity and working features unless explicitly requested.
- Preview major UI changes; work in batches of no more than three tasks, then review.
- Treat source commit, successful build, Render deployment LIVE and real-device testing as separate statuses.

## Checklist
- [ ] Download current main ZIP
- [ ] Confirm main commit 572072d...
- [ ] Set up Node/Java/Android SDK build environment
- [ ] Resolve and verify runner availability
- [ ] Build latest signed APK
- [ ] Verify signer fingerprint and versionCode
- [ ] Test install/update, splash, login, salary, payslip and offline behavior on Android
- [ ] Independently verify Render services and database backup/restore

Summary: the latest source code is preserved in GitHub main. A successful signed APK built from this latest source is not yet available.