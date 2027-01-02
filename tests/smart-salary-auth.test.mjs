// Smart Salary ইমেইলভিত্তিক হিসাব — ভুয়া pool/bcrypt দিয়ে পরীক্ষা।
// আসল ডাটাবেস ছোঁয়া হয় না। চালান: npm run test:auth
import test from 'node:test';
import assert from 'node:assert/strict';
import {
  validateSmartRegistration, publicSmartUser, registerSmartRecovery
} from '../smart-salary-auth.js';
import { loginIdentifier } from '../taqwa-auth.js';

test('validateSmartRegistration: ইমেইল+পাসওয়ার্ডই যথেষ্ট, username/কর্মী কোড লাগে না', () => {
  const ok = validateSmartRegistration({
    email: 'User@Example.com', password: 'password123', termsAccepted: true,
    recoveryQuestion: 'প্রিয় খাবার কী?', recoveryAnswer: ' ভাত '
  });
  assert.equal(ok.email, 'user@example.com');
  assert.equal(ok.username, null);
  assert.equal(ok.employeeCode, null);
  assert.equal(ok.recoveryAnswer, 'ভাত');
  // পুরোনো অ্যাপ username/কর্মী কোড পাঠালে সংরক্ষণের জন্য থাকে
  const legacy = validateSmartRegistration({
    email: 'a@b.co', username: 'Roni01', employeeCode: '12345',
    password: 'password123', termsAccepted: true
  });
  assert.equal(legacy.username, 'roni01');
  assert.equal(legacy.employeeCode, '12345');
  // ইমেইল ছাড়া নতুন হিসাব নয়; শর্ত, ভুল ইমেইল, ছোট পাসওয়ার্ড আটকায়
  assert.ok(validateSmartRegistration({ password: 'password123', termsAccepted: true }).error);
  assert.ok(validateSmartRegistration({ email: 'bad', password: 'password123', termsAccepted: true }).error);
  assert.ok(validateSmartRegistration({ email: 'a@b.co', password: 'password123' }).error);
  assert.ok(validateSmartRegistration({ email: 'a@b.co', password: 'short', termsAccepted: true }).error);
  assert.ok(validateSmartRegistration({
    email: 'a@b.co', password: 'password123', termsAccepted: true, recoveryQuestion: 'প্রশ্ন?'
  }).error);
  // প্রোফাইলের ইমেইলও চলে
  assert.equal(validateSmartRegistration(
    { password: 'password123', termsAccepted: true }, 'P@Example.com').email, 'p@example.com');
});

test('publicSmartUser: নতুন হিসাবে ইমেইলই username, পুরোনোতে username অক্ষত', () => {
  assert.deepEqual(
    publicSmartUser({ id: 7, username: null, employee_code: null, email: 'a@b.co', profile: { id: '99' } }),
    { id: 7, username: 'a@b.co', employeeCode: '99', email: 'a@b.co', profile: { id: '99' } });
  assert.equal(
    publicSmartUser({ id: 1, username: 'roni01', employee_code: '5', email: 'a@b.co', profile: {} }).username,
    'roni01');
});

// --- ভুয়া app/pool দিয়ে পুনরুদ্ধার প্রবাহ ---
function fakeHarness() {
  const routes = new Map();
  const app = { post: (path, ...handlers) => routes.set(`POST ${path}`, handlers.at(-1)) };
  const users = [
    { id: 1, username: 'roni01', employee_code: '5', email: 'roni@example.com',
      profile: { id: '5' }, password_hash: 'hash:oldpassword1',
      recovery_question: 'প্রিয় খাবার কী?', recovery_answer_hash: 'hash:ভাত',
      recovery_code_hash: 'hash:ABCD2345EFGH', recovery_fail_count: 0,
      recovery_locked_until: null, is_active: true },
    { id: 2, username: null, employee_code: null, email: 'new@example.com',
      profile: {}, password_hash: 'hash:password123',
      recovery_question: null, recovery_answer_hash: null,
      recovery_code_hash: null, recovery_fail_count: 0,
      recovery_locked_until: null, is_active: true }
  ];
  const query = async (sql, params = []) => {
    const text = sql.replace(/\s+/g, ' ');
    if (text.includes('FROM app_users WHERE email')) {
      const row = users.find(u => u.email === params[0] && u.is_active);
      return row ? { rowCount: 1, rows: [row] } : { rowCount: 0, rows: [] };
    }
    if (text.includes('FROM app_users WHERE username')) {
      const row = users.find(u => u.username === params[0] && u.is_active);
      return row ? { rowCount: 1, rows: [row] } : { rowCount: 0, rows: [] };
    }
    if (text.startsWith('UPDATE app_users SET recovery_fail_count')) {
      const row = users.find(u => u.id === params[2]);
      row.recovery_fail_count = params[0];
      if (params[1]) row.recovery_locked_until = new Date(Date.now() + 10 * 60000);
      return { rowCount: 1, rows: [] };
    }
    if (text.startsWith('UPDATE app_users SET password_hash')) {
      const row = users.find(u => u.id === params[2]);
      row.password_hash = params[0]; row.recovery_code_hash = params[1];
      row.recovery_fail_count = 0; row.recovery_locked_until = null;
      return { rowCount: 1, rows: [] };
    }
    if (text.startsWith('UPDATE app_users SET recovery_question')) {
      const row = users.find(u => u.id === params[3] && u.is_active);
      if (!row) return { rowCount: 0, rows: [] };
      row.recovery_question = params[0]; row.recovery_answer_hash = params[1];
      row.recovery_code_hash = params[2];
      return { rowCount: 1, rows: [{ id: row.id }] };
    }
    throw new Error(`unexpected SQL: ${text}`);
  };
  const bcrypt = {
    hash: async value => `hash:${value}`,
    compare: async (value, hash) => hash === `hash:${value}`
  };
  registerSmartRecovery(app, {
    pool: { query }, bcrypt,
    sign: claims => `token:${claims.role}:${claims.app}:${claims.sub}`,
    bearer: (req, _res, next) => next(),
    authLimit: (_req, _res, next) => next(),
    asyncRoute: fn => fn,
    loginIdentifier
  });
  const call = async (path, body = {}, claims = null) => {
    const handler = routes.get(`POST ${path}`);
    assert.ok(handler, `route ${path}`);
    const res = {
      statusCode: 200, body: null,
      status(code) { this.statusCode = code; return this; },
      json(payload) { this.body = payload; return this; }
    };
    await handler({ body, claims }, res, () => {});
    return res;
  };
  return { call, users };
}

test('পুনরুদ্ধার: ইমেইল ও পুরোনো username দুটোতেই প্রশ্ন, উত্তর/কোডে নতুন পাসওয়ার্ড', async () => {
  const { call, users } = fakeHarness();
  assert.equal((await call('/api/auth/recovery-question', { email: 'roni@example.com' })).body.question,
    'প্রিয় খাবার কী?');
  assert.equal((await call('/api/auth/recovery-question', { username: 'roni01' })).body.question,
    'প্রিয় খাবার কী?');
  // হিসাব না থাকলেও একই আকার
  assert.equal((await call('/api/auth/recovery-question', { email: 'none@example.com' })).body.question, null);

  const wrong = await call('/api/auth/recover', {
    email: 'roni@example.com', answerOrCode: 'ভুল', newPassword: 'newpassword1'
  });
  assert.equal(wrong.statusCode, 401);
  assert.equal(users[0].password_hash, 'hash:oldpassword1');

  const ok = await call('/api/auth/recover', {
    email: 'roni@example.com', answerOrCode: ' ভাত ', newPassword: 'newpassword1'
  });
  assert.equal(ok.statusCode, 200);
  assert.equal(ok.body.token, 'token:user:smart-salary:1');
  assert.equal(ok.body.user.username, 'roni01');
  assert.match(ok.body.recoveryCode, /^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$/);
  assert.equal(users[0].password_hash, 'hash:newpassword1');

  // কোড দিয়েও (ড্যাশসহ) পুনরুদ্ধার
  const byCode = await call('/api/auth/recover', {
    username: 'roni01', answerOrCode: ok.body.recoveryCode, newPassword: 'anotherpass1'
  });
  assert.equal(byCode.statusCode, 200);
});

test('পুনরুদ্ধার: ৫ বার ভুলে ১০ মিনিট আটক; setup-এ পুরোনো হিসাবে চালু হয়', async () => {
  const { call, users } = fakeHarness();
  for (let i = 0; i < 4; i++) {
    assert.equal((await call('/api/auth/recover', {
      email: 'roni@example.com', answerOrCode: 'ভুল', newPassword: 'newpassword1'
    })).statusCode, 401);
  }
  assert.equal((await call('/api/auth/recover', {
    email: 'roni@example.com', answerOrCode: 'ভুল', newPassword: 'newpassword1'
  })).statusCode, 429);
  assert.equal((await call('/api/auth/recover', {
    email: 'roni@example.com', answerOrCode: 'ভাত', newPassword: 'newpassword1'
  })).statusCode, 429);

  // নতুন হিসাবের সার্ভার-পুনরুদ্ধার setup, তারপর উত্তর দিয়ে পুনরুদ্ধার
  const setup = await call('/api/auth/recovery-setup',
    { recoveryQuestion: 'জন্মস্থান কোথায়?', recoveryAnswer: 'ঢাকা' },
    { sub: 2, role: 'user' });
  assert.equal(setup.statusCode, 200);
  assert.match(setup.body.recoveryCode, /^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$/);
  assert.equal(users[1].recovery_question, 'জন্মস্থান কোথায়?');
  const ok = await call('/api/auth/recover', {
    email: 'new@example.com', answerOrCode: 'ঢাকা', newPassword: 'newpassword2'
  });
  assert.equal(ok.statusCode, 200);
  assert.equal(ok.body.user.username, 'new@example.com');
});
