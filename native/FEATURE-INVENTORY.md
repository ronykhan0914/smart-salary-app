# Smart Salary — ফিচার তালিকা (বর্তমান অ্যাপ অডিট, 2026-12-25)

উৎস: `~/workspace/smart-salary/repo/` (main-এর স্থানীয় clone, শুধু পড়া হয়েছে; কোনো পরিবর্তন নয়)।
বর্তমান প্রযুক্তি: HTML/CSS/JS frontend + Capacitor 8 Android wrapper (`android-wrapper/`), Node.js backend (`server.js`, Render), Neon PostgreSQL (`schema.sql`)।
Application ID: `com.ronykhan.smart.salary` (`android-wrapper/capacitor.config.json`)।

## মূল মডিউল ও বর্তমান অবস্থান

| ফিচার | বর্তমান ফাইল/অবস্থান | Native ধাপ |
|---|---|---|
| হোম/ড্যাশবোর্ড, মেনু টাইল (দৈনিক ইনপুট, বেতন ব্যবস্থাপনা, ছুটির হিসাব, রিপোর্ট, ব্যাকআপ, সেটিংস, অ্যাডমিন প্যানেল, অ্যাপ গাইড) | `index.html` (home-menu-tile) | ধাপ ১ (হোম স্ক্রিন) |
| লগইন/রেজিস্ট্রেশন/auth, প্রোফাইল, অফিস আইডি কার্ড | `index.html`, `server.js` `/api/auth/*`, `/api/profile` | ধাপ ৪ |
| বেতন কাঠামো ও হিসাব (মূল/বাড়ি ভাড়া/চিকিৎসা/যাতায়াত/খাদ্য, গ্রেড ক্যালকুলেটর) | `index.html` `ratesOf()`, `calculateSalaryEstimate()`, `DEFAULT_SALARY_CALC` | ধাপ ১ (লজিক), ধাপ ২ (UI) |
| দৈনিক ইনপুট: হাজিরা, শিফট (A/B/General/Off), ওভারটাইম ঘণ্টা, টিফিন/নাইট বিল | `index.html` `dayCalc()`, `dailyAllowances()` | ধাপ ২ |
| ছুটির হিসাব (নৈমিত্তিক/অর্জিত/অসুস্থতা/বিনা বেতন/কম্পেনসেটরি/উমরাহ/স্পেশাল), অনুপস্থিতি | `index.html` leave view, পে-স্লিপ leaveRows | ধাপ ৩ |
| মাসিক রেকর্ড/ইতিহাস, বোনাস (হাজিরা/শিফট/উৎসব), কর্তন (ফান্ড/বাস/ঋণ/কিউএস/অগ্রিম/কর/স্ট্যাম্প) | `index.html` hist view, `monthlyAutoBonuses()` | ধাপ ৩ |
| পে-স্লিপ (অফিস ফরম্যাট, প্রিন্ট/PDF), রিপোর্ট (OT/বার্ষিক) | `index.html` slip/reports view | ধাপ ৩ |
| ব্যাকআপ/রিস্টোর, ক্লাউড সিঙ্ক, Google Drive ব্যাকআপ | `index.html`, `server.js` `/api/sync*`, `/api/restore`, `/api/backup/drive/run` | ধাপ ৪ |
| নোটিফিকেশন (push, দৈনিক কুরআন/হাদিস), ইনবক্স | `server.js` `/api/push/*`, `/api/notifications/*`, `sw.js` | ধাপ ৪–৫ |
| অ্যাডমিন প্যানেল (ব্যবহারকারী, বেতন ক্যালকুলেটর কনফিগ, push পাঠানো) | `admin.html`, `server.js` `/api/admin/*` | ধাপ ৬ (ওয়েবেই থাকতে পারে, সিদ্ধান্ত বাকি) |
| থিম/ব্যাকগ্রাউন্ড (emerald প্রিমিয়াম থিম) | `index.html` CSS variables | ধাপ ১ (থিম), পরে সম্পূর্ণ |
| তাকওয়া: নামাজের সময়, দৈনিক নামাজের হিসাব (daily), কাজা (qada), তালিম (talim), ইসলামিক ক্যালেন্ডার, রমজান/সেহরি-ইফতার, নামাজের অ্যালার্ম, মসজিদ/লোকেশন (GPS), কিবলা | `namaz-module.js`, `daily.html`, `bangladesh-geo.json`, native alarm Java (`android-wrapper/setup-native-plugins.mjs`) | ধাপ ৫ |
| অফলাইন/PWA | `sw.js`, `manifest.webmanifest` | Native-এ Room/DataStore দিয়ে ধাপ ২–৪ |

## বেতন সূত্র (হুবহু, index.html থেকে)

- কাঠামো: `basic = (total − 2450) / 1.5`; `house = basic × 0.5`; চিকিৎসা 750, খাদ্য 1250, যাতায়াত 450।
- ওভারটাইম হার: `basic / 208 × 2`। দৈনিক মজুরি: `মোট বেতন / 30`।
- টিফিন বিল ৳22 (General শিফটে ঠিক ৫ ঘণ্টা OT); নাইট বিল ৳100 (General, ঠিক ৭ ঘণ্টা OT); নাইট বিল ৳45 (B শিফট, OT ≥ ১ ঘণ্টা); A শিফটে কোনোটিই নয়।
- অনুপস্থিত দিনে মজুরি 0; শুক্রবারে দৈনিক মজুরি প্রযোজ্য।
- হাজিরা বোনাস: মাসের ইনপুট সম্পূর্ণ + অনুপস্থিত 0 + ছুটি ≤ ১ দিন হলেই।
- পে-স্লিপ: `gross = বেতন + টিফিন/নাইট + বকেয়া + বোনাসসমূহ + OT + ধনাত্মক সমন্বয়`; `net = gross − সব কর্তন`।
- গ্রেড রেফারেন্স (প্রাথমিক মডেল): গ্রেড ১=21500, ২=20000, ৩=19200, ৪=17000, ৫=9875।
