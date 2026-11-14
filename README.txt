SMART SALARY — Netlify PWA (clean public build)
================================================

NETLIFY DEPLOY
1. Extract this ZIP.
2. Open the salary-app folder and upload its CONTENTS to Netlify Drop.
3. Keep index.html, manifest.webmanifest, sw.js, api-config.js, admin.html, server/, and all PNG/MP3 files together.
4. HTTPS is required for PWA installation and service workers.

ICON FILES
- manifest.webmanifest and HTML favicon point to Ronykhan_Salaryapp_launcher_2.png (192x192) and Ronykhan_Salaryapp_launcher_1.png (512x512).
- The original custom PNG designs were not present in the uploaded files; the two named PNGs in this package are current icon placeholders. Replace their contents with your own PNGs using the same filenames before the final public deployment if you want your custom artwork.

PUBLIC / CLEAN START
- No demo users, names, passwords, salary records, or personal history are pre-created or auto-imported.
- Every user must register their own account.
- User data is stored locally in that browser/device until the backend is configured.
- Friday dates are visibly marked with a red marker in the date list; daily tables include weekday.
- Daily summary includes A/B/Off/General shifts, 3h/5h/5.5h/other overtime categories, Friday entries, leave and holidays.
- Salary history has year selection (2023–2028), monthly totals, provident-fund totals and charts. Values are formula-driven from the user's profile and monthly inputs.
- Profile editing and optional office ID-card upload are available. Use a clear, well-lit image; keep the full card inside the frame.
- Offline daily entry is supported after the first successful online load/install.
- Phone backup/restore uses a JSON file download/upload. Android browsers choose the download location; a web app cannot silently write to an arbitrary phone folder.

PRIVATE HISTORICAL EXCEL DATA
- Personal salary history is intentionally NOT bundled in this public ZIP.
- To import your own private Excel history, use History > “নিজস্ব পুরোনো ইতিহাস যোগ করুন” and select the separate private history JSON supplied to you.
- Do not upload private history JSON files to Netlify or share them publicly.

GOOGLE DRIVE BACKUP
- The Drive integration requires your own Google OAuth Web Client ID. In index.html replace GCID='PASTE_YOUR_CLIENT_ID.apps.googleusercontent.com', configure Google OAuth consent and add the exact Netlify origin.
- Until configured, the backup buttons use local JSON file export/import.

ONLINE ACCOUNTS / ADMIN / CLOUD SYNC (NOT YET ACTIVE)
- Backend source is included in server/. It has not been deployed or connected to this Netlify site.
- api-config.js currently has an empty API_BASE. Online registration/login, cross-device sync and admin statistics are therefore not active yet; local registration and offline use remain available.
- To activate: deploy server/ as a Render Node service (Root Directory: server; Build: npm install; Start: npm start); run server/schema.sql on PostgreSQL; configure DATABASE_URL, JWT_SECRET (32+ random characters), ADMIN_USERNAME, ADMIN_PASSWORD_HASH, APP_ORIGIN, DATABASE_SSL; then set API_BASE in api-config.js to the deployed API URL and redeploy Netlify.
- Admin password hash must be generated with server/make-admin-hash.js; never put an admin password in frontend files or share it in chat.
- The existing Render Free PostgreSQL test database expires 13 Dec 2026. Export data before expiry; it is not permanent production storage.

IMPORTANT LIMITATIONS
- Admin server actions only affect server-side accounts/backups. They cannot remotely erase data already stored in another person's browser/device.
- Google Drive and online sync are not live until their configuration steps are completed.
- Before real payroll use, test formulas against official payslips and keep independent backups.


নিজস্ব অ্যাপ আইকন: ICON-CUSTOMIZATION.txt ফাইলের নির্দেশনা অনুসরণ করে Ronykhan_Salaryapp_launcher_2.png (192px) এবং Ronykhan_Salaryapp_launcher_1.png (512px) নিজের PNG দিয়ে রিপ্লেস করুন।


R5 UPDATE — USER EXPERIENCE & SECURITY
- Home identity card and top identity link both open the same profile page; no duplicate standalone name shortcut.
- Navigation hides on downward scroll and returns on upward scroll.
- New registrations require a personal email address for Google Drive identity matching. Existing accounts should add the email in Profile before using Drive backup.
- Google Drive backup uses the signed-in Google account's private appDataFolder. Before each Drive action, the verified Google email must match the email saved in that user's profile. Switching app users clears the cached Drive token.
- Configure a Google OAuth Web Client ID in index.html (GCID), add your deployed HTTPS origin to Authorized JavaScript origins, and enable Google Drive API. OAuth consent/scope verification may be required by Google.
- Apply server/schema.sql to the Render PostgreSQL database. It includes a safe is_active migration. Deploy server code and set API_BASE to the deployed API URL.
- Admin panel now lists users, supports search, temporary account disable/enable, backup reset, and permanent account deletion.
- Security note: never share admin credentials, JWT secrets, database URLs, or private history imports. Test with dummy accounts before inviting users. Security is not a guarantee until backend deployment, HTTPS, OAuth consent, database access rules, and real-device tests are verified.

See R5-RELEASE-NOTES.txt for the updated account/email, Google Drive, navigation, Admin, and backend deployment notes. This build is not a live multi-user deployment until the backend and OAuth settings are configured.
