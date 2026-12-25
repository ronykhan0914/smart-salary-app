# Smart Salary Native — আর্কিটেকচার পরিকল্পনা (ধাপ ১)

## সিদ্ধান্ত
- প্রযুক্তি: Kotlin + Jetpack Compose, একই applicationId `com.ronykhan.smart.salary` (আপগ্রেড পথ খোলা রাখতে)।
- বর্তমান চলমান অ্যাপ/main branch অক্ষত; Native প্রজেক্ট আলাদা ফোল্ডারে (`~/workspace/smart-salary/native/`)। সব ধাপ শেষ ও মালিকের অনুমোদন ছাড়া মূল অ্যাপের জায়গায় বসানো হবে না।
- একই backend: Render `https://smart-salary-app.onrender.com` (`api-config.js`-এর `API_BASE`), একই Neon PostgreSQL — পুরোনো অ্যাকাউন্ট ও ডাটা অক্ষত থাকবে।
- অফলাইন-প্রথম: Room (স্থানীয় ডাটা) + DataStore (সেটিংস/টোকেন), পরে `/api/sync` দিয়ে সিঙ্ক — বর্তমান localStorage + cloudSync মডেলের Native রূপ।

## API endpoint তালিকা (server.js থেকে, 2026-12-25 অডিট)
- Auth/প্রোফাইল: `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/change-password`, `GET /api/me`, `PATCH /api/profile`
- সিঙ্ক/ব্যাকআপ: `PUT /api/sync`, `GET|POST /api/sync/operations`, `GET /api/restore`, `POST /api/backup/drive/run`
- পাবলিক কনফিগ: `GET /api/public/salary-calculator`, `GET /api/public/signup-salary-allowances`, `GET /api/health`
- নোটিফিকেশন/push: `GET /api/notifications/inbox`, `GET|PUT /api/notifications/preferences`, `GET /api/push/public-key`, `POST|DELETE /api/push/subscribe`, `POST|DELETE /api/push/native-subscribe`, `GET /api/push/native-status`, `POST /api/push/dispatch/:kind`, `POST /api/push/dispatch/update`
- দৈনিক কনটেন্ট: `GET /api/daily/:kind/:date`, `GET /api/daily/quran/archive/:days`
- অ্যাডমিন: `/api/admin/login|me|stats|users|admins|activity|salary-calculator|signup-salary-allowances|drive/*|push/*` ইত্যাদি (admin.html-এর জন্য; Native অ্যাপে ধাপ ৬-এ সিদ্ধান্ত)

## ধাপ পরিকল্পনা
1. **ধাপ ১ (এই ডেলিভারি):** প্রজেক্ট কাঠামো, emerald থিম, বাংলা হোম স্ক্রিন, বেতন হিসাব লজিক (Kotlin) + unit test, GitHub Actions build workflow (push ছাড়া)।
2. ধাপ ২: দৈনিক ইনপুট (হাজিরা/শিফট/OT), Room ডাটাবেস, বেতন কাঠামো UI।
3. ধাপ ৩: ছুটি, মাসিক রেকর্ড, পে-স্লিপ, রিপোর্ট।
4. ধাপ ৪: লগইন/auth, প্রোফাইল, সিঙ্ক/ব্যাকআপ, নোটিফিকেশন।
5. ধাপ ৫: তাকওয়া মডিউল — নামাজের সময়/হিসাব/কাজা/তালিম/ক্যালেন্ডার/রমজান/অ্যালার্ম/কিবলা/GPS।
6. ধাপ ৬: থিম সম্পূর্ণ, অ্যাডমিন সিদ্ধান্ত, signed APK, বাস্তব ডিভাইস পরীক্ষা, চূড়ান্ত রিলিজ (মালিকের অনুমোদনসাপেক্ষে)।

## Build
- এই মেশিনে Java/Android SDK নেই, তাই local build সম্ভব নয় (build PASS দাবি করা হয়নি)।
- `.github/workflows/android-build.yml` রাখা আছে: `feature/native-*` branch-এ push বা manual dispatch-এ unit test + debug APK build হবে। এখনো push করা হয়নি।

## ধাপ ৪ (সম্পন্ন, 2026-12-25)
- লগইন/auth: `POST /api/auth/login {username,password}` → `{token,user:{id,username,employeeCode,profile}}`; register/change-password/me client-ও আছে। টোকেন AndroidKeyStore AES-GCM এনক্রিপ্টেড (নতুন dependency নয়), পাসওয়ার্ড সংরক্ষণ হয় না। অফলাইনে লগইন ছাড়া অ্যাপ চলে।
- প্রোফাইল: name/ename/desig/employeeCode/email + গ্রেড (রেফারেন্স বেতন 21500/20000/19200/17000/9875)/মাসিক মোট বেতন/শিফট। মাসিক বেতন এখন প্রোফাইল থেকে; সার্ভারে `PATCH /api/profile` শুধু ওই ৫টি key নেয় (email বাধ্যতামূলক), গ্রেড/বেতন ফোনে থাকে।
- সিঙ্ক: `POST /api/sync/operations` entity `day`, payload বর্তমান `{d,st,sh,oh,ti,ni}` আকারে; অফলাইন-প্রথম, সংঘাতে একই তারিখে সর্বশেষ পাঠানো রেকর্ড জেতে (সার্ভারের merge নিয়ম), ডাউনলোড Room-এ upsert। সীমাবদ্ধতা: deletedKeys এখনো পাঠানো হয় না।
- API client: HttpURLConnection + org.json (built-in) — OkHttp/Retrofit/DataStore dependency যোগ হয়নি।
- সেটিংস: থিম পছন্দ (পূর্ণ প্রয়োগ ধাপ ৬), কুরআন/হাদিস নোটিফিকেশন `GET|PUT /api/notifications/preferences`।
- Build: NOT RUN (Java নেই, push নিষেধ)। Live health check-এ Render সাড়া দেয়নি (timeout, সম্ভবত cold start) — live যাচাই হয়নি, endpoint আকার server.js পড়ে যাচাই করা।
