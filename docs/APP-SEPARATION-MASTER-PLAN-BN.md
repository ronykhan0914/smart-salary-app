# দুই অ্যাপে বিভাজন — মাস্টার প্ল্যান

## লক্ষ্য
বর্তমান Smart Salary অ্যাপকে দুটি স্বতন্ত্র অ্যাপে বিভক্ত করা হবে। এই নথি পরিকল্পনা ও কাজের সীমা নির্ধারণ করে; এটি নিজে কোনো ফিচার সরায় না, ডেটাবেস পরিবর্তন করে না, অ্যাপের package ID বা release identity বদলায় না।

## Project A — Smart Salary
Canonical repository: `ronykhan0914/smart-salary-app`
Default branch: `main`
বর্তমান অ্যাপের বেতন-সম্পর্কিত অংশ এখানে থাকবে:
- বেতন ও ওভারটাইম হিসাব
- হাজিরা ও ডিউটি হিসাব
- বোনাস, ভাতা ও কর্তন
- Payslip, export/print
- Salary reports, profile ও সংশ্লিষ্ট salary data flow

## Project B — Prayer App (নাম অনুমোদনের অপেক্ষায়)
প্রস্তাবিত নতুন repository slug: নাম চূড়ান্ত হওয়ার পর নির্ধারিত হবে।
এখানে নামাজ ও ইসলামী সময়-সম্পর্কিত অংশ স্থানান্তর হবে:
- নামাজের সময়সূচি ও পরবর্তী ওয়াক্তের countdown
- নামাজ হিসাব, কাজা ও লক্ষ্য/অগ্রগতি
- GPS/location ও ইউনিয়ন/এলাকা নির্বাচন
- হিজরি তারিখ, ইসলামী গুরুত্বপূর্ণ তারিখ ও চাঁদ-দেখা override
- রমজান countdown, সূর্যোদয়/সূর্যাস্ত
- মসজিদ মোড, offline cache এবং ইসলামিক বার্তা
- নামাজের নিজস্ব notification/alarm ও সংশ্লিষ্ট settings

## অপরিবর্তনীয় সুরক্ষা
1. বিভাজনের আগে বর্তমান `main`-এর পূর্ণ audit এবং baseline backup/restore যাচাই।
2. Smart Salary-এর বর্তমান package ID, signing identity, release channel ও salary data অক্ষত থাকবে—মালিকের আলাদা অনুমোদন ছাড়া পরিবর্তন নয়।
3. Prayer App-এর আলাদা package/application ID, signing key, version sequence, PWA cache, database/API namespace, OAuth redirect এবং notification configuration থাকবে।
4. ব্যক্তিগত salary history, production database dump, secrets, signing keystore/password, .env এবং user tokens কোনো Git repository-তে রাখা যাবে না।
5. প্রথমে prayer module-এর dependency map তৈরি; তারপর প্রয়োজনীয় code/assets/data contracts আলাদা করা। কেবল ফাইল কপি করলেই migration সম্পন্ন বলে গণ্য হবে না।
6. একই shared backend/database ব্যবহার হলে ownership, user identity, data migration, API authorization ও rollback পরিকল্পনা লিখিতভাবে যাচাই ছাড়া কোনো live cutover নয়।
7. কোনো salary screen, formula, feature বা database table অনিচ্ছাকৃতভাবে বদলানো যাবে না।
8. প্রতিটি project-এর নিজস্ব README, AGENTS.md, STRICT_DEVELOPER_POLICY.md, CI workflow, tests, release workflow ও changelog থাকবে।

## ধাপভিত্তিক বাস্তবায়ন
- Phase 0: বর্তমান main-এর source, build, package ID, signing, backend, database ও feature inventory audit।
- Phase 1: নতুন Prayer App-এর নাম, repository, application ID ও branding অনুমোদন।
- Phase 2: নতুন repository তৈরি; project guardrails ও mobile-friendly setup docs যোগ।
- Phase 3: Prayer module dependency graph, shared-vs-owned resources এবং API/data contracts নির্ধারণ।
- Phase 4: prayer-only source/assets স্থানান্তর; Smart Salary-এ salary-only UI রেখে prayer entry points সরানো।
- Phase 5: দুই অ্যাপের unit, integration, browser, Android emulator/device, offline, permission, notification, data isolation ও regression পরীক্ষা।
- Phase 6: পৃথক signed APK/AAB ও release channel; প্রথমে test release, পরে মালিকের অনুমোদনে public release।

## গ্রহণযোগ্যতার শর্ত
- দুইটি আলাদা repository ও আলাদা application ID।
- প্রতিটি অ্যাপ একে অপরের APK update হিসেবে install/overwrite হয় না।
- Smart Salary-এর salary feature ও existing user data অক্ষত।
- Prayer App-এ prayer feature সম্পূর্ণ কাজ করে এবং salary module-এর অপ্রয়োজনীয় অংশ নেই।
- দুই অ্যাপের আলাদা build/test/release pipeline সফল।
- বাস্তব Android পরীক্ষায় permissions, notifications, GPS, offline ও upgrade/install behavior যাচাই।

## বর্তমান অবস্থা
এই branch-এ কেবল পরিকল্পনা ও reusable project instruction files তৈরি হচ্ছে। কোনো source module, database, production deployment বা APK পরিবর্তন করা হয়নি।
