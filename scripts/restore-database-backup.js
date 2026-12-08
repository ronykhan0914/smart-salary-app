import 'dotenv/config';
import { readFile } from 'node:fs/promises';
import { createDecipheriv, createHash } from 'node:crypto';
import { gunzipSync } from 'node:zlib';
import pg from 'pg';

const { Pool } = pg;
const file = process.argv[2];
if (!file) throw new Error('Usage: node scripts/restore-database-backup.js <backup.ssbak>');
if (process.env.RESTORE_CONFIRM !== 'REPLACE_DATABASE_DATA') {
  throw new Error('Safety stop: set RESTORE_CONFIRM=REPLACE_DATABASE_DATA only after confirming the target database may be overwritten.');
}
if (!process.env.DATABASE_URL || !process.env.JWT_SECRET) {
  throw new Error('DATABASE_URL and JWT_SECRET are required in the secure environment.');
}
function key(label) {
  return createHash('sha256').update(String(process.env.JWT_SECRET) + ':smart-salary:' + label).digest();
}
function decrypt(value) {
  if (value?.algorithm !== 'aes-256-gcm') throw new Error('Backup encryption format is unsupported.');
  const decipher = createDecipheriv('aes-256-gcm', key('database-archive'), Buffer.from(value.iv, 'base64'));
  decipher.setAuthTag(Buffer.from(value.tag, 'base64'));
  return Buffer.concat([decipher.update(Buffer.from(value.data, 'base64')), decipher.final()]);
}
const envelope = JSON.parse(await readFile(file, 'utf8'));
if (envelope.format !== 'smart-salary-encrypted-backup-v1') throw new Error('This is not a Smart Salary encrypted database backup.');
const snapshot = JSON.parse(gunzipSync(decrypt(envelope.encryption)).toString('utf8'));
if (snapshot.format !== 'smart-salary-postgres-json-v1' || !snapshot.tables || typeof snapshot.tables !== 'object') {
  throw new Error('Backup snapshot structure is invalid.');
}
const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.DATABASE_SSL === 'false' ? false : { rejectUnauthorized: false }, max: 1 });
const preferredOrder = ['admin_accounts','app_users','app_settings','app_settings_audit','user_data','daily_notifications','push_subscriptions','notification_preferences','admin_push_subscriptions','push_delivery_log'];
const names = Object.keys(snapshot.tables).filter(n => /^[A-Za-z0-9_]+$/.test(n));
const ordered = [...preferredOrder.filter(n => names.includes(n)), ...names.filter(n => !preferredOrder.includes(n)).sort()];
const client = await pool.connect();
try {
  await client.query('BEGIN');
  const quoted = names.map(n => 'public."' + n + '"').join(',');
  if (quoted) await client.query('TRUNCATE TABLE ' + quoted + ' RESTART IDENTITY CASCADE');
  let restored = 0;
  for (const name of ordered) {
    const rows = snapshot.tables[name];
    if (!Array.isArray(rows)) throw new Error('Invalid row list for table ' + name);
    for (const row of rows) {
      const columns = Object.keys(row);
      if (!columns.length || columns.some(c => !/^[A-Za-z0-9_]+$/.test(c))) continue;
      const sqlColumns = columns.map(c => '"' + c + '"').join(',');
      const values = columns.map((_, i) => '$' + (i + 1)).join(',');
      await client.query('INSERT INTO public."' + name + '" (' + sqlColumns + ') VALUES (' + values + ')', columns.map(c => row[c]));
      restored++;
    }
  }
  for (const name of ordered) {
    const rows = snapshot.tables[name] || [];
    if (!rows.length || !Object.prototype.hasOwnProperty.call(rows[0], 'id')) continue;
    const sequence = await client.query('SELECT pg_get_serial_sequence($1,$2) AS seq', ['public."' + name + '"', 'id']);
    if (sequence.rows[0]?.seq) {
      const max = await client.query('SELECT COALESCE(MAX(id),1)::bigint AS value FROM public."' + name + '"');
      await client.query('SELECT setval($1::regclass, $2, $3)', [sequence.rows[0].seq, max.rows[0].value, rows.length > 0]);
    }
  }
  await client.query('COMMIT');
  process.stdout.write(JSON.stringify({ ok: true, tables: ordered.length, rows: restored, backupCreatedAt: snapshot.createdAt }) + '\n');
} catch (error) {
  await client.query('ROLLBACK');
  throw error;
} finally {
  client.release();
  await pool.end();
}
