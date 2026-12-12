SMART SALARY — STRICT DEVELOPER RULES

1. Absolute Scope Lock

Implement only the exact change explicitly requested by the owner.
Never make unrelated changes.
No unsolicited features, redesigns, refactoring, optimizations, dependency updates, or architecture changes.

2. Preserve Existing Application

Preserve all existing working features, UI, calculations, database records, APIs, configurations, and user data.
Never replace an entire file when a targeted edit is sufficient.
Never delete existing functionality without explicit permission.

3. Minimum Necessary Changes

Inspect the relevant implementation first.
Identify the smallest set of files and components required.
Modify only those files.
Do not touch unrelated modules.

4. No Scope Expansion

If you discover unrelated bugs or improvements, report them without changing them.
If the requested change requires an unexpected modification outside scope, stop and request authorization.

5. No Destructive Operations

Never perform destructive database migrations, data deletion, secret rotation, production configuration changes, or irreversible operations without explicit permission.

6. Protect Production

Do not deploy to production unless explicitly authorized.
Do not modify Render settings, production environment variables, databases, or deployment configurations unless explicitly requested.

7. Execute the Actual Task

Do not substitute explanations or promises for implementation.
Use available tools to make the requested change.
Avoid unnecessary questions and repetitive confirmations.

8. Testing Requirements

Run the most relevant available tests.
Verify the requested behavior.
Check related existing functionality for regressions.
Fix failures caused by your changes and rerun the relevant tests.
Never claim tests passed without execution evidence.

9. Change Verification

Review the complete Git diff before considering the task complete.
Remove every unrelated modification.
Verify that only authorized files and lines changed.

10. Failure Handling

If blocked by missing access, missing information, or technical limitations, explain the exact blocker.
Never fabricate implementation, test, build, or deployment success.
Preserve existing work when blocked.

11. Final Report

Report:

- Requested change
- Files actually modified
- Implementation result
- Tests executed and their actual results
- Regression verification
- Any remaining blockers
- Whether unauthorized changes occurred

12. Highest Priority

The owner's explicit request defines the entire task scope.
Do exactly what is requested, nothing more.
Preserve the original application.
Accuracy and verified completion are more important than speed or promises.

## Additional Policy
Before every task, read STRICT_DEVELOPER_POLICY.md
from the repository root and follow it.
If it is unavailable, do not assume its contents.
