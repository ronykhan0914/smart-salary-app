# Source & Deployment Status — Smart Salary

Updated: 2026-11-23

## Source of truth
- Repository: https://github.com/ronykhan0914/smart-salary-app
- Production branch: main
- Main app source: root index.html; backend server.js; schema schema.sql; PWA worker sw.js; Android wrapper android-wrapper/.
- Latest user-provided APK (9.18, v1.0.127) is a separate reference snapshot; it is not guaranteed to match main source.

## Deployment references from existing handover
- Frontend: https://smart-salary-frontend-914.onrender.com
- Backend: https://smart-salary-app.onrender.com
- Health: https://smart-salary-app.onrender.com/api/health
- Render status, database plan/expiry must be checked in dashboard; historical details may have changed.

## Safe update protocol
1. Read current main source and repository tree; do not assume handover status is current.
2. Create branch; make only requested changes.
3. Inspect diff and test/build.
4. Verify version/release metadata, service worker cache version and database migration impact.
5. Commit; deploy only affected service(s).
6. Verify Render deploy LIVE and health endpoint.
7. On-device test before completion claim.
8. Record commit, deploy ID, tests, limitations and rollback plan.

## Safety
- Never upload environment secrets, DB backups containing personal data, signing keystores or passwords to GitHub.
- Never reset/drop production database to repair app issues.
- Production deployment requires owner authorization if not explicitly requested.