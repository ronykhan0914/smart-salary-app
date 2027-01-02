// তাকওয়া (আলাদা Native অ্যাপ) মেইল লগইন — Smart Salary থেকে সম্পূর্ণ আলাদা।
//
// মালিকের সিদ্ধান্ত (2027-01-01): Smart Salary ও তাকওয়া দুটি স্বাধীন অ্যাপ।
// তাই তাকওয়ার হিসাব `app_users`-এ নয়, নিজস্ব `taqwa_users` টেবিলে থাকে:
// - কর্মী কোড (employee_code) লাগে না;
// - তাকওয়ার ডেটা `taqwa_user_data`-তে, Smart Salary-র `user_data` blob-এর
//   সঙ্গে কোনোভাবেই মেশে না;
// - টোকেনে role 'taqwa-user' ও app 'taqwa' থাকে, আর server.js-এর bearer
//   যাচাই তাকওয়া টোকেনকে শুধু /api/taqwa/* পথেই ঢুকতে দেয়।
//
// পাসওয়ার্ড পুনরুদ্ধার মূল অ্যাপের পদ্ধতি অনুযায়ী: পুনরুদ্ধার প্রশ্নের উত্তর
// অথবা পুনরুদ্ধার কোড (নিবন্ধনের সময় একবার দেখানো হয়)। সার্ভারে শুধু
// bcrypt hash থাকে; ৫ বার ভুল হলে ১০ মিনিট আটকে থাকে (মূল অ্যাপের মতোই)।
import { randomBytes } from 'node:crypto';

export const isEmail = value => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
const asObject = value => value && typeof value === 'object' && !Array.isArray(value) ? value : {};

/**
 * মূল অ্যাপের login-এ ইউজারনেম অথবা ইমেইল — দুটোই চলবে।
 * body.username বা body.email, যেটাই আসুক; '@' থাকলে ইমেইল ধরা হয়।
 * ফেরত: { kind: 'email'|'username', value } অথবা null (অবৈধ)।
 */
export function loginIdentifier(body) {
  const raw = String(asObject(body).username || asObject(body).email || '').trim().toLowerCase();
  if (!raw) return null;
  if (raw.includes('@')) {
    return isEmail(raw) && raw.length <= 254 ? { kind: 'email', value: raw } : null;
  }
  return raw.length <= 80 ? { kind: 'username', value: raw } : null;
}

/** পুনরুদ্ধার উত্তরের তুলনা-রূপ: ছোট হাতের, বাড়তি ফাঁক ছাঁটা (মূল অ্যাপের মতো)। */
export const normalizeRecoveryAnswer = value => String(value || '').trim().toLowerCase().replace(/\s+/g, ' ');

/** পুনরুদ্ধার কোডের তুলনা-রূপ: শুধু বড় হাতের অক্ষর/অঙ্ক (ড্যাশ/ফাঁক উপেক্ষা)। */
export const normalizeRecoveryCode = value => String(value || '').toUpperCase().replace(/[^A-Z0-9]/g, '');

// মূল অ্যাপের genCode-এর মতোই বিভ্রান্তিকর অক্ষর (I, L, O, 0, 1) ছাড়া ১২ অক্ষর।
const CODE_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
export function generateRecoveryCode(bytes = randomBytes(12)) {
  let text = '';
  for (const byte of bytes) text += CODE_ALPHABET[byte % CODE_ALPHABET.length];
  return text.match(/.{4}/g).join('-');
}

const passwordProblem = password =>
  password.length < 8 || password.length > 200 || Buffer.byteLength(password, 'utf8') > 72;

/**
 * তাকওয়া নিবন্ধনের যাচাই। সফল হলে পরিষ্কার মান, ব্যর্থ হলে { error }।
 * কর্মী কোড এখানে নেই — তাকওয়া ব্যবহারকারীর তা লাগে না।
 */
export function validateTaqwaRegistration(body) {
  const input = asObject(body);
  if (input.termsAccepted !== true) {
    return { error: 'Terms of Service ও Privacy Policy মেনে নেওয়া বাধ্যতামূলক।' };
  }
  const email = String(input.email || '').trim().toLowerCase();
  const name = String(input.name || '').trim().slice(0, 120);
  const password = String(input.password || '');
  const recoveryQuestion = String(input.recoveryQuestion || '').trim();
  const recoveryAnswer = normalizeRecoveryAnswer(input.recoveryAnswer);
  if (!isEmail(email) || email.length > 254) return { error: 'সঠিক ইমেইল ঠিকানা দিন' };
  if (passwordProblem(password)) return { error: 'পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে' };
  if ((recoveryQuestion && !recoveryAnswer) || (!recoveryQuestion && recoveryAnswer)) {
    return { error: 'পুনরুদ্ধার প্রশ্ন ও উত্তর দুটোই দিন' };
  }
  if (recoveryQuestion.length > 200 || recoveryAnswer.length > 200 ||
      (recoveryQuestion && recoveryQuestion.length < 3) ||
      (recoveryAnswer && recoveryAnswer.length < 2)) {
    return { error: 'পুনরুদ্ধার প্রশ্ন (৩–২০০ অক্ষর) ও উত্তর (২–২০০ অক্ষর) দিন' };
  }
  return { email, name, password, recoveryQuestion, recoveryAnswer };
}

const publicUser = user => ({ id: user.id, email: user.email, name: user.name || '', app: 'taqwa' });
const taqwaToken = (sign, user) => sign({ sub: user.id, role: 'taqwa-user', app: 'taqwa' });

/**
 * তাকওয়ার সব auth/data পথ বসায়। deps server.js থেকে আসে যাতে এই ফাইল
 * আলাদাভাবে পরীক্ষা করা যায় (ভুয়া pool/bcrypt দিয়ে)।
 */
export function registerTaqwaAuth(app, deps) {
  const { pool, bcrypt, sign, bearer, authLimit, registerLimit, asyncRoute, passwordMatches, logDbError } = deps;

  const requireTaqwaUser = (req, res) => {
    if (req.claims?.role !== 'taqwa-user' || req.claims?.app !== 'taqwa') {
      res.status(403).json({ error: 'তাকওয়া হিসাবের অনুমোদন প্রয়োজন' });
      return false;
    }
    return true;
  };

  // নিবন্ধন: হিসাব + খালি ডেটা সারি একসঙ্গে (atomic), মূল অ্যাপের মতোই।
  app.post('/api/taqwa/auth/register', registerLimit, asyncRoute(async (req, res) => {
    const checked = validateTaqwaRegistration(req.body);
    if (checked.error) return res.status(400).json({ error: checked.error });
    const { email, name, password, recoveryQuestion, recoveryAnswer } = checked;
    const recoveryCode = generateRecoveryCode();
    let client;
    try {
      const [passwordHash, answerHash, codeHash] = await Promise.all([
        bcrypt.hash(password, 12),
        recoveryAnswer ? bcrypt.hash(recoveryAnswer, 12) : Promise.resolve(null),
        bcrypt.hash(normalizeRecoveryCode(recoveryCode), 12)
      ]);
      client = await pool.connect();
      await client.query('BEGIN');
      const inserted = await client.query(
        `INSERT INTO taqwa_users (email, name, password_hash, recovery_question, recovery_answer_hash, recovery_code_hash)
         VALUES ($1, $2, $3, $4, $5, $6)
         RETURNING id, email, name`,
        [email, name, passwordHash, recoveryQuestion || null, answerHash, codeHash]
      );
      const user = inserted.rows[0];
      await client.query('INSERT INTO taqwa_user_data (user_id, payload) VALUES ($1, $2::jsonb)', [user.id, '{}']);
      await client.query('COMMIT');
      // পুনরুদ্ধার কোড শুধু এই একবারই দেখানো হয়; সার্ভারে hash থাকে।
      return res.status(201).json({ token: taqwaToken(sign, user), user: publicUser(user), recoveryCode });
    } catch (err) {
      if (client) { try { await client.query('ROLLBACK'); } catch (_) {} }
      if (err.code === '23505') {
        // উত্তর হারিয়ে গেলে একই ইমেইল+পাসওয়ার্ডে আবার চেষ্টা করলে আগের
        // হিসাবই ফেরত আসে (মূল অ্যাপের idempotent retry-এর মতো); নতুন
        // পুনরুদ্ধার কোড দেওয়া হয় না, কারণ আগেরটাই কার্যকর আছে।
        try {
          const existing = await pool.query(
            'SELECT id, email, name, password_hash, is_active FROM taqwa_users WHERE email = $1', [email]
          );
          if (existing.rowCount && existing.rows[0].is_active &&
              await bcrypt.compare(password, existing.rows[0].password_hash)) {
            const user = existing.rows[0];
            return res.status(200).json({ recovered: true, token: taqwaToken(sign, user), user: publicUser(user) });
          }
        } catch (recoveryError) {
          logDbError('TAQWA_REGISTER_RETRY_ERROR', recoveryError);
        }
        return res.status(409).json({ error: 'এই ইমেইল দিয়ে আগেই হিসাব আছে। লগইন করুন, অথবা পাসওয়ার্ড ভুলে গেলে পুনরুদ্ধার করুন।' });
      }
      logDbError('TAQWA_REGISTER_ERROR', err);
      return res.status(500).json({ error: 'সার্ভারে হিসাব তৈরি করা যায়নি' });
    } finally {
      if (client) client.release();
    }
  }));

  app.post('/api/taqwa/auth/login', authLimit, asyncRoute(async (req, res) => {
    const body = asObject(req.body);
    const email = String(body.email || body.username || '').trim().toLowerCase();
    const password = String(body.password || '');
    if (!isEmail(email) || email.length > 254 || !password || password.length > 200) {
      return res.status(400).json({ error: 'সঠিক ইমেইল ও পাসওয়ার্ড দিন' });
    }
    const q = await pool.query(
      'SELECT id, email, name, password_hash, is_active FROM taqwa_users WHERE email = $1', [email]
    );
    // হিসাব না থাকলেও dummy hash-এ তুলনা চলে — সময় দেখে হিসাব আছে কি না বোঝা যায় না।
    if (!q.rowCount || !q.rows[0].is_active ||
        !(await passwordMatches(password, q.rowCount ? q.rows[0].password_hash : ''))) {
      return res.status(401).json({ error: 'ইমেইল বা পাসওয়ার্ড সঠিক নয়' });
    }
    const user = q.rows[0];
    return res.json({ token: taqwaToken(sign, user), user: publicUser(user) });
  }));

  app.post('/api/taqwa/auth/change-password', bearer, authLimit, asyncRoute(async (req, res) => {
    if (!requireTaqwaUser(req, res)) return undefined;
    const currentPassword = String(req.body?.currentPassword || '');
    const newPassword = String(req.body?.newPassword || '');
    if (!currentPassword || currentPassword.length > 200 || passwordProblem(newPassword)) {
      return res.status(400).json({ error: 'বর্তমান পাসওয়ার্ড এবং কমপক্ষে ৮ অক্ষরের নতুন পাসওয়ার্ড দিন' });
    }
    const q = await pool.query(
      'SELECT password_hash FROM taqwa_users WHERE id = $1 AND is_active = TRUE', [req.claims.sub]
    );
    if (!q.rowCount || !(await bcrypt.compare(currentPassword, q.rows[0].password_hash))) {
      return res.status(401).json({ error: 'বর্তমান পাসওয়ার্ড সঠিক নয়' });
    }
    const updated = await pool.query(
      'UPDATE taqwa_users SET password_hash = $1, updated_at = NOW() WHERE id = $2 AND is_active = TRUE RETURNING id',
      [await bcrypt.hash(newPassword, 12), req.claims.sub]
    );
    if (!updated.rowCount) return res.status(404).json({ error: 'হিসাব পাওয়া যায়নি' });
    return res.json({ ok: true, message: 'পাসওয়ার্ড পরিবর্তন হয়েছে' });
  }));

  // পুনরুদ্ধার ধাপ ১: ইমেইল দিলে প্রশ্ন আসে। হিসাব না থাকলেও একই আকারের
  // উত্তর (question: null) — কোন ইমেইলে হিসাব আছে তা ফাঁস হয় না।
  app.post('/api/taqwa/auth/recovery-question', authLimit, asyncRoute(async (req, res) => {
    const email = String(asObject(req.body).email || '').trim().toLowerCase();
    if (!isEmail(email) || email.length > 254) {
      return res.status(400).json({ error: 'সঠিক ইমেইল ঠিকানা দিন' });
    }
    const q = await pool.query(
      'SELECT recovery_question FROM taqwa_users WHERE email = $1 AND is_active = TRUE', [email]
    );
    return res.json({ question: q.rowCount ? (q.rows[0].recovery_question || null) : null });
  }));

  // পুনরুদ্ধার ধাপ ২: উত্তর অথবা কোড মিললে নতুন পাসওয়ার্ড বসে এবং নতুন
  // পুনরুদ্ধার কোড একবার দেখানো হয় (আগের কোড আর চলবে না)।
  app.post('/api/taqwa/auth/recover', authLimit, asyncRoute(async (req, res) => {
    const body = asObject(req.body);
    const email = String(body.email || '').trim().toLowerCase();
    const answerOrCode = String(body.answerOrCode || '');
    const newPassword = String(body.newPassword || '');
    if (!isEmail(email) || email.length > 254 || !answerOrCode || answerOrCode.length > 200 ||
        passwordProblem(newPassword)) {
      return res.status(400).json({ error: 'ইমেইল, পুনরুদ্ধার উত্তর/কোড এবং কমপক্ষে ৮ অক্ষরের নতুন পাসওয়ার্ড দিন' });
    }
    const q = await pool.query(
      `SELECT id, email, name, recovery_answer_hash, recovery_code_hash,
              recovery_fail_count, recovery_locked_until
       FROM taqwa_users WHERE email = $1 AND is_active = TRUE`, [email]
    );
    if (!q.rowCount) return res.status(401).json({ error: 'উত্তর বা পুনরুদ্ধার কোড মিলছে না' });
    const user = q.rows[0];
    if (user.recovery_locked_until && new Date(user.recovery_locked_until) > new Date()) {
      return res.status(429).json({ error: 'অনেকবার ভুল হয়েছে। ১০ মিনিট পরে আবার চেষ্টা করুন' });
    }
    const answerOk = user.recovery_answer_hash
      ? await bcrypt.compare(normalizeRecoveryAnswer(answerOrCode), user.recovery_answer_hash)
      : false;
    const codeOk = user.recovery_code_hash
      ? await bcrypt.compare(normalizeRecoveryCode(answerOrCode), user.recovery_code_hash)
      : false;
    if (!answerOk && !codeOk) {
      const fails = Number(user.recovery_fail_count || 0) + 1;
      const lock = fails >= 5;
      await pool.query(
        `UPDATE taqwa_users SET recovery_fail_count = $1,
           recovery_locked_until = CASE WHEN $2 THEN NOW() + INTERVAL '10 minutes' ELSE recovery_locked_until END,
           updated_at = NOW()
         WHERE id = $3`,
        [lock ? 0 : fails, lock, user.id]
      );
      return res.status(401).json({
        error: lock ? '৫ বার ভুল হয়েছে। ১০ মিনিট অপেক্ষা করুন' : 'উত্তর বা পুনরুদ্ধার কোড মিলছে না'
      });
    }
    const recoveryCode = generateRecoveryCode();
    await pool.query(
      `UPDATE taqwa_users SET password_hash = $1, recovery_code_hash = $2,
         recovery_fail_count = 0, recovery_locked_until = NULL, updated_at = NOW()
       WHERE id = $3`,
      [await bcrypt.hash(newPassword, 12),
       await bcrypt.hash(normalizeRecoveryCode(recoveryCode), 12), user.id]
    );
    return res.json({
      ok: true, message: 'নতুন পাসওয়ার্ড সংরক্ষিত হয়েছে। এখন লগইন করুন।',
      token: taqwaToken(sign, user), user: publicUser(user), recoveryCode
    });
  }));

  app.get('/api/taqwa/me', bearer, asyncRoute(async (req, res) => {
    if (!requireTaqwaUser(req, res)) return undefined;
    const q = await pool.query(
      'SELECT id, email, name, created_at FROM taqwa_users WHERE id = $1', [req.claims.sub]
    );
    if (!q.rowCount) return res.status(404).json({ error: 'হিসাব পাওয়া যায়নি' });
    return res.json({ ...publicUser(q.rows[0]), createdAt: q.rows[0].created_at });
  }));

  // তাকওয়ার নিজস্ব ডেটা blob — Smart Salary-র user_data থেকে আলাদা টেবিলে।
  app.get('/api/taqwa/data', bearer, asyncRoute(async (req, res) => {
    if (!requireTaqwaUser(req, res)) return undefined;
    const q = await pool.query(
      'SELECT payload, updated_at FROM taqwa_user_data WHERE user_id = $1', [req.claims.sub]
    );
    return res.json(q.rows[0] || { payload: {} });
  }));

  app.put('/api/taqwa/data', bearer, asyncRoute(async (req, res) => {
    if (!requireTaqwaUser(req, res)) return undefined;
    const payload = req.body?.payload;
    let serialized;
    try { serialized = JSON.stringify(payload); } catch { serialized = ''; }
    if (!payload || typeof payload !== 'object' || Array.isArray(payload) || !serialized ||
        Buffer.byteLength(serialized, 'utf8') > 1500000) {
      return res.status(400).json({ error: 'ব্যাকআপ ডেটা সঠিক নয় বা খুব বড়' });
    }
    await pool.query(
      `INSERT INTO taqwa_user_data (user_id, payload, updated_at) VALUES ($1, $2::jsonb, NOW())
       ON CONFLICT (user_id) DO UPDATE SET payload = EXCLUDED.payload, updated_at = NOW()`,
      [req.claims.sub, serialized]
    );
    return res.json({ ok: true, updatedAt: new Date().toISOString() });
  }));
}
