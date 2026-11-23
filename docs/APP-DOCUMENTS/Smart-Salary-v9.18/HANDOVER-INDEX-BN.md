# Smart Salary v9.18 — Document Handover Index (বাংলা)

হালনাগাদ: ২৩ নভেম্বর ২০২৬

এই ফোল্ডারটি হ্যান্ডওভার ও reference documents-এর একত্রিত জায়গা। একই তথ্যের একাধিক কপি না রেখে নিচের canonical নথিগুলো ব্যবহার করুন।

## Canonical documents
- [পূর্ণ প্রকল্প হ্যান্ডওভার](../../PROJECT_HANDOVER_BN.md) — architecture, production, formula, limitations ও developer workflow.
- [Owner control & release](../../OWNER-CONTROL-AND-RELEASE-BN.md) — ownership, secrets, release/signing/update policy.
- [Offline-first roadmap](../../../OFFLINE-FIRST-ROADMAP-BN.md) — offline migration পরিকল্পনা ও status.
- [Version/update guide](./VERSION-AND-UPDATE-GUIDE.md) — APK/source update ও নিরাপত্তা.
- [APK recovery report](./LATEST-APK-RECOVERY-REPORT-BN.md) — user-uploaded APK fingerprint ও recovery সীমাবদ্ধতা.
- [Source/deploy status](./SOURCE-AND-DEPLOYMENT-STATUS-BN.md) — source of truth, branch/deploy state.
- [Regression checklist](./REGRESSION-CHECKLIST-BN.md) — developer test list.
- [README](./README-BN.md) — recovered snapshot ও file index.

## Duplicate handling
- Root docs/PROJECT_HANDOVER_BN.md এবং docs/OWNER-CONTROL-AND-RELEASE-BN.md canonical; duplicate কপি রাখা হয়নি।
- পুরোনো release notes/bug-fix notes ইতিহাস হিসেবে আছে; বর্তমান অবস্থা হিসেবে ব্যবহার করবেন না।
- main branch-এর বর্তমান source canonical; user-provided APK হলো reference, source repo-এর বিকল্প নয়।

## Latest user-provided APK
- Filename: Smart-Salary°.apk
- App version: 9.18; embedded release tag: v1.0.127
- Package: com.ronykhan.smart.salary
- SHA-256: b4071cf8d79432c291ea2ac3c2439032a7dae0a16b31cecee7bec25a94a7c5b7
- APK binary ও extracted HTML/assets এই GitHub integration দিয়ে সরাসরি commit করা যায়নি। recovery report-এ সীমাবদ্ধতা ও hash আছে।

## Start here for a new developer
1. Root README, canonical handover ও owner/release policy পড়ুন।
2. main branch checkout করে tree/source/deployment বর্তমান অবস্থা যাচাই করুন।
3. Production data বা secrets স্পর্শ করার আগে owner-এর অনুমতি নিন।
4. পরিবর্তন isolated branch-এ করুন; regression tests, commit SHA ও deploy status লিখুন।
5. APK install/update compatibility ও UI on-device যাচাই না করে কাজ সম্পন্ন বলবেন না।