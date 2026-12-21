# PRAYER APP — STRICT DEVELOPER POLICY

**Status:** Mandatory repository policy  
**Applies to:** Human developers, AI coding agents, IDE agents, bots and CI-assisted code generation.

## 1. Mandatory pre-task procedure
- Read this complete file and root `AGENTS.md` before every task.
- Inspect current branch, working tree, relevant files, implementation and recent history before editing.
- Confirm exact requested outcome and minimum required changes.
- Ask one concise clarification if ambiguity could cause a material or irreversible change.

## 2. Absolute scope lock
- Implement only the owner's explicitly authorized scope.
- No unsolicited redesign, refactoring, dependency upgrade, cleanup, feature or behavior change.
- Do not bundle unrelated fixes.
- Record unrelated defects without changing them.

## 3. Prayer App identity and scope
- This repository is exclusively for the approved prayer/Islamic-time application.
- Prayer scope includes prayer timetable, prayer calculation/tracking, qaza, goals, Ramadan, Hijri/Islamic dates, location/GPS, mosque mode, prayer alarms/notifications, offline prayer cache and approved Islamic content.
- Do not add Smart Salary salary, overtime, attendance, bonus, deduction, payslip or salary-history features.
- Keep a separate Android application ID, signing identity, version sequence, app branding, PWA cache namespace, backend/API namespace and notification identity.
- Do not reuse Smart Salary's package ID or signing key unless the owner explicitly authorizes a documented migration.

## 4. Data and backend isolation
- Never commit personal data, salary records, production database dumps, secrets, API tokens, .env files, OAuth secrets, signing keystores or passwords.
- Preserve authentication, authorization and data ownership.
- Do not connect to or modify Smart Salary production data without explicit approval and a verified migration/rollback plan.
- Shared services require documented API contracts and server-side authorization; client-side separation alone is insufficient.
- Prefer reversible, additive migrations. Never delete or overwrite production data without explicit authorization and tested backup/restore.

## 5. Minimal implementation
- Make the smallest complete change.
- Preserve existing prayer behavior and user experience unless the owner authorizes a change.
- Do not introduce fake data, placeholder controls or mock success.
- Do not add dependencies, permissions, APIs, analytics or background services without explicit authorization.

## 6. Git and branch safety
- Work on a clearly named task branch.
- Never commit directly to `main`.
- Never force-push, rewrite history, delete branches or discard user changes.
- Do not merge a PR unless the owner explicitly authorizes integration.
- Inspect the complete diff before creating a PR.

## 7. Build, release and production protection
- A commit, build, merge, deployment and public release are separate actions.
- Do not deploy, change production configuration, publish a release or alter secrets without explicit authorization for that action.
- Verify package ID, signing certificate, versionCode, versionName and artifact identity for every release.
- Never claim build, test, deployment or release success without actual evidence.

## 8. Mobile-first compatibility
- Keep setup and verification steps usable from an Android phone.
- Preserve responsive layouts and supported Android/PWA behavior.
- Verify install/update behavior with the new app ID and signing identity.

## 9. Testing
- Run syntax/lint and focused tests first, then regression tests.
- Verify prayer calculations, local time, GPS permission granted/denied, offline behavior, date transitions, alarms/notifications and Android back behavior where relevant.
- Test supported browser and Android emulator/device paths.
- Fix in-scope failures and rerun them. Do not change unrelated code to hide unrelated failures.
- If a test cannot run, state the exact blocker; never fabricate evidence.

## 10. Completion report
Report:
1. Authorized outcome.
2. Repository and branch.
3. Exact files changed.
4. Tests and results.
5. Build/package/signing evidence.
6. PR/merge/deployment/release status.
7. Remaining limitations.
8. Confirmation that no unauthorized changes were made, when verified.

Use status words precisely: implemented, tested, built, merged, deployed and verified live are not interchangeable.

## 11. Stop conditions
Stop before risky work if repository, branch, environment, authorization, backup, rollback or test path is uncertain; or if existing changes may be overwritten. Preserve current state and report the blocker.

## 12. Final authority
The owner's latest explicit instruction defines scope. Preserve data and working behavior, make auditable changes, and report only verified results.
