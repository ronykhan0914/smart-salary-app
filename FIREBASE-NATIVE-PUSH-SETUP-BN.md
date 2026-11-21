# Smart Salary App — Android Native Push setup (Bangla)

The Android APK now uses Capacitor Native Push Notifications (Firebase Cloud Messaging), not browser Web Push. The API stores each Android FCM registration token and can send the existing daily Quran/Hadith notifications through Firebase Admin.

## One-time server credential setup

The Android client configuration file (`google-services.json`) is public client configuration. It is **not** sufficient for a server to send FCM messages. The Render API needs a private Firebase Admin service-account key.

1. Open Firebase Console for project **smart-salary-app-3ae61**.
2. Go to **Project settings → Service accounts → Firebase Admin SDK**.
3. Generate a new private key and download the JSON file.
4. Keep that JSON private. Do not upload it to GitHub, do not paste it into ChatGPT, and do not put it in the app.
5. Open Render Dashboard → the **smart-salary-api** web service → **Environment**.
6. Add an environment variable:
   - Key: `FIREBASE_SERVICE_ACCOUNT_JSON`
   - Value: the complete contents of the downloaded service-account JSON file.
7. Save and deploy the service. Do not replace or remove the existing VAPID, JWT, database, or cron-secret variables.

The API reports native FCM readiness at `/api/push/native-status`. It must return `{"native":true,"configured":true}` after the service restarts. Until then, Android devices can register a token, but native push delivery is not active.

## Android permissions and backup storage

- Android 13 and newer require the user to allow notification permission. The app asks when **নোটিফিকেশন চালু করুন** is pressed.
- Android 12 and older do not show the Android 13 runtime permission dialog. The notification toggle is managed from Android **App info → Notifications**.
- On Android 10+, backup files are written directly through Android MediaStore to **Downloads/Smart Salary App**. This scoped-storage method does not require broad Storage permission. Do not add MANAGE_EXTERNAL_STORAGE.
- The APK build workflow adds the native Downloads bridge and POST_NOTIFICATIONS permission automatically.

## Verification checklist

1. Install the newly built release APK.
2. Log into the same account on the app and web version.
3. Save one test month/day on either version and wait about 15 seconds; the other version should refresh from the cloud.
4. Tap **ফোনে ব্যাকআপ** and confirm a JSON file appears in **Downloads/Smart Salary App**.
5. Tap **নোটিফিকেশন চালু করুন**, allow the Android prompt if shown, and confirm the app status says Native notifications are enabled.
6. Send a test notification from the admin panel or wait for the next scheduled daily message. Confirm tapping it opens the Quran/Hadith detail page.

Do not uninstall an older installation or delete any local data until the new APK's backup file has been checked and restored successfully.
