# Smart Salary — স্বয়ংক্রিয় ব্যাকআপ সেটআপ

## কীভাবে ব্যাকআপ কাজ করে

- **Neon PostgreSQL:** অ্যাপের মূল লাইভ ডাটাবেজ; দৈনিক এন্ট্রি সিঙ্ক হলেই সার্ভারে সংরক্ষিত হয়।
- **ফোন:** Android অ্যাপে ডেটা পরিবর্তনের পর স্বয়ংক্রিয় JSON snapshot তৈরি হয়। ফাইলটি `Downloads/Smart Salary App/Smart-Salary-AutoBackup-<account>.json`-এ একই নামে আপডেট হয়; প্রতিবার নতুন duplicate ফাইল জমে না। অ্যাপ আবার foreground-এ এলেও snapshot আপডেট হয়।
- **Admin Google Drive:** সব ব্যবহারকারীর PostgreSQL টেবিলের snapshot gzip করে AES-256-GCM দিয়ে এনক্রিপ্ট করা হয়; `Smart Salary Backups` ফোল্ডারে প্রতিদিন বাংলাদেশ সময় রাত ২টার schedule-এ যায়। সর্বশেষ ৩০ দিনের backup রাখা হয়।
- Google refresh token ডাটাবেজে plaintext নয়; AES-256-GCM encrypted অবস্থায় থাকে। Backup archive-ও আলাদা key দিয়ে encrypted।

## একবারের Google Cloud সেটআপ

1. Google Cloud Console-এ বর্তমান OAuth 2.0 Web Client খুলুন। বর্তমান Client ID অ্যাপের source-এ আগে থেকেই আছে; একই Client ID-এর matching Client Secret ব্যবহার করুন।
2. **Google Drive API** Enable করুন।
3. OAuth Client-এর **Authorized redirect URIs**-এ এই ঠিকানাটি হুবহু যোগ করুন:

   `https://smart-salary-app.onrender.com/api/admin/drive/callback`

4. Render Dashboard → `smart-salary-app` → Environment-এ `GOOGLE_CLIENT_SECRET` নামে matching Client Secret সংরক্ষণ করুন। Secret Chat, Messenger বা GitHub source code-এ দেবেন না। বর্তমান Client ID-ই ব্যবহার করলে `GOOGLE_CLIENT_ID` আলাদা করে সেট করার প্রয়োজন নেই।
5. OAuth consent screen-এ Admin Google Account-টি Test User হিসেবে যুক্ত করুন। স্থায়ী automated backup-এর জন্য app-এর Publishing Status Testing-এ রাখবেন না: Google-এর নিয়মে external app Testing অবস্থায় থাকলে Drive-এর মতো profile/email-এর বাইরে scope-এর refresh token ৭ দিন পর expire হয়। Production publishing/verification সম্পন্ন করুন।

## Admin Google Account সংযোগ

1. নতুন API deploy হওয়ার পর Admin Panel-এ Super Admin হিসেবে login করুন।
2. **নোটিফিকেশন পরীক্ষা** পেজ খুলুন।
3. **কেন্দ্রীয় Google Drive ডাটাবেজ ব্যাকআপ** অংশে **Google Drive সংযুক্ত করুন** চাপুন।
4. যে Admin Google Account-এ সব backup রাখতে চান সেটি নির্বাচন করে অনুমতি দিন।
5. Google থেকে Smart Salary callback page-এ **সংযোগ সফল** দেখালে Admin Panel-এ ফিরে **Backup Status Refresh** চাপুন।

এই প্রক্রিয়ায় Drive-এ দৃশ্যমান `Smart Salary Backups` ফোল্ডার তৈরি হয়। এটি প্রত্যেক কর্মীর ব্যক্তিগত Drive নয়; একটি কেন্দ্রীয় Admin Drive।

## প্রতিদিনের schedule

`.github/workflows/daily-database-backup.yml` GitHub Actions-এ প্রতিদিন `20:00 UTC`-এ চলে, অর্থাৎ বাংলাদেশ সময় রাত ২টা। এটি বিদ্যমান `PUSH_CRON_SECRET` GitHub repository secret ব্যবহার করে; একই secret Render-এর Environment-এও থাকতে হয়। নতুন secret value source code-এ বসানো হয় না।

## Restore

Encrypted `.ssbak` ফাইল ডাউনলোড করে নিরাপদ কম্পিউটার/টার্মিনালে restore utility চালানো যায়। একেবারে নতুন/খালি PostgreSQL database হলে আগে repository-র `schema.sql` প্রয়োগ করুন; তারপর backup restore করুন:

```bash
DATABASE_URL='target-postgresql-url' \
JWT_SECRET='same-render-jwt-secret' \
RESTORE_CONFIRM=REPLACE_DATABASE_DATA \
node scripts/restore-database-backup.js Smart-Salary-DB-YYYY-MM-DD_HH-mm-ss.ssbak
```

**সতর্কতা:** restore utility target database-এর public tables truncate করে backup থেকে পুনরায় পূরণ করে। আগে নিশ্চিত করুন target database-এ থাকা বর্তমান ডেটা overwrite করা নিরাপদ। Live Neon-এ restore চালানোর আগে আলাদা empty/test database-এ পরীক্ষা করুন।

## সীমাবদ্ধতা

- ফোনের automatic snapshot অ্যাপ খোলা থাকা অবস্থায় data change-এর পরে এবং foreground-এ ফেরার সময় চলে। Android অ্যাপ বন্ধ থাকলে WebView-এর localStorage নতুন ডেটা তৈরি করতে পারে না; তাই বন্ধ অবস্থায় নতুন edit backup হওয়ার প্রশ্ন নেই।
- Google Drive automation তখনই সম্পূর্ণ কার্যকর হয় যখন Render-এ Client Secret সেট, OAuth consent সফল এবং GitHub Actions workflow default branch-এ merge করা থাকে।
- Backup archive encrypted; অ্যাপের পুরোনো per-user Google Drive backup flow আলাদা এবং এটি কেন্দ্রীয় database archive-এর বিকল্প নয়।
