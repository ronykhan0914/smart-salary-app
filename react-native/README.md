# Smart Salary — React Native সংস্করণ

রনির নির্দেশে (2026-12-25) Native Kotlin APK ফোনে ইনস্টলযোগ্য না হওয়ায় React Native 0.76 দিয়ে নতুন করে তৈরি।

- applicationId: `com.ronykhan.smart.salary` (বর্তমান অ্যাপের একই — আপডেট ইনস্টলের জন্য)
- versionName: 1.0.<পরের serial>, versionCode: serial + 1 (বিদ্যমান 1.0.x serial ধারাবাহিক; সর্বশেষ যাচাইকৃত release 1.0.2454, default 1.0.2455 / 2456)
- minSdk 24, Hermes, শুধু ARM architecture (armeabi-v7a + arm64-v8a), minify + shrinkResources — APK ছোট রাখতে
- Signing: বর্তমান অ্যাপের একই keystore secret; workflow-তে signer certificate SHA-256 যাচাই হয়
- Backend: একই Render API (`https://smart-salary-app.onrender.com`)

## ফিচার
হোম, দৈনিক ইনপুট (হাজিরা/শিফট/OT/ছুটির ধরন), বেতন কাঠামো ও গ্রেড, মাসের সারসংক্ষেপ, পে-স্লিপ (সব বোনাস/কর্তনসহ, শেয়ার), ছুটির হিসাব, বেতন ইতিহাস, বার্ষিক রিপোর্ট, প্রোফাইল, লগইন/রেজিস্ট্রেশন, ব্যাকআপ ও ক্লাউড সিঙ্ক (deletedKeysসহ), সেটিংস/থিম (emerald/dark/light), অ্যাডমিন (শুধু দেখা), অ্যাপ গাইড (২১ পাঠ), তাকওয়া (অফলাইন নামাজের সময়, দৈনিক হিসাব, কাজা, ইসলামিক ক্যালেন্ডার, সেহরি/ইফতার, কিবলা কম্পাস, GPS, নামাজের অ্যালার্ম নোটিফিকেশন)।

## সীমাবদ্ধতা
- তালিমের পাঠের ধর্মীয় যাচাই বাকি — পাঠের লেখা যোগ করা হয়নি।
- অ্যাডমিনের ঝুঁকিপূর্ণ কাজ ওয়েব অ্যাডমিনে থাকবে।
- বাস্তব ফোনে ইনস্টল/runtime পরীক্ষা APK তৈরি হওয়ার পর বাকি।

## Build
GitHub Actions workflow `.github/workflows/react-native-android-build.yml` (প্রস্তুত কপি: `react-native-android-build-workflow.yml`): unit test → TypeScript check → signed release APK → apksigner/aapt যাচাই → artifact `smart-salary-react-native-release-apk`।

© আব্দুর রহিম খান
