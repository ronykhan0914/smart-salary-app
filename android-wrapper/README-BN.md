# Smart Salary Android APK (Capacitor)

এই আলাদা wrapper folder Render backend/package.json পরিবর্তন করে না।

## Build flow
GitHub Actions-এর `Build Android APK` workflow `workflow_dispatch` থেকে চালানো হবে:
1. Node 22 ও Java 21 setup
2. Capacitor Android project scaffold/sync
3. Debug APK build
4. APK artifact হিসেবে upload

## Important
- Android wrapper hosted frontend URL load করে: https://smart-salary-frontend-914.onrender.com
- APK এখন প্রথম পর্যায়ে hosted web app wrapper; offline data/cache ও push notification native integration এখনও আলাদা করে যাচাই/উন্নয়ন করতে হবে।
- Build সফল হওয়া মানেই ফোনে ইনস্টল/ব্যবহার পরীক্ষা সফল নয়।
- Debug APK testing only; Play Store/release signing setup এখনও প্রয়োজন।
