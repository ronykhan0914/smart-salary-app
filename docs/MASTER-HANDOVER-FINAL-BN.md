# Smart Salary — Master Handover Project (বাংলা)

**Snapshot date:** ৯ ডিসেম্বর ২০২৬  
**Canonical repository:** https://github.com/ronykhan0914/smart-salary-app  
**Branch:** main (প্রকল্পের নিজস্ব policy অনুযায়ী একমাত্র active branch)  
**Current root VERSION:** 1.0.672 — GitHub main-এর VERSION ফাইল থেকে সরাসরি যাচাই করা।  
**Package identity (handover documentation):** com.ronykhan.smart.salary — release artifact/signature independently verify না করে update-compatible বলা যাবে না।

> এই নথি source-of-truth repository-র বর্তমান VERSION এবং project documentation-এর উপর ভিত্তি করে। পুরোনো conversation/release notes-এ থাকা version/tag-কে current main version ধরে নেওয়া হয়নি।

## 1. Source of truth এবং স্থাপত্য
- Frontend/PWA source: `index.html`, `sw.js`, `build-frontend.mjs`
- Backend: `server.js`
- Database schema: `schema.sql` এবং সংশ্লিষ্ট migration/source files
- Android wrapper/build: `android-wrapper/` এবং workflow configuration
- Automated workflows: `.github/workflows/`
- Root VERSION-ই source version; release-এ versionName/versionCode, package identity এবং signing lineage আলাদাভাবে মিলিয়ে নিতে হবে।

## 2. Live deployment references (নথিভুক্ত)
- Frontend: https://smart-salary-frontend-914.onrender.com
- Backend API: https://smart-salary-app.onrender.com
- Render service ও DB plan/expiry/status Dashboard-এ fresh verification ছাড়া স্থায়ী/সক্রিয় ধরে নেওয়া যাবে না।
- GitHub commit, Render deploy LIVE, এবং real Android device test—তিনটি আলাদা verification checkpoint।

## 3. App functionality / owner-approved rules
- Salary, duty/attendance, overtime এবং allowance calculation.
- Leave/holiday calendar; Friday/holiday/workday calculations.
- Payslip generation; existing selectable themes must be preserved. Office-style arrangement and profile-derived company name are requirements; implementation status must be tested against current source.
- Quran/Hadith daily content and scheduled notifications (scheduled workflow success does not prove end-to-end phone delivery).
- Account/admin flows and user data isolation.
- PWA cache/offline behavior, cloud sync/backup and Google Drive integration require end-to-end checks.

### Confirmed salary/allowance regression cases
| Shift | OT | Tiffin | Night |
|---|---:|---:|---:|
| General | 5h | ৳22 | ৳0 |
| General | 7h | ৳0 | ৳100 |
| A Shift | 5h | ৳0 | ৳0 |
| A Shift | 7h | ৳0 | ৳0 |
| B Shift | 3h | ৳0 | ৳45 |
| B Shift | 5h | ৳0 | ৳45 |
| B Shift | 5.5h | ৳0 | ৳45 |

These examples are owner-approved regression expectations; they are not a claim that every historical account record has been recalculated.

## 4. Data, security, backup
- Never place DB URLs/passwords, JWT/VAPID/OAuth secrets, signing keystores, user salary records or private keys in repository/docs.
- Before schema migration: encrypted/secure DB backup, documented migration, and restore test.
- Git history is source backup only—not a backup of user salary/attendance data.
- Android backup/Google Drive backup must be tested with actual export and restore, including account ownership and duplicate handling.
- No destructive reset/drop/truncate or user-data deletion without explicit authorization.

## 5. Release / update compatibility
Before declaring an APK release-ready, verify:
1. applicationId/package name;
2. release signing certificate fingerprint matches installed app;
3. versionCode monotonically increases and versionName matches release metadata;
4. signed APK/AAB build completes and checksum is recorded;
5. clean install and in-place update on supported Android versions;
6. Play Protect/Play Console warning details are investigated from exact detection text—not bypassed;
7. installation/update behavior respects Android user-consent restrictions.

## 6. Current validation gates
- Responsive browser smoke across small and large viewport.
- Intro: portrait/text ordering, one Start/Play control, no overflow/duplicate splash, accessible login/app state after activation.
- Login/register, session restoration, Back navigation.
- Salary cases listed above; holiday/Friday count and monthly workday calculation.
- Payslip preview, theme selection, print/PDF and PNG export (verify each independently).
- Account isolation and data persistence after refresh/reopen.
- PWA cache update and offline/reopen.
- Notifications on real phone; backup/restore round trip.
- Android emulator AND physical handset installation/launch; logcat crash review.
- Production deployment LIVE and rollback commit recorded.

## 7. Recorded CI status from previous investigation (not current run)
Previously recorded Browser UI Smoke Test and Android Emulator Smoke Test failures. Android runner reported emulator boot/device availability timeout (e.g. adb device missing); that is runner/device provisioning failure evidence, not proof of app crash. Browser smoke reported intermittent splash transition assertion failures across viewports, with no pageErrors reported in the summarized output. Holiday-calendar assertions also failed/need exact assertion trace. Re-run current workflows and preserve full logs before declaring resolved.

## 8. M Horse 16 Pro Max compatibility
No physical device validation is asserted in this handover. A broad Android/WebView matrix can reduce risk, but exact compatibility requires handset test. Collect Android version, WebView/Chrome version, RAM, install source, screen dimensions, and logcat on failure. Optimize startup and memory use without removing product features. Do not promise auto-install of sideload updates: Android normally requires user confirmation unless the device is managed/system-privileged.

## 9. Play Protect investigation
A warning is not automatically proof of malware, nor can its cause be inferred from “APK sideload” alone. Obtain exact warning screen/detection label, verify signing identity and source, scan artifact, inspect permissions/dependencies, and use Play Console/App Signing where applicable. Never advise turning off Play Protect as a fix.

## 10. Intro video project
See `docs/SMART-SALARY-INTRO-VIDEO-BN.md` for the proposed scene plan, clean Bengali voice-over script, visual capture checklist and approval gate. Scenes must use actual current app captures; mockups/generated screens must not be presented as real product evidence. Narration and video generation remain pending owner approval of the script and visuals.

## 11. Delivery/change log template
For every cycle record:
- Changed paths + reason
- Commit SHA
- Workflow run URL and results
- Render deploy ID/status (if relevant)
- APK package/version/signature/checksum (if produced)
- Devices/Android/WebView tested
- Backup/restore evidence
- Known limitations and rollback point

## 12. Handover acceptance
A handover is operationally complete only when source snapshot, build/release artifacts, secure data backup, tested restore, live deploy state, and real-device verification are individually recorded. This document consolidates the project; it does not claim those unverified gates passed.
