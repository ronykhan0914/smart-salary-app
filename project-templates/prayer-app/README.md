# Prayer App — Project Starter

> App name, repository slug, Android application ID and release identity remain placeholders until the owner approves the final brand.

## Purpose
A standalone application for prayer times, prayer tracking/calculation, qaza, Ramadan, Hijri/Islamic dates, GPS/location, mosque mode, offline support and prayer notifications.

## Required root files
- `AGENTS.md` — mandatory agent entry instructions.
- `STRICT_DEVELOPER_POLICY.md` — scope, safety, Git and release rules.
- `README.md` — project setup and architecture.
- `.gitignore` — excludes local secrets, build output and personal data.
- `.github/workflows/` — independent CI, Android build and release workflows.
- `docs/` — architecture, migration map, data/API contract, testing and release notes.

## Android-phone setup (GitHub app or mobile browser)
1. Open GitHub and sign in to the owner's account.
2. Create a new repository only after the app name and repository slug are approved.
3. Keep the repository separate from `ronykhan0914/smart-salary-app`; do not fork it as the permanent project.
4. Set visibility intentionally. Public source must never contain secrets or personal records; private is preferred during migration.
5. Add the root `AGENTS.md`, `STRICT_DEVELOPER_POLICY.md`, and this README first.
6. Add the approved project files through GitHub's web editor or upload flow. Use a dedicated task branch and PR for code changes.
7. Enable branch protection for `main`: require pull requests and passing checks; prohibit force pushes and deletion.
8. Add GitHub Actions workflows only after the source layout and Android build commands are audited.
9. Store signing credentials and API secrets only in GitHub Actions Secrets / approved secret manager. Never upload keystores or passwords to the repository.
10. Verify a clean build and install the new APK alongside Smart Salary. Confirm the two package IDs are different.

## Migration rule
Do not copy the entire Smart Salary repository and call it the Prayer App. First map prayer-owned files, shared utilities, backend endpoints, database tables, authentication dependencies, PWA assets and Android wrapper components. Move only approved prayer-owned code, then replace or isolate shared dependencies deliberately.

## Before first build
Fill and verify:
- Approved display name and repository slug
- Android application ID (unique and permanent)
- versionName/versionCode baseline
- signing and release ownership
- backend/API base URL and data ownership
- OAuth redirect URIs and notification identifiers
- app icon, splash screen and privacy policy
- offline cache namespace
- unit/integration/browser/Android test commands

## Current status
Starter documentation only. No app source, Android package, backend, database or release workflow is included yet.
