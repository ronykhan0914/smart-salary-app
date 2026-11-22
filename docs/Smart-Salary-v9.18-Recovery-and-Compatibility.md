# Smart Salary v9.18 Recovery & Compatibility Notes

Updated: 2026-11-23

## Uploaded APK inspected
- File name: Smart-Salary°.apk
- App version name: 9.18
- Embedded release tag: v1.0.127
- Package ID: com.ronykhan.smart.salary
- SHA-256: b4071cf8d79432c291ea2ac3c2439032a7dae0a16b31cecee7bec25a94a7c5b7

## ZIP inspected
- Smart-Salary-v9.18 (1).zip contains one APK named Smart-Salary.apk.
- That APK is byte-identical to Smart-Salary°.apk (same SHA-256).
- The ZIP is not a source-code archive.

## Assistant-built APK inspected
- App version name: 9.16
- Embedded release tag: v1.0.147
- Package ID: com.ronykhan.smart.salary
- SHA-256: 258a05be283bdb709b7202ad72a733cfbf3314dff883f01574f11c54a11b78b6

## Update compatibility
The APKs have the same package ID but different signing certificate fingerprints:
- Uploaded v9.18: 8fc23a3b0acfb0d3c41ae82c4fb1b9ba6746e6ac6f496c7173eb989812ee9300
- Assistant-built APK: 6b651e097ad4c96e3b66b1e49d0e48ae5f9395676a22533666f812e0ea1f15bc

Android cannot install one over the other as an in-place update while signatures differ. Version-number changes alone do not resolve this.

## Recovered assets
The uploaded APK's assets/public files were extracted for recovery, including index.html, admin.html, daily.html, API config, Cordova files, manifest, service worker, icons and audio. These are recovered web assets, not a full Android source project. The original Android project and signing key were not present in the uploaded ZIP/APK.

## Canonical project goal
- Merge v9.18 UI/features into the maintained Android source project.
- Keep package ID: com.ronykhan.smart.salary.
- Align splash, in-app version, Android versionName/versionCode and release metadata.
- Use one signing key for all future updates.
- Preserve data and test update compatibility before asking users to uninstall anything.

## Current published assistant-built downloads
- APK release v1.0.147: https://github.com/ronykhan0914/smart-salary-app-download/releases/download/v1.0.147/Smart-Salary.apk
- Source ZIP release v1.0.147: https://github.com/ronykhan0914/smart-salary-app/releases/download/v1.0.147/Smart-Salary-Source.zip

## Important limitation
The original v9.18 APK and its recovered assets are not uploaded here as binary files. The connected GitHub actions available in this workspace support text file writes, but not direct binary upload/release-asset upload. This document records the findings and links to the existing published release. Do not treat this repository commit as a merged APK or a completed signature migration.
