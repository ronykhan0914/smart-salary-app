> **ঐতিহাসিক নথি — বর্তমান অবস্থা নয়।** এই ফাইলে থাকা release/version/branch/deploy/test তথ্য পুরোনো snapshot এবং বর্তমান নির্দেশনা হিসেবে ব্যবহারযোগ্য নয়। একমাত্র বর্তমান Source of Truth: [docs/MASTER-HANDOVER-FINAL-BN.md](docs/MASTER-HANDOVER-FINAL-BN.md)। এই নথিটি ইতিহাস ও পুরোনো requirement reference হিসেবে রাখা হয়েছে।

# Smart Salary App — MASTER HANDOVER (Source of Truth)

**Document updated:** 2026-12-04  
**Latest successfully published APK:** Build #566 — `v1.0.566-build566`  
**Current source branch:** `main` only  
**Canonical source repository:** https://github.com/ronykhan0914/smart-salary-app  
**APK distribution repository:** https://github.com/ronykhan0914/smart-salary-app-download

> Important: source fixes committed after build #566 are not yet in a new public APK. The release workflow is configured to accept the established release signing identity used by earlier confirmed releases (#180/#566). The exact certificate on the APK currently installed on the owner's phone has not yet been independently re-read from that device; do not claim a guaranteed in-place update until that check is completed.

---

## 1. Latest verified release and upgrade blocker

| Item | Verified value |
|---|---|
| Latest published release tag | `v1.0.566-build566` |
| GitHub Actions run | [#566 / run 47375514194](https://github.com/ronykhan0914/smart-salary-app/actions/runs/47375514194) |
| Workflow result | completed / success |
| Source branch | `main` |
| Source commit used by build | `45b57cc6b44631de9eb7ea832d97891b27d32295` |
| APK asset | `Smart-Salary.apk` |
| APK size | 6,212,571 bytes |
| APK SHA-256 | `26dc3297c064a1160c4c55a8478a4487945b69ebad5b9fa048526f5a8b921e46` |
| Android versionName | `1.0.566` |
| Android versionCode | `567` |
| Application ID | `com.ronykhan.smart.salary` |
| Build APK signer SHA-256 | `2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b` |

**APK download:**  
https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.566-build566/Smart-Salary.apk

**Release page:**  
https://github.com/ronykhan0914/smart-salary-app-download/releases/tag/v1.0.566-build566

### Critical in-place update compatibility

Historical notes about an alleged “9.18” installed app and the `bc6f...` certificate were not supported by an independently inspected APK from the owner's current phone and conflict with other archived diagnostics. They are not a valid source of truth and must not be used as the app's base version or signing identity.

The established release APK identity is signer SHA-256:

`2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b`

This fingerprint is present on previously confirmed release builds #180 and #566 and is the identity currently pinned by the release workflow. The exact currently installed phone APK still needs a device-side certificate check before promising an in-place update. Never uninstall the user's current app as a workaround.

---

## 1A. Permanent version display fix (source committed; APK pending)

The Android workflow already generates `APP_VERSION=MAJOR.MINOR.GITHUB_RUN_NUMBER`, writes it to the HTML `app-version` meta tag, and uses it for Android `versionName`; `versionCode=GITHUB_RUN_NUMBER+1`.

The previous source referenced `splashVersion` and `appVersionCorner` in JavaScript/CSS but did not contain either HTML element. Therefore the generated version existed in the APK metadata but had no visible element to update. Source commit `6fce965a27e4ceff94fc1b648367795424068bd2` adds both permanent elements and aligns the source fallback with `VERSION`. The build workflow now checks that both elements and the central meta-tag reader exist before bundling.

The visible labels will be populated from the same `APP_VERSION` meta tag on the splash screen and inside the app. Every workflow build therefore receives a new displayed version without requiring a separate manual version edit.

**Current main source commit:**  
https://github.com/ronykhan0914/smart-salary-app/commit/5231850b8d6b85686ccc1880d7aa2a38da22c753

**Current release guard:** workflow verifies the APK signer against the established prior release identity `2d3123...` and exits before publishing if it differs. The physical phone's currently installed APK must still be checked before claiming update compatibility.

---
---

## 2. Owner requirements — do not violate

1. Make all ongoing changes directly in the existing `main` branch. Do not create feature, staging, test, recovery, or alternate branches.
2. Maintain one Smart Salary app identity and codebase. Do not create a replacement app, a second package, or a parallel folder/project.
3. Preserve existing user data and the established app UI unless the owner explicitly requests a change.
4. Keep the currently published APK available while preparing a new release.
5. Never publish an APK until the workflow succeeds and the actual release asset, size and checksum have been verified.
6. Never promise an in-place Android update based only on matching package name. The signing certificate must match and versionCode must increase.
7. Never commit private keys, keystores, passwords, service-account JSON, access tokens, database credentials, or real user salary data.
8. The owner wants completed results and evidence, not statements such as “will do” or “should be fixed”.

---

## 3. Project structure and entry points

The project is a JavaScript/HTML application with a Capacitor Android shell and a Node.js API.

| Path | Purpose |
|---|---|
| `index.html` | Main app UI, salary logic, account/session flows and user guide |
| `admin.html` | Admin interface |
| `daily.html` | Daily Quran/Hadith content and detail view |
| `server.js` | Express backend API |
| `schema.sql` | PostgreSQL schema |
| `api-config.js` | API base URL configuration |
| `sw.js` | PWA service worker and web cache |
| `manifest.webmanifest` | PWA metadata |
| `android-wrapper/` | Capacitor Android wrapper, native bridge and Android build inputs |
| `.github/workflows/build-android-apk.yml` | Android build, signing and release automation |
| `VERSION` | Base version input read by the build workflow |
| `docs/` | Project, owner-control and regression documentation |

### Runtime / hosting

- API base URL configured in source: `https://smart-salary-app.onrender.com`
- Previously used Render frontend URL: `https://smart-salary-frontend-914.onrender.com`
- API health endpoint: `/api/health`
- Native push readiness endpoint: `/api/push/native-status`
- Android package/application ID: `com.ronykhan.smart.salary`
- Android minSdk / targetSdk in the established app specification: 24 / 36. Confirm generated Gradle values in the actual workflow artifact before changing.

Check the owner's Render dashboard before changing service settings, environment variables, databases, or deployment configuration. Do not assume historic service IDs or dashboard settings are still current.

---

## 4. Versioning and release automation

The workflow `.github/workflows/build-android-apk.yml` reads the first two numeric components from `VERSION` and appends the GitHub Actions run number:

- `APP_VERSION = MAJOR.MINOR.GITHUB_RUN_NUMBER`
- Release tag = `vAPP_VERSION-buildGITHUB_RUN_NUMBER`
- Android `versionCode = GITHUB_RUN_NUMBER + 1`

For the verified build #414 this produced versionName `1.0.414`, tag `v1.0.414-build414`, and versionCode `415`.

**Version-source caution:** `VERSION` is the source of the major/minor base; the Android workflow appends the unique GitHub Actions run number to produce the release version. The currently checked-in `VERSION` is `1.0.555`. The workflow does not use the `package.json` patch version for Android APK versioning. Keep app display, manifest, Android metadata and release tag synchronized.

The workflow requires GitHub Actions secrets for release signing:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The signing keystore is essential for future in-place upgrades. Maintain at least two secure, encrypted backups outside the repository and verify that the credentials can open the keystore. Never place the keystore or its passwords in this handover document or source ZIP.

---

## 5. Salary rules and owner-approved business behavior

Preserve these explicitly stated rules when changing the salary engine:

- General shift + 5 hours OT: Tiffin allowance ৳22.
- A Shift + 5 hours OT: no tiffin/night allowance (৳0).
- General shift + 7 hours OT: Night Bill ৳100; no tiffin ৳22.
- A Shift + 7 hours OT: Night/Tiffin allowance ৳0.
- B Shift + 3 / 5 / 5.5 hours OT: Night Bill ৳45 (retain unless the owner changes it).
- Leave/Holiday/Friday full-day pay remains as previously specified.
- Exactly 1 leave: Attendance Bonus ৳500.
- 2 leaves: Attendance Bonus ৳0.

Previous-month salary history:
- Keep the five requested fields: year, month, received total salary, overtime hours, and future-fund deduction.
- Support Auto and Manual modes.
- For a historical month, received salary and future-fund deduction must remain separate values. The fund deduction is not part of cash received.
- Example: received salary ৳22,202 and future-fund deduction ৳565 must display separately.

Other retained UI requirements:
- Pay slip is one column, with compact line spacing.
- ID card field label is “Card Number”, not “Code Number”.
- Preserve the established main app design; admin panel changes must not unexpectedly redesign the main user app.
- Maintain responsive behavior across Android screen sizes.

These are owner requirements and regression cases; they are not a claim that every case has been independently re-tested in build #414.

---

## 6. Current functional changes in build #414

The changes included in the latest source commit/build series include:

- Removed the “এক নজরে Smart Salary” home quick-summary section.
- Added browser-history-aware guide lesson navigation so Android Back can return to the prior guide lesson.
- Updated APK download handling to use the native Android Downloads bridge when available, with a browser fallback.
- Added/updated native Android DownloadManager integration for downloading `Smart-Salary.apk` to Downloads and showing Android download notification.
- Updated the in-app release check to perform an initial check shortly after startup and repeat hourly; the last-check timestamp is updated only after a successful API response.
- Added Luxury Gold styling for the update notice.
- Added splash-screen spacing and responsive CSS overrides for smaller-height screens.

**Device acceptance still required:** visually inspect splash portrait/text spacing; verify the update notice appears and its download action works; press Android Back through multiple guide lessons; verify download notification and Downloads file; check smaller screens and startup button behavior.

---

## 7. Notifications, backup and offline status

### Native Android notifications
- Android client uses Capacitor native push notifications / Firebase Cloud Messaging rather than relying only on browser Web Push.
- Firebase Android client configuration is generated in the workflow for package `com.ronykhan.smart.salary`.
- Render API must have the private Firebase Admin service-account JSON configured in environment variable `FIREBASE_SERVICE_ACCOUNT_JSON`.
- Never commit the service-account private JSON to Git.
- Android 13+ requires notification permission. Android 12 and older use the OS App info → Notifications setting.
- Daily target schedule previously requested: Quran at 09:00 and Hadith at 21:00 Bangladesh time (Asia/Dhaka).
- Test delivery, schedule timing, and tap-to-open deep links on a real device; CI readiness alone is not end-to-end proof.

See `FIREBASE-NATIVE-PUSH-SETUP-BN.md`.

### Backup
- Native Android backup/download bridge writes backup files to Downloads / Smart Salary App through Android MediaStore.
- Confirm a backup file exists and can be restored before uninstalling an older installation or migrating user data.
- Google Drive appDataFolder backup was part of the intended architecture; confirm OAuth/Drive configuration and an actual restore before describing it as operational.

### Offline
The current app must **not** be described as fully offline-first. The existing `OFFLINE-FIRST-ROADMAP-BN.md` documents the remaining architecture work. In particular, safe offline multi-device sync needs operation-based synchronization and conflict resolution; the current full-snapshot sync endpoint can overwrite independent edits. Do not implement a naive offline queue against it.

---

## 8. Security and data protection

- Do not store or publish user passwords, salary records, personal identifiers, FCM service-account private keys, JWT secrets, database URLs/passwords, or OAuth credentials in source.
- Do not print secrets in logs or include them in screenshots, handover files, or ZIP archives.
- Keep database backups before schema changes and test restoration.
- Review admin authorization on the server, not only by hiding frontend buttons.
- Treat source-control history as code history, not as a backup of production user data.
- Never delete local user data as part of a migration until the new copy has been validated.

---

## 9. Release and handover procedure for the next developer

1. Open the canonical source repository and inspect the latest `main` commit. Confirm it is newer than or equal to this handover's baseline.
2. Read this file, `README.md`, `docs/PROJECT_HANDOVER_BN.md`, `docs/OWNER-CONTROL-AND-RELEASE-BN.md`, `docs/REGRESSION-CHECKLIST-BN.md`, and the notification/offline documents.
3. Inspect the existing code before editing. Do not recreate a feature that already exists.
4. Make changes directly on `main`; keep the existing package ID and folder architecture.
5. Run syntax checks and the Android release workflow. Do not bypass signing or artifact verification.
6. Verify the new workflow run is completed/successful and inspect the exact published release asset, versionName, versionCode, package ID, APK size and SHA-256.
7. Test the APK on a physical Android device. For upgrade tests, compare signing certificates and back up app data first.
8. Run the regression checklist: login/register, account/session persistence, salary calculations, attendance/leave/holiday, OT allowances, previous-month salary history, reports/pay slip, admin authorization, backup/restore, update checker, Android Back, notifications and small-screen layout.
9. Update this handover document with the new release tag, source commit, workflow run, APK checksum, actual tests performed, and remaining known issues.
10. Only then announce the release to the owner.

---

## 10. Useful repository links

- Source repository: https://github.com/ronykhan0914/smart-salary-app
- Main branch: https://github.com/ronykhan0914/smart-salary-app/tree/main
- Latest verified source commit: https://github.com/ronykhan0914/smart-salary-app/commit/ee90ae2d8af0d1dbbd05831e60eea6dcd2709e4e
- Latest verified workflow run: https://github.com/ronykhan0914/smart-salary-app/actions/runs/46771730510
- APK distribution repository: https://github.com/ronykhan0914/smart-salary-app-download
- Latest verified APK: https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.414-build414/Smart-Salary.apk

**This file contains operational instructions and public project references only. It intentionally contains no passwords, signing material, tokens, service-account private keys, or user data.**
