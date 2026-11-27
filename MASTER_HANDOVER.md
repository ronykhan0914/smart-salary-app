# Smart Salary App — Master Handover
Release: v1.0.222
Date: 2026-11-27
Primary branch: main
Latest source commit: 3c222299fa77acfaa4fbcdbc4aa8b7779285c5b7

## Official release files
- Android APK: https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.222/Smart-Salary.apk
- Full source archive: https://github.com/ronykhan0914/smart-salary-app/releases/download/v1.0.222/Smart-Salary-Source.zip
- APK release page: https://github.com/ronykhan0914/smart-salary-app-download/releases/tag/v1.0.222
- Source release page: https://github.com/ronykhan0914/smart-salary-app/releases/tag/v1.0.222
- Source repository: https://github.com/ronykhan0914/smart-salary-app
- Public APK repository: https://github.com/ronykhan0914/smart-salary-app-download

## Build verification
- GitHub Actions run: https://github.com/ronykhan0914/smart-salary-app/actions/runs/46040969513
- APK release asset: Smart-Salary.apk, 6,351,471 bytes
- APK SHA-256: 55dcdb8b289470768aec442ff29c8aaf7002b8ae17a0b7eaacfacb1b027b0a6a
- APK asset uploaded and published under v1.0.222.
- Source ZIP asset uploaded: Smart-Salary-Source.zip, 683,995 bytes.
- Release build included signed APK verification and passed.
- Android native push status endpoint was checked by the build. Firebase service account was configured.
- Release workflow reported update notification dispatch: 1 successful, 0 failed.

## Hosting
- Backend: https://smart-salary-app.onrender.com
- Frontend service URL (Render): https://smart-salary-frontend-914.onrender.com
- Render backend service ID: srv-dbsb8quk1f9s738q6510
- Render frontend service ID: srv-dbtp1ep42hec73aj4ng0
- Render workspace: tea-dbrm8dp5efls73dbt3jg

## Project handover notes
- Work on the main branch unless the owner explicitly changes this rule.
- Treat the latest successful release as the baseline; do not revive obsolete builds as the baseline.
- Never commit secrets, Firebase service-account JSON, keystores, passwords, access tokens, or database credentials into source control.
- Keep signing credentials and Firebase secrets in the relevant GitHub/Render secret stores. Back up the Android signing keystore securely outside GitHub; loss of the keystore can prevent compatible future updates.
- Before publishing an update: inspect source changes, run the Android workflow, confirm signed APK verification, confirm release assets and checksums, and only then announce the APK.
- A successful CI build is not proof of installation/update compatibility on a physical phone. Test installation and upgrade on a real Android device before claiming that.
- Google Drive backup permissions were not confirmed as granted in the latest known project status.

## Known verification limits / remaining checks
- Physical-device installation and in-place upgrade were not tested by the build environment.
- Quran/Hadith push was configured and the server-side readiness endpoint passed; end-to-end delivery and tap-to-open behavior still require testing on an Android device with notification permission enabled.
- The separate expense-ledger feature in the Finance report was identified as incomplete/unverified. Do not describe it as finished until implemented and tested.
- Startup splash/play-button behavior and full Admin Panel workflows should receive a final device/browser acceptance test.

## Next maintainer checklist
1. Download the source ZIP and keep an independent offline copy.
2. Store the signing keystore and its password in a secure password manager / encrypted backup. Do not put either in this ZIP or GitHub.
3. Verify Render environment variables and database backups before infrastructure changes.
4. Test login, registration, salary calculation, attendance, reports, backup/restore, admin actions, splash screen, and notifications.
5. For each release, keep the APK SHA-256 and source archive together with the release tag.

This handover document contains project links and operational notes only; it intentionally excludes credentials and private secrets.
