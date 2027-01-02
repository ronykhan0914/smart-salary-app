// Smart Salary ইমেইলভিত্তিক হিসাব (মালিকের নির্দেশ, 2027-01-02)।
//
// নতুন হিসাব খোলার নিয়ম: ইমেইল + পাসওয়ার্ডই লগইন পরিচয়; আলাদা
// ইউজারনেম বানাতে হয় না, কর্মী/কার্ড নম্বর প্রোফাইলের তথ্য মাত্র
// (একই নম্বর অন্য প্রতিষ্ঠানের আরেকজনেরও থাকতে পারে, তাই তা দিয়ে
// হিসাব আটকানো হয় না)। বিদ্যমান ব্যবহারকারীর পুরোনো ইউজারনেম
// লগইন পেছনে চলতে থাকে (login-এ username অথবা email, PR #158),
// তাঁদের হিসাব/ডেটা অক্ষত থাকে। পুরোনো অ্যাপ সংস্করণ নিবন্ধনে
// username পাঠালে তা সংরক্ষিত হয়, যাতে ওই লগইনও না ভাঙে।
//
// পাসওয়ার্ড পুনরুদ্ধার মূল অ্যাপের পদ্ধতিতেই: পুনরুদ্ধার প্রশ্নের
// উত্তর অথবা পুনরুদ্ধার কোড (নিবন্ধনে একবার দেখানো হয়, সার্ভারে
// শুধু bcrypt hash); ৫ বার ভুল হলে ১০ মিনিট আটক। আগে এই তথ্য
// শুধু ফোনে থাকত; এখন সার্ভারেও থাকে, যাতে নতুন ফোন থেকেও
// ইমেইল দিয়ে পুনরুদ্ধার করা যায়। ফোনের স্থানীয় পুনরুদ্ধার আগের
// মতোই আছে।
import { randomBytes } from 'node:crypto';

export const isEmail = value => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
const asObject = value => value && typeof value === 'object' && !Array.isArray(value) ? value : {};

/** পুনরুদ্ধার উত্তরের তুলনা-রূপ: ছোট হাতের, বাড়তি ফাঁক ছাঁটা (মূল অ্যাপের মতো)। */
export const normalizeRecoveryAnswer = value =>
  String(value || '').trim().toLowerCase().replace(/\s+/g, ' ');

/** পুনরুদ্ধার কোডের তুলনা-রূপ: শুধু বড় হাতের অক্ষর/অঙ্ক (ড্যাশ/ফাঁক উপেক্ষা)। */
export const normalizeRecoveryCode = value =>
  String(value || '').toUpperCase().replace(/[^A-Z0-9]/g, '');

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
 * নতুন হিসাবের যাচাই। সফল হলে পরিষ্কার মান, ব্যর্থ হলে { error }।
 * ইমেইল বাধ্যতামূলক (লগইন পরিচয়); username/employeeCode ঐচ্ছিক —
 * পুরোনো অ্যাপ পাঠালে সংরক্ষিত হয়, নতুন অ্যাপ পাঠায় না।
 * profileEmail: প্রোফাইলের ভিতরে আসা ইমেইল (body.email না থাকলে)।
 */
export function validateSmartRegistration(body, profileEmail = '') {
  const input = asObject(body);
  if (input.termsAccepted !== true) {
    return { error: 'Terms of Service ও Privacy Policy মেনে নেওয়া বাধ্যতামূলক।' };
  }
  const email = String(input.email || profileEmail || '').trim().toLowerCase();
  const username = String(input.username || '').trim().toLowerCase();
  const employeeCode = String(input.employeeCode || '').trim();
  const password = String(input.password || '');
  const recoveryQuestion = String(input.recoveryQuestion || '').trim();
  const recoveryAnswer = normalizeRecoveryAnswer(input.recoveryAnswer);
  if (!isEmail(email) || email.length > 254) {
    return { error: 'সঠিক ইমেইল ঠিকানা দিন — এই ইমেইল দিয়েই লগইন হবে' };
  }
  if (username && !/^[a-z0-9._-]{3,80}$/.test(username)) {
    return { error: 'ইউজারনেম ৩–৮০ অক্ষরের হতে হবে (ইংরেজি অক্ষর, সংখ্যা, . _ -)' };
  }
  if (employeeCode.length > 80) {
    return { error: 'আইডি কার্ড নাম্বার সর্বোচ্চ ৮০ অক্ষরের হতে পারবে' };
  }
  if (passwordProblem(password)) {
    return { error: 'পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে' };
  }
  if ((recoveryQuestion && !recoveryAnswer) || (!recoveryQuestion && recoveryAnswer)) {
    return { error: 'পুনরুদ্ধার প্রশ্ন ও উত্তর দুটোই দিন' };
  }
  if (recoveryQuestion.length > 200 || recoveryAnswer.length > 200 ||
      (recoveryQuestion && recoveryQuestion.length < 3) ||
      (recoveryAnswer && recoveryAnswer.length < 2)) {
    return { error: 'পুনরুদ্ধার প্রশ্ন (৩–২০০ অক্ষর) ও উত্তর (২–২০০ অক্ষর) দিন' };
  }
  return {
    email,
    username: username || null,
    employeeCode: employeeCode || null,
    password,
    recoveryQuestion,
    recoveryAnswer
  };
}

/**
 * ক্লায়েন্টে পাঠানোর হিসাব-রূপ। নতুন হিসাবে username থাকে না —
 * তখন ইমেইলই username ক্ষেত্রে যায়, যাতে পুরোনো ক্লায়েন্ট কোড
 * (অফলাইন লগইন, হিসাব বদল) আগের মতোই চলে। কর্মী নম্বর না থাকলে
 * প্রোফাইলের id থেকে আসে।
 */
export function publicSmartUser(user) {
  const profile = asObject(user?.profile);
  return {
    id: user.id,
    username: user.username || user.email || null,
    employeeCode: user.employee_code || profile.id || '',
    email: user.email || null,
    profile: user.profile
  };
}

/**
 * ইমেইল/ইউজারনেম দিয়ে সার্ভার-পুনরুদ্ধার পথ বসায়।
 * deps server.js থেকে আসে যাতে ভুয়া pool/bcrypt দিয়ে পরীক্ষা করা যায়।
 */
export function registerSmartRecovery(app, deps) {
  const { pool, bcrypt, sign, bearer, authLimit, asyncRoute, loginIdentifier, revokeAllRefreshTokens } = deps;
  const smartToken = user => sign({ sub: user.id, role: 'user', app: 'smart-salary' });

  // ধাপ ১: ইমেইল/ইউজারনেম দিলে পুনরুদ্ধার প্রশ্ন আসে। হিসাব না
  // থাকলেও একই আকারের উত্তর — কোন ইমেইলে হিসাব আছে ফাঁস হয় না।
  app.post('/api/auth/recovery-question', authLimit, asyncRoute(async (req, res) => {
    const identifier = loginIdentifier(req.body);
    if (!identifier) return res.status(400).json({ error: 'সঠিক ইমেইল বা ইউজারনেম দিন' });
    const column = identifier.kind === 'email' ? 'email' : 'username';
    const q = await pool.query(
      `SELECT recovery_question FROM app_users WHERE ${column} = $1 AND is_active = TRUE`,
      [identifier.value]
    );
    return res.json({ question: q.rowCount ? (q.rows[0].recovery_question || null) : null });
  }));

  // ধাপ ২: উত্তর অথবা কোড মিললে নতুন পাসওয়ার্ড বসে এবং নতুন
  // পুনরুদ্ধার কোড একবার দেখানো হয় (আগের কোড আর চলবে না)।
  app.post('/api/auth/recover', authLimit, asyncRoute(async (req, res) => {
    const body = asObject(req.body);
    const identifier = loginIdentifier(body);
    const answerOrCode = String(body.answerOrCode || body.recoveryAnswer || body.recoveryCode || '');
    const newPassword = String(body.newPassword || '');
    if (!identifier || !answerOrCode || answerOrCode.length > 200 || passwordProblem(newPassword)) {
      return res.status(400).json({
        error: 'ইমেইল/ইউজারনেম, পুনরুদ্ধার উত্তর/কোড এবং কমপক্ষে ৮ অক্ষরের নতুন পাসওয়ার্ড দিন'
      });
    }
    const column = identifier.kind === 'email' ? 'email' : 'username';
    const q = await pool.query(
      `SELECT id, username, employee_code, email, profile, recovery_answer_hash,
              recovery_code_hash, recovery_fail_count, recovery_locked_until
         FROM app_users WHERE ${column} = $1 AND is_active = TRUE`,
      [identifier.value]
    );
    if (!q.rowCount) return res.status(401).json({ error: 'উত্তর বা পুনরুদ্ধার কোড মিলছে না' });
    const user = q.rows[0];
    if (user.recovery_locked_until && new Date(user.recovery_locked_until) > new Date()) {
      return res.status(429).json({ error: 'অনেকবার ভুল হয়েছে। কিছুক্ষণ পরে আবার চেষ্টা করুন' });
    }
    const answerOk = user.recovery_answer_hash
      ? await bcrypt.compare(normalizeRecoveryAnswer(answerOrCode), user.recovery_answer_hash)
      : false;
    const codeOk = !answerOk && user.recovery_code_hash
      ? await bcrypt.compare(normalizeRecoveryCode(answerOrCode), user.recovery_code_hash)
      : false;
    if (!answerOk && !codeOk) {
      const fails = Number(user.recovery_fail_count || 0) + 1;
      const lock = fails >= 5;
      await pool.query(
        `UPDATE app_users SET recovery_fail_count = $1,
           recovery_locked_until = CASE WHEN $2 THEN NOW() + INTERVAL '10 minutes' ELSE recovery_locked_until END,
           updated_at = NOW()
         WHERE id = $3`,
        [lock ? 0 : fails, lock, user.id]
      );
      return res.status(lock ? 429 : 401).json({
        error: lock ? '৫ বার ভুল হয়েছে। ১০ মিনিট অপেক্ষা করুন' : 'উত্তর বা পুনরুদ্ধার কোড মিলছে না'
      });
    }
    const recoveryCode = generateRecoveryCode();
    const [passwordHash, codeHash] = await Promise.all([
      bcrypt.hash(newPassword, 12),
      bcrypt.hash(normalizeRecoveryCode(recoveryCode), 12)
    ]);
    await pool.query(
      `UPDATE app_users SET password_hash = $1, recovery_code_hash = $2,
         recovery_fail_count = 0, recovery_locked_until = NULL, updated_at = NOW()
       WHERE id = $3`,
      [passwordHash, codeHash, user.id]
    );
    // পুনরুদ্ধারে পাসওয়ার্ড বদলালে আগের সব refresh token বাতিল
    if (revokeAllRefreshTokens) await revokeAllRefreshTokens(pool, user.id);
    return res.json({ token: smartToken(user), user: publicSmartUser(user), recoveryCode });
  }));

  // লগইন অবস্থায় পুনরুদ্ধার প্রশ্ন/উত্তর বসানো বা বদলানো — পুরোনো
  // হিসাবের (যাদের তথ্য শুধু ফোনে ছিল) সার্ভার-পুনরুদ্ধার চালু করতে।
  app.post('/api/auth/recovery-setup', bearer, authLimit, asyncRoute(async (req, res) => {
    if (req.claims?.role !== 'user') {
      return res.status(403).json({ error: 'ব্যবহারকারী অনুমোদন প্রয়োজন' });
    }
    const body = asObject(req.body);
    const recoveryQuestion = String(body.recoveryQuestion || '').trim();
    const recoveryAnswer = normalizeRecoveryAnswer(body.recoveryAnswer);
    if (recoveryQuestion.length < 3 || recoveryQuestion.length > 200 ||
        recoveryAnswer.length < 2 || recoveryAnswer.length > 200) {
      return res.status(400).json({ error: 'পুনরুদ্ধার প্রশ্ন (৩–২০০ অক্ষর) ও উত্তর (২–২০০ অক্ষর) দিন' });
    }
    const recoveryCode = generateRecoveryCode();
    const [answerHash, codeHash] = await Promise.all([
      bcrypt.hash(recoveryAnswer, 12),
      bcrypt.hash(normalizeRecoveryCode(recoveryCode), 12)
    ]);
    const updated = await pool.query(
      `UPDATE app_users SET recovery_question = $1, recovery_answer_hash = $2,
         recovery_code_hash = $3, recovery_fail_count = 0,
         recovery_locked_until = NULL, updated_at = NOW()
       WHERE id = $4 AND is_active = TRUE RETURNING id`,
      [recoveryQuestion, answerHash, codeHash, req.claims.sub]
    );
    if (!updated.rowCount) return res.status(404).json({ error: 'হিসাব পাওয়া যায়নি' });
    return res.json({ ok: true, recoveryCode });
  }));
}
