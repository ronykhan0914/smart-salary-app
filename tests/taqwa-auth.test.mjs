// তাকওয়া মেইল লগইন + মূল login-এ ইমেইল — ভুয়া pool/bcrypt দিয়ে পরীক্ষা।
// আসল ডাটাবেস ছোঁয়া হয় না। চালান: npm run test:auth
import test from 'node:test';
import assert from 'node:assert/strict';
import {
  loginIdentifier, validateTaqwaRegistration, generateRecoveryCode,
  normalizeRecoveryAnswer, normalizeRecoveryCode, registerTaqwaAuth
} from '../taqwa-auth.js';

test('loginIdentifier: ইউজারনেম ও ইমেইল দুটোই', () => {
  assert.deepEqual(loginIdentifier({ username: 'Roni01' }), { kind: 'username', value: 'roni01' });
  assert.deepEqual(loginIdentifier({ username: 'Roni@Example.com' }), { kind: 'email', value: 'roni@example.com' });
  assert.deepEqual(loginIdentifier({ email: 'a@b.co' }), { kind: 'email', value: 'a@b.co' });
  assert.equal(loginIdentifier({ username: 'not-an-email@' }), null);
  assert.equal(loginIdentifier({}), null);
  assert.equal(loginIdentifier(null), null);
});

test('validateTaqwaRegistration: কর্মী কোড ছাড়াই চলে, শর্ত বাধ্যতামূলক', () => {
  const ok = validateTaqwaRegistration({
    email: 'User@Example.com', name: 'পরীক্ষা', password: 'password123',
    recoveryQuestion: 'প্রিয় রঙ?', recoveryAnswer: ' সবুজ ', termsAccepted: true
  });
  assert.equal(ok.email, 'user@example.com');
  assert.equal(ok.recoveryAnswer, 'সবুজ');
  assert.ok(validateTaqwaRegistration({ email: 'a@b.co', password: 'password123' }).error);
  assert.ok(validateTaqwaRegistration({ email: 'bad', password: 'password123', termsAccepted: true }).error);
  assert.ok(validateTaqwaRegistration({ email: 'a@b.co', password: 'short', termsAccepted: true }).error);
  assert.ok(validateTaqwaRegistration({
    email: 'a@b.co', password: 'password123', termsAccepted: true, recoveryQuestion: 'প্রশ্ন?'
  }).error);
});

test('recovery code/answer normalization', () => {
  assert.match(generateRecoveryCode(Buffer.alloc(12, 0)), /^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$/);
  assert.equal(normalizeRecoveryCode('ab12-cd34 ef'), 'AB12CD34EF');
  assert.equal(normalizeRecoveryAnswer('  Dhaka   City '), 'dhaka city');
});

// --- ভুয়া app/pool দিয়ে পুরো প্রবাহ ---
function fakeHarness() {
  const routes = new Map();
  const app = {
    post: (path, ...handlers) => routes.set(`POST ${path}`, handlers.at(-1)),
    get: (path, ...handlers) => routes.set(`GET ${path}`, handlers.at(-1)),
    put: (path, ...handlers) => routes.set(`PUT ${path}`, handlers.at(-1))
  };
  const users = new Map(); // email -> row
  const data = new Map();
  let nextId = 1;
  const query = async (sql, params = []) => {
    const text = sql.replace(/\s+/g, ' ');
    if (text.startsWith('INSERT INTO taqwa_users')) {
      const [email, name, passwordHash, question, answerHash, codeHash] = params;
      if (users.has(email)) throw Object.assign(new Error('dup'), { code: '23505' });
      const row = {
        id: nextId++, email, name, password_hash: passwordHash,
        recovery_question: question, recovery_answer_hash: answerHash,
        recovery_code_hash: codeHash, recovery_fail_count: 0,
        recovery_locked_until: null, is_active: true, created_at: new Date()
      };
      users.set(email, row);
      return { rowCount: 1, rows: [row] };
    }
    if (text.startsWith('INSERT INTO taqwa_user_data')) {
      data.set(params[0], JSON.parse(params[1]));
      return { rowCount: 1, rows: [] };
    }
    if (text.includes('FROM taqwa_users WHERE email')) {
      const row = users.get(params[0]);
      return row ? { rowCount: 1, rows: [row] } : { rowCount: 0, rows: [] };
    }
    if (text.includes('FROM taqwa_users WHERE id')) {
      const row = [...users.values()].find(u => u.id === params[0]);
      return row ? { rowCount: 1, rows: [row] } : { rowCount: 0, rows: [] };
    }
    if (text.startsWith('UPDATE taqwa_users SET recovery_fail_count')) {
      const row = [...users.values()].find(u => u.id === params[2]);
      row.recovery_fail_count = params[0];
      if (params[1]) row.recovery_locked_until = new Date(Date.now() + 10 * 60000);
      return { rowCount: 1, rows: [] };
    }
    if (text.startsWith('UPDATE taqwa_users SET password_hash = $1, recovery_code_hash')) {
      const row = [...users.values()].find(u => u.id === params[2]);
      row.password_hash = params[0]; row.recovery_code_hash = params[1];
      row.recovery_fail_count = 0; row.recovery_locked_until = null;
      return { rowCount: 1, rows: [] };
    }
    if (text.startsWith('UPDATE taqwa_users SET password_hash')) {
      const row = [...users.values()].find(u => u.id === params[1]);
      if (!row) return { rowCount: 0, rows: [] };
      row.password_hash = params[0];
      return { rowCount: 1, rows: [{ id: row.id }] };
    }
    if (text.includes('FROM taqwa_user_data')) {
      return data.has(params[0])
        ? { rowCount: 1, rows: [{ payload: data.get(params[0]), updated_at: new Date() }] }
        : { rowCount: 0, rows: [] };
    }
    throw new Error(`unexpected SQL: ${text}`);
  };
  const pool = {
    query,
    connect: async () => ({ query: async sql => (/BEGIN|COMMIT|ROLLBACK/.test(sql) ? { rowCount: 0, rows: [] } : query(sql, arguments[1])), release() {} })
  };
  // connect().query-এর params ঠিকমতো পৌঁছাতে আলাদা client:
  pool.connect = async () => ({
    query: (sql, params) => (/BEGIN|COMMIT|ROLLBACK/.test(sql) ? Promise.resolve({ rowCount: 0, rows: [] }) : query(sql, params)),
    release() {}
  });
  const bcrypt = {
    hash: async value => `hash:${value}`,
    compare: async (value, hash) => hash === `hash:${value}`
  };
  const deps = {
    pool, bcrypt,
    sign: claims => `token:${claims.role}:${claims.app}:${claims.sub}`,
    bearer: (req, _res, next) => next(),
    authLimit: (_req, _res, next) => next(),
    registerLimit: (_req, _res, next) => next(),
    asyncRoute: fn => fn,
    passwordMatches: async (password, hash) => Boolean(hash) && hash === `hash:${password}`,
    logDbError: () => {}
  };
  registerTaqwaAuth(app, deps);
  const call = async (method, path, body = {}, claims = null) => {
    const handler = routes.get(`${method} ${path}`);
    assert.ok(handler, `route ${method} ${path}`);
    const res = {
      statusCode: 200, body: null,
      status(code) { this.statusCode = code; return this; },
      json(payload) { this.body = payload; return this; }
    };
    await handler({ body, claims }, res, () => {});
    return res;
  };
  return { call, users, data };
}

test('তাকওয়া প্রবাহ: নিবন্ধন → লগইন → পুনরুদ্ধার → ডেটা আলাদা', async () => {
  const { call, data } = fakeHarness();
  const reg = await call('POST', '/api/taqwa/auth/register', {
    email: 'user@example.com', name: 'পরীক্ষা', password: 'password123',
    recoveryQuestion: 'প্রিয় রঙ?', recoveryAnswer: 'সবুজ', termsAccepted: true
  });
  assert.equal(reg.statusCode, 201);
  assert.match(reg.body.token, /^token:taqwa-user:taqwa:/);
  assert.match(reg.body.recoveryCode, /^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$/);
  assert.equal(reg.body.user.app, 'taqwa');
  assert.equal(reg.body.user.employeeCode, undefined);

  // একই ইমেইল, ভুল পাসওয়ার্ডে আবার নিবন্ধন = 409; ঠিক পাসওয়ার্ডে recovered
  const dup = await call('POST', '/api/taqwa/auth/register', {
    email: 'user@example.com', password: 'otherpass123', termsAccepted: true
  });
  assert.equal(dup.statusCode, 409);
  const retry = await call('POST', '/api/taqwa/auth/register', {
    email: 'user@example.com', password: 'password123', termsAccepted: true
  });
  assert.equal(retry.statusCode, 200);
  assert.equal(retry.body.recovered, true);

  const badLogin = await call('POST', '/api/taqwa/auth/login',
    { email: 'user@example.com', password: 'wrongpass' });
  assert.equal(badLogin.statusCode, 401);
  const login = await call('POST', '/api/taqwa/auth/login',
    { email: 'USER@example.com', password: 'password123' });
  assert.equal(login.statusCode, 200);

  // পুনরুদ্ধার প্রশ্ন: হিসাব থাকলে প্রশ্ন, না থাকলে null (ফাঁস নয়)
  const q = await call('POST', '/api/taqwa/auth/recovery-question', { email: 'user@example.com' });
  assert.equal(q.body.question, 'প্রিয় রঙ?');
  const qNone = await call('POST', '/api/taqwa/auth/recovery-question', { email: 'none@example.com' });
  assert.equal(qNone.body.question, null);

  const wrongRecover = await call('POST', '/api/taqwa/auth/recover', {
    email: 'user@example.com', answerOrCode: 'লাল', newPassword: 'newpassword123'
  });
  assert.equal(wrongRecover.statusCode, 401);
  const recovered = await call('POST', '/api/taqwa/auth/recover', {
    email: 'user@example.com', answerOrCode: ' সবুজ ', newPassword: 'newpassword123'
  });
  assert.equal(recovered.statusCode, 200);
  assert.ok(recovered.body.recoveryCode);
  const loginNew = await call('POST', '/api/taqwa/auth/login',
    { email: 'user@example.com', password: 'newpassword123' });
  assert.equal(loginNew.statusCode, 200);

  // কোড দিয়েও পুনরুদ্ধার চলে (ড্যাশ ছাড়া লিখলেও)
  const byCode = await call('POST', '/api/taqwa/auth/recover', {
    email: 'user@example.com',
    answerOrCode: recovered.body.recoveryCode.replace(/-/g, '').toLowerCase(),
    newPassword: 'thirdpassword123'
  });
  assert.equal(byCode.statusCode, 200);

  // ডেটা blob তাকওয়ার নিজস্ব টেবিলে; Smart Salary টোকেনে ঢোকা যায় না
  const claims = { sub: 1, role: 'taqwa-user', app: 'taqwa' };
  const put = await call('PUT', '/api/taqwa/data', { payload: { namaz: { days: {} } } }, claims);
  assert.equal(put.statusCode, 200);
  assert.deepEqual(data.get(1), { namaz: { days: {} } });
  const foreign = await call('GET', '/api/taqwa/data', {}, { sub: 1, role: 'user', app: 'smart-salary' });
  assert.equal(foreign.statusCode, 403);
});

test('পুনরুদ্ধারে ৫ বার ভুল = ১০ মিনিট আটক', async () => {
  const { call } = fakeHarness();
  await call('POST', '/api/taqwa/auth/register', {
    email: 'lock@example.com', password: 'password123',
    recoveryQuestion: 'প্রশ্ন?', recoveryAnswer: 'উত্তর', termsAccepted: true
  });
  let last;
  for (let i = 0; i < 5; i++) {
    last = await call('POST', '/api/taqwa/auth/recover', {
      email: 'lock@example.com', answerOrCode: 'ভুল', newPassword: 'newpassword123'
    });
  }
  assert.equal(last.statusCode, 401);
  const locked = await call('POST', '/api/taqwa/auth/recover', {
    email: 'lock@example.com', answerOrCode: 'উত্তর', newPassword: 'newpassword123'
  });
  assert.equal(locked.statusCode, 429);
});
