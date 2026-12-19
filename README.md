# Smart Salary App — Repository Guide

Updated: 2026-12-19

This repository is the canonical source for Smart Salary App. Use the current `main` branch only after checking its latest commit and deployment status.

## Start here
- [Canonical Master Handover (Bangla)](docs/MASTER-HANDOVER-FINAL-BN.md)
- [Historical owner-control notes](docs/OWNER-CONTROL-AND-RELEASE-BN.md)
- [Offline-first roadmap](OFFLINE-FIRST-ROADMAP-BN.md)
- [Regression checklist](docs/REGRESSION-CHECKLIST-BN.md)
- [Canonical base version input](VERSION)

The current `main` branch is the canonical source baseline. `docs/MASTER-HANDOVER-FINAL-BN.md` is the single current project-status handover. Root `VERSION` is the canonical base-version input; the Android release workflow generates the final APK version from its major/minor components plus the GitHub Actions run number.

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

## Single-app / protected-branch policy (owner requirement)
- Follow `AGENTS.md` and `STRICT_DEVELOPER_POLICY.md`: use a named feature/fix branch and a reviewable pull request by default. Do not commit directly to `main` unless the owner explicitly authorizes that specific exception.
- This repository represents exactly one Android app identity: package/application ID `com.ronykhan.smart.salary`, display name `Smart Salary`, and one canonical source/deployment configuration.
- Every release/version must retain the same project structure and app identity. Do not create a differently named or structurally unrelated app that could be mistaken for Smart Salary or conflict with updates.
- Keep package metadata aligned with root `VERSION` as the base version. The Android workflow stamps the generated release version into web UI and APK metadata; versionCode is the Actions run number plus one. Do not treat package.json metadata as the published APK version.
- Before any source change: inspect main, preserve existing features, validate syntax/build, and record what was changed. Never claim a build or device test unless it actually ran.
- Binary APKs, signing keys and secrets must not be committed through text-file actions. Same package ID is not enough for update compatibility; the signing certificate and versionCode must also be compatible.

## Current release source of truth
`VERSION` is the canonical base version. The current source baseline is the latest commit on `main`. The APK workflow generates `MAJOR.MINOR.GITHUB_RUN_NUMBER`, stamps it into the Android app, sets `versionCode=GITHUB_RUN_NUMBER+1`, signs the APK, and publishes the release artifact. The canonical current project status and latest confirmed release are recorded in `docs/MASTER-HANDOVER-FINAL-BN.md`. Verify package ID, signing certificate, and Android versionCode independently before attempting an in-place update.
