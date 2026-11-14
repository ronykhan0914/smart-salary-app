# Smart Salary — Frontend + Backend (R5.2)

এই repository-তে Netlify PWA frontend এবং Render-এ চালানোর Node.js + PostgreSQL API একই root directory-তে আছে।

## বর্তমান অবস্থা
- Frontend: `index.html`, `admin.html`, `api-config.js`, `sw.js`
- Backend: `server.js`, `package.json`
- Database schema/migration: `schema.sql`
- Admin password hash helper: `make-admin-hash.js`
- `api-config.js`-এ `window.API_BASE = ''` রাখা আছে। তাই Backend deploy ও URL বসানো না পর্যন্ত অনলাইন অ্যাকাউন্ট, cross-device sync এবং Admin API সক্রিয় নয়।
- Personal salary-history imports এই public repository-তে নেই এবং এখানে যোগ করা যাবে না।

## Netlify frontend
এই repository-র root directory-ই Netlify publish directory। `netlify.toml` অনুযায়ী publish directory `.`।

## Render backend deploy
এই repository-র root-এ `package.json` এবং `server.js` আছে। তাই Render Web Service তৈরির সময়:
- Repository: `ronykhan0914/smart-salary-app`
- Root Directory: ফাঁকা রাখুন (repository root)
- Runtime: Node
- Build Command: `npm install`
- Start Command: `npm start`
- Node: 20 বা তার বেশি

Render Environment Variables:
- `DATABASE_URL`: Render PostgreSQL-এর Internal Database URL
- `JWT_SECRET`: কমপক্ষে 32 অক্ষরের random secret
- `ADMIN_USERNAME`: আপনার পছন্দের admin username
- `ADMIN_PASSWORD_HASH`: `make-admin-hash.js` দিয়ে তৈরি bcrypt hash
- `APP_ORIGIN`: `https://khanronysalaryapp.netlify.app` (ঠিক origin; শেষে slash নয়)
- `DATABASE_SSL`: Render PostgreSQL-এর জন্য সাধারণত `true`/unset

কোনো secret, database URL, admin password বা token GitHub-এ commit করবেন না এবং ChatGPT-তে পাঠাবেন না।

## Database প্রস্তুত করা
Render PostgreSQL-এর SQL Editor বা অনুমোদিত database client দিয়ে repository root-এর `schema.sql` একবার চালান। এটি `app_users` ও `user_data` তৈরি করে এবং পুরোনো schema-তে `is_active` ও `email` migration চালায়।

## Admin password hash
নিজের কম্পিউটারে Node.js 20+ এবং dependencies ইনস্টল করে:
`node make-admin-hash.js "আপনার-নিজের-দীর্ঘ-অনন্য-পাসওয়ার্ড"`
টার্মিনালে পাওয়া bcrypt hash-টি Render-এর `ADMIN_PASSWORD_HASH` variable-এ দিন। আসল password কাউকে পাঠাবেন না।

## Backend deploy হওয়ার পরে
1. `https://YOUR-API.onrender.com/api/health` খুলে `{"ok":true,...}` দেখুন।
2. `api-config.js`-এ `window.API_BASE = 'https://YOUR-API.onrender.com';` বসান।
3. Netlify-তে frontend redeploy করুন।
4. `/admin.html` খুলে API Base URL, admin username এবং password দিয়ে লগইন পরীক্ষা করুন।
5. আগে শুধু test account ও dummy data দিয়ে registration, login, profile update, sync, restore, admin disable/enable, reset ও delete পরীক্ষা করুন।

## API endpoints
- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/me`
- `PATCH /api/profile`
- `PUT /api/sync`
- `GET /api/restore`
- `POST /api/admin/login`
- `GET /api/admin/stats`
- `PATCH /api/admin/users/:id/status`
- `POST /api/admin/users/:id/reset`
- `POST /api/admin/users/:id/delete`

## গুরুত্বপূর্ণ সীমা ও নিরাপত্তা
- Backend source থাকা মানেই Backend live হওয়া নয়। API deploy, schema migration, CORS এবং end-to-end পরীক্ষা শেষ না হওয়া পর্যন্ত বাস্তব ব্যবহারকারীর তথ্য দেবেন না।
- Admin disable server login/API access বন্ধ করে; অন্যের ফোনে আগে থেকে থাকা localStorage তথ্য দূর থেকে মুছতে পারে না।
- Server backup reset কেবল server-এ থাকা backup মুছে; ফোনের local data নয়।
- Google Drive integration-এর জন্য আলাদা Google OAuth Web Client ID, Drive API এবং consent configuration প্রয়োজন। `GCID` placeholder থাকলে Drive backup চালু নয়।
- Render Free PostgreSQL test database 13 December 2026-এ মেয়াদোত্তীর্ণ হবে। তার আগে প্রয়োজন হলে ডেটা export/migrate করতে হবে; এটিকে স্থায়ী production storage ধরে নেবেন না।
- কোনো hosting plan upgrade বা paid resource তৈরি করবেন না, যদি না আগে খরচ স্পষ্টভাবে অনুমোদন করা হয়।
