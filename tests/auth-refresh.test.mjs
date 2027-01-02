// Refresh token নবায়ন/rotation/বাতিল — ভুয়া DB দিয়ে পরীক্ষা।
// চালান: node --test tests/auth-refresh.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import {
  hashRefreshToken, generateRefreshToken, issueRefreshToken,
  rotateRefreshToken, revokeRefreshToken, revokeAllRefreshTokens
} from '../auth-refresh.js';

function fakeDb() {
  const rows = [];
  let nextId = 1;
  const user = {
    id: 7, username: 'roni01', employee_code: 'E1',
    profile: { name: 'Roni' }, email: 'r@example.com', is_active: true
  };
  return {
    rows,
    async query(sql, params = []) {
      const text = sql.replace(/\s+/g, ' ');
      if (text.startsWith('INSERT INTO refresh_tokens')) {
        const row = {
          id: nextId++, user_id: params[0], token_hash: params[1],
          expires_at: Date.now() + 30 * 86400000, revoked_at: null
        };
        rows.push(row);
        return { rowCount: 1, rows: [row] };
      }
      if (text.includes('FROM refresh_tokens rt')) {
        const row = rows.find(r => r.token_hash === params[0] &&
          !r.revoked_at && r.expires_at > Date.now() && user.is_active);
        if (!row) return { rowCount: 0, rows: [] };
        return {
          rowCount: 1,
          rows: [{
            id: row.id, user_id: row.user_id, username: user.username,
            employee_code: user.employee_code, profile: user.profile,
            email: user.email
          }]
        };
      }
      if (text.startsWith('UPDATE refresh_tokens SET revoked_at = NOW(), last_used_at')) {
        const row = rows.find(r => r.id === params[0] && !r.revoked_at);
        if (!row) return { rowCount: 0, rows: [] };
        row.revoked_at = Date.now();
        return { rowCount: 1, rows: [{ id: row.id }] };
      }
      if (text.includes('WHERE token_hash = $1')) {
        const row = rows.find(r => r.token_hash === params[0] && !r.revoked_at);
        if (!row) return { rowCount: 0, rows: [] };
        row.revoked_at = Date.now();
        return { rowCount: 1, rows: [{ id: row.id }] };
      }
      if (text.includes('WHERE user_id = $1')) {
        let n = 0;
        rows.forEach(r => {
          if (r.user_id === params[0] && !r.revoked_at) {
            r.revoked_at = Date.now(); n++;
          }
        });
        return { rowCount: n, rows: [] };
      }
      throw new Error('unexpected SQL: ' + text);
    }
  };
}

test('hash স্থির ও কাঁচা token থেকে আলাদা', () => {
  const raw = generateRefreshToken();
  assert.ok(raw.length >= 32);
  assert.equal(hashRefreshToken(raw), hashRefreshToken(raw));
  assert.notEqual(hashRefreshToken(raw), raw);
  assert.match(hashRefreshToken(raw), /^[0-9a-f]{64}$/);
});

test('issue → rotate: নতুন token আসে, পুরোনো আবার চলে না', async () => {
  const db = fakeDb();
  const first = await issueRefreshToken(db, 7);
  // সার্ভারে কাঁচা token নয়, hash থাকে
  assert.equal(db.rows[0].token_hash, hashRefreshToken(first));
  const rotated = await rotateRefreshToken(db, first);
  assert.ok(rotated);
  assert.equal(rotated.user.username, 'roni01');
  assert.notEqual(rotated.refreshToken, first);
  // পুরোনো (চুরি হওয়া) token পুনঃব্যবহার ব্যর্থ
  assert.equal(await rotateRefreshToken(db, first), null);
  // নতুনটা চলে
  assert.ok(await rotateRefreshToken(db, rotated.refreshToken));
});

test('logout revoke ও পাসওয়ার্ড বদলে সব revoke', async () => {
  const db = fakeDb();
  const a = await issueRefreshToken(db, 7);
  const b = await issueRefreshToken(db, 7);
  assert.equal(await revokeRefreshToken(db, a), true);
  assert.equal(await rotateRefreshToken(db, a), null);
  await revokeAllRefreshTokens(db, 7);
  assert.equal(await rotateRefreshToken(db, b), null);
  assert.equal(await rotateRefreshToken(db, 'short'), null);
  assert.equal(await rotateRefreshToken(db, ''), null);
});
