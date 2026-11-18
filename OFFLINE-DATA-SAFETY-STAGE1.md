# Offline Data Safety — Stage 1 Technical Plan

Branch: offline-safety-stage-1
Baseline: main (audited 2026-11-18)
Scope: design only; no production data or API changes.

## Confirmed current behavior
- The browser UI stores records in localStorage using keys such as rec_<account>, day_<account>, fund_hist_<account>, sal_<account>, and account/profile keys.
- The daily records are keyed by date when saved; the save path replaces that date's existing entry.
- There are two daily-entry paths. One path saves locally only; the other path attempts cloudSync.
- Monthly salary records and import/restore paths attempt cloudSync.
- cloudSync sends a complete payload to PUT /api/sync.
- Server PUT /api/sync upserts the complete JSON payload to user_data. It is last-write-wins at the snapshot level, not a merge.
- Therefore, don't add a queue that replays whole snapshots from multiple devices. Concurrent offline changes could overwrite each other.

## Safe staged implementation

### Stage 1 — unify local save behavior (no schema changes)
- Introduce one local save helper that checks localStorage write success and returns a clear result.
- Keep the existing key/value data formats and preserve old data.
- Make both daily-entry paths use the same helper.
- Trigger cloud sync only after local save succeeds; keep sync errors visible as pending/retry status rather than silently swallowing.
- Add an explicit last-sync/pending indicator without changing the cloud payload shape.
- Avoid automatic full-snapshot upload on reconnect until reconciliation rules are in place.

### Stage 2 — backup/recovery tests
- Export backup before migration; verify export JSON parse, app version, account identifier, and record counts.
- Restore into a test account/device and compare monthly records, daily records, fund history, profile, ID card, and photo.
- Never overwrite a production account's data during QA.

### Stage 3 — versioned operation sync (additive API)
- Define operation envelopes with unique UUID, user ID (server-derived), entity type, entity key, operation kind, created timestamp, schema version, and payload.
- Types: monthly record upsert/delete; daily record upsert/delete; fund-history cell upsert; profile fields update.
- Idempotency: server unique constraint on operation ID; duplicate retries harmless.
- Server validates ownership and field shapes; never trusts client-supplied user ID.
- Sync response returns accepted operation IDs and server revision; client marks only accepted IDs as synced.
- Conflicts: per-record/per-field policy; preserve both versions or surface conflict rather than silently losing salary data. Deletes use tombstones.
- Additive schema migration only after backup, staging test, and rollback plan. Existing snapshot endpoints remain available until operation-sync is verified.

### Stage 4 — local database
- Use versioned SQLite storage in Capacitor with transactional writes.
- Migrate localStorage by copying, validating record counts and totals, and retaining the original keys until user-verified recovery.
- Offline credential/session strategy must use secure native storage and expire/revoke policy; do not store raw passwords in localStorage.

## Required QA
1. Airplane-mode cold start.
2. Existing account offline access after prior authorization.
3. Save/edit/delete one monthly and daily record; close/reopen; verify totals.
4. Test both daily save paths.
5. Export/restore and compare counts and totals.
6. Two devices edit different records offline; reconnect and confirm both survive.
7. Same record edited on two devices; confirm conflict handling.
8. Network interruption during sync; retry and idempotency.
9. Check pending-sync status, last successful sync, and failure message.

## Safety gate
This document is planning only. No live database migration, destructive data action, or production deployment is authorized by this branch. Production changes require a reviewed backup and test results.

## Additional security finding (confirmed)
- Current login stores the raw username/password pair in localStorage (`cred_<account>`), and offline login compares the entered password against this stored value. This is a sensitive credential-storage risk.
- Do not remove the current offline credential path abruptly, because it would change offline login behavior. Replace it only in a tested migration with a verifier/token design backed by native secure storage where available; preserve account data and provide an explicit re-authentication fallback.
