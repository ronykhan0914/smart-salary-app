# Smart Salary App — Repository Guide

Updated: 2026-11-23

This repository is the canonical source for Smart Salary App. Use the current `main` branch only after checking its latest commit and deployment status.

## Start here
- [Project handover (Bangla)](docs/PROJECT_HANDOVER_BN.md)
- [Owner control, backup & release policy](docs/OWNER-CONTROL-AND-RELEASE-BN.md)
- [Offline-first roadmap](OFFLINE-FIRST-ROADMAP-BN.md)
- [App documents & handover index (v9.18)](docs/APP-DOCUMENTS/Smart-Salary-v9.18/HANDOVER-INDEX-BN.md)
- [Latest uploaded APK recovery report](docs/APP-DOCUMENTS/Smart-Salary-v9.18/LATEST-APK-RECOVERY-REPORT-BN.md)
- [Regression checklist](docs/APP-DOCUMENTS/Smart-Salary-v9.18/REGRESSION-CHECKLIST-BN.md)

## Main source entry points
- `index.html` — main frontend and app logic
- `admin.html` — admin UI
- `daily.html` — daily Quran/Hadith view
- `server.js` — backend API
- `schema.sql` — database schema
- `sw.js` — PWA service worker/cache
- `android-wrapper/` — Android wrapper and local web asset build
- `.github/workflows/` — CI/build/notification workflows

## Deployment
Deployment endpoints and historical service configuration are documented in the project handover. Verify the current Render service status, environment settings and database plan in the owner's dashboard before making changes. Do not rely on old README notes as current credentials or deployment truth.

## Data and security
Never commit `.env`, secrets, API tokens, database passwords, private salary data, push private keys, OAuth secrets, signing keystores or passwords. Git source history is not a database backup. Back up production data securely and test restore before migrations.

## Latest APK reference
The latest user-uploaded APK is version 9.18, embedded tag v1.0.127, package `com.ronykhan.smart.salary`. Its identity and SHA-256 are recorded in the v9.18 recovery report. APK binary upload was not available through the connected GitHub text-file actions; keep a separate backup of the original APK.
