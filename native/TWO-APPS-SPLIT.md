# দুটি আলাদা Native অ্যাপ — কাঠামো ও route ভাগ (Batch 1, 2027-01-01)

মালিক আব্দুর রহিম খান (রনি)-র সিদ্ধান্ত: **Smart Salary** ও **তাকওয়া** সম্পূর্ণ
আলাদা দুটি Native Android অ্যাপ, প্রতিটি তাঁর ট্রেডমার্কসহ। Footer: © আব্দুর রহিম খান।

## কাঠামো সিদ্ধান্ত

| মডিউল | ভূমিকা | applicationId |
|---|---|---|
| `:app` | বিদ্যমান যৌথ অ্যাপ — অক্ষত ও চলমান, ফিচার ভাগ শেষ না হওয়া পর্যন্ত | `com.ronykhan.smart.salary` |
| `:app-smartsalary` | Smart Salary আলাদা অ্যাপের খোলস (manifest, নাম, আইকন placeholder, navigation খোলস, About) | `com.ronykhan.smart.salary` (বিদ্যমান, signing ধারাবাহিকতা অক্ষত) |
| `:app-taqwa` | তাকওয়া আলাদা অ্যাপের খোলস | `com.ronykhan.taqwa` (**প্রস্তাবিত — মালিকের চূড়ান্ত নিশ্চিতকরণ বাকি**) |
| `:core-brand` | shared মালিকানা/ট্রেডমার্ক লেখা + About স্ক্রিন | — (library) |

Product flavor যথেষ্ট নয়: flavor একই মডিউলের variant — দুই অ্যাপের permission,
receiver/service (নামাজের alarm, মসজিদ monitor), FCM, আইকন ও release ধারা আলাদা
হতে হবে এবং দীর্ঘমেয়াদে কোড-সীমানা flavor দিয়ে রক্ষা করা যায় না; ভুল করে এক
অ্যাপের কোড অন্য অ্যাপে চলে যাওয়ার ঝুঁকি থাকে। আলাদা application মডিউলই সীমানা
নিশ্চিত করে। `:app` সরাসরি library হিসেবে reuse করা যায় না (application মডিউল),
তাই ফিচার কোড ধাপে ধাপে core/feature library মডিউলে সরিয়ে দুই খোলসে বসাতে হবে —
প্রথম ব্যাচে কোড সরানো ঝুঁকিপূর্ণ বলে শুধু খোলস + এই নথি।

## Version serial

- Smart Salary: বিদ্যমান ধারা — পরের serial ≥ 2654 (`1.0.2654`, versionCode 2655),
  CI-তে `NATIVE_VERSION_NAME`/`NATIVE_VERSION_CODE` authoritative।
- তাকওয়া: নতুন ধারা প্রস্তাব — `1.0.1` / versionCode 1 থেকে, CI-তে
  `TAQWA_VERSION_NAME`/`TAQWA_VERSION_CODE`। চূড়ান্ত সিদ্ধান্ত মালিকের।

## Route / স্ক্রিন ভাগ (বিদ্যমান :app প্যাকেজ অনুযায়ী)

Smart Salary (`:app-smartsalary`): `salary/`, `payslip/`, বেতন-সংক্রান্ত `data/`,
`sync/`-এর বেতন অংশ, লগইন/প্রোফাইল, অ্যাডমিন। Route খোলস: হোম, হাজিরা, বেতন,
পে-স্লিপ, পরিচিতি।

তাকওয়া (`:app-taqwa`): `taqwa/` (নামাজের সময়/হিসাব/কাজা/তালিম/ক্যালেন্ডার/
রমজান/অ্যালার্ম/কিবলা/GPS, PrayerAlarmReceiver, BootReceiver, MosqueMonitorService),
দৈনিক কুরআন/হাদিস push। Route খোলস: হোম, নামাজ, আমল, ক্যালেন্ডার, পরিচিতি।
Splash লোগো অ্যানিমেশন/অডিও আলাদা কাজে চলছে — এই ব্যাচে ছোঁয়া হয়নি; চূড়ান্ত
লোগো মালিকের বাছাই করা ছবি (transparent করে) পরের ব্যাচে আইকন/splash-এ বসবে।

Shared (`:core-brand` থেকে বাড়বে): brand/About, theme, API client (`net/`),
auth/session, `util/`, push ভিত্তি।

## পরের ব্যাচ তালিকা

1. CI workflow-তে দুই খোলসের build/test যোগ (workflow ফাইল connector-এ লেখা যায়
   না — প্রস্তুত ফাইল মালিক/parent-এর মাধ্যমে বসাতে হবে)।
2. যৌথ কোড core/feature library-তে সরানো (theme, net, auth, util) — `:app` তখনও চলমান।
3. বেতন স্ক্রিন `:app-smartsalary`-তে, নামাজ/তাকওয়া স্ক্রিন `:app-taqwa`-তে বসানো;
   manifest receiver/service/permission চূড়ান্ত ভাগ।
4. তাকওয়া applicationId নিশ্চিতকরণ, চূড়ান্ত লোগো আইকন, FCM google-services
   (প্রতি অ্যাপে আলাদা), signing সিদ্ধান্ত (একই keystore নাকি আলাদা)।
5. দুই অ্যাপের আলাদা signed release ধারা ও বাস্তব ফোনে ইনস্টল যাচাই; সব ফিচার
   ভাগ সম্পূর্ণ ও মালিকের অনুমোদনের পরই যৌথ `:app` অবসর।
