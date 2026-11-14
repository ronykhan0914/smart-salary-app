SMART SALARY — R5.2 FRONTEND + BACKEND
======================================

এই ZIP-এ Netlify PWA frontend এবং Render API একই repository root-এ আছে।

NETLIFY
- Repository root-ই publish directory (netlify.toml-এ publish = ".")।
- index.html, manifest.webmanifest, sw.js, api-config.js, admin.html, server.js, package.json, schema.sql এবং PNG/MP3 ফাইলগুলো একসঙ্গে রাখুন।

RENDER BACKEND
- Render-এ New Web Service তৈরি করে এই GitHub repository connect করুন।
- Root Directory ফাঁকা রাখুন (repository root)।
- Build Command: npm install
- Start Command: npm start
- Node.js 20+ ব্যবহার করুন।
- Render PostgreSQL-এর Internal Database URL `DATABASE_URL`-এ দিন।
- `JWT_SECRET` কমপক্ষে 32 অক্ষরের random secret হবে।
- `ADMIN_USERNAME`, `ADMIN_PASSWORD_HASH`, `APP_ORIGIN` এবং প্রয়োজনমতো `DATABASE_SSL` দিন।
- APP_ORIGIN: https://khanronysalaryapp.netlify.app
- root-এর schema.sql PostgreSQL-এ চালান।
- root-এর make-admin-hash.js দিয়ে Admin password hash তৈরি করুন; plain password কখনো GitHub বা ChatGPT-তে দেবেন না।
- deploy শেষে /api/health পরীক্ষা করুন।
- তারপর api-config.js-এ window.API_BASE-এ deployed API URL বসিয়ে Netlify redeploy করুন।

গুরুত্বপূর্ণ
- api-config.js-এ API_BASE ফাঁকা থাকলে অনলাইন account, sync এবং Admin API সক্রিয় নয়।
- Backend source included; এটি নিজে থেকে deploy/live নয়।
- ব্যক্তিগত বেতন-ইতিহাসের JSON/Excel বা import ZIP এই public repository-তে দেবেন না।
- Render Free PostgreSQL test database 13 Dec 2026-এ মেয়াদোত্তীর্ণ হবে।
- বাস্তব তথ্য ব্যবহারের আগে test account দিয়ে সব flow যাচাই করুন।
