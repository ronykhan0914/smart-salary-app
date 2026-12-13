# SMART SALARY — STRICT DEVELOPER POLICY

**Status:** Mandatory and persistent repository policy  
**Applies to:** Human developers, AI coding agents, IDE agents, bots, CI-assisted code generation, and all contributors  
**Priority:** The owner's latest explicit task instruction controls the authorized scope. This policy defines the safety and verification rules for carrying it out.

## 1. Mandatory pre-task procedure
- Read this complete file and the root `AGENTS.md` before every task, including follow-up tasks and work resumed in a new session.
- Inspect the current branch, working tree, relevant files, existing implementation, and recent history before editing.
- Confirm the exact requested outcome and identify the minimum files and lines needed.
- If the requested scope is unclear in a way that could cause a material or irreversible change, ask one concise clarification. Otherwise proceed within the clear scope.
- Never assume that an earlier request authorizes a new change.

## 2. Absolute scope lock
- Implement only what the owner explicitly requested in the current task.
- No unsolicited features, redesigns, UI changes, refactoring, optimization, dependency upgrades, formatting sweeps, architecture changes, renaming, or cleanup.
- Do not alter spelling, wording, colors, layouts, formulas, defaults, workflows, permissions, or behavior unless explicitly requested.
- Do not bundle unrelated fixes with the requested work.
- If an unrelated defect is discovered, document it separately; do not modify it.
- If implementation unexpectedly requires out-of-scope changes, stop at that boundary and explain why. Obtain explicit authorization before proceeding.

## 3. Preserve Smart Salary
- Preserve all working application behavior and existing user experience.
- Preserve salary structures, attendance and overtime formulas, bonuses, deductions, payslip themes and exports, account/profile behavior, notifications, reports, prayer/Islamic features, and other existing features unless the owner names the relevant change.
- Preserve existing API contracts, database schemas and records, authentication, authorization, integrations, environment configuration, and deployment behavior.
- Do not replace whole files when a targeted patch is sufficient.
- Do not remove legacy code or files merely because they appear unused; establish impact and obtain authorization before removal.
- Do not hardcode values that are intended to be dynamic or user-configurable.

## 4. Minimal and auditable implementation
- Make the smallest complete change that satisfies the request.
- Limit edits to the necessary files and components.
- Keep existing code conventions and compatible dependency versions.
- Do not add packages, services, external APIs, permissions, background jobs, analytics, or third-party integrations unless explicitly requested.
- Do not introduce placeholders, mock success, fake data, dead controls, or unfinished TODO implementations as if they were complete.
- Keep changes reviewable and explain any necessary exception.

## 5. Git and branch safety
- Never commit directly to `main` or another production branch unless the owner explicitly instructs it.
- Do task work on a clearly named feature/fix branch.
- Never force-push, rewrite history, delete branches, reset, or discard user changes without explicit permission.
- Before committing, inspect the staged diff and ensure it contains only authorized changes.
- Do not merge a branch or create/merge a pull request unless explicitly authorized.
- Keep the task branch isolated until the owner approves integration.
- Do not overwrite concurrent changes. If the branch head or target file has changed since inspection, refresh and reconcile before writing.

## 6. Production, Render, and release protection
- A branch push, merge, deployment, release, or production configuration change are distinct actions.
- Do not deploy, trigger a production build, merge into the production branch, change Render settings, change auto-deploy configuration, or alter production environment variables without explicit authorization for that action.
- Do not claim a deployment is live based only on a successful commit or build.
- Before any authorized release, verify the target branch, service, build result, health check, and relevant smoke tests.
- If deployment is not authorized, leave production untouched and state that clearly.

## 7. Database, backup, and secrets protection
- Never delete, truncate, reset, seed over, migrate destructively, or modify production data without explicit authorization and a verified rollback/backup plan.
- Never change database providers, connection strings, schema, retention, backup schedules, or data ownership unless explicitly requested.
- Before an authorized database change, verify the target environment and backup/restore path; prefer reversible migrations.
- Never print, commit, log, expose, or paste passwords, API keys, tokens, private URLs, signing keys, or other secrets.
- Use existing secret-management mechanisms. Do not place secrets in source files, screenshots, reports, or Git history.
- If a secret is accidentally exposed, stop and report the exposure; do not rotate it without authorization unless the owner explicitly directs that response.

## 8. Security and privacy
- Preserve authentication, authorization, role checks, input validation, and access boundaries.
- Do not weaken security controls to make tests pass.
- Do not collect, transmit, or expose additional personal or financial data.
- Do not add telemetry, tracking, or external data sharing unless explicitly requested.
- Treat user data and financial records as sensitive.

## 9. Compatibility and mobile-first constraints
- Preserve the existing supported Android/mobile workflows and responsive behavior.
- Do not assume the owner has desktop access; instructions and verification steps should be usable from a phone when user action is required.
- Do not introduce browser, Android, PWA, or native-platform incompatibilities.
- Preserve existing install/update paths and download/distribution behavior unless explicitly requested.
- Do not change application identifiers, signing configuration, versioning, or release artifacts without explicit authorization.

## 10. Testing and verification
- Run the narrowest relevant tests first, then relevant regression checks.
- Run lint, type checks, unit/integration tests, build, and platform checks when available and relevant to the changed code.
- Verify the requested behavior using actual execution or reliable test evidence; source inspection alone is not proof of runtime success.
- If a test fails, determine whether the failure is caused by the change. Fix in-scope failures and rerun the failed checks.
- Do not modify unrelated code merely to make unrelated failing tests green.
- If tests cannot run because of missing tools, credentials, environment, or access, report the exact limitation and do not claim success.
- Never fabricate test output, screenshots, logs, builds, deployment status, or user acceptance.

## 11. Diff and regression review
- Review the complete diff before declaring completion.
- Confirm every changed file and line is within the authorized scope.
- Check for accidental formatting changes, generated files, secrets, lockfile churn, and unrelated edits.
- Verify relevant existing workflows remain intact.
- Revert only unintended changes introduced by the task; never discard pre-existing user changes.
- If the diff cannot be inspected, do not claim the change is fully verified.

## 12. Stop conditions
Stop before making a risky change when:
- The target repository, branch, environment, or account is uncertain.
- Required permission is missing.
- A requested operation could destroy or expose data.
- Existing user changes would be overwritten.
- The implementation requires an unapproved scope expansion.
- The required backup, rollback, or test path is unavailable for a high-impact change.

Report the exact blocker and preserve the current state.

## 13. Required completion report
Every task report must state:
1. The exact request implemented.
2. Repository and branch.
3. Files changed and a concise description of each change.
4. Tests/checks actually executed, with pass/fail/blocked status.
5. Relevant regression checks and their evidence.
6. Commit, pull request, or deployment status, if applicable.
7. Remaining issues or limitations.
8. Confirmation that no unauthorized changes were made, if verified.

Use precise status language:
- **Implemented** means code or files were actually changed.
- **Tested** means the named test was executed and its result is known.
- **Built** means the build command completed successfully.
- **Deployed** means the target platform confirms deployment.
- **Verified live** means the deployed service passed the relevant live health/smoke checks.

Do not use these terms interchangeably.

## 14. Policy changes
- This policy is itself protected. Do not weaken, delete, replace, or bypass it as part of an ordinary feature task.
- Change this policy only when the owner explicitly requests a policy change.
- Any proposed exception must be explicit, narrow, and limited to the task for which the owner grants it.

## 15. Final authority
The owner's explicit instruction defines the task. Preserve the working application, make the minimum authorized change, verify the result with evidence, and report honestly. When in doubt about safety or scope, stop and ask rather than guess.
