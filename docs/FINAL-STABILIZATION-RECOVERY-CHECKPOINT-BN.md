# Smart Salary final stabilization checkpoint

Date: 2027-01-02

## Recovery point
- Protected snapshot branch: `backup/main-preserved-2027-01-02`
- Snapshot commit: `288a317a28fb08b658e171d77b67c166952b8710`
- Snapshot source: `main` at the time this checkpoint was created.
- This branch is intentionally left unchanged so it remains an exact recovery point.

## Working branch
- `stabilization/final-app-2027-01-02`
- Created from the same snapshot commit.
- Final stabilization work belongs here, not on the recovery branch.

## Recovery procedure
If later changes damage the application, restore the source tree by creating a new branch from
`backup/main-preserved-2027-01-02` (or commit `288a317a28fb08b658e171d77b67c166952b8710`).
Do not force-update or delete the recovery branch.

## Release gates still open at checkpoint
- Signed release APK build and signing/package metadata verification.
- Android emulator upgrade smoke test.
- PR #139 conflict resolution and fresh green CI before considering its changes.
- Full Native Kotlin feature parity, legacy WebView data migration, and physical install-over/data-preservation verification.
- No production Native migration release is approved by this checkpoint.

## Safety rule
Do not merge incomplete Native migration work into the production branch. Keep the existing production app and its package/signing identity intact until all release gates pass.
