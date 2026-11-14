# Smart Salary — আলাদা API সার্ভার

এই সার্ভারটি Netlify-তে থাকা PWA থেকে আলাদা করে Render/Railway/Fly.io-তে চালানোর জন্য প্রস্তুত Node.js + PostgreSQL API starter। এটি নিজে থেকে প্রকাশিত/চালু নয়; আপনার hosting account, PostgreSQL database এবং environment variables সেট করতে হবে।

## কী দেয়
- আলাদা user registration/login; password bcrypt দিয়ে hash হয়
- JWT protected profile, backup sync এবং restore API
- আলাদা Admin login (username/password server environment-এ; frontend-এ নয়)
- Admin stats: মোট account, চলতি মাসের account, সর্বশেষ ৫০ account
- Admin backup reset endpoint
- Rate limiting, Helmet security headers, strict CORS

## Deploy
1. একটি PostgreSQL database তৈরি করুন এবং `schema.sql` একবার চালান।
2. এই `server` ফোল্ডারটি GitHub repository-তে দিন; Render-এ নতুন **Web Service** তৈরি করে Root Directory `server`, Build Command `npm install`, Start Command `npm start` দিন।
3. Render Environment-এ `.env.example`-এর সব মান দিন। `APP_ORIGIN`-এ আপনার Netlify app-এর সঠিক HTTPS origin দিন।
4. Admin password hash তৈরি: `npm install` চালিয়ে `node make-admin-hash.js "আপনার-দীর্ঘ-অনন্য-পাসওয়ার্ড"`; আউটপুট `ADMIN_PASSWORD_HASH`-এ দিন। Plain password কোথাও commit করবেন না।
5. Deploy শেষে `https://আপনার-api-domain/api/health` খুলে `ok:true` দেখুন।

## API endpoints
- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/me` (Bearer user token)
- `PUT /api/sync` (Bearer user token)
- `GET /api/restore` (Bearer user token)
- `POST /api/admin/login`
- `GET /api/admin/stats` (Bearer admin token)
- `POST /api/admin/users/:id/reset` with `{ "confirm": "RESET_USER_DATA" }`

## গুরুত্বপূর্ণ সীমা
এই API starter-এর endpoint-গুলো প্রস্তুত, কিন্তু বর্তমান PWA-র login/register form-এ API domain বসিয়ে পূর্ণ server sync চালু করা এই প্যাকেজের পরবর্তী integration ধাপ। API চালু করলেই বর্তমান localStorage account স্বয়ংক্রিয়ভাবে server-এ চলে যাবে না। Admin reset শুধু server backup মুছে; ফোনে থাকা localStorage data মুছে না। অ্যাপের নতুন সংস্করণ Netlify-তে publish করলে PWA update পাবে; স্বয়ংক্রিয় update notification-এর জন্য পরের ধাপে frontend update banner যুক্ত করতে হবে।

Production ব্যবহারের আগে HTTPS, database backup, privacy policy, account deletion flow এবং security review সম্পন্ন করুন।


## R5 changes
- `schema.sql` now adds `email` and `is_active` columns and a unique email index. Run the complete schema file on the existing database before deploying this version. Existing accounts with no email must add one in their Profile page.
- New registrations require a unique email. The profile endpoint updates email and employee code.
- Admin stats include active/disabled accounts and email; Admin can disable or re-enable accounts. Disabled accounts are rejected at login and each authenticated API request.
- The user must still deploy this API and set the front-end `API_BASE`; the included source is not a live backend deployment.
