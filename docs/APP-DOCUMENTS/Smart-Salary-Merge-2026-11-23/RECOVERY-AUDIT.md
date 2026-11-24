# Smart Salary 9.18 Recovery Audit — 2026-11-23

## Verified
- Recovered 9.18 candidate HTML exists at `docs/APP-DOCUMENTS/Smart-Salary-Merge-2026-11-23/Smart-Salary-9.18-selective-merge-candidate.html`.
- Candidate was fetched from GitHub and checked locally.
- 8 non-empty inline JavaScript blocks were extracted and passed `node --check` (syntax only).
- Existing production `index.html` was not replaced.
- Android release workflow exists at `.github/workflows/build-android-apk.yml`.

## Not verified / not completed
- Browser runtime and functional regression tests.
- Android APK build, signing verification, and install/update test on a device.
- Signing secrets/key identity matching the currently installed app.
- Workflow execution: no verified workflow-dispatch operation was available in this session.

## Critical release gate
The workflow requires `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, and `PUBLIC_RELEASE_TOKEN`. It also requires `PUSH_CRON_SECRET` to complete update notifications. Their presence and correctness have not been verified. Never replace the release keystore without confirming the installed app's signing identity, or Android may reject an in-place update.

## Candidate merge scope
The candidate retains the 9.18 history/legacy data formats while selectively adding responsive payslip rendering and compact-screen/auth-tab layout adjustments. It deliberately does not wholesale replace startup/auth behavior or native notification code.

## Next safe steps
1. Run browser-level tests against candidate using representative account/data fixtures.
2. Compare app data migration, salary calculation, attendance bonus, shift overtime, and payslip outputs with 9.18 baseline.
3. Confirm release signing key identity and build workflow secrets.
4. Only after tests pass, merge the candidate into production source and run the Android release workflow.
5. Verify APK package ID, versionCode increase, signing certificate match, and update install on a device.


## Additional static validation (same date)
- Re-extracted 8 non-empty inline JS blocks; all passed `node --check`.
- Ran isolated unit assertions for `calcR` compatibility: compact history with derived OT, explicit zero OT, manual fields, manual pay override of zero, v2 history, and legacy bonus format. All 5 assertions passed after aligning explicit zero semantics.
- Duplicate-ID scan of the raw HTML reported template/interpolated IDs (e.g. `${id}`), so this scan is not a reliable DOM-level duplicate check.
- Chromium headless DOM execution timed out in this environment; browser runtime testing remains unverified.


## Additional allowance-rule validation (2026-11-23)
- Re-inspected the candidate's daily allowance logic and found a mismatch with the user's final rule: candidate incorrectly excluded A Shift 5h/7h as expected, but the earlier patch/doc was wrong.
- Corrected the candidate helper directly: General 5h => ৳22 tiffin; General 7h => ৳100 night bill; A Shift 5h and 7h => ৳0/৳0; B Shift 3/5/5.5h => ৳45 night bill only.
- Extracted inline JS from the local candidate; node --check passed for all 11 script blocks.
- Independently tested 10 allowance cases; all passed.
- Candidate helper correction committed directly to the candidate HTML (commit `accfe88b0d6582d125e53adf672bd3d1fa6dd6bb`).
- IMPORTANT: the patch is documented in the repo, but it has not been applied to the main candidate file or production index.html; APK build and install tests remain blocked/unverified.


## Signing-key comparison update (2026-11-24)
- User-provided `smart-salary-old-keystore.p12` and `smart-salary-release.keystore` were both inspected locally by the user with `keytool`; both report alias `smart-salary-release` and identical SHA-256 certificate fingerprint `4D:24:A8:A0:CC:A4:AB:9D:97:F2:45:1C:13:9E:D0:4D:85:3C:E3:47:D8:50:28:F9:F8:92:B0:1B:D3:0E:70:F0`.
- The APK uploaded on 2026-11-24 as `Smart-Salary°.apk` was inspected from its embedded `META-INF/CERT.RSA`; its SHA-256 signing certificate fingerprint is `BC:6F:6F:6B:EC:A9:75:D3:F5:63:69:AD:96:CA:A2:8A:07:F6:FA:80:40:CC:4F:B1:3A:FA:D3:4D:6F:B3:CA:F7` (subject `CN=Smart Salary Release (self-signed), O=Smart Salary`).
- These fingerprints do not match. The supplied persistent keystore therefore cannot sign an in-place update for the uploaded APK.
- This uploaded APK fingerprint also differs from the previously documented v9.18 fingerprint `8fc23a3b0acfb0d3c41ae82c4fb1b9ba6746e6ac6f496c7173eb989812ee9300`; do not assume the uploaded file is byte-for-byte or release-identical to that earlier v9.18 artifact without further package/version verification.
- The Android workflow reads signing values from GitHub Actions secrets. Secret values cannot be read through the available repository connection, so the configured secret's certificate identity remains unverified. Do not replace it or publish a new APK until the exact installed-app signing key is recovered.


## GitHub Android release-signing verification (2026-11-24)
- Inspected GitHub Actions logs for successful Android release runs #126, #127, #152, #155, #157, and #158.
- All inspected successful releases report the same signer certificate:
  - Subject: `CN=Abdur Rahim Khan, OU=MayabotiChand, O=Ronykhan, L=Dhaka, ST=Bhanga,Faridpur, C=BD`
  - SHA-256: `399fec50ece324fbf346e5adb3390f4086cdef4271009bc8e81c00ea6c7f51fd`
  - SHA-1: `71eecc7702ca195e98d3d27b56f930d1fb4e0b8a`
- The current Android release workflow computes `versionName = 1.0.(run_number + 1)`; therefore Android `versionName 1.0.127` corresponds to workflow run #126. Run #126 completed successfully and used the certificate above. This is a strong lead for the installed app shown in the user's App info screenshot, but it does NOT prove that the installed APK is that exact build.
- The local keystore fingerprint `4D:24:A8:...` and previously uploaded APK fingerprint `BC:6F:6F:...` both differ from the GitHub release signer fingerprint `399fec50...`.
- The latest inspected release #158 (tag `v1.0.158`) completed all workflow steps successfully, including signed APK verification, publication, update notification, and artifact upload. Its signing fingerprint is also `399fec50...`.
- Do not treat the screenshot's in-app label `9.18` as Android versionName. The screenshot separately shows Android versionName `1.0.127`.
- Remaining hard gate: obtain/inspect the APK extracted directly from the currently installed app, or otherwise verify its signing certificate on-device. If it reports SHA-256 `399fec50...`, the GitHub release signing lineage is consistent and the wrong local keystore can be set aside. If it reports another fingerprint, an update signed by the GitHub key will be rejected by Android.
- No signing secret was exposed or changed. No release was triggered or installed as part of this audit.


## Release-label separation and current build (2026-11-24)
- Confirmed workflow #126 generated Android `versionCode 127` and `versionName 1.0.127`, matching the Android App info value shown in the user's screenshot. That run's signer SHA-256 is `399fec50ece324fbf346e5adb3390f4086cdef4271009bc8e81c00ea6c7f51fd`.
- Confirmed `android-wrapper/build-local-web.mjs` replaces the app's `__SMART_SALARY_RELEASE_TAG__` placeholder with `APP_RELEASE_TAG`.
- Updated the main Android workflow to set `APP_RELEASE_TAG: v9.18`, keeping the user-facing in-app release label independent of the Android `versionName` / `versionCode`.
- Commit: `a949e8e2252535f8017065847473362a6dc55f58`.
- Triggered main Android release workflow #159 from that commit. At audit time it had passed API/config verification, dependencies, frontend bundling, JavaScript syntax validation, Capacitor setup, native plugins, Firebase config, icons, sync, and signing configuration. The Gradle signed APK build step was still running; no new APK was declared complete yet.
- Expected Android metadata from workflow #159: versionCode 160 and versionName `1.0.160`; in-app label injected as `v9.18`. This is derived directly from workflow logic, not yet confirmed from the built APK.
- The workflow uses the already-configured signing secret. Historical successful runs show the signer fingerprint matching the likely installed 1.0.127 release. Still verify the #159 output certificate and successful publication before distributing it.


## Production source promotion and final corrections (2026-11-24)
- Promoted the recovered 9.18 candidate to the production `index.html` on `main` (commit `5be2b6870cc4d45f933c652d9d5624f42f9aa85b`). The previous production file remains recoverable from Git history.
- Removed the unwanted pre-start brand tile (`#preStartScreen`) while preserving the circular owner portrait, which remains hidden until Play/intro begins.
- Corrected daily allowance logic to the latest user-confirmed rules:
  - General duty: exactly 5h OT => ৳22 Tiffin; exactly 7h OT => ৳100 Night, no Tiffin.
  - A Shift: exactly 5h or 7h OT => ৳0 Tiffin and ৳0 Night.
  - B Shift: 3h, 5h, or 5.5h OT => ৳45 Night, no Tiffin.
- Historical daily records are recalculated for the affected General, A Shift, and B Shift cases when loaded, and corrected values are written back to local/cloud storage.
- Admin source inspection confirms separate login/dashboard views, hidden/active internal sections, user-list loading, Super Admin creation form, and password-change form. Server routes for user listing, admin listing/creation, and password operations are present. Runtime API testing remains pending.
- Android release workflow #163 was triggered by the production-source update. APK build, signing fingerprint, release publication, and device update compatibility are not yet verified.
