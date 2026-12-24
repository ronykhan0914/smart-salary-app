# Smart Salary — ইন-প্লেস Android আপডেট ও UI সংরক্ষণ চুক্তি

**মালিকের নির্দেশ:** বর্তমান ফোনে ইনস্টল করা Smart Salary অ্যাপের ওপর সরাসরি আপডেট ইনস্টল হবে; ওয়েবসাইট/অ্যাপের মূল গঠন, ব্যবসায়িক নিয়ম, ডেটা, নেভিগেশন ও সম্পূর্ণ দৃশ্যমান ডিজাইন অক্ষত থাকবে।

## 1. চূড়ান্ত আর্কিটেকচারের সিদ্ধান্ত

বর্তমান production app-এর canonical UI ও business logic থাকবে বিদ্যমান HTML/CSS/JavaScript frontend-এ। Android app থাকবে একই Capacitor 8 Android shell-এ, যেখানে প্রয়োজনীয় platform-specific কাজ Kotlin/Java Capacitor plugin/bridge দিয়ে করা হবে।

এ কাজের অর্থ Compose দিয়ে পুরো UI নতুন করে বানানো নয়। আলাদা Compose UI হলে বর্তমান CSS layout, responsive behavior, typography, animations, screen order, interactions এবং design fidelity বদলে যেতে পারে। তাই Compose preview branch-টি কেবল isolated technical preview; production update path বা final APK-এর উৎস নয়।

- Frontend source of truth: বিদ্যমান root `index.html`, `namaz-module.js`, অন্যান্য HTML/JS/CSS/assets।
- Android packaging: বিদ্যমান `android-wrapper/` + Capacitor 8।
- Existing native integration: `android-wrapper/setup-native-plugins.mjs` এবং Capacitor plugins।
- Backend/API/database: বিদ্যমান Node.js/Express + PostgreSQL contract; অনুমোদন ছাড়া কোনো পরিবর্তন নয়।
- Native additions: কেবল Android platform capability (alarm, notification, exact alarm, background location, sensors/compass, secure local credential storage, file/share, lifecycle) এবং তার bridge/tests। বিদ্যমান screen UI-তে অপ্রয়োজনীয় পরিবর্তন নয়।

## 2. বাধ্যতামূলক in-place update identity

| বিষয় | অপরিবর্তনীয় মান / শর্ত |
|---|---|
| applicationId | `com.ronykhan.smart.salary` |
| App name | `Smart Salary` |
| Release signer SHA-256 | `2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b` |
| Version code | ইনস্টল করা সংস্করণের চেয়ে বড়; সর্বশেষ জানা installed v1.0.2296 / code 2297-এর চেয়ে অবশ্যই বড় |
| Version name | build workflow থেকে নির্ধারিত, APK metadata-তে যাচাই করা |
| Data | update-এর সময় app data, account, salary history, settings বা localStorage মুছে ফেলা যাবে না |

বর্তমান release workflow `versionCode = GITHUB_RUN_NUMBER + 2` ব্যবহার করে এবং pinned signer certificate যাচাই করে। প্রতিটি candidate build-এ actual `aapt dump badging`, `apksigner verify --print-certs`, APK SHA-256 এবং artifact size পরীক্ষা আবশ্যক। শুধু workflow source-এ এই মান লেখা থাকলেই release compatible প্রমাণ হয় না।

## 3. UI ও মূল গঠন সংরক্ষণ

- বিদ্যমান screen hierarchy, HTML structure, CSS selectors/layout, font, icon, color, background, spacing, animation, responsive breakpoints, menu order এবং navigation অপরিবর্তিত।
- অনুমোদিত Prayer design baseline `PRAYER-05-GOLD-03` এবং অন্য সব বিদ্যমান অনুমোদিত screen design অক্ষত।
- Salary calculation, attendance, leave, holiday, OT, allowance, bonus, deduction, history এবং payslip formula/format পরিবর্তন নয়।
- Authentication, profile, role/admin access, API payload, PostgreSQL schema এবং existing account data অপরিবর্তিত।
- Existing localStorage key/data format ও service-worker/cache strategy-তে breaking change নয়। Cache update হলে old/new asset transition পরীক্ষা করতে হবে।
- নতুন native bridge-এ UI পরিবর্তন প্রয়োজন হলে সেটি আলাদা scope; visual parity screenshot এবং owner approval ছাড়া নয়।
- Existing app data clear, reinstall, package ID change, signing key replacement বা production DB reset কোনো অবস্থায় নয়।

## 4. বাস্তবায়ন ধাপ

1. **Baseline freeze:** production `main`-এর exact commit, installed release identity, current web bundle, UI screenshots এবং salary calculation fixtures নথিভুক্ত।
2. **Existing shell hardening:** বর্তমান Capacitor project ও release pipeline-কে canonical রেখে reproducible Gradle sync/build নিশ্চিত।
3. **Native bridge completion:** প্রতিটি প্রয়োজনীয় Android capability-এর bridge contract, permission handling, lifecycle/reboot behavior, error handling ও tests সম্পূর্ণ; frontend API/visual layer অপরিবর্তিত।
4. **Data safety:** localStorage, account/session, offline records, backend sync এবং backup/restore-এর before/after round-trip tests; কোনো destructive migration নয়।
5. **Regression:** login/register, dashboard, daily entry, salary, attendance/leave/holiday, OT, history, payslip/PDF/share, settings, notifications, Prayer/Ramadan, GPS/compass, alarm, backup/restore এবং update flow।
6. **Build validation:** existing production package ID-তে signed release APK; package ID, signer, versionCode, versionName, size, SHA-256 যাচাই।
7. **Install-over test:** বিদ্যমান app uninstall না করে test phone-এ candidate APK install; app data, login/session, salary history, settings, payslip ও core flows যাচাই।
8. **Release gate:** emulator/CI PASS এবং physical-device install-over PASS ছাড়া final update link নয়। Merge/release-এর জন্য মালিকের অনুমোদন প্রয়োজন।

## 5. Native Compose preview-এর সীমা

`native-android/`-এর আলাদা `com.ronykhan.smart.salary.nativepreview` applicationId কেবল isolated preview build-এর জন্য। এটি production app-এর update নয়, production release workflow-তে অন্তর্ভুক্ত হবে না, এবং ব্যবহারকারীকে বর্তমান app-এর ওপর install করতে বলা যাবে না। এই preview-এর scaffold completion-কে app migration বা feature parity বলা যাবে না।

## 6. Release report-এ আবশ্যিক প্রমাণ

- source commit ও branch
- changed-file list এবং diff review
- CI workflow run ও সব test result
- APK package/applicationId, versionName, versionCode
- signer SHA-256
- APK SHA-256 ও byte size
- install-over test-এর ফল ও data-preservation checklist
- known limitations

কোনো পরীক্ষা চালানো না হলে সেটি স্পষ্টভাবে BLOCKED/NOT TESTED হিসেবে থাকবে। Source inspection বা successful compile একা physical install/update compatibility প্রমাণ করে না।