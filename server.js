import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import pg from 'pg';
import fs from 'node:fs';
import path from 'node:path';

const { Pool } = pg;
const required = ['DATABASE_URL', 'JWT_SECRET', 'ADMIN_USERNAME', 'ADMIN_PASSWORD_HASH', 'APP_ORIGIN'];
for (const key of required) if (!process.env[key]) throw new Error(`Missing environment variable: ${key}`);
if (process.env.JWT_SECRET.length < 32) throw new Error('JWT_SECRET must be at least 32 characters');
const pool = new Pool({ connectionString: process.env.DATABASE_URL, ssl: process.env.DATABASE_SSL === 'false' ? false : { rejectUnauthorized: false } });
const app = express();
app.set('trust proxy', 1);
app.use(helmet());
app.use(cors({ origin: process.env.APP_ORIGIN.split(',').map(x => x.trim()), methods: ['GET','POST','PUT','PATCH'], allowedHeaders: ['Content-Type','Authorization'] }));
app.use(express.json({ limit: '2mb' }));
const authLimit = rateLimit({ windowMs: 15 * 60 * 1000, limit: 12, standardHeaders: true, legacyHeaders: false });
const sign = (claims, expiresIn='12h') => jwt.sign(claims, process.env.JWT_SECRET, { expiresIn });
async function bearer(req,res,next){
  try {
    const token=(req.headers.authorization||'').replace(/^Bearer\s+/i,''); if(!token) throw 0;
    req.claims=jwt.verify(token,process.env.JWT_SECRET);
    if(req.claims.role==='user'){
      const q=await pool.query('SELECT is_active FROM app_users WHERE id=$1',[req.claims.sub]);
      if(!q.rowCount||!q.rows[0].is_active)return res.status(403).json({error:'এই অ্যাকাউন্টটি নিষ্ক্রিয়। Admin-এর সঙ্গে যোগাযোগ করুন।'});
    }
    next();
  } catch(e) { if(e===0 || e.name==='JsonWebTokenError' || e.name==='TokenExpiredError')return res.status(401).json({error:'অনুমোদন প্রয়োজন'}); res.status(503).json({error:'অনুমোদন যাচাই করা যাচ্ছে না'}); }
}
function adminOnly(req,res,next){ if(req.claims?.role!=='admin') return res.status(403).json({error:'অনুমতি নেই'}); next(); }
app.get('/api/health', async (_req,res) => { try { await pool.query('SELECT 1'); res.json({ok:true,service:'smart-salary-api'}); } catch { res.status(503).json({ok:false}); } });
app.post('/api/auth/register', authLimit, async (req,res) => {
  const {username, employeeCode, password, profile={}, email}=req.body||{};
  const mail=String(email||profile?.email||'').trim().toLowerCase();
  if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(mail) || !/^[a-z0-9._-]{3,80}$/i.test(username||'') || !employeeCode || String(employeeCode).length>80 || !password || password.length<8) return res.status(400).json({error:'ইউজারনেম, কর্মী কোড ও কমপক্ষে ৮ অক্ষরের পাসওয়ার্ড দিন'});
  try {
    const hash=await bcrypt.hash(password,12);
    const q=await pool.query('INSERT INTO app_users(username,employee_code,password_hash,profile,email) VALUES($1,$2,$3,$4,$5) RETURNING id,username,employee_code,profile,email,created_at',[username.toLowerCase(),String(employeeCode),hash,JSON.stringify({...profile,email:mail}),mail]);
    const u=q.rows[0]; await pool.query('INSERT INTO user_data(user_id,payload) VALUES($1,$2)',[u.id,JSON.stringify({})]);
    res.status(201).json({token:sign({sub:u.id,role:'user'}),user:{id:u.id,username:u.username,employeeCode:u.employee_code,profile:u.profile}});
  } catch(e) { if(e.code==='23505') return res.status(409).json({error:'ইউজারনেম, কর্মী কোড বা ইমেইল আগে থেকেই ব্যবহৃত হচ্ছে'}); res.status(500).json({error:'সার্ভারে হিসাব তৈরি করা যায়নি'}); }
});
app.post('/api/auth/login', authLimit, async (req,res) => {
  const {username,password}=req.body||{}; const q=await pool.query('SELECT * FROM app_users WHERE username=$1',[String(username||'').toLowerCase()]);
  if(!q.rowCount || !q.rows[0].is_active || !(await bcrypt.compare(String(password||''),q.rows[0].password_hash))) return res.status(401).json({error:'ইউজারনেম বা পাসওয়ার্ড সঠিক নয়'});
  const u=q.rows[0]; res.json({token:sign({sub:u.id,role:'user'}),user:{id:u.id,username:u.username,employeeCode:u.employee_code,profile:u.profile}});
});
app.get('/api/me', bearer, async (req,res) => { if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'}); const q=await pool.query('SELECT id,username,employee_code,profile,created_at FROM app_users WHERE id=$1',[req.claims.sub]); if(!q.rowCount)return res.status(404).json({error:'হিসাব পাওয়া যায়নি'}); res.json(q.rows[0]); });
app.patch('/api/profile', bearer, async (req,res) => { if(req.claims.role!=='user')return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'}); const p=req.body?.profile||{}; const email=String(p.email||'').trim().toLowerCase(); if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))return res.status(400).json({error:'সঠিক ইমেইল প্রয়োজন'}); try { const q=await pool.query("UPDATE app_users SET email=$2,employee_code=COALESCE(NULLIF($3,''),employee_code),profile=profile || $1::jsonb,updated_at=NOW() WHERE id=$4 RETURNING id",[JSON.stringify({email,name:String(p.name||''),ename:String(p.ename||''),desig:String(p.desig||'') }),email,String(p.employeeCode||''),req.claims.sub]); if(!q.rowCount)return res.status(404).json({error:'হিসাব পাওয়া যায়নি'}); res.json({ok:true}); } catch(e) { if(e.code==='23505')return res.status(409).json({error:'এই ইমেইল অন্য একটি অ্যাকাউন্টে ব্যবহৃত হচ্ছে'}); res.status(500).json({error:'প্রোফাইল আপডেট করা যায়নি'}); } });
app.put('/api/sync', bearer, async (req,res) => {
  if(req.claims.role!=='user') return res.status(403).json({error:'ব্যবহারকারী অনুমোদন প্রয়োজন'});
  const payload=req.body?.payload; if(!payload || typeof payload!=='object' || JSON.stringify(payload).length>1500000) return res.status(400).json({error:'ব্যাকআপ ডেটা সঠিক নয় বা খুব বড়'});
  await pool.query('INSERT INTO user_data(user_id,payload,updated_at) VALUES($1,$2,NOW()) ON CONFLICT(user_id) DO UPDATE SET payload=EXCLUDED.payload,updated_at=NOW()',[req.claims.sub,JSON.stringify(payload)]);
  res.json({ok:true,updatedAt:new Date().toISOString()});
});
app.get('/api/restore', bearer, async (req,res) => { if(req.claims.role!=='user')return res.status(403).json({error:'অনুমতি নেই'}); const q=await pool.query('SELECT payload,updated_at FROM user_data WHERE user_id=$1',[req.claims.sub]); res.json(q.rows[0]||{payload:{}}); });
app.post('/api/admin/login', authLimit, async (req,res) => {
  const {username,password}=req.body||{};
  const ok=String(username||'')===process.env.ADMIN_USERNAME && await bcrypt.compare(String(password||''),process.env.ADMIN_PASSWORD_HASH);
  if(!ok)return res.status(401).json({error:'Admin পরিচয় সঠিক নয়'});
  res.json({token:sign({role:'admin'},'30m'),expiresIn:1800});
});
app.get('/api/admin/stats', bearer, adminOnly, async (_req,res) => {
  const q=await pool.query("SELECT COUNT(*)::int AS total, COUNT(*) FILTER (WHERE is_active)::int AS active, COUNT(*) FILTER (WHERE NOT is_active)::int AS disabled, COUNT(*) FILTER (WHERE created_at >= date_trunc('month',NOW()))::int AS this_month FROM app_users");
  const recent=await pool.query("SELECT id,username,employee_code,email,is_active,created_at FROM app_users ORDER BY created_at DESC LIMIT 100");
  res.json({counts:q.rows[0],recentUsers:recent.rows});
});
app.patch('/api/admin/users/:id/status', bearer, adminOnly, async (req,res) => { const active=req.body?.active; if(typeof active!=='boolean')return res.status(400).json({error:'active true/false দিতে হবে'}); const q=await pool.query('UPDATE app_users SET is_active=$1,updated_at=NOW() WHERE id=$2 RETURNING id,is_active',[active,req.params.id]); if(!q.rowCount)return res.status(404).json({error:'ব্যবহারকারী পাওয়া যায়নি'}); res.json({ok:true,user:q.rows[0]}); });
app.post('/api/admin/users/:id/reset', bearer, adminOnly, async (req,res) => {
  if(req.body?.confirm!=='RESET_USER_DATA')return res.status(400).json({error:'নিশ্চিতকরণ টোকেন মেলেনি'});
  await pool.query('DELETE FROM user_data WHERE user_id=$1',[req.params.id]); res.json({ok:true,message:'ব্যবহারকারীর সার্ভার ব্যাকআপ মুছে দেওয়া হয়েছে; অ্যাকাউন্ট রাখা হয়েছে'});
});

app.post('/api/admin/users/:id/delete', bearer, adminOnly, async (req,res) => {
  if(req.body?.confirm!=='DELETE_USER_ACCOUNT')return res.status(400).json({error:'নিশ্চিতকরণ টোকেন মেলেনি'});
  const q=await pool.query('DELETE FROM app_users WHERE id=$1 RETURNING id',[req.params.id]);
  if(!q.rowCount)return res.status(404).json({error:'ব্যবহারকারী পাওয়া যায়নি'});
  res.json({ok:true,message:'সার্ভার অ্যাকাউন্ট ও তার ডেটা মুছে দেওয়া হয়েছে'});
});
app.use((_req,res)=>res.status(404).json({error:'Not found'}));
const port=Number(process.env.PORT||8080);
app.listen(port,()=>console.log(`Smart Salary API listening on ${port}`));
