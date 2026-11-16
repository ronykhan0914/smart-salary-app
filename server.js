import 'dotenv/config';
import { readFile } from 'node:fs/promises';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import pg from 'pg';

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
  'https://smart-salary-frontend-914.onrender.com'
]);
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: process.env.DATABASE_SSL === 'false' ? false : { rejectUnauthorized: false },
  max: Number(process.env.DB_POOL_MAX || 10),
  idleTimeoutMillis: 30000,
  connectionTimeoutMillis: 10000
});
pool.on('error', err => console.error('POSTGRES_POOL_ERROR:', { code: err.code || 'UNKNOWN', message: err.message }));

const app = express();
app.disable('x-powered-by');
app.set('trust proxy', 1);
app.use(helmet());
app.use(cors({
  origin(origin, callback) {
    if (!origin || allowedOrigins.has(origin)) return callback(null, true);
    return callback(new Error('Origin not allowed by CORS'));
  },
  methods: ['GET', 'POST', 'PUT', 'PATCH', 'OPTIONS'],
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
// Allow normal workplace groups to register without a tiny shared-IP signup ceiling.
const registerLimit = rateLimit({ windowMs: 60 * 60 * 1000, limit: 40, standardHeaders: true, legacyHeaders: false, skipSuccessfulRequests: true });
const sign = (claims, expiresIn = '12h') => jwt.sign(claims, process.env.JWT_SECRET, { expiresIn });
const asyncRoute = fn => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
const isEmail = value => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
const asObject = value => value && typeof value === 'object' && !Array.isArray(value) ? value : {};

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
    }
    return next();
  } catch (err) {
    if (err.name === 'JsonWebTokenError' || err.name === 'TokenExpiredError') {
      return res.status(401).json({ error: 'অনুমোদন প্রয়োজন' });
    }
    console.error('AUTH_CHECK_ERROR:', { code: err.code || 'UNKNOWN', message: err.message });
    return res.status(503).json({ error: 'অনুমোদন যাচাই করা যাচ্ছে না' });
  }
}
function adminOnly(req, res, next) {
  if (req.claims?.role !== 'admin') return res.status(403).json({ error: 'অনুমতি নেই' });
  return next();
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
  if (err.code === '23505') return res.status(409).json({ error: 'ইউজারনেম, কর্মী কোড বা ইমেইল আগে থেকেই ব্যবহৃত হচ্ছে' });
  if (err.code === '23503') return res.status(400).json({ error: 'সংশ্লিষ্ট অ্যাকাউন্ট পাওয়া যায়নি' });
  if (err.code === '42P01' || err.code === '42703') return res.status(503).json({ error: 'ডাটাবেসের Schema প্রস্তুত নেই। schema.sql প্রয়োগ করতে হবে।' });
  return res.status(500).json({ error: fallback });
}

app.get('/api/health', asyncRoute(async (_req, res) => {
  try {
    if (!(await ensureSchema())) return res.status(503).json({ ok: false, service: 'smart-salary-api', database: 'schema_not_ready' });
    await pool.query('SELECT id, username, employee_code, password_hash, profile, email, is_active, created_at, updated_at FROM app_users LIMIT 0');
    await pool.query('SELECT user_id, payload, updated_at FROM user_data LIMIT 0');
    return res.json({ ok: true, service: 'smart-salary-api', database: 'ready' });
  } catch (err) {
    logDbError('HEALTH_CHECK_ERROR', err);
    return res.status(503).json({ ok: false, service: 'smart-salary-api', database: 'schema_not_ready' });
  }
}));

// Registration is atomic: either both account and empty backup row are saved, or neither is.
app.post('/api/auth/register', registerLimit, asyncRoute(async (req, res) => {
  const body = asObject(req.body);
  const username = String(body.username || '').trim().toLowerCase();
  const employeeCode = String(body.employeeCode || '').trim();
  const password = String(body.password || '');
  const profile = asObject(body.profile);
  const email = String(body.email || profile.email || '').trim().toLowerCase();

  if ((email && (!isEmail(email) || email.length > 254)) || !/^[a-z0-9._-]{3,80}$/.test(username) ||
      !employeeCode || employeeCode.length > 80 || password.length < 8 || password.length > 200 || Buffer.byteLength(password, 'utf8') > 72) {
    return res.status(400).json({ error: 'সঠিক ইমেইল (ঐচ্ছিক), ৩–৮০ অক্ষরের ইউজারনেম, সর্বোচ্চ ৮০ অক্ষরের কর্মী কোড ও ৮–৭২ বাইটের পাসওয়ার্ড দিন' });
  }

  let client;
  try {
    const passwordHash = await bcrypt.hash(password, 12);
    client = await pool.connect();
    await client.query('BEGIN');
    const inserted = await client.query(
      `INSERT INTO app_users (username, employee_code, password_hash, profile, email)
       VALUES ($1, $2, $3, $4::jsonb, $5)
       RETURNING id, username, employee_code, profile`,
      [username, employeeCode, passwordHash, JSON.stringify({ ...profile, email: email || null }), email || null]
    );
    const user = inserted.rows[0];
    await client.query('INSERT INTO user_data (user_id, payload) VALUES ($1, $2::jsonb)', [user.id, '{}']);
    await client.query('COMMIT');
    return res.status(201).json({
      token: sign({ sub: user.id, role: 'user' }),
      user: { id: user.id, username: user.username, employeeCode: user.employee_code, profile: user.profile }
    });
  } catch (err) {
    if (client) { try { await client.query('ROLLBACK'); } catch (_) {} }
    // Idempotent retry protection: if the first request committed but its response
    // was lost (mobile network/app closed), a retry with the same username,
    // employee code and password returns the already-created account instead
    // of making the user believe registration failed or creating duplicates.
    if (err.code === '23505') {
      try {
        const existing = await pool.query(
          'SELECT id, username, employee_code, password_hash, profile, is_active FROM app_users WHERE username = $1',
          [username]
        );
        if (existing.rowCount && existing.rows[0].employee_code === employeeCode &&
            existing.rows[0].is_active && await bcrypt.compare(password, existing.rows[0].password_hash)) {
          const user = existing.rows[0];
          return res.status(200).json({
            recovered: true,
            token: sign({ sub: user.id, role: 'user' }),
            user: { id: user.id, username: user.username, employeeCode: user.employee_code, profile: user.profile }
          });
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
  const username = String(body.username || '').trim().toLowerCase();
  const password = String(body.password || '');
  if (!username || username.length > 80 || !password || password.length > 200) return res.status(400).json({ error: 'সঠিক ইউজারনেম ও পাসওয়ার্ড দিন' });
  const q = await pool.query('SELECT id, username, employee_code, password_hash, profile, is_active FROM app_users WHERE username = $1', [username]);
  if (!q.rowCount || !q.rows[0].is_active || !(await bcrypt.compare(password, q.rows[0].password_hash))) {
    return res.status(401).json({ error: 'ইউজারনেম বা পাসওয়ার্ড সঠিক নয়' });
  }
  const user = q.rows[0];
  return res.json({ token: sign({ sub: user.id, role: 'user' }), user: { id: user.id, username: user.username, employeeCode: user.employee_code, profile: user.profile } });
}));

app.get('/api/me', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
  const q = await pool.query('SELECT id, username, employee_code, profile, email, created_at FROM app_users WHERE id = $1', [req.claims.sub]);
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

app.get('/api/restore', bearer, asyncRoute(async (req, res) => {
  if (req.claims.role !== 'user') return res.status(403).json({ error: 'অনুমতি নেই' });
  const q = await pool.query('SELECT payload, updated_at FROM user_data WHERE user_id = $1', [req.claims.sub]);
  return res.json(q.rows[0] || { payload: {} });
}));

app.post('/api/admin/login', authLimit, asyncRoute(async (req, res) => {
  const body = asObject(req.body);
  const username = String(body.username || '');
  const password = String(body.password || '');
  if (username.length > 120 || password.length > 200) return res.status(400).json({ error: 'Admin পরিচয় সঠিক নয়' });
  const ok = username === process.env.ADMIN_USERNAME && password && await bcrypt.compare(password, process.env.ADMIN_PASSWORD_HASH);
  if (!ok) return res.status(401).json({ error: 'Admin পরিচয় সঠিক নয়' });
  return res.json({ token: sign({ role: 'admin' }, '30m'), expiresIn: 1800 });
}));

app.get('/api/admin/stats', bearer, adminOnly, asyncRoute(async (_req, res) => {
  const counts = await pool.query(
    `SELECT COUNT(*)::int AS total,
      COUNT(*) FILTER (WHERE is_active)::int AS active,
      COUNT(*) FILTER (WHERE NOT is_active)::int AS disabled,
      COUNT(*) FILTER (WHERE created_at >= date_trunc('month', NOW()))::int AS this_month
     FROM app_users`
  );
  const recent = await pool.query('SELECT id, username, employee_code, email, is_active, created_at FROM app_users ORDER BY created_at DESC LIMIT 100');
  return res.json({ counts: counts.rows[0], recentUsers: recent.rows });
}));

app.patch('/api/admin/users/:id/status', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (typeof req.body?.active !== 'boolean') return res.status(400).json({ error: 'active true/false দিতে হবে' });
  const q = await pool.query('UPDATE app_users SET is_active = $1, updated_at = NOW() WHERE id = $2 RETURNING id, is_active', [req.body.active, req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'ব্যবহারকারী পাওয়া যায়নি' });
  return res.json({ ok: true, user: q.rows[0] });
}));

app.post('/api/admin/users/:id/reset', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (req.body?.confirm !== 'RESET_USER_DATA') return res.status(400).json({ error: 'নিশ্চিতকরণ টোকেন মেলেনি' });
  await pool.query('DELETE FROM user_data WHERE user_id = $1', [req.params.id]);
  return res.json({ ok: true, message: 'ব্যবহারকারীর সার্ভার ব্যাকআপ মুছে দেওয়া হয়েছে; অ্যাকাউন্ট রাখা হয়েছে' });
}));

app.post('/api/admin/users/:id/delete', bearer, adminOnly, asyncRoute(async (req, res) => {
  if (!/^\d+$/.test(req.params.id)) return res.status(400).json({ error: 'সঠিক user ID প্রয়োজন' });
  if (req.body?.confirm !== 'DELETE_USER_ACCOUNT') return res.status(400).json({ error: 'নিশ্চিতকরণ টোকেন মেলেনি' });
  const q = await pool.query('DELETE FROM app_users WHERE id = $1 RETURNING id', [req.params.id]);
  if (!q.rowCount) return res.status(404).json({ error: 'ব্যবহারকারী পাওয়া যায়নি' });
  return res.json({ ok: true, message: 'সার্ভার অ্যাকাউন্ট ও তার ডেটা মুছে দেওয়া হয়েছে' });
}));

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
