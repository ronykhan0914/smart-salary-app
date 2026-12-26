# Smart Salary — Native Android Migration Foundation

এই ডিরেক্টরিতে Kotlin + Jetpack Compose ভিত্তিক আলাদা Android application scaffold আছে।

## নিরাপত্তা ও ইনস্টলেশন
- Preview application ID: `com.ronykhan.smart.salary.nativepreview`
- Production application ID: `com.ronykhan.smart.salary`
- Preview-টি ইচ্ছাকৃতভাবে আলাদা ID ব্যবহার করে; এটি বিদ্যমান Smart Salary ইনস্টলেশন overwrite করতে পারে না।
- এটি production release নয় এবং বর্তমান অ্যাপের পূর্ণ feature replacement নয়।

## Build
GitHub Actions workflow `.github/workflows/native-android-preview.yml` এই project build করে Debug APK artifact প্রকাশ করে।

## এখনো অসম্পূর্ণ
Salary calculation, login, payslip, backend sync, Room persistence, GPS, compass, prayer notifications/alarm, backup/restore, production signing, feature parity, device QA—কোনোটিই এই scaffold-এ সম্পন্ন বলে গণ্য নয়।

## পরবর্তী acceptance gates
1. Feature/API/data inventory ও regression fixtures।
2. Production identity/signing-compatible release plan।
3. Data/API repositories এবং tested Room migrations।
4. Feature-by-feature Compose port ও screenshot/functional parity।
5. Android permission/alarm/GPS physical-device tests।
6. Low-end device profiling ও regression suite।
7. Owner-approved signed production APK/AAB।


## পূর্ণ Native Migration-এর বর্তমান অগ্রগতি

কার্যকরী feature parity, data migration এবং release gate-এর অবস্থা `docs/NATIVE-ANDROID-MIGRATION-EXECUTION-TRACKER-BN.md`-এ রেকর্ড করা আছে। এই Preview APK কেবল Compose scaffold compile/launch যাচাই করে; এটি পূর্ণ Smart Salary Native app নয় এবং Production app-এর ওপর install করা যাবে না।