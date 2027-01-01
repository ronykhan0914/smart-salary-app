# Native FCM push চালু করতে যা লাগবে

কোড সম্পূর্ণ আছে (token নিবন্ধন/re-register, foreground ব্যানার,
channel `daily-islamic`, TTL মেনে চলা)। শুধু Firebase-এর Android
client config ফাইলটি এই build-এ নেই বলে push এখন নিষ্ক্রিয় থাকে;
অ্যাপের বাকি সব কাজ স্বাভাবিক চলে।

## একটাই ফাইল লাগবে: `native/app/google-services.json`

1. Firebase Console-এ বিদ্যমান প্রকল্পটি খুলুন (Capacitor সংস্করণে
   যে প্রকল্পে push চলছে, সেটাই — নতুন প্রকল্প নয়)।
2. Project settings → Your apps-এ Android অ্যাপ
   `com.ronykhan.smart.salary` থাকলে সেখান থেকে
   `google-services.json` ডাউনলোড করুন। না থাকলে Add app → Android,
   package name হুবহু `com.ronykhan.smart.salary` দিয়ে যোগ করে
   ডাউনলোড করুন।
3. ফাইলটি রাখুন: `native/app/google-services.json`
   (নাম হুবহু, `app/` ফোল্ডারে — root বা `src/`-এ নয়)।
4. পরের Native build-এই push চালু হবে: Gradle-এ শর্তসাপেক্ষে
   google-services plugin apply হয়, ফাইল থাকলেই Firebase init হয়।
   আর কোনো কোড বদল লাগবে না।

`google-services.json` client config, গোপন চাবি নয়। তবে সার্ভারের
service-account JSON (Render-এর `FIREBASE_SERVICE_ACCOUNT_JSON`)
গোপন — সেটি অ্যাপে বা repo-তে কখনো নয়; সার্ভারে তা আগেই বসানো
আছে (Capacitor push চলছে), নতুন করে কিছু লাগবে না।

## যাচাই

- সার্ভার প্রস্তুত কি না: `GET /api/push/native-status` →
  `{"native":true,"configured":true}` হতে হবে।
- ফোনে: লগইন + নোটিফিকেশন অনুমতি চালু → token সার্ভারে নিবন্ধিত হবে।
- অ্যাডমিন test push বা পরের দৈনিক কুরআন/হাদিস বার্তায় ব্যানার
  আসবে — অ্যাপ খোলা থাকলেও (foreground ব্যানার), বন্ধ থাকলেও।
  ব্যানারে ট্যাপ করলে নোটিফিকেশন কেন্দ্র খুলবে।

## CI-তে ফাইল পৌঁছানো

Native workflow (`.github/workflows/native-android-build.yml`) এখন
`google-services.json` বসায় না। Capacitor workflow-এর মতো build-এর
আগে ফাইলটি তৈরি/বসানোর ধাপ যোগ করলে প্রতিটি CI APK-তে push চালু
থাকবে; নইলে ফাইলটি repo-তে commit করতে হবে।
