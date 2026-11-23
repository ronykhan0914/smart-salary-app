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
