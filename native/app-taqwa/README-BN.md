# তাকওয়া — Native Android অ্যাপ

তাকওয়া একটি সম্পূর্ণ স্বতন্ত্র Native Android অ্যাপ (Kotlin + Jetpack Compose)।
এটি Smart Salary থেকে আলাদা অ্যাপ: আলাদা package (`com.ronykhan.taqwa`),
আলাদা version ধারা, আলাদা ডেটা। Smart Salary-র বেতন/পে-স্লিপ অংশ এতে নেই।

- **ট্রেডমার্ক ও মালিকানা:** © আব্দুর রহিম খান। তাকওয়া তাঁর ট্রেডমার্কে পরিচালিত।
- **বর্তমান version:** `1.0.1` (versionCode `1`) — তাকওয়ার নিজস্ব ধারার প্রথম release।

## অ্যাপে যা আছে

- নামাজের সময়, আজান/নামাজের অ্যালার্ম ও দৈনিক নামাজের হিসাব
- কাজা নামাজের হিসাব
- ইসলামিক (হিজরি) ক্যালেন্ডার, রমজান, সেহরি-ইফতার
- কিবলা দিক
- তালিম পাঠের লাইব্রেরি
- বাংলাদেশের পূর্ণ অবস্থান-তালিকা অনুযায়ী অবস্থান বাছাই: ৮ বিভাগ, ৬৪ জেলা,
  ৫০৩ উপজেলা, ১৩ সিটি কর্পোরেশন, ৪,৫৮২ ইউনিয়ন, ৩২৫ পৌরসভা,
  ৯০,০৪৯ গ্রাম, ৬৩,২৩৮ মৌজা, ১০,৬৩৬ পৌর এলাকা ও ৪,৫১৭ সিটি এলাকা
  (বাংলা + ইংরেজি নাম, স্থানাঙ্ক যেখানে আছে)। বাংলা/ইংরেজি দুটোতেই
  বানান-ভিন্নতা সহ্য করে খোঁজা যায়; GPS থেকে নিকটতম গ্রাম/এলাকা
  অফলাইনে বের হয়। যেসব স্থানের বাংলা নাম উৎসে নেই (গ্রাম ১,৯০১,
  মৌজা ৯,০৬০, পৌর এলাকা ৪,২৯৪, সিটি এলাকা ২,৮৬৬, পৌরসভা ২০,
  ইউনিয়ন ৩), সেগুলোর ইংরেজি নাম দেখানো হয় — অনুমানী নাম বসানো হয়নি।
- মসজিদের কাছে গেলে নীরব (DND) মোডের সুবিধা (ব্যবহারকারী চালু করলে)

## ডেটা উৎস ও লাইসেন্স

- অবস্থান-তালিকার ডেটা: **Bangladesh Geo by Sharif Uddin Jumman
  (Jummania)**, https://geo.jummania.com/ — ডেটা লাইসেন্স
  **CC BY 4.0** (https://creativecommons.org/licenses/by/4.0/)।
  উৎস repo: https://github.com/jummania/Bangladesh-Geo
  (commit `bd650197d287dfe697e2e7312003fd60da4b9c5d`)।
- অভিযোজন: প্রয়োজনীয় ক্ষেত্র বাছাই, স্থানাঙ্ক ৫ দশমিক পর্যন্ত সংক্ষেপ,
  সিটি এলাকা তাদের থানা অনুযায়ী গোষ্ঠীভুক্ত, ইউনিয়ন/থানা-বিহীন মৌজা
  প্রমাণিত সংযোগ থাকলে সেই ইউনিয়ন/থানায় যুক্ত; নাম বদলানো হয়নি।
- Asset: `src/main/assets/bangladesh-geo.txt` (hierarchy) ও
  `bangladesh-places-1..4.txt` (গ্রাম/মৌজা/এলাকা, একটি যৌক্তিক ফাইলের ৪ খণ্ড)। পুরোনো
  `bangladesh-villages.txt` আর ব্যবহার হয় না (নির্দেশিকা stub)।
- একই কৃতিত্ব অ্যাপের শর্তাবলিতেও (`terms-bn.txt`) আছে।

## অফলাইন নীতি

- অ্যাপটি **অফলাইন-প্রথম**: নামাজের সময়, ক্যালেন্ডার, হিসাব ও তালিম
  ইন্টারনেট ছাড়াই ফোনে হিসাব/সংরক্ষণ হয়।
- ব্যবহারকারীর নামাজের হিসাব, কাজা, সেটিংস ও অবস্থান **ফোনেই থাকে**;
  নিজস্ব কোনো সার্ভারে পাঠানো হয় না।
- ইন্টারনেট লাগতে পারে শুধু ঐচ্ছিক সুবিধায় (নিচে Google লগইন/Drive ব্যাকআপ)
  এবং ব্যবহারকারী নিজে চালু করলে অবস্থান (GPS) যাচাইয়ে।

## Google লগইন (ঐচ্ছিক)

- Google লগইন **বাধ্যতামূলক নয়**। লগইন ছাড়াই অ্যাপের সব মূল সুবিধা চলবে।
- লগইন করলে সুবিধা: নিজের Google Drive-এ হিসাবের ব্যাকআপ রাখা ও
  অন্য ফোনে ফিরিয়ে আনা। ব্যাকআপ ব্যবহারকারীর নিজের Drive-এ থাকে।
- লগইন/ব্যাকআপ বন্ধ করলে বা লগআউট করলে ফোনের ডেটা মুছে যায় না;
  Drive-এর ব্যাকআপ ব্যবহারকারী নিজে Drive থেকে মুছতে পারবেন।

## Version serial নিয়ম

- তাকওয়ার version ধারা Smart Salary থেকে সম্পূর্ণ আলাদা:
  `1.0.1` (code 1) → `1.0.2` (code 2) → এভাবে ধারাবাহিকভাবে বাড়বে।
- Smart Salary-র serial (যেমন `1.0.26xx`) বা `NATIVE_VERSION_*` env
  তাকওয়ায় ব্যবহার করা যাবে না।
- প্রতিটি নতুন release-এ versionName ও versionCode দুটোই এক ধাপ বাড়াতে হবে,
  এবং `.github/workflows/taqwa-android-build.yml`-এর `TAQWA_VERSION_NAME`/
  `TAQWA_VERSION_CODE` একই পরিবর্তনে হালনাগাদ করতে হবে — নইলে CI-র
  version যাচাই fail করবে (ইচ্ছাকৃত সুরক্ষা)।
- Signed release APK-ই দেওয়া হবে, debug APK নয়। Signing key মালিকের
  বিদ্যমান release key (একই keystore secret পুনঃব্যবহার); CI প্রত্যাশিত
  certificate digest মিলিয়ে যাচাই করে।

## Build নির্দেশ

প্রয়োজন: JDK 17, Gradle 8.9 (repo-তে Gradle wrapper নেই; CI
`gradle/actions/setup-gradle@v4` দিয়ে Gradle 8.9 বসায়)।

```bash
cd native
gradle :app-taqwa:testDebugUnitTest
gradle :app-taqwa:assembleRelease
```

- Signed release build-এর জন্য env লাগবে: `ANDROID_KEYSTORE_PATH`
  (module ফোল্ডার `app-taqwa/`-এর সাপেক্ষে keystore ফাইলের নাম),
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`।
  Env না থাকলে release APK unsigned থাকবে — তা প্রকাশযোগ্য নয়।
- CI: `.github/workflows/taqwa-android-build.yml` — pull_request ও
  main push-এ (`native/app-taqwa/**`, `native/settings.gradle.kts` ইত্যাদি
  বদলালে) এবং manual (`workflow_dispatch`) চলবে। ধাপ: unit test →
  keystore বসানো → signed `assembleRelease` → signer certificate ও
  package/version (`com.ronykhan.taqwa`, `1.0.1`, code `1`) যাচাই →
  APK artifact upload। **CI public release প্রকাশ করে না**; release
  মালিকের চূড়ান্ত নিশ্চিতকরণে।
- শুধু `:app-taqwa` scope-এ build/test চালাতে হবে; সব module একসঙ্গে
  (`gradle test`) চালালে Smart Salary `:app`-এর অবস্থা তাকওয়ার ফলকে
  প্রভাবিত করতে পারে।

## নথি

- শর্তাবলি (খসড়া): `src/main/assets/terms-bn.txt`
- গোপনীয়তা নীতি (খসড়া): `src/main/assets/privacy-bn.txt`
- দুটোই খসড়া; প্রকাশের আগে আইনি পর্যালোচনা বাকি।

## জানা ঘাটতি / বাকি কাজ

<!-- প্রতিটি ধাপ শেষে এখানে হালনাগাদ করতে হবে; ঘাটতি লুকানো যাবে না। -->

- [ ] **দৈনিক আমল Final handoff Native-এ নেই** — তাসবীহ counter, reader
      (সূরা/দুআ পাঠ), custom আমল, লিঙ্গ/মাসিক মোড, আমল রিপোর্ট ও হুবহু
      handoff ডিজাইন এখনো বাকি। এখন "দৈনিক আমল" টাইল দৈনিক নামাজের
      হিসাব (daily) পেজে যায়; নামাজ হিসাব মেনুতে নতুন কাজ যোগ করা হয়নি।
- [ ] **Google client ID সেটআপ হয়নি** — `TAQWA_GOOGLE_WEB_CLIENT_ID`
      (Web client ID) না বসালে Google লগইন চালু হবে না; অ্যাপে
      "Google লগইন এখনো সেটআপ হয়নি" বার্তা দেখাবে, ভুয়া সাইন-ইন নয়।
- [ ] **Drive OAuth / আসল Drive ব্যাকআপ সংযোগ হয়নি** — এখন ফোনে
      ব্যাকআপ ফাইল (JSON) পর্যন্ত আছে; Google Drive-এ আপলোড/ফিরিয়ে
      আনার production OAuth প্রবাহ আলাদা ধাপে আসবে।
- [ ] **FCM `google-services.json` নেই** — তাকওয়ার নিজস্ব Firebase
      Android app (`com.ronykhan.taqwa`) নিবন্ধন করে
      `native/app-taqwa/google-services.json` বসাতে হবে; ততদিন কুরআন/
      হাদিস push notification পৌঁছাবে না। Smart Salary-রটা কপি করা যাবে না।
- [ ] **Hijri বাংলাদেশি anchor মেয়াদোত্তীর্ণ** — anchor
      2026-12-11 = ১ রজব ১৪৪৮ (৩০ দিন) শেষ; এর বাইরে Umm al-Qura/
      ট্যাবুলার গণনায় চাঁদ-দেখা ঘোষণার সঙ্গে ±১ দিন পার্থক্য হতে পারে
      (রমজান/ঈদের তারিখে প্রভাব)। নতুন anchor হালনাগাদের ব্যবস্থা বাকি।
- [ ] **বাস্তব ফোনে পরীক্ষা বাকি** — ইনস্টল, গতি/হ্যাং (কম ক্ষমতার ফোনসহ),
      exact alarm, মসজিদ foreground/DND, কিবলা sensor, GPS ও permission
      প্রবাহ কোনোটিই বাস্তব ফোনে প্রমাণিত নয়।
- [ ] CI workflow repo-তে বসানো ও প্রথম CI run (compile + unit test +
      signed build) যাচাই — এই staging থেকে push-এর পরেই প্রমাণ হবে।
- [ ] Emulator-এ ইনস্টল ও মূল flow (onboarding → হোম → নামাজ হিসাব →
      অ্যালার্ম) যাচাই।
- [ ] Terms/Privacy খসড়ার আইনি পর্যালোচনা ও চূড়ান্ত অনুমোদন।
- [ ] মালিকের চূড়ান্ত নিশ্চিতকরণের পর merge/release।
