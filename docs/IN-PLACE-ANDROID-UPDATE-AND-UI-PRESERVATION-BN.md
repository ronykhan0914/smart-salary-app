# Smart Salary — সম্পূর্ণ Native Android Migration Contract

**মালিকের নতুন নির্দেশ (2026-12-24):** Production Smart Salary-কে সম্পূর্ণ Native Android (Kotlin + Jetpack Compose) অ্যাপে রূপান্তর করতে হবে। HTML/CSS/JavaScript + Capacitor WebView আর চূড়ান্ত Production UI/runtime হবে না।

## লক্ষ্য আর্কিটেকচার
- Android UI: Kotlin + Jetpack Compose; প্রতিটি production screen native Compose-এ।
- Architecture: MVVM + ViewModel + Kotlin Coroutines/Flow; domain/use-case layer এবং repository boundary।
- Local persistence: Room; encrypted DataStore/Android Keystore যেখানে প্রয়োজন।
- Network: Retrofit/OkHttp বা Ktor-এর একটি consistent client; বিদ্যমান Node.js/Express API contract অপরিবর্তিত।
- Background work: WorkManager; exact prayer alarms-এর জন্য Android AlarmManager এবং প্রয়োজনীয় permission/reboot rescheduling।
- Location/sensors: Fused Location Provider/GNSS, Geocoder এবং Android sensor APIs; runtime permission ও battery policy handling।
- PDF/share/files: Android Storage Access Framework, FileProvider ও native share sheet।
- Notifications: Android notification channels, FCM integration, daily Quran/Hadith, alarm/full-screen intent policy।
- Backend: Render Node.js/Express + PostgreSQL/Neon schema/API অপরিবর্তিত; production DB destructive migration নিষিদ্ধ।

## UI ও আচরণগত সমতা
- বিদ্যমান Smart Salary-এর সব screen, navigation, typography, colors, card hierarchy, spacing, icons, animation, responsive behavior এবং user flow-এর visual/functional parity আবশ্যক।
- Approved prayer baseline PRAYER-05-GOLD-03-সহ বিদ্যমান অনুমোদিত ডিজাইন screenshot reference হিসেবে freeze করতে হবে।
- Compose-এ নতুন করে আঁকার সময় অনিচ্ছাকৃত redesign নয়; screen-by-screen screenshot comparison ও owner acceptance প্রয়োজন।
- Weather animation অপসারণের পূর্ব নির্দেশনা বহাল।
- Salary calculation, attendance, OT, leave, holiday, allowance, bonus, deduction, payslip, history, account/admin, backup, prayer, Ramadan, GPS, compass ও alarm-এর বর্তমান নিয়ম/ফিচার বাদ দেওয়া যাবে না।

## ইন-প্লেস আপডেট ও ডেটা নিরাপত্তা
- Production applicationId অপরিবর্তিত: com.ronykhan.smart.salary।
- App name: Smart Salary।
- Release signer SHA-256 অপরিবর্তিত: 2d312373b38393e8c9309ed328084f1a4a9bac662da2c1566d7f3f73f660e91b।
- versionCode সর্বশেষ ইনস্টল করা code 2297-এর চেয়ে বেশি; প্রতিটি build-এ actual APK metadata যাচাই।
- পুরোনো WebView app থেকে Room-এ account/session/preferences/salary/history/local records নিরাপদে স্থানান্তরের one-time migration path আবশ্যক। Export/import বা signed migration bridge ছাড়া WebView data সরাসরি মুছে ফেলা যাবে না।
- একই backend/API এবং user account বজায় থাকবে। DB reset, schema drop, app data clear, package ID change, signing-key replacement বা uninstall-নির্ভর update নিষিদ্ধ।
- Native app parity ও migration tests PASS না হওয়া পর্যন্ত পুরোনো production APK install/update path অক্ষত থাকবে।

## বাস্তবায়নের বাধ্যতামূলক পর্যায়
1. Inventory/freeze: main source commit, all routes/screens, JS functions, API endpoints, localStorage keys, calculation fixtures, screenshots ও native plugin behavior catalog।
2. Domain/API port: existing rules-কে Kotlin domain models/use-cases-এ port; golden test fixtures দিয়ে পুরোনো ফলাফলের সঙ্গে exact comparison।
3. Persistence migration: Room schema, DAO/repository, encrypted preferences, legacy WebView storage extraction ও retry-safe migration।
4. Feature-by-feature Compose port: authentication, dashboard, attendance, salary, OT, leave/holiday, history, payslip, profile/admin, settings/themes, backup/restore, prayer/Ramadan, GPS/compass, alarms/notifications।
5. Platform integrations: FCM, exact alarms, full-screen alarm, reboot restore, background location, sensors, PDF/share, offline cache ও lifecycle।
6. Parity/regression: automated unit/UI/API tests, screenshot diff, accessibility, Bengali font/rendering, low-memory performance, offline/online and permission-denial cases।
7. Release candidate: same package ID and signer, greater versionCode; APK/AAB metadata, signature, SHA-256, payload and install-over tests।
8. Physical device gate: existing app uninstall না করে install; account/session, local history, settings, payslip, backend sync, alarms/GPS/notifications verify। Data loss বা visual/feature regression থাকলে release blocked।
9. Release: CI and physical tests PASS, report with evidence, then owner approval before merge/release।

## বর্তমান Native preview-এর অবস্থা
native-android/ Compose scaffold কেবল প্রাথমিক placeholder; এটি পূর্ণ Smart Salary নয়। এর আলাদা preview applicationId production update হিসেবে ব্যবহার করা যাবে না। Migration implementation শেষ হলে production package identity ও existing signer-এ আলাদা release candidate তৈরি হবে। Preview scaffold compile হওয়া migration completion বা feature parity-এর প্রমাণ নয়।

## কাজের নীতি
- Existing main ও user data সুরক্ষিত; feature-by-feature incremental migration।
- No speculative success claims; প্রতিটি gate PASS/BLOCKED/NOT TESTED হিসেবে রিপোর্ট।
- Production release, main merge বা data-affecting action-এর আগে owner approval।