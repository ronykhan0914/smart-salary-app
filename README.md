# Smart Salary App — Repository Guide

Updated: 2026-12-01

This repository is the canonical source for Smart Salary App. Use the current `main` branch only after checking its latest commit and deployment status.

## Start here
- [Project handover (Bangla)](docs/PROJECT_HANDOVER_BN.md)
- [Owner control, backup & release policy](docs/OWNER-CONTROL-AND-RELEASE-BN.md)
- [Offline-first roadmap](OFFLINE-FIRST-ROADMAP-BN.md)
- [Regression checklist](docs/REGRESSION-CHECKLIST-BN.md)
- [Current release version](VERSION)

> Historical v9.18 recovery documents are archived references only. They are not the source of truth for this app and must not be used as its baseline. Continue development from the latest successful build and the current `main` branch.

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

## Single-app / single-branch policy (owner requirement)
- All development and releases must be committed directly to the existing `main` branch. Do not create feature, staging, recovery, or release branches.
- This repository represents exactly one Android app identity: package/application ID `com.ronykhan.smart.salary`, display name `Smart Salary`, and one canonical source/deployment configuration.
- Every release/version must retain the same project structure and app identity. Do not create a differently named or structurally unrelated app that could be mistaken for Smart Salary or conflict with updates.
- Keep version metadata synchronized across web UI, PWA manifest, Android wrapper, release workflow, and APK. Increase Android versionCode monotonically; versionName should match the release label.
- Before any source change: inspect main, preserve existing features, validate syntax/build, and record what was changed. Never claim a build or device test unless it actually ran.
- Binary APKs, signing keys and secrets must not be committed through text-file actions. Same package ID is not enough for update compatibility; the signing certificate and versionCode must also be compatible.

## Current release source of truth
`VERSION` is the canonical release version. The current source baseline is the latest commit on `main`; the APK release workflow reads `VERSION`, embeds that version into the Android app, signs the APK, and publishes the release artifact. Do not infer compatibility with any unrelated or historical v9.18 APK. Verify package ID, signing certificate, and Android versionCode independently before attempting an in-place update.
