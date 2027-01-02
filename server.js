import 'dotenv/config';
import { readFile } from 'node:fs/promises';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import pg from 'pg';
import webpush from 'web-push';
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getMessaging } from 'firebase-admin/messaging';
import { timingSafeEqual, createCipheriv, createDecipheriv, createHash, randomBytes } from 'node:crypto';
import { gzipSync } from 'node:zlib';
import { loginIdentifier, registerTaqwaAuth } from './taqwa-auth.js';
import {
  validateSmartRegistration, publicSmartUser, registerSmartRecovery,
  generateRecoveryCode, normalizeRecoveryCode
} from './smart-salary-auth.js';
import {
  issueRefreshToken, rotateRefreshToken, revokeRefreshToken,
  revokeAllRefreshTokens
} from './auth-refresh.js';

const { Pool } = pg;

// Required Render environment variables. Never put real secrets in this file.
const required = ['DATABASE_URL', 'JWT_SECRET', 'ADMIN_USERNAME', 'ADMIN_PASSWORD_HASH', 'APP_ORIGIN'];
for (const key of required) {
  if (!process.env[key]?.trim()) throw new Error(`Missing environment variable: ${key}`);
}
if (process.env.JWT_SECRET.length < 32) throw new Error('JWT_SECRET must be at least 32 characters');

// Keep the production Netlify origin explicitly allowed as well as any configured origins.
// This prevents browser 'Failed to fetch' errors when APP_ORIGIN was entered with a stale URL.
const allowedOrigins = new Set([
  ...process.env.APP_ORIGIN.split(',').map(v => v.trim()).filter(Boolean),
  'https://khanronysalaryapp.netlify.app',
  'https://smart-salary-frontend-914.onrender.com',
  'capacitor://localhost',
  'https://localhost',
  'http://localhost'
]);
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.DATABASE_SSL === 'false' ? false : { rejectUnauthorized: true },
  max: Number(process.env.DB_POOL_MAX || 10),
  idleTimeoutMillis: 30000,
  connectionTimeoutMillis: 10000
});
pool.on('error', err => console.error('POSTGRES_POOL_ERROR:', { code: err.code || 'UNKNOWN', message: err.message }));

const app = express();
// Short, shareable APK link. The release URL remains the single source of truth.
app.get('/d', (_req, res) => res.redirect(302, 'https://github.com/ronykhan0914/smart-salary-app-download/releases/latest/download/Smart-Salary.apk'));
app.disable('x-powered-by');
app.set('trust proxy', 1);
app.use(helmet());
app.use(cors({
  origin(origin, callback) {
    if (!origin || allowedOrigins.has(origin)) return callback(null, true);
    return callback(new Error('Origin not allowed by CORS'));
  },
  methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization']
}));
app.use((req, res, next) => {
  // API responses can contain salary and identity data: never let shared caches retain them.
  if (req.path.startsWith('/api/')) res.setHeader('Cache-Control', 'no-store, private');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  next();
});
app.use(express.json({ limit: '2mb', strict: true, type: 'application/json' }));

// A global ceiling protects database-backed endpoints; authentication endpoints
// additionally have their own stricter failure-focused limiter below.
const apiLimit = rateLimit({ windowMs: 15 * 60 * 1000, limit: 600, standardHeaders: true, legacyHeaders: false });
app.use('/api', apiLimit);

// Return a readable API error for rejected origins and malformed requests.
app.use((err, _req, res, next) => {
  if (err && /Origin not allowed by CORS/.test(err.message || '')) {
    return res.status(403).json({ error: 'এই সাইট থেকে API ব্যবহারের অনুমতি নেই (CORS)।' });
  }
  return next(err);
});

// Safe, idempotent schema bootstrap: schema.sql only creates missing tables,
// adds missing columns/indexes and backfills email; it never drops user data.
let schemaReady = false;
let schemaInitPromise = null;
async function ensureSchema() {
  if (schemaReady) return true;
  if (!schemaInitPromise) {
    schemaInitPromise = (async () => {
      try {
        const sql = await readFile(new URL('./schema.sql', import.meta.url), 'utf8');
        await pool.query(sql);
        await pool.query(
          `INSERT INTO admin_accounts(username,password_hash,is_active,is_superadmin)
           VALUES($1,$2,TRUE,TRUE)
           ON CONFLICT(username) DO NOTHING`,
          [String(process.env.ADMIN_USERNAME).trim().toLowerCase(), process.env.ADMIN_PASSWORD_HASH]
        );
        schemaReady = true;
        console.log('DATABASE_SCHEMA_READY');
        return true;
      } catch (err) {
        logDbError('SCHEMA_BOOTSTRAP_ERROR', err);
        return false;
      } finally {
        schemaInitPromise = null;
      }
    })();
  }
  return schemaInitPromise;
}
// All API operations except health wait until the safe migration has completed.
app.use('/api', async (req, res, next) => {
  if (req.path === '/health') return next();
  if (!(await ensureSchema())) return res.status(503).json({ error: 'ডাটাবেস প্রস্তুত করা যাচ্ছে না; কিছুক্ষণ পর আবার চেষ্টা করুন' });
  return next();
});

const authLimit = rateLimit({ windowMs: 15 * 60 * 1000, limit: 20, standardHeaders: true, legacyHeaders: false, skipSuccessfulRequests: true });
const adminRecoveryLimit = rateLimit({ windowMs: 15 * 60 * 1000, limit: 5, standardHeaders: true, legacyHeaders: false });
// Allow normal workplace groups to register without a tiny shared-IP signup ceiling.
const registerLimit = rateLimit({ windowMs: 60 * 60 * 1000, limit: 40, standardHeaders: true, legacyHeaders: false, skipSuccessfulRequests: true });
const sign = (claims, expiresIn = '12h') => jwt.sign(claims, process.env.JWT_SECRET, { expiresIn });
const asyncRoute = fn => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
const isEmail = value => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
const asObject = value => value && typeof value === 'object' && !Array.isArray(value) ? value : {};
// Compared against when an account does not exist, so login timing does not
// reveal whether a username is registered (audit S2).
const dummyPasswordHashPromise = bcrypt.hash(randomBytes(24).toString('hex'), 12).catch(() => '');
async function passwordMatches(password, storedHash) {
  const hash = storedHash || await dummyPasswordHashPromise;
  if (!hash) return false;
  try { return Boolean(storedHash) && await bcrypt.compare(password, hash); } catch { return false; }
}
// Dead push endpoints: FCM codes that mean the token itself is unusable.
// invalid-argument can also mean a bad payload, so it only counts when the
// message blames the registration token (audit notification M3).
function isDeadPushError(err) {
  if ([404, 410].includes(err?.statusCode)) return true;
  const code = String(err?.code || err?.errorInfo?.code || '');
  if (/registration-token-not-registered|invalid-registration-token|sender-id-mismatch|mismatched-credential/i.test(code)) return true;
  return /invalid-argument/i.test(code) && /registration token|invalid[^.]*token|token[^.]*invalid/i.test(String(err?.message || ''));
}

async function bearer(req, res, next) {
  try {
    const header = req.headers.authorization || '';
    const match = header.match(/^Bearer\s+(.+)$/i);
    if (!match) return res.status(401).json({ error: 'অনুমোদন প্রয়োজন' });
    req.claims = jwt.verify(match[1], process.env.JWT_SECRET, { algorithms: ['HS256'] });
    if (req.claims.role === 'user') {
      const q = await pool.query('SELECT is_active FROM app_users WHERE id = $1', [req.claims.sub]);
      if (!q.rowCount || !q.rows[0].is_active) {
        return res.status(403).json({ error: 'এই অ্যাকাউন্টটি নিষ্ক্রিয়। Admin-এর সঙ্গে যোগাযোগ করুন।' });
      }
    } else if (req.claims.role === 'admin') {
      const q = await pool.query('SELECT is_active, is_superadmin FROM admin_accounts WHERE id = $1', [req.claims.sub]);
      if (!q.rowCount || !q.rows[0].is_active) return res.status(403).json({ error: 'এই Admin অ্যাকাউন্টটি নিষ্ক্রিয়' });
      // Super Admin status comes from the database, not only the token claim,
      // so a demotion takes effect immediately (audit S1).
      req.claims.superadmin = Boolean(q.rows[0].is_superadmin);
    } else if (req.claims.role === 'taqwa-user' && req.claims.app === 'taqwa') {
      // তাকওয়া (আলাদা অ্যাপ) টোকেন শুধু /api/taqwa/* পথে চলবে; Smart
      // Salary-র কোনো পথে এই টোকেন দিয়ে ঢোকা যাবে না।
      if (!req.path.startsWith('/api/taqwa/')) {
        return res.status(403).json({ error: 'এই হিসাবটি তাকওয়া অ্যাপের; Smart Salary-তে চলবে না' });
      }
      const q = await pool.query('SELECT is_active FROM taqwa_users WHERE id = $1', [req.claims.sub]);
      if (!q.rowCount || !q.rows[0].is_active) {
        return res.status(403).json({ error: 'এই অ্যাকাউন্টটি নিষ্ক্রিয়।' });
      }
    } else {
      // Tokens minted for other purposes (e.g. Drive OAuth state) must not
      // pass as API credentials (audit S1).
      return res.status(401).json({ error: 'অনুমোদন প্রয়োজন' });
    }
    return next();
  } catch (err) {
    if (err.name === 'JsonWebTokenError' || err.name === 'TokenExpiredError') {
      // ক্লায়েন্ট token_expired পেলে refresh token দিয়ে নবায়ন করে
      // একবার আবার চেষ্টা করে; অন্য 401-এ সরাসরি লগইন চায়।
      return res.status(401).json({
        error: 'অনুমোদন প্রয়োজন',
        code: err.name === 'TokenExpiredError' ? 'token_expired' : 'unauthorized'
      });
    }
    console.error('AUTH_CHECK_ERROR:', { code: err.code || 'UNKNOWN', message: err.message });
    return res.status(503).json({ error: 'অনুমোদন যাচাই করা যাচ্ছে না' });
  }
}
async function adminOnly(req, res, next) {
  const denied = 'দুঃখিত! এই বিভাগে প্রবেশের অনুমতি আপনার নেই। শুধুমাত্র অনুমোদিত অ্যাডমিন প্রবেশ করতে পারবেন।';
  if (req.claims?.role !== 'admin' || !req.claims?.sub) return res.status(403).json({ error: denied });
  try {
    const active = await pool.query('SELECT id FROM admin_accounts WHERE id=$1 AND is_active=TRUE LIMIT 1', [req.claims.sub]);
    if (!active.rowCount) return res.status(403).json({ error: denied });
    req.adminId = active.rows[0].id;
    return next();
  } catch (err) {
    logDbError('ADMIN_AUTHORIZATION_CHECK', err);
    return res.status(503).json({ error: 'অ্যাডমিন অনুমতি যাচাই করা যাচ্ছে না। পরে আবার চেষ্টা করুন।' });
  }
}
async function logAdminActivity(req, action, targetType, targetId, details = {}) {
  try {
    await pool.query(
      "INSERT INTO app_settings_audit(setting_key,setting_value,changed_by) VALUES('admin_activity',$1::jsonb,$2)",
      [JSON.stringify({action:String(action).slice(0,80),targetType:String(targetType||'system').slice(0,40),targetId:targetId==null?null:String(targetId).slice(0,80),details,ip:String(req.headers['x-forwarded-for']||req.ip||'').slice(0,120),at:new Date().toISOString()}),req.claims?.sub||null]
    );
  } catch (err) { logDbError('ADMIN_ACTIVITY_LOG',err); }
}
function logDbError(label, err) {
  // Do not log passwords, tokens, SQL parameters, or DATABASE_URL.
  console.error(`${label}:`, {
    code: err.code || 'UNKNOWN', constraint: err.constraint || null,
    table: err.table || null, column: err.column || null,
    message: err.message || 'Unknown database error'
  });
}
function dbErrorResponse(res, err, fallback) {
  if (err.code === '23505') return res.status(409).json({ error: 'এই ইমেইল বা ইউজারনেম আগে থেকেই ব্যবহৃত হচ্ছে' });
  if (err.code === '23503') return res.status(400).json({ error: 'সংশ্লিষ্ট অ্যাকাউন্ট পাওয়া যায়নি' });
  if (err.code === '42P01' || err.code === '42703') return res.status(503).json({ error: 'ডাটাবেসের Schema প্রস্তুত নেই। schema.sql প্রয়োগ করতে হবে।' });
  return res.status(500).json({ error: fallback });
}

app.get('/api/health', asyncRoute(async (_req, res) => {
  try {
    if (!(await ensureSchema())) return res.status(503).json({ ok: false, service: 'smart-salary-api', database: 'schema_not_ready' });
    await pool.query('SELECT id, username, employee_code, password_hash, profile, email, recovery_question, recovery_answer_hash, recovery_code_hash, is_active, created_at, updated_at FROM app_users LIMIT 0');
    await pool.query('SELECT user_id, payload, updated_at FROM user_data LIMIT 0');
    await pool.query('SELECT id, email, name, password_hash, is_active FROM taqwa_users LIMIT 0');
    await pool.query('SELECT user_id, payload, updated_at FROM taqwa_user_data LIMIT 0');
    await pool.query('SELECT user_id, storage_key, payload, revision, updated_at FROM user_sync_state LIMIT 0');
    await pool.query('SELECT id, user_id, operation_id, storage_key, created_at FROM user_sync_operations LIMIT 0');
    // Verify notification schema too; ensureSchema applies these additive tables safely.
    await pool.query('SELECT id, user_id, endpoint, subscription FROM push_subscriptions LIMIT 0');
    await pool.query('SELECT id, user_id, token_hash, expires_at, revoked_at FROM refresh_tokens LIMIT 0');
    await pool.query('SELECT id, kind, content_date, content_key, title, arabic, translation, reference, source_url, source_name, transliteration, footnotes FROM daily_notifications LIMIT 0');
    await pool.query('SELECT daily_id, endpoint, sent_at FROM push_delivery_log LIMIT 0');
    return res.json({ ok: true, service: 'smart-salary-api', database: 'ready', notifications: 'ready' });
  } catch (err) {
    logDbError('HEALTH_CHECK_ERROR', err);
    return res.status(503).json({ ok: false, service: 'smart-salary-api', database: 'schema_not_ready' });
  }
}));

// নতুন হিসাব ইমেইল + পাসওয়ার্ডে (2027-01-02): ইমেইলই লগইন পরিচয়,
// আলাদা ইউজারনেম লাগে না; কর্মী/কার্ড নম্বর প্রোফাইলের তথ্য মাত্র।
// পুরোনো অ্যাপ username পাঠালে তা সংরক্ষিত হয়, যাতে বিদ্যমান
// ইউজারনেম লগইন না ভাঙে। Registration is atomic: either both
// account and empty backup row are saved, or neither is.
app.post('/api/auth/register', registerLimit, asyncRoute(async (req, res) => {
  const body = asObject(req.body);
  const rawProfile = asObject(body.profile);
  // Only known profile fields are stored; credential-like or arbitrary keys
  // sent directly to the API are dropped, and sizes are bounded (audit U2/M3).
  const profile = {};
  for (const key of ['name', 'ename', 'email', 'id', 'desig', 'company', 'dept', 'grade', 'doj', 'div', 'sec', 'sub', 'unit', 'floor', 'line']) {
    if (typeof rawProfile[key] === 'string') profile[key] = rawProfile[key].slice(0, 300);
  }
  for (const key of ['days', 'present', 'salaryTotal', 'pfRate', 'pfDed', 'otRate', 'adj', 'attB', 'shiftB', 'busDed', 'fundDed']) {
    const value = Number(rawProfile[key]);
    if (Number.isFinite(value) && Math.abs(value) <= 100000000) profile[key] = value;
  }
  if (rawProfile.e && typeof rawProfile.e === 'object' && !Array.isArray(rawProfile.e)) {
    profile.e = {};
    for (const key of ['basic', 'house', 'medical', 'travel', 'food']) {
      const value = Number(rawProfile.e[key]);
      profile.e[key] = Number.isFinite(value) && Math.abs(value) <= 100000000 ? value : 0;
    }
  }
  if (Array.isArray(rawProfile.hist)) {
    profile.hist = rawProfile.hist.filter(row => row && typeof row === 'object' && !Array.isArray(row)).slice(0, 600);
  }
  if (Buffer.byteLength(JSON.stringify(profile), 'utf8') > 262144) {
    return res.status(400).json({ error: 'প্রোফাইলের তথ্য খুব বড়' });
  }
  const checked = validateSmartRegistration(body, profile.email);
  if (checked.error) return res.status(400).json({ error: checked.error });
  const { email, username, employeeCode, password, recoveryQuestion, recoveryAnswer } = checked;
  profile.termsAcceptedAt = new Date().toISOString();
  profile.termsVersion = '2026-12-19';
  // পুনরুদ্ধার প্রশ্ন দিলে কোড তৈরি হয় ও একবার ফেরত যায়; পুরোনো
  // অ্যাপ প্রশ্ন পাঠায় না, তাদের ফোনের স্থানীয় কোডই আগের মতো থাকে।
  const recoveryCode = recoveryQuestion ? generateRecoveryCode() : null;

  let client;
  try {
    const [passwordHash, answerHash, codeHash] = await Promise.all([
      bcrypt.hash(password, 12),
      recoveryAnswer ? bcrypt.hash(recoveryAnswer, 12) : Promise.resolve(null),
      recoveryCode ? bcrypt.hash(normalizeRecoveryCode(recoveryCode), 12) : Promise.resolve(null)
    ]);
    client = await pool.connect();
    await client.query('BEGIN');
    const inserted = await client.query(
      `INSERT INTO app_users (username, employee_code, password_hash, profile, email,
                              recovery_question, recovery_answer_hash, recovery_code_hash)
       VALUES ($1, $2, $3, $4::jsonb, $5, $6, $7, $8)
       RETURNING id, username, employee_code, email, profile`,
      [username, employeeCode, passwordHash,
       JSON.stringify({ ...profile, email }), email,
       recoveryQuestion || null, answerHash, codeHash]
    );
    const user = inserted.rows[0];
    await client.query('INSERT INTO user_data (user_id, payload) VALUES ($1, $2::jsonb)', [user.id, '{}']);
    await client.query('COMMIT');
    notifyAdminsOfNewAccount(user).catch(err => console.warn('ADMIN_NEW_ACCOUNT_PUSH_ERROR:', err.message || String(err)));
    return res.status(201).json({
      token: sign({ sub: user.id, role: 'user', app: 'smart-salary' }),
      user: publicSmartUser(user),
      ...(recoveryCode ? { recoveryCode } : {})
    });
  } catch (err) {
    if (client) { try { await client.query('ROLLBACK'); } catch (_) {} }
    // Idempotent retry protection: if the first request committed but its response
    // was lost (mobile network/app closed), a retry with the same email and
    // password returns the already-created account instead of making the user
    // believe registration failed or creating duplicates. নতুন পুনরুদ্ধার
    // কোড দেওয়া হয় না, কারণ আগেরটাই কার্যকর আছে।
    if (err.code === '23505') {
      try {
        const existing = await pool.query(
          'SELECT id, username, employee_code, email, password_hash, profile, is_active FROM app_users WHERE email = $1',
          [email]
        );
        if (existing.rowCount && existing.rows[0].is_active &&
            await bcrypt.compare(password, existing.rows[0].password_hash)) {
          const user = existing.rows[0];
          return res.status(200).json({
            recovered: true,
            token: sign({ sub: user.id, role: 'user', app: 'smart-salary' }),
            user: publicSmartUser(user)
          });
        }
        if (existing.rowCount) {
          return res.status(409).json({
            error: 'এই ইমেইল দিয়ে আগেই হিসাব আছে। লগইন করুন, অথবা পাসওয়ার্ড ভুলে গেলে পুনরুদ্ধার করুন।'
          });
        }
        if (username) {
          const byUsername = await pool.query(
            'SELECT id FROM app_users WHERE username = $1', [username]);
          if (byUsername.rowCount) {
            return res.status(409).json({ error: 'এই ইউজারনেম আগে থেকেই ব্যবহৃত হচ্ছে' });
          }
        }
      } catch (recoveryError) {
        logDbError('REGISTER_RETRY_RECOVERY_ERROR', recoveryError);
      }
    }
    logDbError('REGISTER_ERROR', err);
    return dbErrorResponse(res, err, 'সার্ভারে হিসাব তৈরি করা যায়নি');
  } finally {
    if (client) client.release();
  }
}));

app.post('/api/auth/login', authLimit, asyncRoute(async (req, res) => {
  const body = asObject(req.body);
  // ইউজারনেম অথবা ইমেইল — দুটো দিয়েই লগইন চলবে (username বা email ক্ষেত্রে)।
  const identifier = loginIdentifier(body);
  const password = String(body.password || '');
  if (!identifier || !password || password.length > 200) return res.status(400).json({ error: 'সঠিক ইউজারনেম/ইমেইল ও পাসওয়ার্ড দিন' });
  const column = identifier.kind === 'email' ? 'email' : 'username';
  const q = await pool.query(
    `SELECT id, username, employee_code, password_hash, profile, email, is_active FROM app_users WHERE ${column} = $1`,
    [identifier.value]
  );
  if (!q.rowCount || !q.rows[0].is_active || !(await passwordMatches(password, q.rowCount ? q.rows[0].password_hash : ''))) {
    return res.status(401).json({ error: 'ইউজারনেম/ইমেইল বা পাসওয়ার্ড সঠিক নয়' });
  }
  const user = q.rows[0];
  // "মনে রাখুন" না দিলে refresh token দেওয়া হয় না: access token-এর
  // ১২ ঘণ্টা মেয়াদ শেষ হলেই আবার লগইন লাগবে (মূল session নিয়ম)।
  const refreshToken = body.remember === false
    ? null : await issueRefreshToken(pool, user.id);
  return res.json({ token: sign({ sub: user.id, role: 'user', app: 'smart-salary' }), refreshToken, user: publicSmartUser(user) });
}));

// Access JWT (১২ ঘণ্টা) মেয়াদ শেষ হলে refresh token (৩০ দিন, rotation)
// দিয়ে নতুন জোড়া; পাসওয়ার্ড সংরক্ষণ/পাঠানো লাগে না।
app.post('/api/auth/refresh', authLimit, asyncRoute(async (req, res) => {
  const rotated = await rotateRefreshToken(pool, req.body?.refreshToken);
  if (!rotated) {
    return res.status(401).json({
      error: 'সেশন মেয়াদ শেষ। আবার লগইন করুন।', code: 'refresh_expired'
    });
  }
  return res.json({
    token: sign({ sub: rotated.userId, role: 'user', app: 'smart-salary' }),
    refreshToken: rotated.refreshToken,
    user: publicSmartUser({
      id: rotated.user.id, username: rotated.user.username,
      employee_code: rotated.user.employeeCode,
      email: rotated.user.email, profile: rotated.user.profile
    })
  });
}));

// লগআউটে এই ডিভাইসের refresh token সার্ভারেও বাতিল হয়।
app.post('/api/auth/logout', asyncRoute(async (req, res) => {
  await revokeRefreshToken(pool, req.body?.refreshToken);
  return res.json({ ok: true });
}));

app.post('/api/auth/change-password', bearer, authLimit, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const currentPassword = String(req.body?.currentPassword || '');
  const newPassword = String(req.body?.newPassword || '');
  if (!currentPassword || currentPassword.length > 200 || newPassword.length < 8 ||
      newPassword.length > 200 || Buffer.byteLength(newPassword, 'utf8') > 72) {
    return res.status(400).json({ error: 'বর্তমান পাসওয়ার্ড এবং ৮–৭২ বাইটের নতুন পাসওয়ার্ড দিন' });
  }
  const q = await pool.query('SELECT password_hash FROM app_users WHERE id = $1 AND is_active = TRUE', [req.claims.sub]);
  if (!q.rowCount || !(await bcrypt.compare(currentPassword, q.rows[0].password_hash))) {
    return res.status(401).json({ error: 'বর্তমান পাসওয়ার্ড সঠিক নয়' });
  }
  const passwordHash = await bcrypt.hash(newPassword, 12);
  const updated = await pool.query('UPDATE app_users SET password_hash = $1, updated_at = NOW() WHERE id = $2 AND is_active = TRUE RETURNING id', [passwordHash, req.claims.sub]);
  if (!updated.rowCount) return res.status(404).json({ error: 'অ্যাকাউন্ট পাওয়া যায়নি' });
  // পাসওয়ার্ড বদলালে অন্য ডিভাইসের refresh token বাতিল; এই ডিভাইসের
  // জন্য নতুন জোড়া ফেরত যায় যাতে হঠাৎ লগআউট না হয়।
  await revokeAllRefreshTokens(pool, req.claims.sub);
  const refreshToken = await issueRefreshToken(pool, req.claims.sub);
  return res.json({
    ok: true, message: 'পাসওয়ার্ড পরিবর্তন হয়েছে',
    token: sign({ sub: req.claims.sub, role: 'user', app: 'smart-salary' }),
    refreshToken
  });
}));

// Smart Salary পাসওয়ার্ড পুনরুদ্ধার: ইমেইল/ইউজারনেম + প্রশ্নের উত্তর
// অথবা পুনরুদ্ধার কোড (smart-salary-auth.js)।
registerSmartRecovery(app, {
  pool, bcrypt, sign, bearer, authLimit, asyncRoute, loginIdentifier,
  revokeAllRefreshTokens
});

// তাকওয়া (আলাদা অ্যাপ) মেইল লগইন/নিবন্ধন/পুনরুদ্ধার ও নিজস্ব ডেটা —
// taqwa-auth.js-এ; হিসাব ও ডেটা Smart Salary থেকে সম্পূর্ণ আলাদা টেবিলে।
registerTaqwaAuth(app, {
  pool, bcrypt, sign, bearer, authLimit, registerLimit, asyncRoute, passwordMatches, logDbError
});

app.get('/api/me', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const q = await pool.query('SELECT id, COALESCE(username, email) AS username, COALESCE(employee_code, profile->>\'id\', \'\') AS employee_code, profile, email, created_at FROM app_users WHERE id = $1', [req.claims.sub]);
  if (!q.rowCount) return res.status(404).json({ error: 'হিসাব পাওয়া যায়নি' });
  return res.json(q.rows[0]);
}));

app.patch('/api/profile', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const incoming = asObject(req.body?.profile);
  const allowedProfileKeys = new Set(['email', 'name', 'ename', 'desig', 'employeeCode']);
  const profile = Object.fromEntries(Object.entries(incoming).filter(([key]) => allowedProfileKeys.has(key)));
  if (Object.keys(profile).length !== Object.keys(incoming).length) return res.status(400).json({ error: 'প্রোফাইলের কিছু তথ্য পরিবর্তনের অনুমতি নেই' });
  for (const [key, value] of Object.entries(profile)) {
    if (typeof value !== 'string' || value.length > (key === 'email' ? 254 : 160)) return res.status(400).json({ error: 'প্রোফাইলের তথ্য সঠিক নয়' });
  }
  const email = String(profile.email || '').trim().toLowerCase();
  const employeeCode = String(profile.employeeCode || '').trim();
  if (!isEmail(email) || email.length > 254) return res.status(400).json({ error: 'সঠিক ইমেইল প্রয়োজন' });
  if (employeeCode.length > 80) return res.status(400).json({ error: 'কর্মী কোড সর্বোচ্চ ৮০ অক্ষরের হতে পারে' });
  try {
    const q = await pool.query(
      `UPDATE app_users SET email = $1,
       employee_code = COALESCE(NULLIF($2, ''), employee_code),
       profile = profile || $3::jsonb, updated_at = NOW()
       WHERE id = $4 RETURNING id`,
      [email, employeeCode, JSON.stringify({ ...profile, email }), req.claims.sub]
    );
    if (!q.rowCount) return res.status(404).json({ error: 'হিসাব পাওয়া যায়নি' });
    return res.json({ ok: true });
  } catch (err) {
    logDbError('PROFILE_UPDATE_ERROR', err);
    return dbErrorResponse(res, err, 'প্রোফাইল আপডেট করা যায়নি');
  }
}));

app.put('/api/sync', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const payload = req.body?.payload;
  let serialized;
  try { serialized = JSON.stringify(payload); } catch { serialized = ''; }
  if (!payload || typeof payload !== 'object' || Array.isArray(payload) || !serialized || Buffer.byteLength(serialized, 'utf8') > 1500000) {
    return res.status(400).json({ error: 'ব্যাকআপ ডেটা সঠিক নয় বা খুব বড়' });
  }
  await pool.query(
    `INSERT INTO user_data (user_id, payload, updated_at) VALUES ($1, $2::jsonb, NOW())
     ON CONFLICT (user_id) DO UPDATE SET payload = EXCLUDED.payload, updated_at = NOW()`,
    [req.claims.sub, serialized]
  );
  return res.json({ ok: true, updatedAt: new Date().toISOString() });
}));

const SYNC_ENTITY_KEYS=new Set(['rec','day','leave','fund','calendarHolidays','namaz','profile','idCard','photo']);
function mergeSyncRows(existing,incoming,keyFn){
 const map=new Map();
 const validRow=row=>row&&typeof row==='object'&&!Array.isArray(row);
 (Array.isArray(existing)?existing:[]).filter(validRow).forEach(row=>map.set(String(keyFn(row)),row));
 (Array.isArray(incoming)?incoming:[]).filter(validRow).forEach(row=>{
  const key=String(keyFn(row)),prior=map.get(key);
  // A stale device syncing late must not overwrite a newer edit of the same row.
  if(prior&&Number(row?._ssUpdatedAt)>0&&Number(prior?._ssUpdatedAt)>Number(row._ssUpdatedAt))return;
  map.set(key,row);
 });
 return [...map.values()];
}
function mergeOfflineSyncPayload(key,existing,incoming){
 const prior=existing??(key==='namaz'?{}:Array.isArray(incoming)||['rec','day','leave'].includes(key)?[]:{});
 if(['rec','day','leave'].includes(key)){
  const rows=Array.isArray(incoming)?incoming:(Array.isArray(incoming?.items)?incoming.items:[]);
  const keyFn=key==='rec'?x=>String(x.y)+'-'+String(x.m):key==='day'?x=>String(x.d):x=>String(x.id);
  const merged=mergeSyncRows(prior,rows,keyFn),deleted=new Set((Array.isArray(incoming?.deletedKeys)?incoming.deletedKeys:[]).map(String)),deletedAt=Number(incoming?.deletedAt)||0;
  return merged.filter(row=>!deleted.has(String(keyFn(row)))||(deletedAt>0&&Number(row?._ssUpdatedAt)>deletedAt));
 }
 if(key==='namaz'){
  const a=asObject(prior),b=asObject(incoming),goalsA=asObject(a.goals),goalsB=asObject(b.goals),ramadanA=asObject(a.ramadanPlan),ramadanB=asObject(b.ramadanPlan);
  const days={...asObject(a.days),...asObject(b.days)},deletedDays=new Set((b.__deletedDays||[]).map(String));deletedDays.forEach(d=>delete days[d]);
  const qada=mergeSyncRows(a.qada,b.qada,x=>String(x.id)),deletedQada=new Set((b.__deletedQada||[]).map(String));
  const mergedQada=qada.filter(x=>!deletedQada.has(String(x.id)));
  const daily={...asObject(goalsA.daily),...asObject(goalsB.daily)},deletedDaily=new Set((b.__deletedGoalDays||[]).map(String));deletedDaily.forEach(d=>delete daily[d]);
  const planDays={...asObject(ramadanA.days),...asObject(ramadanB.days)},deletedPlan=new Set((b.__deletedRamadanDays||[]).map(String));deletedPlan.forEach(d=>delete planDays[d]);
  const mergedGoals={...goalsA,...goalsB,daily},mergedRamadan={...ramadanA,...ramadanB,days:planDays},result={...a,...b,days,qada:mergedQada,goals:mergedGoals,ramadanPlan:mergedRamadan};
  (Array.isArray(b.__deletedTopLevel)?b.__deletedTopLevel:[]).forEach(k=>delete result[String(k)]);
  (Array.isArray(goalsB.__deletedKeys)?goalsB.__deletedKeys:[]).forEach(k=>delete mergedGoals[String(k)]);
  (Array.isArray(ramadanB.__deletedKeys)?ramadanB.__deletedKeys:[]).forEach(k=>delete mergedRamadan[String(k)]);
  ['__deletedDays','__deletedQada','__deletedGoalDays','__deletedRamadanDays','__deletedTopLevel'].forEach(k=>delete result[k]);
  delete mergedGoals.__deletedKeys;delete mergedRamadan.__deletedKeys;
  return result;
 }
 if(['fund','calendarHolidays','profile'].includes(key)){
  const merged={...asObject(prior),...asObject(incoming)},deleted=new Set((incoming?.__deletedKeys||[]).map(String));deleted.forEach(k=>delete merged[k]);delete merged.__deletedKeys;return merged;
 }
 return incoming;
}
async function readOfflineSyncState(userId){
 const q=await pool.query('SELECT storage_key,payload,revision,updated_at FROM user_sync_state WHERE user_id=$1 ORDER BY storage_key',[userId]);
 const revision=await pool.query('SELECT COALESCE(MAX(id),0) AS revision FROM user_sync_operations WHERE user_id=$1',[userId]);
 return {state:q.rows,revision:Number(revision.rows[0]?.revision||0),updatedAt:q.rows.reduce((v,x)=>!v||new Date(x.updated_at)>new Date(v)?x.updated_at:v,null)};
}
app.get('/api/sync/operations',bearer,asyncRoute(async(req,res)=>{
 if(req.claims.role!=='user')return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
 const result=await readOfflineSyncState(req.claims.sub);
 res.setHeader('Cache-Control','no-store, private');
 return res.json({ok:true,...result});
}));
app.post('/api/sync/operations',bearer,asyncRoute(async(req,res)=>{
 if(req.claims.role!=='user')return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
 const operations=req.body?.operations;
 if(!Array.isArray(operations)||operations.length<1||operations.length>12)return res.status(400).json({error:'সিঙ্ক অপারেশনের সংখ্যা সঠিক নয়'});
 const client=await pool.connect();
 try{
  await client.query('BEGIN');
  await client.query('SELECT pg_advisory_xact_lock($1::bigint)',[req.claims.sub]);
  for(const op of operations){
   const operationId=String(op?.operationId||''),entity=String(op?.entity||'');
   if(!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(operationId)||!SYNC_ENTITY_KEYS.has(entity))throw Object.assign(new Error('সিঙ্ক অপারেশনের পরিচয় বা ধরন সঠিক নয়'),{status:400});
   const payload=op.payload;
   if(payload===undefined||(payload===null&&!['idCard','photo'].includes(entity))||(payload!==null&&typeof payload!=='object'&&typeof payload!=='string'))throw Object.assign(new Error('সিঙ্ক ডেটা সঠিক নয়'),{status:400});
   // Shape-check per entity so one malformed row cannot poison every later
   // sync with a 500 rollback (audit calculation M9).
   const badShape=()=>{
     if(['rec','day','leave'].includes(entity))return !(Array.isArray(payload)||(payload&&typeof payload==='object'&&Array.isArray(payload.items)));
     if(['fund','calendarHolidays','profile','namaz'].includes(entity))return !(payload&&typeof payload==='object'&&!Array.isArray(payload));
     return !(payload===null||typeof payload==='string');
   };
   if(badShape())throw Object.assign(new Error('সিঙ্ক ডেটার গঠন সঠিক নয়'),{status:400});
   const serialized=JSON.stringify(payload);
   if(!serialized||Buffer.byteLength(serialized,'utf8')>1500000)throw Object.assign(new Error('সিঙ্ক ডেটা ১.৫ MB সীমা অতিক্রম করেছে'),{status:413});
   const claimed=await client.query('INSERT INTO user_sync_operations(user_id,operation_id,storage_key) VALUES($1,$2,$3) ON CONFLICT(user_id,operation_id) DO NOTHING RETURNING id',[req.claims.sub,operationId,entity]);
   if(!claimed.rowCount)continue;
   const prior=await client.query('SELECT payload FROM user_sync_state WHERE user_id=$1 AND storage_key=$2 FOR UPDATE',[req.claims.sub,entity]);
   const merged=mergeOfflineSyncPayload(entity,prior.rowCount?prior.rows[0].payload:null,payload);
   await client.query('INSERT INTO user_sync_state(user_id,storage_key,payload,revision,updated_at) VALUES($1,$2,$3::jsonb,1,NOW()) ON CONFLICT(user_id,storage_key) DO UPDATE SET payload=EXCLUDED.payload,revision=user_sync_state.revision+1,updated_at=NOW()',[req.claims.sub,entity,JSON.stringify(merged)]);
  }
  await client.query('COMMIT');
 }catch(error){await client.query('ROLLBACK');throw error}
 finally{client.release()}
 const result=await readOfflineSyncState(req.claims.sub);
 res.setHeader('Cache-Control','no-store, private');
 return res.json({ok:true,...result});
}));

app.get('/api/restore', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'অনুমতি নেই' });
  const q = await pool.query('SELECT payload, updated_at FROM user_data WHERE user_id = $1', [req.claims.sub]);
  return res.json(q.rows[0] || { payload: {} });
}));

app.post('/api/admin/recover', adminRecoveryLimit, asyncRoute(async (req, res) => {
  const username = String(req.body?.username || '').trim().toLowerCase();
  const recoveryCode = String(req.body?.recoveryCode || '');
  const newPassword = String(req.body?.newPassword || '');
  const configuredCode = String(process.env.ADMIN_RECOVERY_CODE || '');
  if (!configuredCode || configuredCode.length < 32) {
    return res.status(503).json({ error: 'Admin Recovery এখনো সার্ভারে নিরাপদভাবে কনফিগার করা হয়নি।' });
  }
  if (!username || username.length > 80 || !recoveryCode || recoveryCode.length > 256 ||
      newPassword.length < 10 || newPassword.length > 200 || Buffer.byteLength(newPassword, 'utf8') > 72) {
    return res.status(400).json({ error: 'ইউজারনেম, Recovery Code এবং কমপক্ষে ১০ অক্ষরের নতুন পাসওয়ার্ড দিন।' });
  }
  const supplied = Buffer.from(recoveryCode, 'utf8');
  const expected = Buffer.from(configuredCode, 'utf8');
  const codeValid = supplied.length === expected.length && timingSafeEqual(supplied, expected);
  if (!codeValid) return res.status(401).json({ error: 'Recovery তথ্য সঠিক নয়।' });
  const q = await pool.query('SELECT id FROM admin_accounts WHERE username=$1 AND is_superadmin=TRUE AND is_active=TRUE', [username]);
  if (!q.rowCount) return res.status(401).json({ error: 'Recovery তথ্য সঠিক নয়।' });
  const hash = await bcrypt.hash(newPassword, 12);
  await pool.query('UPDATE admin_accounts SET password_hash=$1,updated_at=NOW() WHERE id=$2', [hash, q.rows[0].id]);
  return res.json({ ok: true, message: 'Admin পাসওয়ার্ড পুনরুদ্ধার হয়েছে। এখন নতুন পাসওয়ার্ড দিয়ে লগইন করুন।' });
}));

app.post('/api/admin/login', authLimit, asyncRoute(async (req, res) => {
  const body = asObject(req.body);
  const username = String(body.username || '').trim().toLowerCase();
  const password = String(body.password || '');
  if (!/^[a-z0-9._@-]{3,80}$/.test(username) || !password || password.length > 200) return res.status(400).json({ error: 'Admin পরিচয় সঠিক নয়' });
  const q = await pool.query('SELECT id,username,password_hash,is_active,is_superadmin FROM admin_accounts WHERE username=$1', [username]);
  if (!q.rowCount || !q.rows[0].is_active || !(await passwordMatches(password, q.rowCount ? q.rows[0].password_hash : ''))) return res.status(401).json({ error: 'Admin পরিচয় সঠিক নয়' });
  const a = q.rows[0];
  return res.json({ token: sign({ sub: a.id, role: 'admin', superadmin: a.is_superadmin }, '30m'), expiresIn: 1800, admin: { id: a.id, username: a.username, isSuperadmin: a.is_superadmin } });
}));

app.get('/api/admin/me', bearer, adminOnly, asyncRoute(async (req, res) => {
  const q = await pool.query('SELECT id,username,is_superadmin,is_active FROM admin_accounts WHERE id=$1', [req.claims.sub]);
  if (!q.rowCount) return res.status(404).json({error:'Admin পাওয়া যায়নি'});
  return res.json({admin:{id:q.rows[0].id,username:q.rows[0].username,isSuperadmin:q.rows[0].is_superadmin,isActive:q.rows[0].is_active}});
}));

app.get('/api/admin/users', bearer, adminOnly, asyncRoute(async (req, res) => {
  const page = Math.max(1, Math.min(100000, Number.parseInt(req.query.page,10)||1));
  const limit = Math.max(1, Math.min(50, Number.parseInt(req.query.limit,10)||20));
  const qtext = String(req.query.q||'').trim().slice(0,100);
  const status = ['active','disabled'].includes(req.query.status) ? req.query.status : 'all';
  const pattern = '%' + qtext.replace(/[\\%_]/g, ch => '\\' + ch) + '%';
  const where = `WHERE ($1='' OR username ILIKE $2 ESCAPE '\\' OR employee_code ILIKE $2 ESCAPE '\\' OR COALESCE(email,'') ILIKE $2 ESCAPE '\\' OR id::text ILIKE $2 ESCAPE '\\') AND ($3='all' OR ($3='active' AND is_active=TRUE) OR ($3='disabled' AND is_active=FALSE))`;
  const args=[qtext,pattern,status];
  const count=await pool.query(`SELECT COUNT(*)::int AS total FROM app_users ${where}`,args);
  const rows=await pool.query(`SELECT id,COALESCE(username,email) AS username,COALESCE(employee_code,profile->>'id','') AS employee_code,email,is_active,created_at FROM app_users ${where} ORDER BY created_at DESC,id DESC LIMIT $4 OFFSET $5`,[...args,limit,(page-1)*limit]);
  return res.json({users:rows.rows,total:count.rows[0].total,page,limit,totalPages:Math.max(1,Math.ceil(count.rows[0].total/limit))});
}));

app.get('/api/admin/admins', bearer, adminOnly, asyncRoute(async (req,res)=>{
  if(!req.claims.superadmin) return res.status(403).json({error:'শুধু Super Admin এই অংশ ব্যবহার করতে পারবেন'});
  const q=await pool.query('SELECT id,username,is_active,is_superadmin,created_at FROM admin_accounts ORDER BY is_superadmin DESC,created_at ASC');
  return res.json({admins:q.rows});
}));
app.post('/api/admin/admins', bearer, adminOnly, asyncRoute(async (req,res)=>{
  if(!req.claims.superadmin) return res.status(403).json({error:'শুধু Super Admin নতুন Admin তৈরি করতে পারবেন'});
  const username=String(req.body?.username||'').trim().toLowerCase();
  const password=String(req.body?.password||'');
  if(!/^[a-z0-9._-]{3,80}$/.test(username)||password.length<10||password.length>200||Buffer.byteLength(password,'utf8')>72)
    return res.status(400).json({error:'ইউজারনেম ৩–৮০ অক্ষর এবং পাসওয়ার্ড কমপক্ষে ১০ অক্ষরের দিন'});
  try{
    const hash=await bcrypt.hash(password,12);
    const q=await pool.query('INSERT INTO admin_accounts(username,password_hash,is_active,is_superadmin) VALUES($1,$2,TRUE,FALSE) RETURNING id,username,is_active,created_at',[username,hash]);
    await logAdminActivity(req,'admin_created','admin',q.rows[0].id,{username:q.rows[0].username});
    return res.status(201).json({admin:q.rows[0]});
  }catch(err){if(err.code==='23505')return res.status(409).json({error:'এই Admin ইউজারনেম আগে থেকেই আছে'});throw err;}
}));
app.patch('/api/admin/admins/:id/status', bearer, adminOnly, asyncRoute(async (req,res)=>{
  if(!req.claims.superadmin) return res.status(403).json({error:'শুধু Super Admin এই পরিবর্তন করতে পারবেন'});
  if(!/^\\d+$/.test(req.params.id)||typeof req.body?.active!=='boolean')return res.status(400).json({error:'তথ্য সঠিক নয়'});
  if(String(req.claims.sub)===req.params.id&&req.body.active===false)return res.status(400).json({error:'নিজের Admin অ্যাকাউন্ট বন্ধ করা যাবে না'});
  const q=await pool.query('UPDATE admin_accounts SET is_active=$1,updated_at=NOW() WHERE id=$2 AND is_superadmin=FALSE RETURNING id,username,is_active',[req.body.active,req.params.id]);
  if(!q.rowCount)return res.status(404).json({error:'সাধারণ Admin পাওয়া যায়নি'});
  await logAdminActivity(req,'admin_status_changed','admin',q.rows[0].id,{active:q.rows[0].is_active,username:q.rows[0].username});
  return res.json({admin:q.rows[0]});
}));
// Super Admin can reset another ordinary Admin's password.
app.post('/api/admin/admins/:id/password', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!req.claims.superadmin) return res.status(403).json({ error: 'শুধু Super Admin এই পরিবর্তন করতে পারবেন' });
  if (!/^\d+$/.test(req.params.id) || String(req.claims.sub) === req.params.id)
    return res.status(400).json({ error: 'অন্য Admin-এর সঠিক ID দিন; নিজের পাসওয়ার্ড Security থেকে বদলান' });
  const password = String(req.body?.newPassword || '');
  if (password.length < 10 || password.length > 200 || Buffer.byteLength(password, 'utf8') > 72)
    return res.status(400).json({ error: 'নতুন পাসওয়ার্ড কমপক্ষে ১০ অক্ষরের হতে হবে' });
  const hash = await bcrypt.hash(password, 12);
  const q = await pool.query('UPDATE admin_accounts SET password_hash=$1,updated_at=NOW() WHERE id=$2 AND is_superadmin=FALSE RETURNING id,username', [hash, req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'সাধারণ Admin পাওয়া যায়নি' });
  await logAdminActivity(req,'admin_password_reset','admin',q.rows[0].id,{username:q.rows[0].username});
  return res.json({ ok: true, message: 'Admin পাসওয়ার্ড রিসেট হয়েছে', admin: q.rows[0] });
}));

app.post('/api/admin/change-password', bearer, adminOnly, authLimit, asyncRoute(async(req,res)=>{
  const current=String(req.body?.currentPassword||''), next=String(req.body?.newPassword||'');
  if(!current||current.length>200||next.length<10||next.length>200||Buffer.byteLength(next,'utf8')>72)
    return res.status(400).json({error:'বর্তমান পাসওয়ার্ড এবং কমপক্ষে ১০ অক্ষরের নতুন পাসওয়ার্ড দিন'});
  const q=await pool.query('SELECT password_hash FROM admin_accounts WHERE id=$1 AND is_active=TRUE',[req.claims.sub]);
  if(!q.rowCount||!(await bcrypt.compare(current,q.rows[0].password_hash)))return res.status(401).json({error:'বর্তমান পাসওয়ার্ড সঠিক নয়'});
  const hash=await bcrypt.hash(next,12);
  await pool.query('UPDATE admin_accounts SET password_hash=$1,updated_at=NOW() WHERE id=$2',[hash,req.claims.sub]);
  await logAdminActivity(req,'admin_own_password_changed','admin',req.claims.sub,{});
  return res.json({ok:true,message:'Admin পাসওয়ার্ড পরিবর্তন হয়েছে; আবার লগইন করুন'});
}));


// Public read-only configuration for the provisional RMG salary calculator.
// Shared fixed allowances for new employee registration. Existing profiles are not changed.
const DEFAULT_SIGNUP_ALLOWANCES={version:1,medical:0,transport:0,food:0,houseRentRate:0.5};
app.get('/api/public/signup-salary-allowances',asyncRoute(async(_req,res)=>{
  const q=await pool.query("SELECT setting_value,updated_at FROM app_settings WHERE setting_key='signup_salary_allowances'");
  return res.json({config:q.rows[0]?.setting_value||DEFAULT_SIGNUP_ALLOWANCES,updatedAt:q.rows[0]?.updated_at||null});
}));
app.get('/api/admin/signup-salary-allowances',bearer,adminOnly,asyncRoute(async(_req,res)=>{
  const [current,history]=await Promise.all([
    pool.query("SELECT setting_value,updated_at FROM app_settings WHERE setting_key='signup_salary_allowances'"),
    pool.query("SELECT setting_value,changed_at FROM app_settings_audit WHERE setting_key='signup_salary_allowances' ORDER BY changed_at DESC LIMIT 10")
  ]);
  return res.json({config:current.rows[0]?.setting_value||DEFAULT_SIGNUP_ALLOWANCES,updatedAt:current.rows[0]?.updated_at||null,history:history.rows});
}));
app.put('/api/admin/signup-salary-allowances',bearer,adminOnly,asyncRoute(async(req,res)=>{
  const c=req.body?.config,num=v=>Number.isFinite(Number(v))&&Number(v)>=0&&Number(v)<=1000000;
  if(!c||!['medical','transport','food'].every(k=>num(c[k])))
    return res.status(400).json({error:'চিকিৎসা, গাড়ি ও খাদ্য ভাতার সঠিক পরিমাণ লিখুন (০ থেকে ১০,০০,০০০)'});
  const clean={version:1,medical:Number(c.medical),transport:Number(c.transport),food:Number(c.food),houseRentRate:0.5};
  const client=await pool.connect();
  try{
    await client.query('BEGIN');
    await client.query("INSERT INTO app_settings_audit(setting_key,setting_value,changed_by) SELECT 'signup_salary_allowances',setting_value,$1 FROM app_settings WHERE setting_key='signup_salary_allowances'",[req.claims.sub]);
    await client.query("INSERT INTO app_settings(setting_key,setting_value,updated_by,updated_at) VALUES('signup_salary_allowances',$1::jsonb,$2,NOW()) ON CONFLICT(setting_key) DO UPDATE SET setting_value=EXCLUDED.setting_value,updated_by=EXCLUDED.updated_by,updated_at=NOW()",[JSON.stringify(clean),req.claims.sub]);
    await client.query('COMMIT');
  }catch(e){await client.query('ROLLBACK');throw e}finally{client.release()}
  await logAdminActivity(req,'signup_allowances_updated','signup_salary_allowances',null,{medical:clean.medical,transport:clean.transport,food:clean.food});
  return res.json({ok:true,config:clean,message:'নতুন হিসাবের জন্য সবার ভাতা সংরক্ষণ হয়েছে'});
}));

app.get('/api/public/salary-calculator', asyncRoute(async (_req,res)=>{
  const q=await pool.query("SELECT setting_value,updated_at FROM app_settings WHERE setting_key='rmg_salary_calculator'");
  if(!q.rowCount)return res.status(503).json({error:'বেতন সূত্র এখনো প্রস্তুত নয়'});
  return res.json({config:q.rows[0].setting_value,updatedAt:q.rows[0].updated_at});
}));
app.get('/api/admin/salary-calculator', bearer, adminOnly, asyncRoute(async (_req,res)=>{
  const [current,history]=await Promise.all([
    pool.query("SELECT setting_value,updated_at FROM app_settings WHERE setting_key='rmg_salary_calculator'"),
    pool.query("SELECT setting_value,changed_at FROM app_settings_audit WHERE setting_key='rmg_salary_calculator' ORDER BY changed_at DESC LIMIT 10")
  ]);
  return res.json({config:current.rows[0]?.setting_value||null,updatedAt:current.rows[0]?.updated_at||null,history:history.rows});
}));
app.put('/api/admin/salary-calculator', bearer, adminOnly, asyncRoute(async (req,res)=>{
  const c=req.body?.config;
  const num=v=>Number.isFinite(Number(v))&&Number(v)>=0;
  if(!c||typeof c!=='object'||!c.grades||!c.allowances||
     !['1','2','3','4','5'].every(k=>num(c.grades[k]))||
     !['medical','food','transport'].every(k=>num(c.allowances[k]))||
     !num(c.houseRentRate)||Number(c.houseRentRate)>2||
     !num(c.otMultiplier)||Number(c.otMultiplier)>5||
     !num(c.otDivisor)||Number(c.otDivisor)<1||Number(c.otDivisor)>1000||
     !/^\d{4}-\d{2}-\d{2}$/.test(String(c.effectiveDate||''))||
     !['provisional','gazette'].includes(c.status))
    return res.status(400).json({error:'সূত্রের তথ্য সঠিক নয়; সব গ্রেড, ভাতা, হার ও কার্যকর তারিখ যাচাই করুন'});
  const clean={version:1,effectiveDate:c.effectiveDate,status:c.status,grades:Object.fromEntries(['1','2','3','4','5'].map(k=>[k,Number(c.grades[k])])),allowances:Object.fromEntries(['medical','food','transport'].map(k=>[k,Number(c.allowances[k])])),houseRentRate:Number(c.houseRentRate),otMultiplier:Number(c.otMultiplier),otDivisor:Number(c.otDivisor),note:String(c.note||'').slice(0,300)};
  const client=await pool.connect();
  try{
    await client.query('BEGIN');
    await client.query("INSERT INTO app_settings_audit(setting_key,setting_value,changed_by) SELECT 'rmg_salary_calculator',setting_value,$1 FROM app_settings WHERE setting_key='rmg_salary_calculator'",[req.claims.sub]);
    await client.query("INSERT INTO app_settings(setting_key,setting_value,updated_by,updated_at) VALUES('rmg_salary_calculator',$1::jsonb,$2,NOW()) ON CONFLICT(setting_key) DO UPDATE SET setting_value=EXCLUDED.setting_value,updated_by=EXCLUDED.updated_by,updated_at=NOW()",[JSON.stringify(clean),req.claims.sub]);
    await client.query('COMMIT');
  }catch(e){await client.query('ROLLBACK');throw e}finally{client.release()}
  await logAdminActivity(req,'salary_formula_updated','salary_formula',null,{effectiveDate:clean.effectiveDate,status:clean.status,version:clean.version});
  return res.json({ok:true,config:clean,message:'বেতন সূত্র সংরক্ষণ হয়েছে'});
}));

app.get('/api/admin/activity', bearer, adminOnly, asyncRoute(async (req,res)=>{
  const limit=Math.max(1,Math.min(100,Number.parseInt(req.query.limit,10)||50));
  const q=await pool.query(
    "SELECT a.id,a.setting_value,a.changed_at,ad.username AS admin_username FROM app_settings_audit a LEFT JOIN admin_accounts ad ON ad.id=a.changed_by WHERE a.setting_key='admin_activity' ORDER BY a.changed_at DESC LIMIT $1",
    [limit]
  );
  return res.json({events:q.rows});
}));

app.get('/api/admin/stats', bearer, adminOnly, asyncRoute(async (_req, res) => {
  const counts = await pool.query(
    `SELECT COUNT(*)::int AS total,
      COUNT(*) FILTER (WHERE is_active)::int AS active,
      COUNT(*) FILTER (WHERE NOT is_active)::int AS disabled,
      COUNT(*) FILTER (WHERE created_at >= date_trunc('month', NOW()))::int AS this_month
     FROM app_users`
  );
  const recent = await pool.query('SELECT id, COALESCE(username, email) AS username, COALESCE(employee_code, profile->>\'id\', \'\') AS employee_code, email, is_active, created_at FROM app_users ORDER BY created_at DESC LIMIT 100');
  return res.json({ counts: counts.rows[0], recentUsers: recent.rows });
}));

app.patch('/api/admin/users/:id/status', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (typeof req.body?.active !== 'boolean') return res.status(400).json({ error: 'active true/false দিতে হবে' });
  const q = await pool.query('UPDATE app_users SET is_active = $1, updated_at = NOW() WHERE id = $2 RETURNING id, is_active', [req.body.active, req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'ব্যবহারকারী পাওয়া যায়নি' });
  await logAdminActivity(req,'user_status_changed','user',q.rows[0].id,{active:q.rows[0].is_active});
  return res.json({ ok: true, user: q.rows[0] });
}));

// Admin-assisted user password reset; user data and salary records remain untouched.
app.post('/api/admin/users/:id/password', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  const password = String(req.body?.newPassword || '');
  if (password.length < 8 || password.length > 200 || Buffer.byteLength(password, 'utf8') > 72)
    return res.status(400).json({ error: 'নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের এবং সর্বোচ্চ ৭২ বাইটের হতে হবে' });
  const hash = await bcrypt.hash(password, 12);
  const q = await pool.query('UPDATE app_users SET password_hash=$1,updated_at=NOW() WHERE id=$2 RETURNING id,username', [hash, req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'ব্যবহারকারী পাওয়া যায়নি' });
  await logAdminActivity(req,'user_password_reset','user',q.rows[0].id,{username:q.rows[0].username});
  return res.json({ ok: true, message: 'ব্যবহারকারীর পাসওয়ার্ড রিসেট হয়েছে', user: q.rows[0] });
}));

app.post('/api/admin/users/:id/reset', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (req.body?.confirm !== 'RESET_USER_DATA') return res.status(400).json({ error: 'নিশ্চিতকরণ টোকেন মেলেনি' });
  await pool.query('DELETE FROM user_data WHERE user_id = $1', [req.params.id]);
  await logAdminActivity(req,'user_data_reset','user',req.params.id,{});
  return res.json({ ok: true, message: 'ব্যবহারকারীর সার্ভার ব্যাকআপ মুছে দেওয়া হয়েছে; অ্যাকাউন্ট রাখা হয়েছে' });
}));

app.post('/api/admin/users/:id/delete', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (req.body?.confirm !== 'DELETE_USER_ACCOUNT') return res.status(400).json({ error: 'নিশ্চিতকরণ টোকেন মেলেনি' });
  const q = await pool.query('DELETE FROM app_users WHERE id = $1 RETURNING id', [req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'ব্যবহারকারী পাওয়া যায়নি' });
  await logAdminActivity(req,'user_account_deleted','user',q.rows[0].id,{});
  return res.json({ ok: true, message: 'সার্ভার অ্যাকাউন্ট ও তার ডেটা মুছে দেওয়া হয়েছে' });
}));


// ===== Daily Quran and Sahih Hadith Web Push =====
const vapidReady = Boolean(process.env.VAPID_PUBLIC_KEY && process.env.VAPID_PRIVATE_KEY && process.env.VAPID_SUBJECT);
if (vapidReady) webpush.setVapidDetails(process.env.VAPID_SUBJECT, process.env.VAPID_PUBLIC_KEY, process.env.VAPID_PRIVATE_KEY);
let firebaseAdminApp = null;
try {
  if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim()) {
    const serviceAccount = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON);
    firebaseAdminApp = getApps().length ? getApps()[0] : initializeApp({ credential: cert(serviceAccount) });
  }
} catch (err) {
  console.error('FCM_CONFIG_ERROR:', err.message || 'Invalid Firebase service account JSON');
}
const fcmReady = Boolean(firebaseAdminApp);
async function notifyAdminsOfNewAccount(user) {
  const subs = await pool.query(
    `SELECT aps.endpoint, aps.subscription
     FROM admin_push_subscriptions aps
     JOIN admin_accounts aa ON aa.id = aps.admin_id
     WHERE aa.is_active = TRUE`
  );
  const profile = asObject(user.profile);
  const displayName = String(profile.name || profile.ename || user.username || user.email || '').slice(0, 80);
  const employeeCode = String(user.employee_code || '').slice(0, 80);
  const payload = {
    title: 'Smart Salary · নতুন হিসাব খোলা হয়েছে',
    body: displayName + ' নামে নতুন ব্যবহারকারী নিবন্ধিত হয়েছেন' + (employeeCode ? ' · কার্ড/কর্মী নম্বর: ' + employeeCode : ''),
    url: '/admin.html?page=users',
    kind: 'new-user-registration',
    tag: 'smart-salary-new-user-' + user.id
  };
  let sent = 0, failed = 0;
  for (const row of subs.rows) {
    try { await deliverPush(row, payload, 86400); sent++; }
    catch (err) {
      failed++;
      if (isDeadPushError(err)) {
        await pool.query('DELETE FROM admin_push_subscriptions WHERE endpoint=$1', [row.endpoint]);
      }
      console.warn('ADMIN_REGISTRATION_PUSH_DELIVERY_FAILED:', {
        endpointPrefix: String(row.endpoint).slice(0, 24),
        code: err.code || err.errorInfo?.code || null,
        status: err.statusCode || err.httpErrorCode || null,
        message: err.message || String(err)
      });
    }
  }
  console.log('ADMIN_REGISTRATION_PUSH_RESULT:', { userId: user.id, subscribers: subs.rowCount, sent, failed });
  return { subscribers: subs.rowCount, sent, failed };
}

async function deliverPush(row, payload, ttl = 86400) {
  if (String(row.endpoint).startsWith('fcm:')) {
    if (!fcmReady) throw new Error('FCM service account is not configured');
    const sub = asObject(row.subscription), token = String(sub.token || '');
    if (!token) throw new Error('FCM token missing');
    const data = Object.fromEntries(Object.entries(payload).map(([k,v]) => [k, String(v ?? '')]));
    return getMessaging(firebaseAdminApp).send({
      token,
      notification: { title: String(payload.title || 'Smart Salary App'), body: String(payload.body || '') },
      data,
      android: { priority: 'high', ttl: Math.min(Math.max(Number(ttl) || 0, 0), 28 * 86400) * 1000, collapseKey: String(payload.tag || payload.kind || 'smart-salary').slice(0, 64), notification: { channelId: 'daily-islamic', sound: 'default' } }
    });
  }
  if (!vapidReady) throw new Error('Web Push is not configured');
  return webpush.sendNotification(row.subscription, JSON.stringify(payload), { TTL: ttl });
}

app.post('/api/admin/push/subscribe', bearer, adminOnly, asyncRoute(async(req,res)=>{
  const sub = asObject(req.body?.subscription), keys = asObject(sub.keys), endpoint = String(sub.endpoint || '');
  if (!vapidReady) return res.status(503).json({error:'Admin Web Push চালু করতে Render-এ VAPID key কনফিগার করতে হবে'});
  if (!endpoint.startsWith('https://') || endpoint.length > 2048 ||
      typeof keys.p256dh !== 'string' || typeof keys.auth !== 'string' ||
      keys.p256dh.length > 256 || keys.auth.length > 256)
    return res.status(400).json({error:'Admin Push subscription সঠিক নয়'});
  const saved = await pool.query(
    `INSERT INTO admin_push_subscriptions(admin_id,endpoint,subscription,updated_at)
     VALUES($1,$2,$3::jsonb,NOW())
     ON CONFLICT(endpoint) DO UPDATE SET subscription=EXCLUDED.subscription,updated_at=NOW()
     WHERE admin_push_subscriptions.admin_id=EXCLUDED.admin_id RETURNING id`,
    [req.adminId, endpoint, JSON.stringify({endpoint,keys,expirationTime:sub.expirationTime ?? null})]
  );
  if (!saved.rowCount) return res.status(409).json({error:'এই ডিভাইসের নোটিফিকেশন অন্য অ্যাকাউন্টে চালু আছে'});
  return res.status(201).json({ok:true});
}));
app.post('/api/admin/push/native-subscribe', bearer, adminOnly, asyncRoute(async(req,res)=>{
  const token = String(req.body?.token || '').trim();
  if (!fcmReady) return res.status(503).json({error:'Firebase Admin service account সার্ভারে কনফিগার করা নেই'});
  if (token.length < 20 || token.length > 4096 || !/^[A-Za-z0-9:_-]+$/.test(token))
    return res.status(400).json({error:'FCM token সঠিক নয়'});
  const endpoint = 'fcm:' + token;
  const saved = await pool.query(
    `INSERT INTO admin_push_subscriptions(admin_id,endpoint,subscription,updated_at)
     VALUES($1,$2,$3::jsonb,NOW())
     ON CONFLICT(endpoint) DO UPDATE SET subscription=EXCLUDED.subscription,updated_at=NOW()
     WHERE admin_push_subscriptions.admin_id=EXCLUDED.admin_id RETURNING id`,
    [req.adminId, endpoint, JSON.stringify({token})]
  );
  if (!saved.rowCount) return res.status(409).json({error:'এই ডিভাইসের নোটিফিকেশন অন্য অ্যাকাউন্টে চালু আছে'});
  return res.status(201).json({ok:true});
}));
app.delete('/api/admin/push/subscribe', bearer, adminOnly, asyncRoute(async(req,res)=>{
  const endpoint = String(req.body?.endpoint || '');
  if (!endpoint.startsWith('https://') && !endpoint.startsWith('fcm:'))
    return res.status(400).json({error:'Admin Push endpoint সঠিক নয়'});
  await pool.query('DELETE FROM admin_push_subscriptions WHERE admin_id=$1 AND endpoint=$2',[req.adminId,endpoint]);
  return res.json({ok:true});
}));

app.get('/api/push/public-key', (_req, res) => {
  if (!vapidReady) return res.status(503).json({ error: 'নোটিফিকেশন সার্ভার প্রস্তুত নয়' });
  return res.json({ publicKey: process.env.VAPID_PUBLIC_KEY });
});

app.post('/api/push/subscribe', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const sub = asObject(req.body?.subscription), keys = asObject(sub.keys), endpoint = String(sub.endpoint || '');
  if (!endpoint.startsWith('https://') || endpoint.length > 2048 || typeof keys.p256dh !== 'string' || typeof keys.auth !== 'string' || keys.p256dh.length > 256 || keys.auth.length > 256)
    return res.status(400).json({ error: 'Push subscription সঠিক নয়' });
  const saved = await pool.query("INSERT INTO push_subscriptions(user_id,endpoint,subscription,updated_at) VALUES($1,$2,$3::jsonb,NOW()) ON CONFLICT(endpoint) DO UPDATE SET subscription=EXCLUDED.subscription,updated_at=NOW() WHERE push_subscriptions.user_id=EXCLUDED.user_id RETURNING id",
    [req.claims.sub, endpoint, JSON.stringify({endpoint,keys,expirationTime:sub.expirationTime ?? null})]);
  if (!saved.rowCount) return res.status(409).json({ error: 'এই ডিভাইসের নোটিফিকেশন অন্য অ্যাকাউন্টে চালু আছে; আগের অ্যাকাউন্ট থেকে বন্ধ করে আবার চেষ্টা করুন' });
  return res.status(201).json({ok:true});
}));

app.delete('/api/push/subscribe', bearer, asyncRoute(async (req,res) => {
  if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
  const endpoint=String(req.body?.endpoint||'');
  if(!endpoint.startsWith('https://')||endpoint.length>2048) return res.status(400).json({error:'Endpoint সঠিক নয়'});
  await pool.query('DELETE FROM push_subscriptions WHERE user_id=$1 AND endpoint=$2',[req.claims.sub,endpoint]);
  return res.json({ok:true});
}));

app.get('/api/push/native-status', (_req,res)=>res.json({native:true,configured:fcmReady}));
app.post('/api/push/native-subscribe', bearer, asyncRoute(async(req,res)=>{
  if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
  const token=String(req.body?.token||'').trim();
  if(token.length<20||token.length>4096||!/^[A-Za-z0-9:_-]+$/.test(token)) return res.status(400).json({error:'FCM token সঠিক নয়'});
  const endpoint='fcm:'+token;
  const saved = await pool.query("INSERT INTO push_subscriptions(user_id,endpoint,subscription,updated_at) VALUES($1,$2,$3::jsonb,NOW()) ON CONFLICT(endpoint) DO UPDATE SET subscription=EXCLUDED.subscription,updated_at=NOW() WHERE push_subscriptions.user_id=EXCLUDED.user_id RETURNING id",
    [req.claims.sub,endpoint,JSON.stringify({token,platform:'android'})]);
  if (!saved.rowCount) return res.status(409).json({error:'এই ডিভাইসের নোটিফিকেশন অন্য অ্যাকাউন্টে চালু আছে; আগের অ্যাকাউন্ট থেকে বন্ধ করে আবার চেষ্টা করুন'});
  return res.status(201).json({ok:true,configured:fcmReady});
}));
app.delete('/api/push/native-subscribe', bearer, asyncRoute(async(req,res)=>{
  if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
  const token=String(req.body?.token||'').trim();
  if(token.length<20||token.length>4096) return res.status(400).json({error:'FCM token সঠিক নয়'});
  await pool.query('DELETE FROM push_subscriptions WHERE user_id=$1 AND endpoint=$2',[req.claims.sub,'fcm:'+token]);
  return res.json({ok:true});
}));

const adminPushTestLimit=rateLimit({windowMs:5*60*1000,limit:1,standardHeaders:true,legacyHeaders:false});
app.post('/api/admin/push/test',bearer,adminOnly,adminPushTestLimit,asyncRoute(async(req,res)=>{
  if(!vapidReady&&!fcmReady) return res.status(503).json({error:'নোটিফিকেশন সার্ভার প্রস্তুত নয়'});
  const subs=await pool.query('SELECT endpoint,subscription FROM push_subscriptions');
  let sent=0,failed=0,expired=0;
  const payload={title:'Smart Salary App · Test Notification',body:'নোটিফিকেশন সংযোগ পরীক্ষা সফল হলে এই বার্তাটি দেখবেন।',url:'/daily.html?kind=quran',kind:'test',tag:'smart-salary-test-'+Date.now()};
  for(const row of subs.rows){
    try{await deliverPush(row,payload,60);sent++;}
    catch(err){failed++;if(isDeadPushError(err)){expired++;await pool.query('DELETE FROM push_subscriptions WHERE endpoint=$1',[row.endpoint]);}}
  }
  await logAdminActivity(req,'admin_push_test','push',null,{subscribers:subs.rowCount,sent,failed,expired});
  return res.json({ok:true,subscribers:subs.rowCount,sent,failed,expired});
}));



const adminPushSendLimit=rateLimit({windowMs:5*60*1000,limit:1,standardHeaders:true,legacyHeaders:false});
app.post('/api/admin/push/send',bearer,adminOnly,adminPushSendLimit,asyncRoute(async(req,res)=>{
  if(!vapidReady&&!fcmReady) return res.status(503).json({error:'নোটিফিকেশন সার্ভার প্রস্তুত নয়'});
  const title=String(req.body?.title||'').trim(),body=String(req.body?.body||'').trim(),url=String(req.body?.url||'/').trim();
  if(!title||title.length>100||!body||body.length>300) return res.status(400).json({error:'শিরোনাম (১–১০০) ও বার্তা (১–৩০০ অক্ষর) আবশ্যক'});
  if(url.length>500||(!url.startsWith('/')&&!/^https:\/\//i.test(url))) return res.status(400).json({error:'লিংকটি / দিয়ে শুরু হওয়া অ্যাপের পথ অথবা HTTPS URL হতে হবে'});
  const subs=await pool.query('SELECT endpoint,subscription FROM push_subscriptions');
  let sent=0,failed=0,expired=0;
  const payload={title,body,url,kind:'admin',tag:'smart-salary-admin-'+Date.now()};
  for(const row of subs.rows){
    try{await deliverPush(row,payload,60);sent++;}
    catch(err){failed++;if(isDeadPushError(err)){expired++;await pool.query('DELETE FROM push_subscriptions WHERE endpoint=$1',[row.endpoint]);}}
  }
  await logAdminActivity(req,'admin_push_send','push',null,{title,subscribers:subs.rowCount,sent,failed,expired});
  return res.json({ok:true,subscribers:subs.rowCount,sent,failed,expired});
}));

function dhakaDate(){
  const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Dhaka',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
  const v=Object.fromEntries(parts.map(p=>[p.type,p.value]));
  return v.year+'-'+v.month+'-'+v.day;
}
async function fetchDailyJson(url){
  const r=await fetch(url,{headers:{'User-Agent':'SmartSalaryApp/9.14'},signal:AbortSignal.timeout(15000)});
  if(!r.ok) throw new Error('Content provider HTTP '+r.status);
  return r.json();
}
const QURAN_SURAH_BN=["আল-ফাতিহা","আল-বাকারা","আলে ইমরান","আন-নিসা","আল-মায়িদা","আল-আনআম","আল-আরাফ","আল-আনফাল","আত-তাওবা","ইউনুস","হুদ","ইউসুফ","আর-রাদ","ইবরাহিম","আল-হিজর","আন-নাহল","আল-ইসরা","আল-কাহফ","মারইয়াম","ত্ব-হা","আল-আম্বিয়া","আল-হজ্জ","আল-মুমিনুন","আন-নূর","আল-ফুরকান","আশ-শুআরা","আন-নামল","আল-কাসাস","আল-আনকাবুত","আর-রূম","লুকমান","আস-সাজদাহ","আল-আহযাব","সাবা","ফাতির","ইয়াসিন","আস-সাফফাত","সোয়াদ","আয-যুমার","গাফির","ফুসসিলাত","আশ-শূরা","আয-যুখরুফ","আদ-দুখান","আল-জাসিয়া","আল-আহকাফ","মুহাম্মদ","আল-ফাতহ","আল-হুজুরাত","কাফ","আয-যারিয়াত","আত-তূর","আন-নাজম","আল-কামার","আর-রহমান","আল-ওয়াকিয়া","আল-হাদিদ","আল-মুজাদিলা","আল-হাশর","আল-মুমতাহিনা","আস-সাফ","আল-জুমুআ","আল-মুনাফিকুন","আত-তাগাবুন","আত-তালাক","আত-তাহরিম","আল-মুলক","আল-কলম","আল-হাক্কাহ","আল-মাআরিজ","নূহ","আল-জিন","আল-মুজ্জাম্মিল","আল-মুদ্দাসসির","আল-কিয়ামাহ","আল-ইনসান","আল-মুরসালাত","আন-নাবা","আন-নাযিআত","আবাসা","আত-তাকবির","আল-ইনফিতার","আল-মুতাফফিফিন","আল-ইনশিকাক","আল-বুরুজ","আত-তারিক","আল-আলা","আল-গাশিয়াহ","আল-ফজর","আল-বালাদ","আশ-শামস","আল-লাইল","আদ-দুহা","আশ-শারহ","আত-তিন","আল-আলাক","আল-কদর","আল-বাইয়িনাহ","আয-যিলযাল","আল-আদিয়াত","আল-কারিয়াহ","আত-তাকাসুর","আল-আসর","আল-হুমাযাহ","আল-ফিল","কুরাইশ","আল-মাউন","আল-কাউসার","আল-কাফিরুন","আন-নাসর","আল-মাসাদ","আল-ইখলাস","আল-ফালাক","আন-নাস"];
const QURAN_COUNTS=[7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6];
async function makeQuranItem(date){
  const day=Math.floor(Date.parse(date+'T00:00:00Z')/86400000);
  // Prefer the live translation list, but do not let a transient listing API
  // failure block the daily notification. QuranEnc publishes this Bengali key.
  let tr=null;
  try{
    const list=await fetchDailyJson('https://quranenc.com/api/v1/translations/list/bn?localization=bn');
    const arr=Array.isArray(list)?list:(list.translations||[]);
    tr=arr.find(x=>x.language_iso_code==='bn'&&x.key&&x.version)||arr.find(x=>x.key)||null;
  }catch(err){console.warn('QuranEnc Bengali list unavailable; using published key:',err.message||String(err));}
  tr=tr||{key:'bengali_zakaria',title:'বাংলা ভাষায় অনুবাদ- ড. আবূ বকর মুহাম্মাদ যাকারিয়া',version:'1.1.1'};
  const total=QURAN_COUNTS.reduce((a,b)=>a+b,0);
  for(let offset=0;offset<total;offset++){
    let n=(day+offset)%total,sura=1;
    while(n>=QURAN_COUNTS[sura-1]){n-=QURAN_COUNTS[sura-1];sura++;}
    const aya=n+1,key=sura+':'+aya;
    const old=await pool.query("SELECT 1 FROM daily_notifications WHERE kind='quran' AND content_key=$1 LIMIT 1",[key]);
    if(old.rowCount) continue;
    const data=await fetchDailyJson('https://quranenc.com/api/v1/translation/aya/'+encodeURIComponent(tr.key)+'/'+sura+'/'+aya);
    const v=data.result||data;
    if(!v.arabic_text||!v.translation) continue;
    let transliteration=String(v.transliteration||v.transliteration_text||v.transliteration_bn||'').trim();
    if(!transliteration){
      try{
        const phonetic=await fetchDailyJson('https://api.alquran.cloud/v1/ayah/'+sura+':'+aya+'/en.transliteration');
        transliteration=String(phonetic.data?.text||'').trim();
      }catch(error){console.warn('Quran transliteration provider unavailable:',error.message||String(error));}
    }
    if(!transliteration)continue;
    return {kind:'quran',date,contentKey:key,title:'আজকের কোরআনের আয়াত',arabic:v.arabic_text,transliteration,translation:v.translation,footnotes:String(v.footnotes||''),reference:'সূরা '+(QURAN_SURAH_BN[sura-1]||sura)+' ('+sura+'), আয়াত '+aya,sourceUrl:'https://quranenc.com/bn/browse/bengali_zakaria',sourceName:'QuranEnc.com · '+(tr.title||tr.key)+' · সংস্করণ '+tr.version+(transliteration?' · উচ্চারণ: AlQuran Cloud, en.transliteration':'')};
  }
  throw new Error('No unused Quran verse remains');
}
async function hydrateQuranRecord(row){
 if(!row||row.kind!=='quran')return row;
 const match=String(row.content_key||'').match(/^(\d{1,3}):(\d{1,3})$/);
 if(!match)return row;
 const sura=Number(match[1]),aya=Number(match[2]);
 let transliteration=String(row.transliteration||'').trim(),footnotes=String(row.footnotes||'');
 if(!transliteration){
  try{
   const phonetic=await fetchDailyJson('https://api.alquran.cloud/v1/ayah/'+sura+':'+aya+'/en.transliteration');
   transliteration=String(phonetic.data?.text||'').trim();
  }catch(error){console.warn('Quran transliteration backfill skipped:',error.message||String(error))}
 }
 if(!footnotes){
  try{const noteData=await fetchDailyJson('https://quranenc.com/api/v1/translation/aya/bengali_zakaria/'+sura+'/'+aya);footnotes=String((noteData.result||noteData).footnotes||'')}catch(error){console.warn('QuranEnc footnote backfill skipped:',error.message||String(error))}
 }
 const reference='সূরা '+(QURAN_SURAH_BN[sura-1]||sura)+' ('+sura+'), আয়াত '+aya;
 const sourceName=String(row.source_name||'QuranEnc.com')+(transliteration&&!String(row.source_name||'').includes('Quran.com API')?' · উচ্চারণ: AlQuran Cloud, en.transliteration':'');
 if(transliteration!==String(row.transliteration||'')||footnotes!==String(row.footnotes||'')||reference!==row.reference||sourceName!==row.source_name){
  await pool.query('UPDATE daily_notifications SET transliteration=$1,footnotes=$2,reference=$3,source_name=$4 WHERE kind=$5 AND content_date=$6',[transliteration,footnotes,reference,sourceName,row.kind,row.content_date]);
 }
 return {...row,transliteration,footnotes,reference,source_name:sourceName};
}
const hadithSectionCache=new Map();
async function fetchHadithSection(book,edition,section){
  const cacheKey=book+':'+edition+':'+section;
  if(hadithSectionCache.has(cacheKey)) return hadithSectionCache.get(cacheKey);
  const paths=[
    'https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/'+edition+'/sections/'+section+'.min.json',
    'https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/'+edition+'/sections/'+section+'.json',
    'https://raw.githubusercontent.com/fawazahmed0/hadith-api/1/editions/'+edition+'/sections/'+section+'.json'
  ];
  let lastError;
  for(const url of paths){
    try{
      const r=await fetch(url,{headers:{'User-Agent':'SmartSalaryApp/9.14'},signal:AbortSignal.timeout(12000)});
      if(!r.ok) throw new Error('Hadith CDN HTTP '+r.status);
      const data=await r.json();
      if(!Array.isArray(data.hadiths)) throw new Error('Hadith section format invalid');
      hadithSectionCache.set(cacheKey,data);
      return data;
    }catch(err){lastError=err}
  }
  throw lastError||new Error('Hadith provider unavailable');
}
async function makeHadithItem(date){
  const day=Math.floor(Date.parse(date+'T00:00:00Z')/86400000);
  const books=day%2===0?['bukhari','muslim']:['muslim','bukhari'];
  for(const book of books){
    const sectionCount=book==='bukhari'?97:56;
    const start=Math.floor(day/2)%sectionCount;
    for(let offset=0;offset<sectionCount;offset++){
      const section=((start+offset)%sectionCount)+1;
      const [bn,ar]=await Promise.all([
        fetchHadithSection(book,'ben-'+book,section),
        fetchHadithSection(book,'ara-'+book,section)
      ]);
      const arabicByNumber=new Map(ar.hadiths.map(h=>[String(h.hadithnumber),h.text]));
      const records=bn.hadiths||[];
      const recordStart=Math.abs(day+section)%Math.max(1,records.length);
      for(let n=0;n<records.length;n++){
        const h=records[(recordStart+n)%records.length];
        const arabic=arabicByNumber.get(String(h.hadithnumber));
        const translation=String(h.text||'').trim();
        if(!arabic||!translation||!String(arabic).trim()) continue;
        const key=book+':'+h.hadithnumber;
        const old=await pool.query("SELECT 1 FROM daily_notifications WHERE kind='hadith' AND content_key=$1 LIMIT 1",[key]);
        if(old.rowCount) continue;
        const name=book==='bukhari'?'সহিহ বুখারি':'সহিহ মুসলিম';
        return {kind:'hadith',date,contentKey:key,title:'আজকের সহিহ হাদিস',arabic,translation,reference:name+', হাদিস '+h.hadithnumber,sourceUrl:'https://github.com/fawazahmed0/hadith-api/tree/1/editions/'+('ben-'+book),sourceName:'Hadith API · Bengali ben-'+book+' ও Arabic ara-'+book+' edition; collection '+name};
      }
    }
  }
  throw new Error('No unused Bengali/Arabic hadith record available in Sahih collections');
}

app.post('/api/push/dispatch/update', asyncRoute(async(req,res)=>{
  const supplied=Buffer.from(String(req.get('x-push-secret')||'')), expected=Buffer.from(String(process.env.PUSH_CRON_SECRET||''));
  if(!expected.length||supplied.length!==expected.length||!timingSafeEqual(supplied,expected)) return res.status(401).json({error:'অনুমোদন নেই'});
  if(!vapidReady&&!fcmReady) return res.status(503).json({error:'Web Push বা Firebase FCM এখনো প্রস্তুত নয়'});
  const release=String(req.body?.release||'').slice(0,80);
  const apkUrl='https://smart-salary-app.onrender.com/d';
  const payload={title:'Smart Salary App · নতুন আপডেট',body:release?release+' প্রকাশিত হয়েছে। নতুন APK ডাউনলোড করতে ট্যাপ করুন।':'নতুন সংস্করণ প্রকাশিত হয়েছে। APK ডাউনলোড করতে ট্যাপ করুন।',url:apkUrl,kind:'update',tag:'smart-salary-update-'+(release||Date.now())};
  const subs=await pool.query('SELECT endpoint,subscription FROM push_subscriptions');
  // Idempotency: claim each (release, endpoint) pair before sending so a
  // workflow curl retry or re-run cannot push the same update twice.
  // push_delivery_log cannot be reused (its daily_id references
  // daily_notifications), so claims live in app_settings under a hashed key;
  // the endpoint itself is never stored in the key.
  const claimRelease=release||('unknown-'+dhakaDate());
  await pool.query("DELETE FROM app_settings WHERE setting_key LIKE 'update_push_claim:%' AND updated_at < NOW() - INTERVAL '90 days'");
  let sent=0,failed=0,expired=0,skipped=0;
  for(const row of subs.rows){
    const claimKey='update_push_claim:'+createHash('sha256').update(claimRelease+'\n'+row.endpoint).digest('hex');
    const claim=await pool.query('INSERT INTO app_settings(setting_key,setting_value,updated_at) VALUES($1,$2::jsonb,NOW()) ON CONFLICT(setting_key) DO NOTHING RETURNING setting_key',[claimKey,JSON.stringify({release:claimRelease,at:new Date().toISOString()})]);
    if(!claim.rowCount){skipped++;continue;}
    try{await deliverPush(row,payload,86400);sent++;}
    catch(err){failed++;await pool.query('DELETE FROM app_settings WHERE setting_key=$1',[claimKey]);if(isDeadPushError(err)){expired++;await pool.query('DELETE FROM push_subscriptions WHERE endpoint=$1',[row.endpoint]);}console.error('UPDATE_PUSH_FAILED:',{endpointPrefix:String(row.endpoint).slice(0,24),code:err.code||null,status:err.statusCode||null,message:err.message});}
  }
  return res.json({ok:true,kind:'update',release,sent,failed,expired,skipped,total:subs.rowCount});
}));

app.post('/api/push/dispatch/:kind', asyncRoute(async(req,res)=>{
  const supplied=Buffer.from(String(req.get('x-push-secret')||'')), expected=Buffer.from(String(process.env.PUSH_CRON_SECRET||''));
  if(!expected.length||supplied.length!==expected.length||!timingSafeEqual(supplied,expected)) return res.status(401).json({error:'অনুমোদন নেই'});
  if(!vapidReady&&!fcmReady) return res.status(503).json({error:'Web Push বা Firebase FCM এখনো প্রস্তুত নয়'});
  const kind=req.params.kind;
  if(kind!=='quran'&&kind!=='hadith') return res.status(400).json({error:'kind quran অথবা hadith হতে হবে'});
  const date=dhakaDate();
  let result=await pool.query('SELECT * FROM daily_notifications WHERE kind=$1 AND content_date=$2',[kind,date]);
  if(!result.rowCount){
    let item;
    if(kind==='quran'){
      item=await makeQuranItem(date);
    }else{
      try{
        item=await makeHadithItem(date);
      }catch(providerError){
        // Reuse a previously stored, already-validated Sahih Bukhari/Muslim entry
        // when the live content provider is unavailable. Never invent or translate text.
        const cached=await pool.query("SELECT content_key,title,arabic,translation,reference,source_url,source_name FROM daily_notifications WHERE kind='hadith' AND arabic IS NOT NULL AND translation IS NOT NULL ORDER BY content_date DESC LIMIT 1");
        if(!cached.rowCount) throw providerError;
        const c=cached.rows[0];
        item={kind:'hadith',date,contentKey:c.content_key,title:c.title,arabic:c.arabic,translation:c.translation,reference:c.reference,sourceUrl:c.source_url,sourceName:c.source_name+' · পূর্বে যাচাইকৃত সংরক্ষিত কপি'};
        console.warn('Hadith provider unavailable; using previously stored verified item:',providerError.message);
      }
    }
    const inserted=await pool.query("INSERT INTO daily_notifications(kind,content_date,content_key,title,arabic,translation,reference,source_url,source_name,transliteration,footnotes) VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11) ON CONFLICT(kind,content_date) DO NOTHING RETURNING *",
      [item.kind,item.date,item.contentKey,item.title,item.arabic,item.translation,item.reference,item.sourceUrl,item.sourceName,item.transliteration||'',item.footnotes||'']);
    result=inserted.rowCount?inserted:await pool.query('SELECT * FROM daily_notifications WHERE kind=$1 AND content_date=$2',[kind,date]);
  }
  const item=result.rows[0], subs=await pool.query("SELECT ps.endpoint,ps.subscription FROM push_subscriptions ps LEFT JOIN notification_preferences np ON np.user_id=ps.user_id WHERE CASE WHEN $1='quran' THEN COALESCE(np.quran_enabled,TRUE) ELSE COALESCE(np.hadith_enabled,TRUE) END",[kind]);
  let sent=0,failed=0,skipped=0;
  for(const row of subs.rows){
    const claim=await pool.query('INSERT INTO push_delivery_log(daily_id,endpoint) VALUES($1,$2) ON CONFLICT DO NOTHING RETURNING daily_id',[item.id,row.endpoint]);
    if(!claim.rowCount){skipped++;continue;}
    const payload={title:item.title,body:item.reference+' — '+String(item.translation).slice(0,180),url:'/daily.html?kind='+kind+'&date='+date,kind,date,tag:'daily-'+kind+'-'+date};
    try{await deliverPush(row,payload,86400);sent++;}
    catch(err){
      await pool.query('DELETE FROM push_delivery_log WHERE daily_id=$1 AND endpoint=$2',[item.id,row.endpoint]);
      if(isDeadPushError(err)) await pool.query('DELETE FROM push_subscriptions WHERE endpoint=$1',[row.endpoint]);
      console.warn('Push delivery failed:',JSON.stringify({status:err.statusCode||err.httpErrorCode||null,code:err.code||err.errorInfo?.code||null,message:err.message||String(err),details:err.errorInfo?.message||err.response?.data?.error?.message||null}));
      failed++;
    }
  }
  return res.json({ok:true,kind,date,sent,failed,skipped,subscribers:subs.rowCount});
}));

// Public daily content: strict date validation, a dedicated rate limit, and
// content creation only for today (Dhaka). Past/future dates can only read
// already-stored rows, so anonymous requests cannot force repeated external
// provider fetches and DB writes for arbitrary dates.
const dailyPublicLimit=rateLimit({windowMs:15*60*1000,limit:120,standardHeaders:true,legacyHeaders:false});
function isRealDailyDate(date){
  const m=/^(\d{4})-(\d{2})-(\d{2})$/.exec(String(date||''));
  if(!m) return false;
  const y=+m[1],mo=+m[2],d=+m[3],dt=new Date(Date.UTC(y,mo-1,d));
  if(dt.getUTCFullYear()!==y||dt.getUTCMonth()!==mo-1||dt.getUTCDate()!==d) return false;
  const today=dhakaDate();
  const diffDays=Math.round((Date.parse(date+'T00:00:00Z')-Date.parse(today+'T00:00:00Z'))/86400000);
  return diffDays<=1&&diffDays>=-366;
}
const dailyCreationInFlight=new Map();
function makeQuranItemOnce(date){
  if(!dailyCreationInFlight.has(date)){
    dailyCreationInFlight.set(date,makeQuranItem(date).finally(()=>dailyCreationInFlight.delete(date)));
  }
  return dailyCreationInFlight.get(date);
}
app.get('/api/daily/:kind/:date',dailyPublicLimit,asyncRoute(async(req,res)=>{
  const {kind,date}=req.params;
  if(!['quran','hadith'].includes(kind)||!isRealDailyDate(date)) return res.status(400).json({error:'তারিখ বা ধরন সঠিক নয়'});
  let q=await pool.query('SELECT kind,content_date,content_key,title,arabic,transliteration,translation,footnotes,reference,source_url,source_name FROM daily_notifications WHERE kind=$1 AND content_date=$2',[kind,date]);
  if(!q.rowCount&&kind==='quran'&&date===dhakaDate()){
    const item=await makeQuranItemOnce(date);
    await pool.query("INSERT INTO daily_notifications(kind,content_date,content_key,title,arabic,translation,reference,source_url,source_name,transliteration,footnotes) VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11) ON CONFLICT(kind,content_date) DO NOTHING",
      [item.kind,item.date,item.contentKey,item.title,item.arabic,item.translation,item.reference,item.sourceUrl,item.sourceName,item.transliteration||'',item.footnotes||'']);
    q=await pool.query('SELECT kind,content_date,content_key,title,arabic,transliteration,translation,footnotes,reference,source_url,source_name FROM daily_notifications WHERE kind=$1 AND content_date=$2',[kind,date]);
  }
  if(!q.rowCount) return res.status(404).json({error:'এই দিনের পাঠ এখনো তৈরি হয়নি'});
  if(kind==='quran')q.rows[0]=await hydrateQuranRecord(q.rows[0]);
  res.setHeader('Cache-Control','public, max-age=86400, stale-while-revalidate=604800');
  return res.json(q.rows[0]);
}));

app.get('/api/daily/quran/archive/:days',dailyPublicLimit,asyncRoute(async(req,res)=>{
  if(!/^\d{1,3}$/.test(String(req.params.days||''))) return res.status(400).json({error:'দিনের সংখ্যা সঠিক নয়'});
  const days=Math.max(1,Math.min(90,Number.parseInt(req.params.days,10)||45));
  const today=dhakaDate(),items=[];
  for(let offset=days-1;offset>=0;offset--){
    const d=new Date(today+'T12:00:00+06:00');d.setDate(d.getDate()-offset);
    const date=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Dhaka',year:'numeric',month:'2-digit',day:'2-digit'}).format(d);
    let q=await pool.query("SELECT kind,content_date,content_key,title,arabic,transliteration,translation,footnotes,reference,source_url,source_name FROM daily_notifications WHERE kind='quran' AND content_date=$1",[date]);
    if(!q.rowCount&&date===today){
      const item=await makeQuranItemOnce(date);
      await pool.query("INSERT INTO daily_notifications(kind,content_date,content_key,title,arabic,transliteration,translation,footnotes,reference,source_url,source_name) VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11) ON CONFLICT(kind,content_date) DO NOTHING",
        [item.kind,item.date,item.contentKey,item.title,item.arabic,item.transliteration||'',item.translation,item.footnotes||'',item.reference,item.sourceUrl,item.sourceName]);
      q=await pool.query("SELECT kind,content_date,content_key,title,arabic,transliteration,translation,footnotes,reference,source_url,source_name FROM daily_notifications WHERE kind='quran' AND content_date=$1",[date]);
    }
    if(q.rowCount)items.push(await hydrateQuranRecord(q.rows[0]));
  }
  res.setHeader('Cache-Control','public, max-age=3600, stale-while-revalidate=86400');
  return res.json({ok:true,days,items});
}));



app.get('/api/notifications/preferences',bearer,asyncRoute(async(req,res)=>{
 if(req.claims.role!=='user')return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
 const q=await pool.query('SELECT quran_enabled,hadith_enabled FROM notification_preferences WHERE user_id=$1',[req.claims.sub]);
 return res.json(q.rowCount?q.rows[0]:{quran_enabled:true,hadith_enabled:true});
}));
app.put('/api/notifications/preferences',bearer,asyncRoute(async(req,res)=>{
 if(req.claims.role!=='user')return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
 const quran=typeof req.body?.quran_enabled==='boolean'?req.body.quran_enabled:true;
 const hadith=typeof req.body?.hadith_enabled==='boolean'?req.body.hadith_enabled:true;
 const q=await pool.query('INSERT INTO notification_preferences(user_id,quran_enabled,hadith_enabled,updated_at) VALUES($1,$2,$3,NOW()) ON CONFLICT(user_id) DO UPDATE SET quran_enabled=EXCLUDED.quran_enabled,hadith_enabled=EXCLUDED.hadith_enabled,updated_at=NOW() RETURNING quran_enabled,hadith_enabled',[req.claims.sub,quran,hadith]);
 return res.json({ok:true,...q.rows[0]});
}));

// Authenticated in-app notification inbox: recent Quran/Hadith entries + latest APK release.
app.get('/api/notifications/inbox', bearer, asyncRoute(async(req,res)=>{
  if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
  const q=await pool.query(
    'SELECT kind,content_date,title,arabic,translation,reference,source_url,source_name FROM daily_notifications ORDER BY content_date DESC, kind ASC LIMIT 40'
  );
  let release=null;
  try{
    const response=await fetch('https://api.github.com/repos/ronykhan0914/smart-salary-app-download/releases/latest',{
      headers:{'Accept':'application/vnd.github+json','User-Agent':'SmartSalaryApp/1.0'},
      signal:AbortSignal.timeout(8000)
    });
    if(response.ok){
      const data=await response.json();
      const apk=(data.assets||[]).find(a=>a.name==='Smart-Salary.apk');
      if(data.tag_name&&apk?.browser_download_url){
        release={tag:data.tag_name,name:data.name||('Smart Salary App '+data.tag_name),publishedAt:data.published_at||data.created_at||null,downloadUrl:'https://smart-salary-app.onrender.com/d',releaseUrl:data.html_url||null};
      }
    }
  }catch(err){console.warn('Latest APK release lookup failed:',err.message||String(err));}
  res.setHeader('Cache-Control','no-store, private');
  return res.json({ok:true,release,items:q.rows});
}));


// ===== CENTRAL ADMIN GOOGLE DRIVE DATABASE BACKUP =====
const DRIVE_CLIENT_ID = String(process.env.GOOGLE_CLIENT_ID || '52535101689-8vokoih7ku1rdbqr63524okoqseue67n.apps.googleusercontent.com').trim();
const DRIVE_CLIENT_SECRET = String(process.env.GOOGLE_CLIENT_SECRET || '').trim();
const DRIVE_REDIRECT_URI = String(process.env.GOOGLE_REDIRECT_URI || 'https://smart-salary-app.onrender.com/api/admin/drive/callback').trim();
const DRIVE_SCOPE = 'openid email https://www.googleapis.com/auth/drive.file';
function derivedBackupKey(label) { return createHash('sha256').update(String(process.env.JWT_SECRET) + ':smart-salary:' + label).digest(); }
function sealBackupBytes(value, label) { const iv=randomBytes(12),cipher=createCipheriv('aes-256-gcm',derivedBackupKey(label),iv),encrypted=Buffer.concat([cipher.update(value),cipher.final()]);return{algorithm:'aes-256-gcm',iv:iv.toString('base64'),tag:cipher.getAuthTag().toString('base64'),data:encrypted.toString('base64')}; }
function openBackupBytes(value, label) { if(!value||value.algorithm!=='aes-256-gcm')throw new Error('Encrypted backup credential format is invalid');const d=createDecipheriv('aes-256-gcm',derivedBackupKey(label),Buffer.from(value.iv,'base64'));d.setAuthTag(Buffer.from(value.tag,'base64'));return Buffer.concat([d.update(Buffer.from(value.data,'base64')),d.final()]); }
async function readDriveBackupSettings(){const q=await pool.query("SELECT setting_value FROM app_settings WHERE setting_key='admin_drive_backup' LIMIT 1");return q.rowCount?asObject(q.rows[0].setting_value):null;}
async function saveDriveBackupSettings(value){await pool.query("INSERT INTO app_settings(setting_key,setting_value,updated_at) VALUES('admin_drive_backup',$1::jsonb,NOW()) ON CONFLICT(setting_key) DO UPDATE SET setting_value=EXCLUDED.setting_value,updated_at=NOW()",[JSON.stringify(value)]);}
async function googleDriveAccessToken(refreshToken){if(!DRIVE_CLIENT_SECRET)throw new Error('Render-এ GOOGLE_CLIENT_SECRET কনফিগার করা নেই');const form=new URLSearchParams({client_id:DRIVE_CLIENT_ID,client_secret:DRIVE_CLIENT_SECRET,refresh_token:refreshToken,grant_type:'refresh_token'});const r=await fetch('https://oauth2.googleapis.com/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:form,signal:AbortSignal.timeout(20000)});const d=await r.json().catch(()=>({}));if(!r.ok||!d.access_token)throw new Error('Google refresh token গ্রহণ করেনি: '+(d.error_description||d.error||r.status));return d.access_token;}
async function driveRequest(token,url,options={}){const r=await fetch(url,{...options,headers:{Authorization:'Bearer '+token,...(options.headers||{})},signal:AbortSignal.timeout(45000)});const raw=await r.text();let d={};try{d=raw?JSON.parse(raw):{}}catch(_){}if(!r.ok)throw new Error('Google Drive API HTTP '+r.status+': '+String(d.error?.message||raw).slice(0,300));return d;}
async function getOrCreateDriveBackupFolder(token,settings){if(settings.folderId)return settings.folderId;const q=encodeURIComponent("name='Smart Salary Backups' and mimeType='application/vnd.google-apps.folder' and trashed=false");const found=await driveRequest(token,'https://www.googleapis.com/drive/v3/files?q='+q+'&pageSize=20&fields=files(id,name)');let id=found.files?.[0]?.id;if(!id){const made=await driveRequest(token,'https://www.googleapis.com/drive/v3/files?fields=id,name',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:'Smart Salary Backups',mimeType:'application/vnd.google-apps.folder'})});id=made.id;}if(!id)throw new Error('Google Drive backup folder তৈরি হয়নি');settings.folderId=id;await saveDriveBackupSettings(settings);return id;}
function dhakaBackupStamp(){const p=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Dhaka',year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit',hourCycle:'h23'}).formatToParts(new Date());const v=Object.fromEntries(p.map(x=>[x.type,x.value]));return v.year+'-'+v.month+'-'+v.day+'_'+v.hour+'-'+v.minute+'-'+v.second;}
async function makeDatabaseSnapshot(){const client=await pool.connect();try{await client.query('BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY');const tables=await client.query("SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' ORDER BY table_name");const data={};let totalRows=0;for(const row of tables.rows){const name=String(row.table_name);if(!/^[a-zA-Z0-9_]+$/.test(name))throw new Error('Unexpected database table name');const result=await client.query('SELECT * FROM public."'+name+'"');data[name]=result.rows;totalRows+=result.rowCount;}await client.query('COMMIT');return{format:'smart-salary-postgres-json-v1',createdAt:new Date().toISOString(),timezone:'Asia/Dhaka',tableCount:tables.rowCount,rowCount:totalRows,tables:data};}catch(e){try{await client.query('ROLLBACK')}catch(_){}throw e;}finally{client.release();}}
async function runAdminDriveBackup(){const settings=await readDriveBackupSettings();if(!settings?.refreshToken)throw new Error('Admin Google Drive এখনো সংযুক্ত হয়নি');const refresh=openBackupBytes(settings.refreshToken,'drive-refresh-token').toString('utf8');const access=await googleDriveAccessToken(refresh),folder=await getOrCreateDriveBackupFolder(access,settings),snapshot=await makeDatabaseSnapshot(),compressed=gzipSync(Buffer.from(JSON.stringify(snapshot)),{level:9}),encrypted=sealBackupBytes(compressed,'database-archive'),archive=Buffer.from(JSON.stringify({format:'smart-salary-encrypted-backup-v1',createdAt:snapshot.createdAt,compression:'gzip',encryption:encrypted})),fileName='Smart-Salary-DB-'+dhakaBackupStamp()+'.ssbak';const form=new FormData();form.append('metadata',new Blob([JSON.stringify({name:fileName,parents:[folder],mimeType:'application/octet-stream',appProperties:{app:'smart-salary',backupFormat:'v1'}})],{type:'application/json'}));form.append('file',new Blob([archive],{type:'application/octet-stream'}),fileName);const uploaded=await driveRequest(access,'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,createdTime',{method:'POST',body:form});if(!uploaded.id)throw new Error('Google Drive backup file ID ফেরত দেয়নি');const q=encodeURIComponent("'"+folder+"' in parents and trashed=false"),list=await driveRequest(access,'https://www.googleapis.com/drive/v3/files?q='+q+'&pageSize=100&orderBy=createdTime desc&fields=files(id,name,createdTime)');const cutoff=Date.now()-30*86400000;let deleted=0;for(const file of list.files||[]){if(file.id===uploaded.id)continue;const created=Date.parse(file.createdTime||'');if(Number.isFinite(created)&&created<cutoff){await driveRequest(access,'https://www.googleapis.com/drive/v3/files/'+encodeURIComponent(file.id),{method:'DELETE'});deleted++;}}const status={ok:true,fileName,fileId:uploaded.id,createdAt:snapshot.createdAt,tableCount:snapshot.tableCount,rowCount:snapshot.rowCount,archiveBytes:archive.length,retentionDays:30,expiredFilesDeleted:deleted};await pool.query("INSERT INTO app_settings(setting_key,setting_value,updated_at) VALUES('admin_drive_backup_status',$1::jsonb,NOW()) ON CONFLICT(setting_key) DO UPDATE SET setting_value=EXCLUDED.setting_value,updated_at=NOW()",[JSON.stringify(status)]);return status;}
app.get('/api/admin/drive/connect',bearer,adminOnly,asyncRoute(async(req,res)=>{if(!req.claims.superadmin)return res.status(403).json({error:'শুধু Super Admin Google Drive যুক্ত করতে পারবেন'});if(!DRIVE_CLIENT_SECRET)return res.status(503).json({error:'Render-এ GOOGLE_CLIENT_SECRET কনফিগার করা নেই'});const state=sign({sub:req.adminId,role:'drive-oauth'},'15m');await logAdminActivity(req,'drive_connect_started','drive',null,{});const p=new URLSearchParams({client_id:DRIVE_CLIENT_ID,redirect_uri:DRIVE_REDIRECT_URI,response_type:'code',scope:DRIVE_SCOPE,access_type:'offline',prompt:'consent',include_granted_scopes:'true',state});return res.json({authUrl:'https://accounts.google.com/o/oauth2/v2/auth?'+p.toString()});}));
app.get('/api/admin/drive/status',bearer,adminOnly,asyncRoute(async(_req,res)=>{const settings=await readDriveBackupSettings(),q=await pool.query("SELECT setting_value FROM app_settings WHERE setting_key='admin_drive_backup_status' LIMIT 1");return res.json({connected:Boolean(settings?.refreshToken),email:settings?.email||null,lastBackup:q.rowCount?asObject(q.rows[0].setting_value):null,redirectUri:DRIVE_REDIRECT_URI});}));
app.get('/api/admin/drive/callback',asyncRoute(async(req,res)=>{const fail=message=>res.status(400).type('html').send('<meta charset="utf-8"><title>Smart Salary Backup</title><h2>Google Drive সংযোগ হয়নি</h2><p>'+String(message).replace(/[&<>\"]/g,ch=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[ch]))+'</p><p>Admin Panel-এ ফিরে আবার চেষ্টা করুন।</p>');if(req.query.error)return fail('Google অনুমতি দেয়নি: '+String(req.query.error).slice(0,100));let state;try{state=jwt.verify(String(req.query.state||''),process.env.JWT_SECRET,{algorithms:['HS256']});}catch(_){return fail('OAuth state মেয়াদোত্তীর্ণ বা সঠিক নয়');}if(state.role!=='drive-oauth'||!state.sub)return fail('OAuth state অনুমোদিত নয়');const admin=await pool.query('SELECT id FROM admin_accounts WHERE id=$1 AND is_active=TRUE AND is_superadmin=TRUE',[state.sub]);if(!admin.rowCount)return fail('Super Admin অনুমোদন যাচাই হয়নি');const code=String(req.query.code||'');if(!code||!DRIVE_CLIENT_SECRET)return fail('Google authorization code বা Client Secret পাওয়া যায়নি');const form=new URLSearchParams({code,client_id:DRIVE_CLIENT_ID,client_secret:DRIVE_CLIENT_SECRET,redirect_uri:DRIVE_REDIRECT_URI,grant_type:'authorization_code'});const tr=await fetch('https://oauth2.googleapis.com/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:form,signal:AbortSignal.timeout(20000)}),td=await tr.json().catch(()=>({}));if(!tr.ok||!td.refresh_token)return fail('Google refresh token দেয়নি। OAuth consent-এ আবার অনুমতি দিন; প্রয়োজনে আগের অ্যাপ অনুমতি প্রত্যাহার করে পুনরায় সংযোগ করুন।');const ur=await fetch('https://www.googleapis.com/oauth2/v3/userinfo',{headers:{Authorization:'Bearer '+td.access_token},signal:AbortSignal.timeout(15000)}),identity=await ur.json().catch(()=>({}));if(!ur.ok||!identity.email||identity.email_verified!==true)return fail('Google ইমেইল যাচাই হয়নি');await saveDriveBackupSettings({refreshToken:sealBackupBytes(Buffer.from(td.refresh_token),'drive-refresh-token'),email:String(identity.email).toLowerCase(),folderId:null,connectedAt:new Date().toISOString()});return res.type('html').send('<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Smart Salary Backup</title><h2>Google Drive সংযোগ সফল</h2><p>Admin Google Account: '+String(identity.email).replace(/[&<>\"]/g,ch=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[ch]))+'</p><p>এই পৃষ্ঠা বন্ধ করে Admin Panel-এ Backup Status Refresh করুন।</p>');}));
app.post('/api/backup/drive/run',asyncRoute(async(req,res)=>{const supplied=Buffer.from(String(req.get('x-backup-secret')||'')),expected=Buffer.from(String(process.env.PUSH_CRON_SECRET||''));if(!expected.length||supplied.length!==expected.length||!timingSafeEqual(supplied,expected))return res.status(401).json({error:'Backup authorization failed'});try{const result=await runAdminDriveBackup();console.log('ADMIN_DRIVE_BACKUP_SUCCESS:',result);return res.json(result);}catch(e){console.error('ADMIN_DRIVE_BACKUP_FAILED:',{message:e.message||String(e)});return res.status(500).json({ok:false,error:e.message||'Google Drive backup failed'});}}));

app.use((_req, res) => res.status(404).json({ error: 'Not found' }));
app.use((err, _req, res, _next) => {
  if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'JSON তথ্য সঠিক নয়' });
  if (err.message === 'Origin not allowed by CORS') return res.status(403).json({ error: 'এই ওয়েবসাইট থেকে অনুরোধ অনুমোদিত নয়' });
  console.error('UNHANDLED_API_ERROR:', { message: err.message || 'Unknown error', code: err.code || null });
  return res.status(500).json({ error: 'সার্ভারে সমস্যা হয়েছে' });
});

const port = Number(process.env.PORT || 8080);
const server = app.listen(port, () => console.log(`Smart Salary API listening on ${port}`));
async function shutdown(signal) {
  console.log(`${signal} received; closing server`);
  server.close(async () => {
    try { await pool.end(); } catch (err) { console.error('POOL_CLOSE_ERROR:', err.message); }
    process.exit(0);
  });
  setTimeout(() => process.exit(1), 10000).unref();
}
process.on('SIGTERM', () => shutdown('SIGTERM'));
process.on('SIGINT', () => shutdown('SIGINT'));
