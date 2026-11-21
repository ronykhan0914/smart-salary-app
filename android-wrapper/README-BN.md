# Smart Salary Android APK (Capacitor)

- The Android wrapper bundles the frontend locally into `android-wrapper/web`; the app shell does not load the hosted frontend remotely.
- API connectivity remains configured through `api-config.js`; online services require internet access.
- `node build-local-web.mjs` bundles the frontend.
- GitHub Actions workflow `.github/workflows/build-android-apk.yml` builds a signed Release APK, verifies its signature, publishes it to the public download repository, sends an update push, and uploads the APK as a workflow artifact.
- The workflow requires configured Android signing secrets and release/push secrets. It is not a debug-only build.

## Build steps
1. Node 22 and Java 21 setup
2. Install Android SDK 36/build tools
3. Install wrapper dependencies
4. Bundle frontend assets
5. Generate Capacitor Android project and native plugins
6. Configure Firebase client and release signing
7. Build and verify signed APK
8. Publish APK release and notify app users

## Limitations that remain
- Offline authentication and local SQLite/IndexedDB storage are not implemented/verified.
- Durable offline queue and conflict-safe sync are not verified.
- Quran/Hadith local archive and native scheduled notifications are not verified.
- Device testing for cross-device sync, offline mode, and responsive UI is required.
- Do not claim full offline operation until these are implemented and tested.
