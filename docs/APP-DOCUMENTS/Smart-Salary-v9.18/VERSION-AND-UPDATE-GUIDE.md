# ভবিষ্যৎ আপডেট নির্দেশিকা (বাংলা)

1. এই snapshot-টি সর্বশেষ user-confirmed app version-এর reference; production source replace করার জন্য একে একা ব্যবহার করবেন না।
2. কাজ শুরুর আগে GitHub repository-এর `main` branch-এর বর্তমান source এবং deployment status যাচাই করুন।
3. APK ও snapshot-এর feature/UI behavior তুলনা করে পরিবর্তন নির্ধারণ করুন।
4. API/configuration secrets, personal salary data, database credentials বা user data GitHub-এ যোগ করবেন না।
5. Android APK update-এর জন্য package ID একই থাকতে হবে এবং signing key/versionCode ধারাবাহিকতা যাচাই করতে হবে। Signing key না থাকলে upgrade compatibility নিশ্চিত নয়; uninstall করলে local data হারানোর ঝুঁকি আছে।
6. Build/deploy করার আগে responsive UI, login/register, salary calculation, persistence, notifications, admin flow, permissions, offline behavior ও install/update compatibility regression-test করুন।
7. ব্যবহারকারীর confirmation ছাড়া confirmed-final UI/logic পরিবর্তন বা production deploy করবেন না।
