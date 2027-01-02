-- Smart Salary App database schema
-- Safe to run repeatedly. Does not delete existing employee/account data.

CREATE TABLE IF NOT EXISTS app_users (
  id BIGSERIAL PRIMARY KEY,
  -- ইমেইলই নতুন হিসাবের লগইন পরিচয় (2027-01-02); username শুধু
  -- বিদ্যমান হিসাবের পুরোনো লগইনের জন্য থাকে, নতুন হিসাবে NULL।
  username VARCHAR(80) UNIQUE,
  -- কর্মী/কার্ড নম্বর প্রোফাইলের তথ্য মাত্র: একই নম্বর অন্য
  -- প্রতিষ্ঠানের আরেকজনেরও থাকতে পারে, তাই UNIQUE নয়।
  employee_code VARCHAR(80),
  password_hash TEXT NOT NULL,
  profile JSONB NOT NULL DEFAULT '{}'::jsonb,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  email VARCHAR(254),
  recovery_question TEXT,
  recovery_answer_hash TEXT,
  recovery_code_hash TEXT,
  recovery_fail_count INTEGER NOT NULL DEFAULT 0,
  recovery_locked_until TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE app_users ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS email VARCHAR(254);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS profile JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- Backfill legacy email values when available; leave unknown emails NULL.
UPDATE app_users
SET email = LOWER(BTRIM(profile->>'email'))
WHERE email IS NULL AND profile ? 'email'
  AND BTRIM(COALESCE(profile->>'email', '')) <> '';

CREATE UNIQUE INDEX IF NOT EXISTS app_users_email_unique_idx
  ON app_users (email) WHERE email IS NOT NULL;

-- ইমেইলভিত্তিক হিসাবের additive migration (2027-01-02): বিদ্যমান
-- হিসাব/ডেটা অক্ষত থাকে; শুধু username/কর্মী কোডের বাধ্যতামূলক ও
-- কর্মী কোডের UNIQUE শর্ত ওঠে, পুনরুদ্ধারের কলাম যোগ হয়।
ALTER TABLE app_users ALTER COLUMN username DROP NOT NULL;
ALTER TABLE app_users ALTER COLUMN employee_code DROP NOT NULL;
ALTER TABLE app_users DROP CONSTRAINT IF EXISTS app_users_employee_code_key;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_question TEXT;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_answer_hash TEXT;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_code_hash TEXT;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_fail_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_locked_until TIMESTAMPTZ;
CREATE INDEX IF NOT EXISTS app_users_employee_code_idx ON app_users (employee_code);
CREATE INDEX IF NOT EXISTS app_users_created_at_idx ON app_users (created_at DESC);

CREATE TABLE IF NOT EXISTS user_data (
  user_id BIGINT PRIMARY KEY REFERENCES app_users(id) ON DELETE CASCADE,
  payload JSONB NOT NULL DEFAULT '{}'::jsonb,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Ensure older versions have the expected backup columns.
ALTER TABLE user_data ADD COLUMN IF NOT EXISTS payload JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE user_data ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- Additive tables for Web Push and daily Islamic content. Existing salary/account rows remain untouched.
-- Versioned per-domain offline sync state. Operations are idempotent and additive.
CREATE TABLE IF NOT EXISTS user_sync_state (
 user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 storage_key TEXT NOT NULL,
 payload JSONB NOT NULL DEFAULT '{}'::jsonb,
 revision BIGINT NOT NULL DEFAULT 1,
 updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 PRIMARY KEY(user_id,storage_key)
);
CREATE TABLE IF NOT EXISTS user_sync_operations (
 id BIGSERIAL PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 operation_id UUID NOT NULL,
 storage_key TEXT NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 UNIQUE(user_id,operation_id)
);
CREATE INDEX IF NOT EXISTS user_sync_operations_user_id_idx ON user_sync_operations(user_id,id DESC);

CREATE TABLE IF NOT EXISTS push_subscriptions (
 id BIGSERIAL PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
 endpoint TEXT NOT NULL UNIQUE,
 subscription JSONB NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS push_subscriptions_user_idx ON push_subscriptions(user_id);
CREATE TABLE IF NOT EXISTS daily_notifications (
 id BIGSERIAL PRIMARY KEY,
 kind TEXT NOT NULL CHECK(kind IN ('quran','hadith')),
 content_date DATE NOT NULL,
 content_key TEXT NOT NULL,
 title TEXT NOT NULL,
 arabic TEXT NOT NULL,
 translation TEXT NOT NULL,
 reference TEXT NOT NULL,
 source_url TEXT NOT NULL,
 source_name TEXT NOT NULL,
 transliteration TEXT NOT NULL DEFAULT '',
 footnotes TEXT NOT NULL DEFAULT '',
 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 UNIQUE(kind,content_date),
 UNIQUE(kind,content_key)
);
ALTER TABLE daily_notifications ADD COLUMN IF NOT EXISTS transliteration TEXT NOT NULL DEFAULT '';
ALTER TABLE daily_notifications ADD COLUMN IF NOT EXISTS footnotes TEXT NOT NULL DEFAULT '';
CREATE TABLE IF NOT EXISTS notification_preferences (
 user_id BIGINT PRIMARY KEY REFERENCES app_users(id) ON DELETE CASCADE,
 quran_enabled BOOLEAN NOT NULL DEFAULT TRUE,
 hadith_enabled BOOLEAN NOT NULL DEFAULT TRUE,
 updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS push_delivery_log (
 daily_id BIGINT NOT NULL REFERENCES daily_notifications(id) ON DELETE CASCADE,
 endpoint TEXT NOT NULL,
 sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
 PRIMARY KEY(daily_id,endpoint)
);


-- Separate administrator identities; additive migration only.
CREATE TABLE IF NOT EXISTS admin_accounts (
  id BIGSERIAL PRIMARY KEY,
  username VARCHAR(80) NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  is_superadmin BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);


-- Push endpoints for administrator devices are kept separate from employee subscriptions.
CREATE TABLE IF NOT EXISTS admin_push_subscriptions (
  id BIGSERIAL PRIMARY KEY,
  admin_id BIGINT NOT NULL REFERENCES admin_accounts(id) ON DELETE CASCADE,
  endpoint TEXT NOT NULL UNIQUE,
  subscription JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS admin_push_subscriptions_admin_idx ON admin_push_subscriptions(admin_id);

CREATE INDEX IF NOT EXISTS admin_accounts_created_idx ON admin_accounts(created_at DESC);


-- Central, durable salary-calculator configuration and immutable change history.
CREATE TABLE IF NOT EXISTS app_settings (
  setting_key VARCHAR(100) PRIMARY KEY,
  setting_value JSONB NOT NULL,
  updated_by BIGINT REFERENCES admin_accounts(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS app_settings_audit (
  id BIGSERIAL PRIMARY KEY,
  setting_key VARCHAR(100) NOT NULL,
  setting_value JSONB NOT NULL,
  changed_by BIGINT REFERENCES admin_accounts(id) ON DELETE SET NULL,
  changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS app_settings_audit_recent_idx ON app_settings_audit(setting_key, changed_at DESC);
INSERT INTO app_settings(setting_key,setting_value)
VALUES('rmg_salary_calculator', '{"version":1,"effectiveDate":"2026-12-01","status":"provisional","grades":{"1":21500,"2":20000,"3":19200,"4":17000,"5":9875},"allowances":{"medical":750,"food":1250,"transport":450},"houseRentRate":0.5,"otMultiplier":2,"otDivisor":208,"note":"প্রাথমিক মডেল—সরকারি গেজেট প্রকাশিত হলে সংশোধনযোগ্য"}'::jsonb)
ON CONFLICT(setting_key) DO NOTHING;

-- তাকওয়া (সম্পূর্ণ আলাদা Native অ্যাপ) মেইল লগইন: হিসাব ও ডেটা Smart
-- Salary-র app_users/user_data থেকে আলাদা টেবিলে, যাতে দুই অ্যাপের ডেটা
-- কখনো না মেশে। কর্মী কোড এখানে নেই। Additive migration only; বিদ্যমান
-- Smart Salary হিসাব/ডেটা অক্ষত থাকে।
CREATE TABLE IF NOT EXISTS taqwa_users (
  id BIGSERIAL PRIMARY KEY,
  email VARCHAR(254) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL DEFAULT '',
  password_hash TEXT NOT NULL,
  recovery_question TEXT,
  recovery_answer_hash TEXT,
  recovery_code_hash TEXT,
  recovery_fail_count INTEGER NOT NULL DEFAULT 0,
  recovery_locked_until TIMESTAMPTZ,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE IF NOT EXISTS taqwa_user_data (
  user_id BIGINT PRIMARY KEY REFERENCES taqwa_users(id) ON DELETE CASCADE,
  payload JSONB NOT NULL DEFAULT '{}'::jsonb,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Refresh token (JWT নবায়ন): কাঁচা token নয়, SHA-256 hash; ৩০ দিন মেয়াদ,
-- প্রতিটি নবায়নে rotation ও পুরোনোটি বাতিল। Additive migration only।
CREATE TABLE IF NOT EXISTS refresh_tokens (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL UNIQUE,
  expires_at TIMESTAMPTZ NOT NULL,
  revoked_at TIMESTAMPTZ,
  last_used_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS refresh_tokens_user_idx ON refresh_tokens(user_id);
