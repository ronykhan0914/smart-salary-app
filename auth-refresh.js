// Smart Salary refresh token: ১২ ঘণ্টার access JWT মেয়াদ শেষ হলে
// পাসওয়ার্ড ছাড়াই নবায়ন (মূল অ্যাপের ভাঙা সংরক্ষিত-পাসওয়ার্ড পথের বদলে)।
// কাঁচা token শুধু ক্লায়েন্টে থাকে; সার্ভারে SHA-256 hash, ৩০ দিন মেয়াদ
// (মূল "মনে রাখুন ৩০ দিন" session-এর সঙ্গে মিলিয়ে)। প্রতিটি নবায়নে
// rotation: পুরোনো token বাতিল হয়ে নতুন আসে, চুরি হওয়া পুরোনো token
// আবার ব্যবহার হলে তা আর চলবে না।
import { createHash, randomBytes } from 'node:crypto';

export const REFRESH_TOKEN_DAYS = 30;

export function hashRefreshToken(raw) {
  return createHash('sha256').update(String(raw || ''), 'utf8').digest('hex');
}

export function generateRefreshToken() {
  return randomBytes(48).toString('base64url');
}

export async function issueRefreshToken(db, userId) {
  const raw = generateRefreshToken();
  await db.query(
    `INSERT INTO refresh_tokens (user_id, token_hash, expires_at)
     VALUES ($1, $2, NOW() + ($3 || ' days')::interval)`,
    [userId, hashRefreshToken(raw), String(REFRESH_TOKEN_DAYS)]
  );
  return raw;
}

/**
 * বৈধ refresh token ঘুরিয়ে নতুন জোড়া দেওয়ার তথ্য ফেরত দেয়।
 * অবৈধ/মেয়াদোত্তীর্ণ/বাতিল/নিষ্ক্রিয় অ্যাকাউন্টে null।
 */
export async function rotateRefreshToken(db, raw) {
  const token = String(raw || '').trim();
  if (token.length < 32 || token.length > 512) return null;
  const found = await db.query(
    `SELECT rt.id, rt.user_id, u.username, u.employee_code, u.profile, u.email
     FROM refresh_tokens rt
     JOIN app_users u ON u.id = rt.user_id
     WHERE rt.token_hash = $1 AND rt.revoked_at IS NULL
       AND rt.expires_at > NOW() AND u.is_active = TRUE`,
    [hashRefreshToken(token)]
  );
  if (!found.rowCount) return null;
  const row = found.rows[0];
  // Rotation: পুরোনোটা আগে বাতিল; সমান্তরাল দ্বিতীয় ব্যবহারে
  // revoked_at শর্তে দ্বিতীয়টি আটকাবে।
  const revoked = await db.query(
    `UPDATE refresh_tokens SET revoked_at = NOW(), last_used_at = NOW()
     WHERE id = $1 AND revoked_at IS NULL RETURNING id`,
    [row.id]
  );
  if (!revoked.rowCount) return null;
  const refreshToken = await issueRefreshToken(db, row.user_id);
  return {
    userId: row.user_id,
    refreshToken,
    user: {
      id: row.user_id, username: row.username,
      employeeCode: row.employee_code, email: row.email || null,
      profile: row.profile
    }
  };
}

export async function revokeRefreshToken(db, raw) {
  const token = String(raw || '').trim();
  if (token.length < 32 || token.length > 512) return false;
  const q = await db.query(
    `UPDATE refresh_tokens SET revoked_at = NOW()
     WHERE token_hash = $1 AND revoked_at IS NULL RETURNING id`,
    [hashRefreshToken(token)]
  );
  return q.rowCount > 0;
}

export async function revokeAllRefreshTokens(db, userId) {
  await db.query(
    `UPDATE refresh_tokens SET revoked_at = NOW()
     WHERE user_id = $1 AND revoked_at IS NULL`,
    [userId]
  );
}
