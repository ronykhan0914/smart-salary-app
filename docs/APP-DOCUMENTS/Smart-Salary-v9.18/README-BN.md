# Smart Salary App — সর্বশেষ ব্যবহারকারীর APK থেকে উদ্ধার করা snapshot

এই ফোল্ডারটি ব্যবহারকারীর সরবরাহ করা সর্বশেষ চূড়ান্ত APK (Smart Salary v9.18) থেকে উদ্ধার করা ফাইলগুলোর সংরক্ষণ কপি। এটিকে ভবিষ্যৎ আপডেটের জন্য reference/source snapshot হিসেবে ব্যবহার করতে হবে।

**গুরুত্বপূর্ণ:** এটি repository-এর বর্তমান production source-এর বিকল্প নয়; APK থেকে উদ্ধার করা HTML/assets-এর snapshot। পরবর্তী পরিবর্তনের আগে মূল repository-এর সর্বশেষ source, এই snapshot এবং APK-র আচরণ মিলিয়ে যাচাই করতে হবে। Snapshot থেকে সরাসরি production deploy করা যাবে না।

- App/package: Smart Salary / `com.ronykhan.smart.salary`
- Release label: `9.18`
- APK-এর HTML release tag: `v1.0.127`
- User-provided APK SHA-256: `b4071cf8d79432c291ea2ac3c2439032a7dae0a16b31cecee7bec25a94a7c5b7`

## ফাইলসমূহ
- `recovered-assets/index.html`: প্রধান অ্যাপ UI
- `recovered-assets/admin.html`: Admin UI
- `recovered-assets/daily.html`: Daily/related UI
- `recovered-assets/api-config.js`: API endpoint configuration
- `recovered-assets/sw.js`: Service worker
- `recovered-assets/manifest.webmanifest`: Web manifest
- `recovered-assets/COMPATIBILITY-REPORT.txt`: APK recovery/compatibility report

APK থেকে উদ্ধার করা binary assets (PNG/MP3) ও ZIP archive এই GitHub text-file uploader দিয়ে আপলোড করা যায়নি। সম্পূর্ণ archive আলাদা backup-এ রাখুন।
