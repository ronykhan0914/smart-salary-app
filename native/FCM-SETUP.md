# FCM push চালু করতে যা লাগবে (বর্তমানে বন্ধ)

Native অ্যাপে push কোড সম্পূর্ণ আছে (`PushNotifications`,
`SmartSalaryMessagingService`, সার্ভারে `/api/push/native-subscribe`),
কিন্তু এই repo-তে `native/app/google-services.json` নেই বলে
Firebase init হয় না এবং push বাস্তবে আসে না। ভুয়া সফল দাবি করা যাবে না।

## চালু করার ধাপ

1. Firebase console-এ (সার্ভারের FCM service account যে project-এর,
   সেই একই project) Android app যোগ করুন:
   package name `com.ronykhan.smart.salary`।
2. সেখান থেকে `google-services.json` ডাউনলোড করে
   `native/app/google-services.json` হিসেবে বসান।
   `native/app/build.gradle.kts` ফাইল থাকলেই google-services plugin
   নিজে apply করে — কোড বদল লাগবে না।
3. সার্ভারে (Render) FCM service account env ঠিক আছে কি না যাচাই:
   `GET /api/push/native-status` → `configured: true` হতে হবে।
4. নতুন signed APK বানিয়ে ফোনে: লগইন → নোটিফিকেশন অনুমতি Allow →
   Admin push test পাঠিয়ে ব্যানার আসে কি না পরীক্ষা।

## Google Drive backup-এর জন্য

Drive কোড AuthorizationClient দিয়ে তৈরি। একই Google Cloud
project-এ Android OAuth client নিবন্ধিত থাকতে হবে:
package `com.ronykhan.smart.salary` + release signing SHA-1।
না থাকলে অ্যাপে সেই ত্রুটিই দেখাবে; JSON ব্যাকআপ তখনো চলবে।
