# Smart Salary 9.18 Recovery & Selective Merge — 2026-11-23

## Recovered inputs
- User-uploaded Smart Salary v9.18 APK
- User-uploaded APK (14)
- v9.18 recovered web assets ZIP
- Prior selective merge candidate and report

## Work completed
- Recovered prior uploads from the Library; no re-upload required.
- Re-validated the selective candidate's inline JavaScript with Node.js syntax checks: all non-empty inline scripts passed.
- Archived the full candidate on `main` at `docs/APP-DOCUMENTS/Smart-Salary-Merge-2026-11-23/Smart-Salary-9.18-selective-merge-candidate.html`.
- Added a downloadable recovery package for handoff.
- Kept the production root `index.html` unchanged to avoid deploying untested code.

## Candidate scope
The candidate is based on 9.18 and contains the previously documented narrow compatibility edits:
- backward-compatible history calculation support
- responsive payslip rows / small-screen and print CSS
- authentication tabs constrained to their container and allowed to wrap

It intentionally does not replace 9.18's startup/auth/session flow wholesale or enable native push without validating plugin and server configuration.

## Not completed / blockers
- No Android APK build was performed.
- No device installation or runtime regression testing was performed.
- Original signing key is not available in this environment; an APK signed with a different key cannot update the installed package in place.
- The full Android Gradle project/build environment is not available here.

## Git
Candidate archived on main in commit: `badd1c06e61dd5570f06bf17c59c1aea32a73fa9`.
