# Smart Salary APK Merge Verification — 2026-11-23

## Inputs
- Older installed APK: `Smart-Salary (13).apk`
- New in-app update APK: `Smart-Salary (14).apk`

## Findings
- Both APKs contain 551 common archive entries.
- Inspected app assets differ only at `assets/public/index.html`.
- Older embedded release tag: `v1.0.147`.
- Newer embedded release tag: `v1.0.152`.
- The newer index includes revised salary-slip responsive layout CSS (row layout, spacing, and small-screen handling).
- The other inspected assets (admin.html, daily.html, service worker, manifest, API config, launcher images, and native bridge) are byte-identical.
- APK v2 signing-certificate SHA-256 matches for both: `399fec50ece324fbf346e5adb3390f4086cdef4271009bc8e81c00ea6c7f51fd`. This supports update compatibility, subject to Android package/version metadata verification.

## Recommended combined baseline
Use APK (14), the newer complete APK, as the combined baseline. It already contains the older shared assets plus the newer index. No manual asset merge is needed for these inspected files.

## SHA-256
- APK (13): `258a05be283bdb709b7202ad72a733cfbf3314dff883f01574f11c54a11b78b6`
- APK (14): `38251ac8e44b7f643915585e4a71c934c1f7cf4e3a777df0c5c826d9d54c42fd`
- APK (14) `assets/public/index.html`: `66827a42c41190fef99d973b332b3523881b176de4f461ef541d48cceba7528c`

## Limits
This repository snapshot contains the extracted UTF-8 web asset and comparison report, not the APK binary or a complete Android native source project. Package name and versionCode were not independently decoded/verified in this inspection. The APK binary cannot be uploaded using the available GitHub text-file action; publish it as a GitHub Release asset using a browser or a release-upload workflow.
