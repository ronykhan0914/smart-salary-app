import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const appId = 'com.ronykhan.smart.salary';
const javaDir = resolve('android/app/src/main/java', ...appId.split('.'));
await mkdir(javaDir, { recursive: true });

const plugin = `package com.ronykhan.smart.salary;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.AlarmClock;
import android.media.RingtoneManager;
import android.media.AudioManager;
import android.app.TimePickerDialog;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.MessageDigest;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;

import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import android.app.Activity;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;

@CapacitorPlugin(name = "NativeBackup")
public class NativeBackupPlugin extends Plugin {
    private static final String OFFLINE_KEY_ALIAS = "smart_salary_offline_auth_v1";
    private SecretKey offlineAuthKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key key = store.getKey(OFFLINE_KEY_ALIAS, null);
        if (key instanceof SecretKey) return (SecretKey) key;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(OFFLINE_KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build());
        return generator.generateKey();
    }
    private static byte[] offlinePasswordHash(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 210000, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        finally { spec.clearPassword(); }
    }
    private static String offlineCredentialKey(String username) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(username.trim().toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return "credential_" + android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP | android.util.Base64.URL_SAFE);
    }
    @PluginMethod
    public void saveOfflineCredential(PluginCall call) {
        String username = call.getString("username", "").trim().toLowerCase(java.util.Locale.ROOT);
        String password = call.getString("password", "");
        if (username.isEmpty() || password.length() < 8 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            call.reject("Offline credential data is invalid"); return;
        }
        try {
            byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
            byte[] hash = offlinePasswordHash(password, salt);
            org.json.JSONObject record = new org.json.JSONObject();
            record.put("username", username);
            record.put("salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP));
            record.put("hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP));
            record.put("iterations", 210000);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, offlineAuthKey());
            byte[] encrypted = cipher.doFinal(record.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String packed = android.util.Base64.encodeToString(cipher.getIV(), android.util.Base64.NO_WRAP) + "." + android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP);
            getContext().getSharedPreferences("smart_salary_secure_auth", Context.MODE_PRIVATE).edit().putString(offlineCredentialKey(username), packed).apply();
            JSObject result = new JSObject(); result.put("saved", true); result.put("secureStorage", "Android Keystore AES-GCM + PBKDF2-HMAC-SHA256"); call.resolve(result);
        } catch (Exception error) { call.reject("Secure offline credential could not be saved: " + error.getMessage(), error); }
    }
    @PluginMethod
    public void verifyOfflineCredential(PluginCall call) {
        String username = call.getString("username", "").trim().toLowerCase(java.util.Locale.ROOT);
        String password = call.getString("password", "");
        try {
            String packed = getContext().getSharedPreferences("smart_salary_secure_auth", Context.MODE_PRIVATE).getString(offlineCredentialKey(username), null);
            if (packed == null) { JSObject missing = new JSObject(); missing.put("valid", false); missing.put("reason", "not_enrolled"); call.resolve(missing); return; }
            String[] parts = packed.split("\\\\.", 2);
            if (parts.length != 2) throw new IllegalStateException("Encrypted credential record is damaged");
            byte[] iv = android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP);
            byte[] encrypted = android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, offlineAuthKey(), new GCMParameterSpec(128, iv));
            org.json.JSONObject record = new org.json.JSONObject(new String(cipher.doFinal(encrypted), java.nio.charset.StandardCharsets.UTF_8));
            byte[] salt = android.util.Base64.decode(record.getString("salt"), android.util.Base64.NO_WRAP);
            byte[] expected = android.util.Base64.decode(record.getString("hash"), android.util.Base64.NO_WRAP);
            byte[] actual = offlinePasswordHash(password, salt);
            boolean valid = username.equals(record.getString("username")) && MessageDigest.isEqual(expected, actual);
            JSObject result = new JSObject(); result.put("valid", valid); result.put("username", valid ? username : ""); call.resolve(result);
        } catch (Exception error) { call.reject("Secure offline credential verification failed: " + error.getMessage(), error); }
    }
    @PluginMethod
    public void clearOfflineCredential(PluginCall call) {
        try {
            String username = call.getString("username", "").trim().toLowerCase(java.util.Locale.ROOT);
            getContext().getSharedPreferences("smart_salary_secure_auth", Context.MODE_PRIVATE).edit().remove(offlineCredentialKey(username)).apply();
            call.resolve();
        } catch (Exception error) { call.reject("Secure offline credential could not be cleared", error); }
    }

    private SecretKey legacyStorageKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key existing = store.getKey("smart_salary_legacy_storage_v1", null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(
            "smart_salary_legacy_storage_v1",
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build());
        return generator.generateKey();
    }

    @PluginMethod
    public void saveLegacyStorageSnapshot(PluginCall call) {
        try {
            JSObject snapshot = call.getObject("snapshot");
            if (snapshot == null || snapshot.optInt("schemaVersion", 0) != 1) {
                call.reject("Legacy storage snapshot schema is invalid"); return;
            }
            org.json.JSONArray entries = snapshot.optJSONArray("entries");
            if (entries == null || entries.length() == 0 || entries.length() > 100000) {
                call.reject("Legacy storage snapshot entry count is invalid"); return;
            }
            for (int i = 0; i < entries.length(); i++) {
                org.json.JSONObject item = entries.optJSONObject(i);
                if (item == null || !item.has("key") || !item.has("value")) {
                    call.reject("Legacy storage snapshot contains a malformed entry"); return;
                }
                String key = item.optString("key", "");
                if (key.trim().isEmpty() || key.length() > 512) {
                    call.reject("Legacy storage snapshot contains an invalid key"); return;
                }
            }
            String plaintext = snapshot.toString();
            byte[] clear = plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (clear.length > 32 * 1024 * 1024) {
                call.reject("Legacy storage snapshot exceeds the safe export limit"); return;
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, legacyStorageKey());
            byte[] encrypted = cipher.doFinal(clear);
            String packed = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "." +
                Base64.encodeToString(encrypted, Base64.NO_WRAP);

            File directory = getContext().getFilesDir();
            File target = new File(directory, "smart_salary_legacy_storage_v1.enc");
            File temporary = new File(directory, "smart_salary_legacy_storage_v1.tmp");
            File previous = new File(directory, "smart_salary_legacy_storage_v1.previous");
            try (FileOutputStream output = new FileOutputStream(temporary, false)) {
                output.write(packed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.getFD().sync();
            }
            if (previous.exists()) {
                if (!target.exists()) previous.renameTo(target);
                else previous.delete();
            }
            boolean movedOld = !target.exists() || target.renameTo(previous);
            if (!movedOld || !temporary.renameTo(target)) {
                if (previous.exists() && !target.exists()) previous.renameTo(target);
                temporary.delete();
                call.reject("Legacy storage snapshot could not be committed atomically"); return;
            }
            if (previous.exists()) previous.delete();

            byte[] digest = MessageDigest.getInstance("SHA-256").digest(clear);
            StringBuilder checksum = new StringBuilder();
            for (byte value : digest) checksum.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
            JSObject result = new JSObject();
            result.put("saved", true);
            result.put("entryCount", entries.length());
            result.put("plaintextBytes", clear.length);
            result.put("snapshotSha256", checksum.toString());
            result.put("encryptedFile", "smart_salary_legacy_storage_v1.enc");
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Legacy WebView storage snapshot could not be encrypted and saved: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void hideKeyboard(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null) { call.resolve(); return; }
        activity.runOnUiThread(() -> {
            try {
                android.view.View focused = activity.getCurrentFocus();
                android.view.inputmethod.InputMethodManager manager = (android.view.inputmethod.InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (focused != null) {
                    if (manager != null) manager.hideSoftInputFromWindow(focused.getWindowToken(), 0);
                    focused.clearFocus();
                }
                activity.getWindow().getDecorView().clearFocus();
                call.resolve();
            } catch (Exception error) { call.reject("Authentication keyboard could not be dismissed", error); }
        });
    }

    @PluginMethod
    public void consumePrayerTimetableLaunch(PluginCall call) {
        Activity activity = getActivity();
        boolean open = false;
        if (activity != null) {
            Intent intent = activity.getIntent();
            if (intent != null) {
                open = intent.getBooleanExtra("openPrayerTimetable", false);
                if (open) {
                    intent.removeExtra("openPrayerTimetable");
                    activity.setIntent(intent);
                }
            }
        }
        JSObject result = new JSObject();
        result.put("open", open);
        call.resolve(result);
    }

    @PluginMethod
    public void openFullScreenIntentSettings(PluginCall call) {
        try {
            boolean allowed = Build.VERSION.SDK_INT < 34;
            if (Build.VERSION.SDK_INT >= 34) {
                android.app.NotificationManager manager = (android.app.NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
                allowed = manager != null && manager.canUseFullScreenIntent();
                if (!allowed) {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
                    intent.setData(Uri.parse("package:" + getContext().getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    getContext().startActivity(intent);
                }
            }
            JSObject result = new JSObject();
            result.put("opened", true);
            result.put("allowed", allowed);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Full-screen alarm permission settings could not be opened", error);
        }
    }

    @PluginMethod
    public void pickAlarmRingtone(PluginCall call) {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "নামাজের অ্যালার্মের রিংটোন");
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        String saved = getContext().getSharedPreferences("smart_salary_prayer_alarm_auto", Context.MODE_PRIVATE).getString("alarm_ringtone_uri", "");
        Uri existing = saved.isEmpty() ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) : Uri.parse(saved);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing);
        startActivityForResult(call, intent, "handleAlarmRingtoneResult");
    }

    @PluginMethod
    public void pickPrayerAlarmTime(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null) { call.reject("Prayer alarm time picker is unavailable"); return; }
        int hour = Math.max(0, Math.min(23, call.getInt("hour", 5)));
        int minute = Math.max(0, Math.min(59, call.getInt("minute", 0)));
        activity.runOnUiThread(() -> {
            try {
                TimePickerDialog dialog = new TimePickerDialog(activity, (picker, selectedHour, selectedMinute) -> {
                    JSObject result = new JSObject();
                    result.put("selected", true);
                    result.put("hour", selectedHour);
                    result.put("minute", selectedMinute);
                    result.put("time", String.format(java.util.Locale.US, "%02d:%02d", selectedHour, selectedMinute));
                    call.resolve(result);
                }, hour, minute, false);
                dialog.setTitle("আমল ট্র্যাকার · নামাজের অ্যালার্ম");
                dialog.setOnCancelListener(ignored -> call.resolve(new JSObject()));
                dialog.show();
            } catch (Exception error) {
                call.reject("Prayer alarm clock could not be opened: " + error.getMessage(), error);
            }
        });
    }

    @ActivityCallback
    private void handleAlarmRingtoneResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result == null || result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.resolve(new JSObject());
            return;
        }
        Uri picked = result.getData().getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        // Android returns null when the user explicitly chooses the system-default alarm sound.
        String selectedUri = picked == null ? "" : picked.toString();
        getContext().getSharedPreferences("smart_salary_prayer_alarm_auto", Context.MODE_PRIVATE).edit().putString("alarm_ringtone_uri", selectedUri).apply();
        JSObject response = new JSObject();
        response.put("selected", true);
        response.put("saved", true);
        response.put("systemDefault", selectedUri.isEmpty());
        call.resolve(response);
    }

    @PluginMethod
    public void setDefaultAlarm(PluginCall call) {
        Integer hour = call.getInt("hour");
        Integer minute = call.getInt("minute");
        if (hour == null || minute == null || hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            call.reject("Valid 24-hour alarm time is required");
            return;
        }
        try {
            Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM);
            intent.putExtra(AlarmClock.EXTRA_HOUR, hour);
            intent.putExtra(AlarmClock.EXTRA_MINUTES, minute);
            intent.putExtra(AlarmClock.EXTRA_MESSAGE, call.getString("message", "Smart Salary Prayer Alarm"));
            intent.putExtra(AlarmClock.EXTRA_VIBRATE, call.getBoolean("vibrate", true));
            intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            JSObject result = new JSObject();
            result.put("opened", true);
            result.put("hour", hour);
            result.put("minute", minute);
            result.put("userConfirmationRequired", true);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("No compatible Android Clock app could open the alarm screen: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void configurePrayerAlarms(PluginCall call) {
        String configJson = call.getString("configJson");
        if (configJson == null || configJson.length() > 20000) { call.reject("Prayer alarm configuration is missing or too large"); return; }
        try {
            boolean changed = PrayerAlarmScheduler.saveConfig(getContext(), configJson);
            boolean cachedSchedule = false;
            if (!PrayerAlarmScheduler.hasActiveAlarms(configJson)) {
                PrayerAlarmScheduler.cancelScheduled(getContext());
                PrayerAlarmScheduler.cancelRefresh(getContext());
            } else {
                org.json.JSONObject config = new org.json.JSONObject(configJson);
                org.json.JSONObject today = config.optJSONObject("cachedToday");
                org.json.JSONObject tomorrow = config.optJSONObject("cachedTomorrow");
                String todayDate = config.optString("cachedTodayDate", "");
                String tomorrowDate = config.optString("cachedTomorrowDate", "");
                if (today != null && tomorrow != null && !todayDate.isEmpty() && !tomorrowDate.isEmpty()) {
                    PrayerAlarmScheduler.schedule(getContext(), config, today, tomorrow, todayDate, tomorrowDate);
                    java.util.Set<String> ids = getContext().getSharedPreferences(PrayerAlarmScheduler.PREFS, android.content.Context.MODE_PRIVATE).getStringSet("scheduled_ids", java.util.Collections.emptySet());
                    cachedSchedule = ids != null && !ids.isEmpty();
                }
                if (changed || call.getBoolean("force", false)) PrayerAlarmScheduler.enqueueRefresh(getContext());
            }
            JSObject result = new JSObject();
            result.put("accepted", true);
            result.put("cachedSchedule", cachedSchedule);
            result.put("exactAlarmPermission", PrayerAlarmScheduler.canScheduleExactAlarms(getContext()));
            boolean fullScreenIntentAllowed = Build.VERSION.SDK_INT < 34;
            if (Build.VERSION.SDK_INT >= 34) {
                android.app.NotificationManager notificationManager = (android.app.NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
                fullScreenIntentAllowed = notificationManager != null && notificationManager.canUseFullScreenIntent();
            }
            result.put("fullScreenIntentAllowed", fullScreenIntentAllowed);
            call.resolve(result);
        } catch (Exception error) { call.reject("Prayer alarms could not be saved: " + error.getMessage(), error); }
    }

    @PluginMethod
    public void openExactAlarmSettings(PluginCall call) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                intent.setData(Uri.parse("package:" + getContext().getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
            }
            JSObject result = new JSObject(); result.put("opened", true); call.resolve(result);
        } catch (Exception error) { call.reject("Exact alarm permission settings could not be opened: " + error.getMessage(), error); }
    }

    @PluginMethod
    public void openLocationSettings(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) { call.reject("Location settings could not be opened", error); }
    }

    @PluginMethod
    public void openAppLocationSettings(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getContext().getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) { call.reject("App location permission settings could not be opened", error); }
    }

    @PluginMethod
    public void showDefaultAlarms(PluginCall call) {
        try {
            Intent intent = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) {
            call.reject("Android Clock alarm list could not be opened: " + error.getMessage(), error);
        }
    }
    @PluginMethod
    public void openNotificationSettings(PluginCall call) {
        try {
            Intent intent;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, getContext().getPackageName());
            } else {
                intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(Uri.parse("package:" + getContext().getPackageName()));
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) {
            call.reject("Notification settings could not be opened", error);
        }
    }

    @PluginMethod
    public void savePngToDownloads(PluginCall call) {
        String fileName = call.getString("fileName", "Smart-Salary-Payslip.png");
        String encoded = call.getString("data");
        if (encoded == null || encoded.length() > 24000000) {
            call.reject("PNG image data is missing or too large");
            return;
        }
        fileName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!fileName.toLowerCase().endsWith(".png")) fileName += ".png";
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (bytes.length < 8 || bytes[0] != (byte)0x89 || bytes[1] != 0x50 ||
                bytes[2] != 0x4E || bytes[3] != 0x47) {
                throw new IllegalArgumentException("Invalid PNG image");
            }
            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Smart Salary App");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IllegalStateException("Android could not create the payslip file");
                try (OutputStream output = getContext().getContentResolver().openOutputStream(uri)) {
                    if (output == null) throw new IllegalStateException("Could not open the payslip file");
                    output.write(bytes);
                    output.flush();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                if (getContext().getContentResolver().update(uri, done, null, null) < 1)
                    throw new IllegalStateException("Payslip file could not be finalized");
                try (java.io.InputStream verify = getContext().getContentResolver().openInputStream(uri)) {
                    if (verify == null || verify.read() == -1) throw new IllegalStateException("Saved payslip file is empty");
                }
            } else {
                File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Smart Salary App");
                if (!folder.exists() && !folder.mkdirs()) throw new IllegalStateException("Downloads folder could not be created");
                File file = new File(folder, fileName);
                try (FileOutputStream output = new FileOutputStream(file)) {
                    output.write(bytes);
                    output.flush();
                }
                uri = Uri.fromFile(file);
            }
            JSObject result = new JSObject();
            result.put("uri", uri.toString());
            result.put("fileName", fileName);
            result.put("folder", "Downloads/Smart Salary App");
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Payslip PNG could not be saved to Downloads: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void savePngToGallery(PluginCall call) {
        String fileName = call.getString("fileName", "Smart-Salary-Payslip.png");
        String encoded = call.getString("data");
        if (encoded == null || encoded.length() > 24000000) {
            call.reject("PNG image data is missing or too large");
            return;
        }
        fileName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!fileName.toLowerCase().endsWith(".png")) fileName += ".png";
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            if (bytes.length < 8 || bytes[0] != (byte)0x89 || bytes[1] != 0x50 ||
                bytes[2] != 0x4E || bytes[3] != 0x47) {
                throw new IllegalArgumentException("Invalid PNG image");
            }
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Smart Salary App");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            Uri uri = getContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("Gallery image entry could not be created");
            try (OutputStream output = getContext().getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("Gallery image could not be opened");
                output.write(bytes);
                output.flush();
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                if (getContext().getContentResolver().update(uri, done, null, null) < 1)
                    throw new IllegalStateException("Gallery image could not be finalized");
            }
            JSObject result = new JSObject();
            result.put("uri", uri.toString());
            result.put("fileName", fileName);
            result.put("folder", "Pictures/Smart Salary App");
            call.resolve(result);
        } catch (Exception error) {
            call.reject("PNG could not be saved to Gallery: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void pickBackupFile(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/json", "application/octet-stream" });
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(call, intent, "handleBackupFilePicker");
    }

    @ActivityCallback
    private void handleBackupFilePicker(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result == null || result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("ফাইল নির্বাচন বাতিল হয়েছে");
            return;
        }
        Uri uri = result.getData().getData();
        try (java.io.InputStream input = getContext().getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IllegalStateException("নির্বাচিত ফাইলটি খোলা যায়নি");
            byte[] buffer = new byte[8192];
            int count, total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > 8 * 1024 * 1024) throw new IllegalArgumentException("ব্যাকআপ ফাইল ৮ MB-এর বেশি");
                output.write(buffer, 0, count);
            }
            byte[] bytes = output.toByteArray();
            if (bytes.length == 0) throw new IllegalArgumentException("ব্যাকআপ ফাইলটি খালি");
            JSObject response = new JSObject();
            response.put("data", Base64.encodeToString(bytes, Base64.NO_WRAP));
            response.put("fileName", uri.getLastPathSegment() == null ? "backup.json" : uri.getLastPathSegment());
            response.put("mimeType", getContext().getContentResolver().getType(uri));
            call.resolve(response);
        } catch (Exception error) {
            call.reject("ব্যাকআপ ফাইল পড়া যায়নি: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void saveToDownloads(PluginCall call) {
        String fileName = call.getString("fileName");
        String encoded = call.getString("data");
        if (fileName == null || encoded == null || encoded.length() > 12000000) {
            call.reject("Backup file data is missing or too large");
            return;
        }
        fileName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!fileName.endsWith(".json")) fileName += ".json";
        byte[] bytes;
        try { bytes = Base64.decode(encoded, Base64.DEFAULT); }
        catch (Exception error) { call.reject("Backup data could not be decoded", error); return; }
        try {
            Uri uri = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                String relativePath = Environment.DIRECTORY_DOWNLOADS + "/Smart Salary App";
                String[] projection = { MediaStore.MediaColumns._ID };
                try (android.database.Cursor cursor = getContext().getContentResolver().query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, projection,
                    MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[] { fileName, relativePath }, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        uri = android.content.ContentUris.withAppendedId(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)));
                    }
                }
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                if (uri == null) uri = getContext().getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                else getContext().getContentResolver().update(uri, values, null, null);
                if (uri == null) throw new IllegalStateException("Android could not create the backup file");
                try (OutputStream output = getContext().getContentResolver().openOutputStream(uri, "wt")) {
                    if (output == null) throw new IllegalStateException("Could not open backup file");
                    output.write(bytes);
                    output.flush();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                int updated = getContext().getContentResolver().update(uri, done, null, null);
                if (updated < 1) throw new IllegalStateException("Backup file could not be finalized");
                try (java.io.InputStream verify = getContext().getContentResolver().openInputStream(uri)) {
                    if (verify == null || verify.read() == -1) throw new IllegalStateException("Saved backup file is empty");
                }
            } else {
                File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Smart Salary App");
                if (!folder.exists() && !folder.mkdirs()) throw new IllegalStateException("Downloads folder could not be created");
                File file = new File(folder, fileName);
                try (FileOutputStream output = new FileOutputStream(file)) { output.write(bytes); output.flush(); }
                uri = Uri.fromFile(file);
            }
            JSObject result = new JSObject();
            result.put("uri", uri.toString());
            result.put("fileName", fileName);
            result.put("folder", "Downloads/Smart Salary App");
            call.resolve(result);
        } catch (Exception error) {
            call.reject("Backup could not be saved to Downloads: " + error.getMessage(), error);
        }
    }
}
`;
await writeFile(resolve(javaDir, 'NativeBackupPlugin.java'), plugin, 'utf8');
const prayerAlarmScheduler = "package com.ronykhan.smart.salary;\nimport android.app.AlarmManager;\nimport android.app.PendingIntent;\nimport android.content.Context;\nimport android.content.Intent;\nimport android.os.Build;\nimport android.util.Log;\nimport org.json.JSONObject;\nimport org.json.JSONArray;\nimport java.text.SimpleDateFormat;\nimport java.util.Date;\nimport java.util.Calendar;\nimport java.util.HashSet;\nimport java.util.Locale;\nimport java.util.Set;\nimport java.util.TimeZone;\nimport java.util.regex.Matcher;\nimport java.util.regex.Pattern;\nimport androidx.work.Constraints;\nimport androidx.work.ExistingPeriodicWorkPolicy;\nimport androidx.work.ExistingWorkPolicy;\nimport androidx.work.NetworkType;\nimport androidx.work.OneTimeWorkRequest;\nimport androidx.work.PeriodicWorkRequest;\nimport androidx.work.WorkManager;\nimport java.util.concurrent.TimeUnit;\n\npublic final class PrayerAlarmScheduler {\n    static final String PREFS = \"smart_salary_prayer_alarm_auto\";\n    static final String CONFIG = \"config_json\";\n    static final String WORK_NOW = \"smart_salary_prayer_alarm_refresh_now\";\n    static final String WORK_DAILY = \"smart_salary_prayer_alarm_refresh_daily\";\n    private static final String TAG = \"PrayerAlarmScheduler\";\n    private static final String ACTION_PREFIX = \"com.ronykhan.smart.salary.PRAYER_ALARM.\";\n    private PrayerAlarmScheduler() {}\n    static boolean saveConfig(Context c, String json) {\n        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);\n        boolean exact = canScheduleExactAlarms(c);\n        boolean changed = !json.equals(p.getString(CONFIG, null)) || exact != p.getBoolean(\"exact_permission\", false);\n        String address=\"\",profileName=\"\";try{JSONObject cfg=new JSONObject(json);address=cfg.optString(\"address\",\"\");profileName=cfg.optString(\"profileName\",\"\");}catch(Exception ignored){}\n        p.edit().putString(CONFIG, json).putString(\"display_address\",address).putString(\"profile_name\",profileName).putBoolean(\"exact_permission\", exact).apply();\n        return changed;\n    }\n    static boolean hasActiveAlarms(String json) throws Exception {\n        JSONObject root = new JSONObject(json), prayers = root.optJSONObject(\"prayers\");\n        if (prayers == null) return false;\n        for (String id : new String[]{\"fajr\",\"dhuhr\",\"asr\",\"maghrib\",\"isha\"}) {\n            JSONObject p = prayers.optJSONObject(id);\n            if (p != null && (p.optBoolean(\"waqtEnabled\", false) || p.optBoolean(\"jamaatEnabled\", false))) return true;\n        }\n        return false;\n    }\n    static void cancelRefresh(Context c) {\n        WorkManager.getInstance(c).cancelUniqueWork(WORK_NOW);\n        WorkManager.getInstance(c).cancelUniqueWork(WORK_DAILY);\n    }\n    static boolean canScheduleExactAlarms(Context c) {\n        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;\n        AlarmManager m = (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);\n        return m != null && m.canScheduleExactAlarms();\n    }\n    static void enqueueRefresh(Context c) {\n        Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();\n        OneTimeWorkRequest now = new OneTimeWorkRequest.Builder(PrayerAlarmWorker.class).setConstraints(constraints).build();\n        WorkManager wm = WorkManager.getInstance(c);\n        wm.enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, now);\n        PeriodicWorkRequest daily = new PeriodicWorkRequest.Builder(PrayerAlarmWorker.class, 24, TimeUnit.HOURS).setConstraints(constraints).build();\n        wm.enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.KEEP, daily);\n    }\n    static boolean scheduleCachedFromPrefs(Context c) {\n        try {\n            String raw=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(CONFIG,null);\n            if(raw==null)return false;\n            JSONObject config=new JSONObject(raw);\n            JSONArray cache=config.optJSONArray(\"cachedSchedule\");\n            if(cache==null||cache.length()<2)return false;\n            TimeZone zone=TimeZone.getTimeZone(\"Asia/Dhaka\");\n            SimpleDateFormat iso=new SimpleDateFormat(\"yyyy-MM-dd\",Locale.US);iso.setTimeZone(zone);\n            Calendar calendar=Calendar.getInstance(zone,Locale.US);\n            String today=iso.format(calendar.getTime());\n            calendar.add(Calendar.DAY_OF_YEAR,1);\n            String tomorrow=iso.format(calendar.getTime());\n            JSONObject todayTimes=null,tomorrowTimes=null;\n            for(int i=0;i<cache.length();i++){\n                JSONObject entry=cache.optJSONObject(i);if(entry==null)continue;\n                String date=entry.optString(\"date\",\"\");\n                if(today.equals(date))todayTimes=entry.optJSONObject(\"timings\");\n                if(tomorrow.equals(date))tomorrowTimes=entry.optJSONObject(\"timings\");\n            }\n            if(todayTimes==null||tomorrowTimes==null){\n                Log.w(TAG,\"Offline alarm restore skipped: cached prayer times do not cover today and tomorrow\");\n                return false;\n            }\n            schedule(c,config,todayTimes,tomorrowTimes,today,tomorrow);\n            Log.i(TAG,\"Restored cached prayer alarms without network access\");\n            return true;\n        }catch(Exception error){\n            Log.w(TAG,\"Could not restore cached prayer alarms offline\",error);\n            return false;\n        }\n    }\n    static void cancelScheduled(Context c) {\n        Set<String> old = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(\"scheduled_ids\", new HashSet<>());\n        if (old != null) for (String id : new HashSet<>(old)) cancelOne(c, id);\n        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(\"scheduled_ids\").apply();\n    }\n    static void schedule(Context c, JSONObject config, JSONObject today, JSONObject tomorrow, String todayDate, String tomorrowDate) throws Exception {\n        JSONObject prayers = config.optJSONObject(\"prayers\");\n        if (prayers == null) { cancelScheduled(c); return; }\n        boolean any = false;\n        String[] pids={\"fajr\",\"dhuhr\",\"asr\",\"maghrib\",\"isha\"}, keys={\"Fajr\",\"Dhuhr\",\"Asr\",\"Maghrib\",\"Isha\"}, names={\"ফজর\",\"যোহর\",\"আসর\",\"মাগরিব\",\"ইশা\"};\n        for (String id:pids) { JSONObject p=prayers.optJSONObject(id); if(p!=null&&(p.optBoolean(\"waqtEnabled\",false)||p.optBoolean(\"jamaatEnabled\",false))) any=true; }\n        if (!any) { cancelScheduled(c); return; }\n        cancelScheduled(c);\n        Set<String> ids=new HashSet<>();\n        JSONArray cachedSchedule=config.optJSONArray(\"cachedSchedule\");\n        JSONObject[] days; String[] dates;\n        if(cachedSchedule!=null&&cachedSchedule.length()>=2){\n            int futureCount=0;\n            for(int d=0;d<cachedSchedule.length();d++)if(cachedSchedule.getJSONObject(d).getString(\"date\").compareTo(tomorrowDate)>0)futureCount++;\n            days=new JSONObject[2+futureCount];dates=new String[2+futureCount];\n            days[0]=today;dates[0]=todayDate;days[1]=tomorrow;dates[1]=tomorrowDate;\n            int position=2;\n            for(int d=0;d<cachedSchedule.length();d++){\n                JSONObject entry=cachedSchedule.getJSONObject(d);String date=entry.getString(\"date\");\n                if(date.compareTo(tomorrowDate)>0){days[position]=entry.getJSONObject(\"timings\");dates[position]=date;position++;}\n            }\n        }else{days=new JSONObject[]{today,tomorrow};dates=new String[]{todayDate,tomorrowDate};}\n        for(int d=0;d<days.length;d++) for(int i=0;i<pids.length;i++) {\n            JSONObject p=prayers.optJSONObject(pids[i]); if(p==null) continue;\n            if(p.optBoolean(\"waqtEnabled\",false)) {\n                String rawTime=days[d].optString(keys[i],\"\");\n                boolean friday=isFriday(dates[d]);String manual=p.optString(\"waqtAlarmTime\",\"\");boolean manualValid=manual.length()==5&&manual.charAt(2)==':'&&manual.charAt(0)>='0'&&manual.charAt(0)<='2'&&(manual.charAt(0)=='2'?manual.charAt(1)<='3':manual.charAt(1)>='0'&&manual.charAt(1)<='9')&&manual.charAt(3)>='0'&&manual.charAt(3)<='5'&&manual.charAt(4)>='0'&&manual.charAt(4)<='9';String time=(p.optBoolean(\"waqtManual\",false)&&manualValid?manual:shiftTime(rawTime,Math.max(0,Math.min(15,p.optInt(\"delayAfter\",5)))));\n                String endTime=i==0?days[d].optString(\"Sunrise\",\"\"):i==4?(d+1<days.length?days[d+1].optString(\"Fajr\",\"\"):\"পরদিন ফজর\"):days[d].optString(keys[i+1],\"\");\n                String alarmTitle=i==1&&friday?\"জুম্মা নামাজের অ্যালার্ম\":names[i]+\" নামাজের ওয়াক্ত\";String alarmBody=i==1&&friday?\"জুম্মার নামাজের সময় হয়েছে।\":names[i]+\" নামাজের ওয়াক্ত শুরু হয়েছে।\";scheduleOne(c,dates[d]+\"_\"+pids[i]+\"_waqt\",alarmTitle,alarmBody,dates[d],time,rawTime,endTime,ids);\n            }\n            if(p.optBoolean(\"jamaatEnabled\",false))\n                scheduleOne(c,dates[d]+\"_\"+pids[i]+\"_jamaat\",names[i]+\" জামাত\",names[i]+\" নামাজের জামাতের সময় হয়েছে।\",dates[d],p.optString(\"jamaatTime\",\"\"),p.optString(\"jamaatTime\",\"\"),\"\",ids);\n        }\n        c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putStringSet(\"scheduled_ids\",ids).apply();\n        Log.i(TAG,\"Scheduled \"+ids.size()+\" prayer alarms; exact=\"+canScheduleExactAlarms(c));\n    }\n    private static boolean isFriday(String date) { try { SimpleDateFormat f=new SimpleDateFormat(\"yyyy-MM-dd\",Locale.US);f.setTimeZone(TimeZone.getTimeZone(\"Asia/Dhaka\"));Date d=f.parse(date);if(d==null)return false;java.util.Calendar c=java.util.Calendar.getInstance(TimeZone.getTimeZone(\"Asia/Dhaka\"),Locale.US);c.setTime(d);return c.get(java.util.Calendar.DAY_OF_WEEK)==java.util.Calendar.FRIDAY;}catch(Exception e){return false;} } private static String shiftTime(String raw,int delta) {\n        Matcher m=Pattern.compile(\"(\\\\d{1,2}):(\\\\d{2})\").matcher(raw==null?\"\":raw);\n        if(!m.find())return \"\"; int n=(Integer.parseInt(m.group(1))*60+Integer.parseInt(m.group(2))+delta+1440)%1440;\n        return String.format(Locale.US,\"%02d:%02d\",n/60,n%60);\n    }\n    private static void scheduleOne(Context c,String id,String title,String body,String date,String time,String startTime,String endTime,Set<String> ids) {\n        Matcher m=Pattern.compile(\"^(\\\\d{1,2}):(\\\\d{2})$\").matcher(time==null?\"\":time); if(!m.find())return;\n        try {\n            SimpleDateFormat fmt=new SimpleDateFormat(\"yyyy-MM-dd HH:mm\",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone(\"Asia/Dhaka\"));\n            Date at=fmt.parse(date+\" \"+String.format(Locale.US,\"%02d:%02d\",Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2))));\n            if(at==null||at.getTime()<=System.currentTimeMillis())return;\n            AlarmManager manager=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(manager==null)return;\n            Intent intent=new Intent(c,PrayerAlarmReceiver.class);intent.setAction(ACTION_PREFIX+id);intent.putExtra(\"alarm_id\",id);intent.putExtra(\"title\",title);intent.putExtra(\"body\",body);\n            intent.putExtra(\"waqt_start\",startTime);intent.putExtra(\"waqt_end\",endTime);\n            int request=id.hashCode()&0x7fffffff;\n            PendingIntent pi=PendingIntent.getBroadcast(c,request,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);\n            if(canScheduleExactAlarms(c)) {\n                try {\n                    Intent showAlarm = new Intent(c, MainActivity.class);\n                    showAlarm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);\n                    PendingIntent show = PendingIntent.getActivity(c, (request + 1) & 0x7fffffff, showAlarm, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);\n                    if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.LOLLIPOP) {\n                        AlarmManager.AlarmClockInfo alarmClock = new AlarmManager.AlarmClockInfo(at.getTime(), show);\n                        manager.setAlarmClock(alarmClock, pi);\n                    } else if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.M) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n                    else manager.setExact(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n                } catch (SecurityException exactDenied) {\n                    Log.w(TAG,\"Exact prayer alarm permission changed while scheduling; using inexact fallback for \"+id,exactDenied);\n                    if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.M) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n                    else manager.set(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n                }\n            } else if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.M) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n            else manager.set(AlarmManager.RTC_WAKEUP,at.getTime(),pi);\n            ids.add(id);\n            Log.i(TAG,\"Alarm scheduled id=\"+id+\" at=\"+fmt.format(at)+\" exact=\"+canScheduleExactAlarms(c));\n        } catch(Exception e){Log.w(TAG,\"Could not schedule \"+id,e);}\n    }\n    private static void cancelOne(Context c,String id) {\n        Intent intent=new Intent(c,PrayerAlarmReceiver.class);intent.setAction(ACTION_PREFIX+id);\n        PendingIntent pi=PendingIntent.getBroadcast(c,id.hashCode()&0x7fffffff,intent,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);\n        if(pi!=null){AlarmManager m=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);if(m!=null)m.cancel(pi);pi.cancel();}\n    }\n}";
const prayerAlarmWorker = "package com.ronykhan.smart.salary;\nimport android.content.Context;\nimport android.util.Log;\nimport androidx.annotation.NonNull;\nimport androidx.work.Worker;\nimport androidx.work.WorkerParameters;\nimport org.json.JSONObject;\nimport java.io.BufferedReader;\nimport java.io.InputStream;\nimport java.io.InputStreamReader;\nimport java.net.HttpURLConnection;\nimport java.net.URL;\nimport java.text.SimpleDateFormat;\nimport java.util.Calendar;\nimport java.util.Date;\nimport java.util.Locale;\nimport java.util.TimeZone;\n\npublic class PrayerAlarmWorker extends Worker {\n    public PrayerAlarmWorker(@NonNull Context c,@NonNull WorkerParameters p){super(c,p);}\n    @NonNull @Override public Result doWork() {\n        Context c=getApplicationContext();\n        try {\n            String raw=c.getSharedPreferences(PrayerAlarmScheduler.PREFS,Context.MODE_PRIVATE).getString(PrayerAlarmScheduler.CONFIG,null);\n            if(raw==null)return Result.success();\n            JSONObject config=new JSONObject(raw),prayers=config.optJSONObject(\"prayers\");boolean active=false;\n            if(prayers!=null)for(String id:new String[]{\"fajr\",\"dhuhr\",\"asr\",\"maghrib\",\"isha\"}){JSONObject p=prayers.optJSONObject(id);if(p!=null&&(p.optBoolean(\"waqtEnabled\",false)||p.optBoolean(\"jamaatEnabled\",false)))active=true;}\n            if(!active){PrayerAlarmScheduler.cancelScheduled(c);return Result.success();}\n            double lat=config.optDouble(\"latitude\",Double.NaN),lon=config.optDouble(\"longitude\",Double.NaN);if(!config.has(\"latitude\")||!config.has(\"longitude\")||Double.isNaN(lat)||Double.isNaN(lon)||Double.isInfinite(lat)||Double.isInfinite(lon))return Result.retry();\n            TimeZone tz=TimeZone.getTimeZone(\"Asia/Dhaka\");Calendar cal=Calendar.getInstance(tz,Locale.US);\n            SimpleDateFormat iso=new SimpleDateFormat(\"yyyy-MM-dd\",Locale.US),api=new SimpleDateFormat(\"dd-MM-yyyy\",Locale.US);iso.setTimeZone(tz);api.setTimeZone(tz);\n            Date todayDate=cal.getTime();cal.add(Calendar.DAY_OF_YEAR,1);Date tomorrowDate=cal.getTime();\n            JSONObject today=fetch(api.format(todayDate),lat,lon,config),tomorrow=fetch(api.format(tomorrowDate),lat,lon,config);\n            PrayerAlarmScheduler.schedule(c,config,today,tomorrow,iso.format(todayDate),iso.format(tomorrowDate));\n            return Result.success();\n        }catch(Exception e){Log.w(\"PrayerAlarmWorker\",\"Refresh failed; previously scheduled alarms retained\",e);return Result.retry();}\n    }\n    private JSONObject fetch(String date,double lat,double lon,JSONObject config)throws Exception{\n        String u=\"https://api.aladhan.com/v1/timings/\"+date+\"?latitude=\"+lat+\"&longitude=\"+lon+\"&method=\"+config.optInt(\"method\",1)+\"&school=\"+config.optInt(\"school\",1);\n        HttpURLConnection cn=(HttpURLConnection)new URL(u).openConnection();cn.setRequestMethod(\"GET\");cn.setConnectTimeout(12000);cn.setReadTimeout(12000);cn.setRequestProperty(\"Accept\",\"application/json\");\n        try{int status=cn.getResponseCode();if(status<200||status>=300)throw new IllegalStateException(\"Aladhan HTTP \"+status);\n            try(InputStream in=cn.getInputStream();BufferedReader r=new BufferedReader(new InputStreamReader(in,\"UTF-8\"))){StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null)b.append(line);\n                JSONObject root=new JSONObject(b.toString());if(root.optInt(\"code\",0)!=200)throw new IllegalStateException(\"Invalid prayer time response\");\n                JSONObject t=root.getJSONObject(\"data\").getJSONObject(\"timings\"),o=config.optJSONObject(\"offsets\");\n                if(o!=null)for(String k:new String[]{\"Fajr\",\"Dhuhr\",\"Asr\",\"Maghrib\",\"Isha\"}){int delta=Math.max(-15,Math.min(15,o.optInt(k,0)));if(delta!=0)t.put(k,shift(t.optString(k,\"\"),delta));}\n                return t;\n            }\n        }finally{cn.disconnect();}\n    }\n    private String shift(String raw,int delta){java.util.regex.Matcher m=java.util.regex.Pattern.compile(\"(\\\\d{1,2}):(\\\\d{2})\").matcher(raw);if(!m.find())return raw;int n=(Integer.parseInt(m.group(1))*60+Integer.parseInt(m.group(2))+delta+1440)%1440;return String.format(Locale.US,\"%02d:%02d\",n/60,n%60);}\n}";
const prayerAlarmReceiver = "package com.ronykhan.smart.salary;\nimport android.app.NotificationChannel;\nimport android.app.NotificationManager;\nimport android.app.PendingIntent;\nimport android.content.BroadcastReceiver;\nimport android.content.Context;\nimport android.content.Intent;\nimport android.media.AudioAttributes;\nimport android.media.RingtoneManager;\nimport android.graphics.Bitmap;\nimport android.graphics.BitmapFactory;\nimport android.graphics.RectF;\nimport android.graphics.Canvas;\nimport android.graphics.Paint;\nimport android.graphics.LinearGradient;\nimport android.graphics.Shader;\nimport android.graphics.Typeface;\nimport android.os.Build;\nimport java.io.InputStream;\nimport androidx.core.app.NotificationCompat;\nimport androidx.core.app.NotificationManagerCompat;\n\npublic class PrayerAlarmReceiver extends BroadcastReceiver {\n    private static final String CHANNEL=\"smart_salary_prayer_alarm_channel_v2\";\n    @Override public void onReceive(Context c,Intent i){\n        String title=i.getStringExtra(\"title\"),body=i.getStringExtra(\"body\"),id=i.getStringExtra(\"alarm_id\");\n        if(title==null||body==null)return;\n        NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(m==null)return;\n        String ringtoneUri=c.getSharedPreferences(PrayerAlarmScheduler.PREFS,Context.MODE_PRIVATE).getString(\"alarm_ringtone_uri\",\"\");\n        String channelId=ringtoneUri.isEmpty()?CHANNEL:CHANNEL+\"_\"+Integer.toHexString(ringtoneUri.hashCode());\n        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O&&m.getNotificationChannel(channelId)==null){\n            NotificationChannel ch=new NotificationChannel(channelId,\"নামাজের অ্যালার্ম\",NotificationManager.IMPORTANCE_HIGH);\n            ch.setDescription(\"নামাজের ওয়াক্ত ও জামাতের সময়ের অ্যালার্ম\");ch.enableVibration(true);ch.setVibrationPattern(new long[]{0,650,350,650,900});ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);\n            android.net.Uri sound=ringtoneUri.isEmpty()?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM):android.net.Uri.parse(ringtoneUri);\n            ch.setSound(sound,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());m.createNotificationChannel(ch);\n        }\n        Intent launch=new Intent(c,MainActivity.class);launch.setAction(\"com.ronykhan.smart.salary.OPEN_PRAYER_TIMETABLE\");launch.putExtra(\"openPrayerTimetable\",true);launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);\n        PendingIntent content=PendingIntent.getActivity(c,(id==null?1:id.hashCode())&0x7fffffff,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);\n        Intent alarmScreen=new Intent(c,PrayerAlarmActivity.class);alarmScreen.putExtra(\"alarm_id\",id);alarmScreen.putExtra(\"title\",title);alarmScreen.putExtra(\"body\",body);alarmScreen.putExtra(\"address\",c.getSharedPreferences(PrayerAlarmScheduler.PREFS,0).getString(\"display_address\",\"\"));alarmScreen.putExtra(\"profile_name\",c.getSharedPreferences(PrayerAlarmScheduler.PREFS,0).getString(\"profile_name\",\"\"));alarmScreen.putExtra(\"waqt_start\",i.getStringExtra(\"waqt_start\"));alarmScreen.putExtra(\"waqt_end\",i.getStringExtra(\"waqt_end\"));\n        PendingIntent fullScreen=PendingIntent.getActivity(c,(id==null?2:id.hashCode()+1)&0x7fffffff,alarmScreen,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);\n        int nid=(id==null?title:id).hashCode()&0x7fffffff;\n        String prayer=id==null?\"isha\":id.contains(\"_fajr_\")?\"fajr\":id.contains(\"_dhuhr_\")?\"dhuhr\":id.contains(\"_asr_\")?\"asr\":id.contains(\"_maghrib_\")?\"maghrib\":\"isha\";\n        Bitmap card=Bitmap.createBitmap(900,450,Bitmap.Config.ARGB_8888);\n        Canvas canvas=new Canvas(card);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);\n        try(InputStream input=c.getAssets().open(\"public/prayer-scenes/\"+prayer+\".jpg\")){\n            Bitmap photo=BitmapFactory.decodeStream(input);\n            if(photo==null)throw new IllegalStateException(\"Prayer photo could not be decoded\");\n            float scale=Math.max(900f/photo.getWidth(),450f/photo.getHeight());\n            float width=photo.getWidth()*scale,height=photo.getHeight()*scale;\n            float left=(900f-width)/2f,top=(450f-height)/2f;\n            canvas.drawBitmap(photo,null,new RectF(left,top,left+width,top+height),paint);\n            photo.recycle();\n        }catch(Exception error){\n            android.util.Log.e(\"PrayerAlarmReceiver\",\"Could not load bundled prayer photo: \"+prayer,error);\n            paint.setColor(0xff071a20);canvas.drawRect(0,0,900,450,paint);\n        }\n        paint.setColor(0x77030b14);canvas.drawRect(0,0,900,450,paint);\n        paint.setColor(0xfff8f1d5);paint.setTextSize(46);paint.setTypeface(Typeface.create(\"sans-serif-medium\",Typeface.BOLD));\n        canvas.drawText(title,38,380,paint);\n        NotificationCompat.Builder b=new NotificationCompat.Builder(c,channelId).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(body).setStyle(new NotificationCompat.BigPictureStyle().bigPicture(card).bigLargeIcon((Bitmap)null).setBigContentTitle(title).setSummaryText(body)).setLargeIcon(card).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setAutoCancel(true).setDefaults(NotificationCompat.DEFAULT_SOUND|NotificationCompat.DEFAULT_VIBRATE).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setFullScreenIntent(fullScreen,true);\n        if(content!=null)b.setContentIntent(content);\n        try{NotificationManagerCompat.from(c).notify(nid,b.build());}catch(SecurityException e){android.util.Log.w(\"PrayerAlarmReceiver\",\"Notification permission missing\",e);}\n    }\n}";
const prayerAlarmActivity = `package com.ronykhan.smart.salary;

import android.app.Activity;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.LinearGradient;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioFocusRequest;
import android.net.Uri;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.VibratorManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.io.InputStream;

public class PrayerAlarmActivity extends Activity {
    private float downX;
    private boolean dismissed=false;
    private ObjectAnimator swipeAnimator;
    private Ringtone alarmRingtone;
    private Vibrator alarmVibrator;
    private AudioManager alarmAudioManager;
    private AudioFocusRequest alarmAudioFocusRequest;
    private AudioManager.OnAudioFocusChangeListener alarmAudioFocusListener;
    private boolean alarmVolumeMuted=false;
    private final String[] verses = {
        "إِنَّ الصَّلَاةَ تَنْهَىٰ عَنِ الْفَحْشَاءِ وَالْمُنكَرِ\\nনিশ্চয়ই নামাজ অশ্লীল ও মন্দ কাজ থেকে বিরত রাখে। (সূরা আল-আনকাবুত ২৯:৪৫)",
        "حَافِظُوا عَلَى الصَّلَوَاتِ\\nতোমরা নামাজসমূহের হেফাজত করো। (সূরা আল-বাকারা ২:২৩৮)",
        "وَارْكَعُوا مَعَ الرَّاكِعِينَ\\nরুকুকারীদের সঙ্গে রুকু করো। (সূরা আল-বাকারা ২:৪৩)",
        "وَأَقِيمُوا الصَّلَاةَ وَآتُوا الزَّكَاةَ\\nনামাজ প্রতিষ্ঠা করো এবং যাকাত দাও। (সূরা আল-বাকারা ২:৪৩)"
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        startAlarmFeedback();
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON|WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_FULLSCREEN);
        String id=getIntent().getStringExtra("alarm_id");
        String title=getIntent().getStringExtra("title");
        String address=getIntent().getStringExtra("address");
        String start=getIntent().getStringExtra("waqt_start");
        String end=getIntent().getStringExtra("waqt_end");
        if(title==null)title="নামাজের সময়";
        if(address==null||address.isEmpty())address="আপনার নির্বাচিত অবস্থান";
        int index=Math.floorMod(id==null?title.hashCode():id.hashCode(),verses.length);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER_HORIZONTAL);root.setPadding(18,18,18,28);
        root.setBackgroundColor(Color.TRANSPARENT);
        ImageView logo=new ImageView(this);try{logo.setImageDrawable(getPackageManager().getApplicationIcon(getPackageName()));}catch(Exception ignored){}LinearLayout.LayoutParams logoParams=new LinearLayout.LayoutParams(42,42);logoParams.gravity=Gravity.CENTER;root.addView(logo,logoParams);
        TextView app=label(\"🕌 SMART SALARY · PRAYER\",13,Color.rgb(238,207,116));root.addView(app);
        String profileName=getIntent().getStringExtra(\"profile_name\");if(profileName==null||profileName.trim().isEmpty())profileName=\"Smart Salary ব্যবহারকারী\";
        TextView profile=label(profileName,20,Color.rgb(255,211,116));profile.setContentDescription(profileName);root.addView(profile);
        String englishDate=new SimpleDateFormat(\"EEEE, d MMMM yyyy\",java.util.Locale.US).format(new Date());
        String banglaDate=new SimpleDateFormat(\"EEEE, d MMMM yyyy\",new java.util.Locale(\"bn\",\"BD\")).format(new Date());
        String hijriDate=\"\";if(Build.VERSION.SDK_INT>=26){try{java.time.chrono.HijrahDate hd=java.time.chrono.HijrahDate.now();java.time.format.DateTimeFormatter hf=java.time.format.DateTimeFormatter.ofPattern(\"d MMMM yyyy\",new java.util.Locale(\"bn\",\"BD\")).withChronology(java.time.chrono.HijrahChronology.INSTANCE);hijriDate=hf.format(hd)+\" হিজরি\";}catch(Exception ignored){}}
        TextView date=label(englishDate+\"\\n\"+banglaDate+(hijriDate.isEmpty()?\"\":\"\\n\"+hijriDate),14,Color.WHITE);date.setBackground(panel(0x5540525c));root.addView(date);
        android.widget.TextClock clock=new android.widget.TextClock(this);clock.setFormat12Hour("hh:mm:ss a");clock.setTextColor(Color.WHITE);clock.setTextSize(46);clock.setGravity(Gravity.CENTER);root.addView(clock);
        TextView bell=label("🔔",42,Color.rgb(255,220,120));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-2);bp.topMargin=10;root.addView(bell,bp);
        TextView prayer=label(title,34,Color.WHITE);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=8;root.addView(prayer,pp);
        if(alarmVolumeMuted){TextView volumeHint=label("অ্যালার্মের শব্দ শুনতে ফোনের Alarm volume বাড়ান।",14,Color.rgb(255,220,120));volumeHint.setBackground(panel(0x99513d20));root.addView(volumeHint,new LinearLayout.LayoutParams(-1,-2));}
        String prayerName=title.contains("জুম্মা")?"জুম্মা":id!=null&&id.contains("_fajr_")?"ফজর":id!=null&&id.contains("_dhuhr_")?"যোহর":id!=null&&id.contains("_asr_")?"আসর":id!=null&&id.contains("_maghrib_")?"মাগরিব":"এশা";
        String invitation="প্রিয় "+profileName+", "+prayerName+" নামাজের ওয়াক্ত হয়েছে।\\nজামায়াতের সঙ্গে নামাজ আদায় করে নিলে আল্লাহ সন্তুষ্ট হবেন, ইনশাআল্লাহ।";
        TextView msg=label(invitation,20,Color.rgb(255,239,190));msg.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));msg.setGravity(Gravity.CENTER);msg.setPadding(18,17,18,17);msg.setBackground(panel(0x99513d20));LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=12;mp.bottomMargin=5;root.addView(msg,mp);
        TextView place=label("📍 "+address,16,Color.WHITE);place.setBackground(panel(0x5540525c));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=10;place.setBackground(panel(0x5540525c));root.addView(place,lp);
        TextView times=label("ওয়াক্ত শুরু: "+formatPrayerTime(start)+"   ·   শেষ: "+formatPrayerTime(end),15,Color.rgb(255,220,120));times.setBackground(panel(0x5540525c));LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=8;times.setBackground(panel(0x5540525c));root.addView(times,tp);
        TextView verse=label(verses[index],17,Color.WHITE);verse.setBackground(panel(0x6640525c));LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=12;verse.setBackground(panel(0x6640525c));root.addView(verse,vp);
        LinearLayout swipeBox=new LinearLayout(this);swipeBox.setOrientation(LinearLayout.HORIZONTAL);swipeBox.setGravity(Gravity.CENTER_VERTICAL);swipeBox.setPadding(20,12,20,12);swipeBox.setMinimumHeight(82);
        GradientDrawable swipeBg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff39745a,0xff174b38,0xff0a2b23});swipeBg.setCornerRadius(42f);swipeBox.setBackground(swipeBg);swipeBox.setElevation(16f);swipeBox.setTranslationZ(8f);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=20;sp.bottomMargin=10;swipeBox.setLayoutParams(sp);
        TextView swipeIcon=label("➜",38,Color.rgb(255,220,120));swipeIcon.setGravity(Gravity.CENTER);swipeBox.addView(swipeIcon,new LinearLayout.LayoutParams(58,58));
        TextView swipe=label("ডানদিকে টেনে অ্যালার্ম বন্ধ করুন",18,Color.WHITE);swipe.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));swipe.setGravity(Gravity.CENTER);LinearLayout.LayoutParams stp=new LinearLayout.LayoutParams(0,-2,1f);stp.leftMargin=10;swipeBox.addView(swipe,stp);root.addView(swipeBox,sp);
        swipeAnimator=ObjectAnimator.ofFloat(swipeIcon,"translationX",0f,26f,0f);swipeAnimator.setDuration(1350);swipeAnimator.setRepeatCount(ValueAnimator.INFINITE);swipeAnimator.setRepeatMode(ValueAnimator.RESTART);swipeAnimator.start();
        swipeBox.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_DOWN){downX=event.getX();if(swipeAnimator!=null)swipeAnimator.cancel();return true;}if(event.getAction()==MotionEvent.ACTION_MOVE){float dx=Math.max(0f,Math.min(event.getX()-downX,v.getWidth()-swipeIcon.getWidth()-40f));swipeIcon.setTranslationX(dx);return true;}if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){float dx=event.getX()-downX;if(event.getAction()==MotionEvent.ACTION_UP&&dx>=Math.max(75f,v.getWidth()*.42f)){swipeIcon.setTranslationX(Math.max(0f,(v.getWidth()-swipeIcon.getWidth())*.5f));swipeIcon.setText("✓");swipe.setText("অ্যালার্ম বন্ধ হচ্ছে…");stopAlarmFeedback();new Handler().postDelayed(this::dismissAlarm,180);return true;}swipeIcon.animate().translationX(0f).setDuration(160).withEndAction(()->{if(!dismissed&&swipeAnimator!=null)swipeAnimator.start();}).start();return true;}return true;});
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);scroll.setBackground(prayerPhotoBackground(id));scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
    }
    @Override protected void onDestroy(){stopAlarmFeedback();if(swipeAnimator!=null){swipeAnimator.cancel();swipeAnimator=null;}super.onDestroy();}
    private Drawable prayerPhotoBackground(String id){
        String prayer=id==null?"isha":id.contains("_fajr_")?"fajr":id.contains("_dhuhr_")?"dhuhr":id.contains("_asr_")?"asr":id.contains("_maghrib_")?"maghrib":"isha";
        try(InputStream input=getAssets().open("public/prayer-scenes/"+prayer+".jpg")){
            android.graphics.Bitmap bitmap=BitmapFactory.decodeStream(input);
            if(bitmap==null)throw new IllegalStateException("Prayer photo could not be decoded: "+prayer);
            BitmapDrawable photo=new BitmapDrawable(getResources(),bitmap);
            photo.setGravity(Gravity.FILL);
            GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x55030b14,0x22030b14,0x99030b14});
            return new LayerDrawable(new Drawable[]{photo,shade});
        }catch(Exception error){
            android.util.Log.e("PrayerAlarmActivity","Bundled prayer photo unavailable: "+prayer,error);
            return new ColorDrawable(0xff071a20);
        }
    }
    private GradientDrawable panel(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(22);d.setStroke(1,0x88f1d18a);return d;}

    private String formatPrayerTime(String value){
        if(value==null||value.trim().isEmpty())return "—";
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("(\\\\d{1,2}):(\\\\d{2})\\\\s*(AM|PM)?",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(value);
        if(!matcher.find())return value;
        int hour=Integer.parseInt(matcher.group(1));
        String suffix=matcher.group(3);
        if(suffix!=null&&suffix.equalsIgnoreCase("PM")&&hour<12)hour+=12;
        if(suffix!=null&&suffix.equalsIgnoreCase("AM")&&hour==12)hour=0;
        return String.format(Locale.US,"%02d:%s %s",hour%12==0?12:hour%12,matcher.group(2),hour<12?"AM":"PM");
    }
    private TextView label(String text,int size,int color){TextView t=new TextView(this);t.setText(text);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));t.setPadding(6,5,6,5);return t;}
    private void startAlarmFeedback(){
        try{
            alarmAudioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
            alarmVolumeMuted=alarmAudioManager!=null&&alarmAudioManager.getStreamVolume(AudioManager.STREAM_ALARM)==0;
            AudioAttributes alarmAttributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            if(alarmAudioManager!=null){
                alarmAudioFocusListener=change->{};
                if(Build.VERSION.SDK_INT>=26){
                    alarmAudioFocusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(alarmAttributes).setAcceptsDelayedFocusGain(false).setWillPauseWhenDucked(false).build();
                    alarmAudioManager.requestAudioFocus(alarmAudioFocusRequest);
                }else alarmAudioManager.requestAudioFocus(alarmAudioFocusListener,AudioManager.STREAM_ALARM,AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            }
            String saved=getSharedPreferences(PrayerAlarmScheduler.PREFS,MODE_PRIVATE).getString("alarm_ringtone_uri","");
            Uri uri=saved.isEmpty()?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM):Uri.parse(saved);
            if(uri==null)uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            alarmRingtone=RingtoneManager.getRingtone(this,uri);
            if(alarmRingtone==null){Uri fallback=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);if(fallback==null)fallback=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);if(fallback!=null)alarmRingtone=RingtoneManager.getRingtone(this,fallback);}
            if(alarmRingtone!=null){if(Build.VERSION.SDK_INT>=21)alarmRingtone.setAudioAttributes(alarmAttributes);if(Build.VERSION.SDK_INT>=28){alarmRingtone.setLooping(true);alarmRingtone.setVolume(1f);}alarmRingtone.play();}
            else android.util.Log.e("PrayerAlarmActivity","No usable alarm ringtone URI is available");
        }catch(Exception error){android.util.Log.e("PrayerAlarmActivity","Could not play selected alarm ringtone",error);}
        try{
            if(Build.VERSION.SDK_INT>=31){VibratorManager manager=(VibratorManager)getSystemService(VIBRATOR_MANAGER_SERVICE);alarmVibrator=manager==null?null:manager.getDefaultVibrator();}
            else alarmVibrator=(Vibrator)getSystemService(VIBRATOR_SERVICE);
            if(alarmVibrator!=null&&alarmVibrator.hasVibrator()){long[] pattern={0,650,350,650,900};if(Build.VERSION.SDK_INT>=26)alarmVibrator.vibrate(VibrationEffect.createWaveform(pattern,0));else alarmVibrator.vibrate(pattern,0);}
        }catch(Exception error){android.util.Log.e("PrayerAlarmActivity","Could not start alarm vibration",error);}
    }
    private void stopAlarmFeedback(){
        try{if(alarmRingtone!=null&&alarmRingtone.isPlaying())alarmRingtone.stop();}catch(Exception ignored){}
        try{if(alarmVibrator!=null)alarmVibrator.cancel();}catch(Exception ignored){}
        try{if(alarmAudioManager!=null){if(Build.VERSION.SDK_INT>=26&&alarmAudioFocusRequest!=null)alarmAudioManager.abandonAudioFocusRequest(alarmAudioFocusRequest);else if(alarmAudioFocusListener!=null)alarmAudioManager.abandonAudioFocus(alarmAudioFocusListener);}}catch(Exception ignored){}
    }
    private void dismissAlarm(){if(dismissed)return;dismissed=true;stopAlarmFeedback();finish();}
    @Override public void onBackPressed(){dismissAlarm();}
}`;
await writeFile(resolve(javaDir, 'PrayerAlarmActivity.java'), prayerAlarmActivity, 'utf8');

const prayerAlarmBootReceiver = "package com.ronykhan.smart.salary;\nimport android.content.BroadcastReceiver;\nimport android.content.Context;\nimport android.content.Intent;\npublic class PrayerAlarmBootReceiver extends BroadcastReceiver {\n    @Override public void onReceive(Context c,Intent i){\n        if(i==null||i.getAction()==null)return;\n        PrayerAlarmScheduler.scheduleCachedFromPrefs(c);\n        PrayerAlarmScheduler.enqueueRefresh(c);\n    }\n}";
await writeFile(resolve(javaDir, 'PrayerAlarmScheduler.java'), prayerAlarmScheduler, 'utf8');
await writeFile(resolve(javaDir, 'PrayerAlarmWorker.java'), prayerAlarmWorker, 'utf8');
await writeFile(resolve(javaDir, 'PrayerAlarmReceiver.java'), prayerAlarmReceiver, 'utf8');
await writeFile(resolve(javaDir, 'PrayerAlarmBootReceiver.java'), prayerAlarmBootReceiver, 'utf8');

const compassPlugin = `package com.ronykhan.smart.salary;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.GeomagneticField;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NativeCompass")
public class NativeCompassPlugin extends Plugin implements SensorEventListener {
    private SensorManager manager;
    private Sensor rotation;
    private boolean running = false;
    private double declination = 0.0;

    @PluginMethod
    public void start(PluginCall call) {
        try {
            manager = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
            double latitude = call.getDouble("latitude", 0.0), longitude = call.getDouble("longitude", 0.0);
            if (Double.isFinite(latitude) && Double.isFinite(longitude) && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180) {
                GeomagneticField field = new GeomagneticField((float)latitude, (float)longitude, 0f, System.currentTimeMillis());
                declination = field.getDeclination();
            }
            rotation = manager == null ? null : manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotation == null) {
                JSObject unavailable = new JSObject();
                unavailable.put("available", false);
                call.resolve(unavailable);
                return;
            }
            if (!running) running = manager.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI);
            JSObject result = new JSObject();
            result.put("available", running);
            result.put("sensor", rotation.getName());
            call.resolve(result);
        } catch (Exception error) { call.reject("Compass sensor could not start: " + error.getMessage(), error); }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        if (manager != null && running) manager.unregisterListener(this);
        running = false;
        call.resolve();
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        float[] matrix = new float[9];
        float[] orientation = new float[3];
        SensorManager.getRotationMatrixFromVector(matrix, event.values);
        SensorManager.getOrientation(matrix, orientation);
        double magneticHeading = (Math.toDegrees(orientation[0]) + 360.0) % 360.0;
        double heading = (magneticHeading + declination + 360.0) % 360.0;
        JSObject payload = new JSObject();
        payload.put("heading", heading);
        payload.put("magneticHeading", magneticHeading);
        payload.put("declination", declination);
        notifyListeners("heading", payload);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override protected void handleOnDestroy() {
        if (manager != null && running) manager.unregisterListener(this);
        running = false;
        super.handleOnDestroy();
    }
}
`;
await writeFile(resolve(javaDir, 'NativeCompassPlugin.java'), compassPlugin, 'utf8');

const mosqueMonitor = `package com.ronykhan.smart.salary;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;

public class MosqueMonitorService extends Service implements LocationListener {
    private static final String TAG = "MosqueMonitor";
    private static final String CHANNEL = "smart_salary_mosque_monitor";
    private static final String PREFS = "smart_salary_mosque_monitor";
    private static final String DND_PREFS = "smart_salary_mosque_dnd";
    private static final String PREVIOUS = "previous_filter";
    private static final String ACTIVE = "active";
    private final Map<String, JSONObject> mosques = new HashMap<>();
    private final Map<String, Long> entered = new HashMap<>();
    private LocationManager locations;

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "মসজিদ মোড GPS", NotificationManager.IMPORTANCE_LOW));
        }
        Notification notification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Smart Salary · মসজিদ মোড").setContentText("মসজিদের অবস্থান ও Silent mode পর্যবেক্ষণ চলছে").setOngoing(true).build()
            : new Notification.Builder(this).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Smart Salary · মসজিদ মোড").setContentText("মসজিদের অবস্থান পর্যবেক্ষণ চলছে").setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(9137, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        else startForeground(9137, notification);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        try {
            String raw = intent == null ? getSharedPreferences(PREFS, MODE_PRIVATE).getString("mosques_json", "[]") : intent.getStringExtra("mosques");
            if (raw != null) {
                JSONArray list = new JSONArray(raw);
                mosques.clear();
                for (int i=0;i<list.length();i++) {
                    JSONObject m=list.getJSONObject(i);
                    String id=m.optString("id","");
                    double lat=m.optDouble("lat",Double.NaN),lon=m.optDouble("lon",Double.NaN);
                    if (!id.isEmpty() && !Double.isNaN(lat) && !Double.isInfinite(lat) && !Double.isNaN(lon) && !Double.isInfinite(lon)) mosques.put(id,m);
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("mosques_json", raw).apply();
            }
            locations=(LocationManager)getSystemService(LOCATION_SERVICE);
            if (locations == null || !getPackageManager().hasSystemFeature("android.hardware.location.gps")) throw new IllegalStateException("GPS provider unavailable");
            if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) throw new IllegalStateException("GPS_DISABLED");
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) throw new SecurityException("Precise location permission required");
            locations.removeUpdates(this);
            locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 30000L, 10f, this);
            restoreEntered();
            if (!entered.isEmpty()) setSilent(true);
            return START_STICKY;
        } catch (Exception e) {
            Log.e(TAG,"Could not start mosque GPS monitor",e);
            stopSelf();
            return START_NOT_STICKY;
        }
    }

    @Override public void onLocationChanged(Location location) {
        if (location == null) return;
        long now=System.currentTimeMillis();
        boolean insideAny=false;
        for (Map.Entry<String,JSONObject> entry:mosques.entrySet()) {
            String id=entry.getKey(); JSONObject m=entry.getValue();
            float[] distance=new float[1];
            Location.distanceBetween(location.getLatitude(),location.getLongitude(),m.optDouble("lat"),m.optDouble("lon"),distance);
            boolean inside=distance[0] <= Math.max(30,Math.min(1000,m.optDouble("radius",100)));
            if (inside) insideAny=true;
            if (inside && !entered.containsKey(id)) { entered.put(id,now); saveEvent(id,m,"enter",now,0); }
            else if (!inside && entered.containsKey(id)) { long start=entered.remove(id); saveEvent(id,m,"exit",now,Math.max(0,now-start)); }
        }
        persistEntered();
        setSilent(insideAny);
    }

    private void restoreEntered() {
        try {
            JSONObject saved = new JSONObject(getSharedPreferences(PREFS, MODE_PRIVATE).getString("entered_json", "{}"));
            java.util.Iterator<String> keys = saved.keys();
            while (keys.hasNext()) { String id = keys.next(); long at = saved.optLong(id, 0L); if (at > 0 && mosques.containsKey(id)) entered.put(id, at); }
        } catch (Exception e) { Log.w(TAG, "Could not restore active mosque visits", e); }
    }

    private void persistEntered() {
        try {
            JSONObject saved = new JSONObject();
            for (Map.Entry<String,Long> item : entered.entrySet()) saved.put(item.getKey(), item.getValue());
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("entered_json", saved.toString()).apply();
        } catch (Exception e) { Log.w(TAG, "Could not persist active mosque visits", e); }
    }

    private void setSilent(boolean enabled) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (nm==null || !nm.isNotificationPolicyAccessGranted()) return;
        android.content.SharedPreferences p=getSharedPreferences(DND_PREFS,MODE_PRIVATE);
        try {
            if (enabled) {
                if (!p.getBoolean(ACTIVE,false)) p.edit().putInt(PREVIOUS,nm.getCurrentInterruptionFilter()).putBoolean(ACTIVE,true).apply();
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
            } else if (p.getBoolean(ACTIVE,false)) {
                nm.setInterruptionFilter(p.getInt(PREVIOUS,NotificationManager.INTERRUPTION_FILTER_ALL));
                p.edit().remove(PREVIOUS).putBoolean(ACTIVE,false).apply();
            }
        } catch (Exception e) { Log.w(TAG,"Could not change DND filter",e); }
    }

    private void saveEvent(String id, JSONObject mosque, String type, long at, long duration) {
        try {
            android.content.SharedPreferences p=getSharedPreferences(PREFS,MODE_PRIVATE);
            JSONArray events=new JSONArray(p.getString("events","[]"));
            JSONObject event=new JSONObject();
            event.put("mosqueId",id); event.put("mosqueName",mosque.optString("name","মসজিদ"));
            event.put("type",type); event.put("timestamp",at); event.put("durationMs",duration);
            events.put(event);
            while(events.length()>500) events.remove(0);
            p.edit().putString("events",events.toString()).apply();
        } catch(Exception e) { Log.w(TAG,"Could not save mosque visit event",e); }
    }

    @Override public void onDestroy() {
        if (locations != null) try { locations.removeUpdates(this); } catch(Exception ignored) {}
        long now = System.currentTimeMillis();
        for (Map.Entry<String,Long> item : entered.entrySet()) { JSONObject mosque = mosques.get(item.getKey()); if (mosque != null) saveEvent(item.getKey(), mosque, "exit", now, Math.max(0, now - item.getValue())); }
        entered.clear();
        persistEntered();
        setSilent(false);
        super.onDestroy();
    }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override public IBinder onBind(Intent intent) { return null; }
}
`;
await writeFile(resolve(javaDir, 'MosqueMonitorService.java'), mosqueMonitor, 'utf8');

const mosquePlugin = `package com.ronykhan.smart.salary;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.location.LocationManager;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NativeMosqueMonitor")
public class NativeMosqueMonitorPlugin extends Plugin {
    @PluginMethod
    public void startMonitoring(PluginCall call) {
        String mosques=call.getString("mosquesJson","[]");
        if (mosques.length()>50000) { call.reject("Mosque list is too large"); return; }
        if (getContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            call.reject("PRECISE_LOCATION_REQUIRED"); return;
        }
        if (Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q && getContext().checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)!=PackageManager.PERMISSION_GRANTED) {
            call.reject("BACKGROUND_LOCATION_REQUIRED"); return;
        }
        if (Build.VERSION.SDK_INT>=Build.VERSION_CODES.M) {
            android.app.NotificationManager nm=(android.app.NotificationManager)getContext().getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            if (nm==null || !nm.isNotificationPolicyAccessGranted()) { call.reject("DND_ACCESS_REQUIRED"); return; }
        }
        LocationManager lm=(LocationManager)getContext().getSystemService(android.content.Context.LOCATION_SERVICE);
        if (lm==null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) { call.reject("GPS_DISABLED"); return; }
        try {
            Intent intent=new Intent(getContext(),MosqueMonitorService.class);
            intent.putExtra("mosques",mosques);
            if (Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) getContext().startForegroundService(intent); else getContext().startService(intent);
            JSObject result=new JSObject(); result.put("started",true); result.put("backgroundLocationRequired",false); call.resolve(result);
        } catch(Exception e) { call.reject("Mosque GPS monitor could not start: "+e.getMessage(),e); }
    }

    @PluginMethod
    public void stopMonitoring(PluginCall call) {
        try {
            Intent intent=new Intent(getContext(),MosqueMonitorService.class);
            intent.setAction("STOP");
            getContext().startService(intent);
            JSObject result=new JSObject(); result.put("stopped",true); call.resolve(result);
        } catch(Exception e) { call.reject("Mosque GPS monitor could not stop",e); }
    }

    @PluginMethod
    public void getEvents(PluginCall call) {
        try {
            String raw=getContext().getSharedPreferences("smart_salary_mosque_monitor",0).getString("events","[]");
            JSObject result=new JSObject(); result.put("events",new org.json.JSONArray(raw)); call.resolve(result);
        } catch(Exception e) { call.reject("Mosque visit events unavailable",e); }
    }
}
`;
await writeFile(resolve(javaDir, 'NativeMosqueMonitorPlugin.java'), mosquePlugin, 'utf8');

const mainPath = resolve(javaDir, 'MainActivity.java');
let main = await readFile(mainPath, 'utf8');
if (!main.includes('NativeBackupPlugin.class')) {
  main = main.replace('import com.getcapacitor.BridgeActivity;', `import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;`);
  main = main.replace(/public class MainActivity extends BridgeActivity\s*\{\s*\}/, `public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeBackupPlugin.class);
        registerPlugin(NativeCompassPlugin.class);
        super.onCreate(savedInstanceState);
        // SS-LOW-RAM-WEBVIEW-SOFTWARE-FALLBACK: reduce GPU compositor pressure on low-RAM / 32-bit devices.
        if (getBridge() != null && getBridge().getWebView() != null) {
            ActivityManager activityManager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo memoryInfo = new ActivityManager.MemoryInfo();
            if (activityManager != null) activityManager.getMemoryInfo(memoryInfo);
            boolean lowRam = memoryInfo.lowMemory
                || (memoryInfo.totalMem > 0 && memoryInfo.totalMem <= 3L * 1024L * 1024L * 1024L)
                || Build.SUPPORTED_64_BIT_ABIS.length == 0;
            if (lowRam) getBridge().getWebView().setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        // Allow requested startup audio without a preliminary Play screen.
        if (getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().getSettings().setMediaPlaybackRequiresUserGesture(false);
        }
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().post(() -> getBridge().getWebView().evaluateJavascript(
                "window.ssConsumePrayerAlarmLaunch && window.ssConsumePrayerAlarmLaunch()", null));
        }
    }
}`);
  if (!main.includes('NativeBackupPlugin.class')) throw new Error('Could not register NativeBackupPlugin in MainActivity');
  await writeFile(mainPath, main, 'utf8');
}

if (!main.includes('import android.content.Intent;')) {
  main = main.replace('import com.getcapacitor.BridgeActivity;', 'import android.content.Intent;\nimport com.getcapacitor.BridgeActivity;');
}
if (!main.includes('ssConsumePrayerAlarmLaunch')) {
  main = main.replace(/\n}\s*$/, `
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().post(() -> getBridge().getWebView().evaluateJavascript(
                "window.ssConsumePrayerAlarmLaunch && window.ssConsumePrayerAlarmLaunch()", null));
        }
    }
}`);
  if (!main.includes('ssConsumePrayerAlarmLaunch')) throw new Error('Could not add prayer alarm intent handoff to MainActivity');
  await writeFile(mainPath, main, 'utf8');
}

if (!main.includes('NativeMosqueMonitorPlugin.class')) {
  if (!main.includes('registerPlugin(NativeBackupPlugin.class);')) throw new Error('NativeBackupPlugin registration missing for mosque monitor');
  main = main.replace('registerPlugin(NativeBackupPlugin.class);', 'registerPlugin(NativeBackupPlugin.class);\n        registerPlugin(NativeMosqueMonitorPlugin.class);');
  await writeFile(mainPath, main, 'utf8');
}

if (!main.includes('NativeCompassPlugin.class')) {
  if (!main.includes('registerPlugin(NativeBackupPlugin.class);')) throw new Error('NativeBackupPlugin registration missing for compass integration');
  main = main.replace('registerPlugin(NativeBackupPlugin.class);', 'registerPlugin(NativeBackupPlugin.class);\n        registerPlugin(NativeCompassPlugin.class);');
  await writeFile(mainPath, main, 'utf8');
}

const printPlugin = `package com.ronykhan.smart.salary;

import android.content.Context;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NativePrint")
public class NativePrintPlugin extends Plugin {
    @PluginMethod
    public void print(PluginCall call) {
        final String name = call.getString("documentName", "Smart Salary");
        final String html = call.getString("html");
        if (html == null || html.trim().isEmpty()) {
            call.reject("Print document is empty");
            return;
        }
        getActivity().runOnUiThread(() -> {
            try {
                PrintManager manager = (PrintManager) getContext().getSystemService(Context.PRINT_SERVICE);
                if (manager == null) throw new IllegalStateException("Android Print Service is unavailable");
                WebView printView = new WebView(getContext());
                printView.getSettings().setJavaScriptEnabled(false);
                printView.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView view, String url) {
                        try {
                            PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(name);
                            String orientation = call.getString("orientation", "portrait");
                            PrintAttributes.MediaSize mediaSize = PrintAttributes.MediaSize.ISO_A4;
                            if ("landscape".equalsIgnoreCase(orientation)) mediaSize = mediaSize.asLandscape();
                            PrintAttributes attributes = new PrintAttributes.Builder()
                                .setMediaSize(mediaSize)
                                .setResolution(new PrintAttributes.Resolution("smart_salary_print", "Smart Salary", 300, 300))
                                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                .build();
                            manager.print(name, adapter, attributes);
                            JSObject result = new JSObject();
                            result.put("started", true);
                            call.resolve(result);
                        } catch (Exception error) {
                            view.destroy();
                            call.reject("Android print dialog failed: " + error.getMessage(), error);
                        }
                    }
                });
                printView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null);
            } catch (Exception error) {
                call.reject("Android Print Service could not start: " + error.getMessage(), error);
            }
        });
    }
}
`;
await writeFile(resolve(javaDir, 'NativePrintPlugin.java'), printPlugin, 'utf8');


if (!main.includes('NativePrintPlugin.class')) {
  main = main.replace('registerPlugin(NativeBackupPlugin.class);', 'registerPlugin(NativeBackupPlugin.class);\n        registerPlugin(NativePrintPlugin.class);');
  if (!main.includes('NativePrintPlugin.class')) throw new Error('Could not register NativePrintPlugin in MainActivity');
  await writeFile(mainPath, main, 'utf8');
}


const dndPlugin = `package com.ronykhan.smart.salary;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.content.SharedPreferences;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "NativeDnd")
public class NativeDndPlugin extends Plugin {
    private static final String PREFS = "smart_salary_mosque_dnd";
    private static final String PREVIOUS = "previous_filter";
    private static final String ACTIVE = "active";

    @PluginMethod
    public void setMosqueSilent(PluginCall call) {
        boolean enabled = call.getBoolean("enabled", false);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            call.reject("Android DND control requires Android 6 or later");
            return;
        }
        NotificationManager manager = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) { call.reject("Notification Manager unavailable"); return; }
        if (!manager.isNotificationPolicyAccessGranted()) {
            call.reject("DND_ACCESS_REQUIRED");
            return;
        }
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            if (enabled) {
                if (!prefs.getBoolean(ACTIVE, false)) {
                    prefs.edit().putInt(PREVIOUS, manager.getCurrentInterruptionFilter()).putBoolean(ACTIVE, true).apply();
                }
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
            } else if (prefs.getBoolean(ACTIVE, false)) {
                int previous = prefs.getInt(PREVIOUS, NotificationManager.INTERRUPTION_FILTER_ALL);
                manager.setInterruptionFilter(previous);
                prefs.edit().putBoolean(ACTIVE, false).remove(PREVIOUS).apply();
            }
            JSObject result = new JSObject();
            result.put("enabled", enabled);
            result.put("active", prefs.getBoolean(ACTIVE, false));
            call.resolve(result);
        } catch (Exception error) {
            call.reject("DND mode could not be changed: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void openDndSettings(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) {
            call.reject("DND permission settings could not be opened", error);
        }
    }
}
`;
await writeFile(resolve(javaDir, 'NativeDndPlugin.java'), dndPlugin, 'utf8');

if (!main.includes('NativeDndPlugin.class')) {
  main = main.replace('registerPlugin(NativePrintPlugin.class);', 'registerPlugin(NativePrintPlugin.class);\n        registerPlugin(NativeDndPlugin.class);');
  if (!main.includes('NativeDndPlugin.class')) throw new Error('Could not register NativeDndPlugin in MainActivity');
  await writeFile(mainPath, main, 'utf8');
}

const manifestPath = resolve('android/app/src/main/AndroidManifest.xml');
let manifest = await readFile(manifestPath, 'utf8');
const requiredPermissions = ['android.permission.VIBRATE', 'android.permission.USE_FULL_SCREEN_INTENT', 'android.permission.POST_NOTIFICATIONS', 'android.permission.ACCESS_COARSE_LOCATION', 'android.permission.ACCESS_FINE_LOCATION', 'android.permission.ACCESS_BACKGROUND_LOCATION', 'android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_LOCATION', 'android.permission.ACCESS_NOTIFICATION_POLICY', 'com.android.alarm.permission.SET_ALARM', 'android.permission.SCHEDULE_EXACT_ALARM', 'android.permission.RECEIVE_BOOT_COMPLETED'];
for (const permission of requiredPermissions) {
  if (permission === 'android.permission.REQUEST_INSTALL_PACKAGES') continue;
  if (!manifest.includes(permission)) {
    manifest = manifest.replace(/(<manifest[^>]*>)/, '$1\n    <uses-permission android:name="' + permission + '" />');
  }
}
// Preserve Android system automatic backup (user explicitly requires it).
if (/<application\b[^>]*\ballowBackup\s*=/.test(manifest)) {
  manifest = manifest.replace(/(<application\b[^>]*\ballowBackup\s*=\s*")[^"]*(")/, '$1true$2');
} else {
  manifest = manifest.replace(/<application\b/, '<application android:allowBackup="true"');
}
manifest = manifest.replace(/\s*<uses-permission\s+android:name=["']android\.permission\.REQUEST_INSTALL_PACKAGES["']\s*\/>/g, '');
if (!manifest.includes('MosqueMonitorService')) {
  manifest = manifest.replace(/<\/application>/, '    <service android:name=".MosqueMonitorService" android:enabled="true" android:exported="false" android:foregroundServiceType="location" />\n</application>');
}
if (!manifest.includes('PrayerAlarmActivity')) {
  manifest = manifest.replace(/<\/application>/, '    <activity android:name=".PrayerAlarmActivity" android:exported="false" android:showWhenLocked="true" android:turnScreenOn="true" android:excludeFromRecents="true" android:launchMode="singleTop" />\\n</application>');
}
if (!manifest.includes('PrayerAlarmReceiver')) {
  manifest = manifest.replace(/<\/application>/, '    <receiver android:name=".PrayerAlarmReceiver" android:enabled="true" android:exported="false" />\n    <receiver android:name=".PrayerAlarmBootReceiver" android:enabled="true" android:exported="false"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED" /><action android:name="android.intent.action.TIME_SET" /><action android:name="android.intent.action.TIMEZONE_CHANGED" /><action android:name="android.intent.action.MY_PACKAGE_REPLACED" /></intent-filter></receiver>\n</application>');
}
await writeFile(manifestPath, manifest, 'utf8');
const appGradlePath = resolve('android/app/build.gradle');
let appGradle = await readFile(appGradlePath, 'utf8');
if (!appGradle.includes('androidx.work:work-runtime')) {
  if (!/dependencies\s*\{/.test(appGradle)) throw new Error('Android app Gradle dependencies block is missing');
  appGradle = appGradle.replace(/dependencies\s*\{/, match => match + "\n    implementation 'androidx.work:work-runtime:2.9.1'");
  await writeFile(appGradlePath, appGradle, 'utf8');
}

// Prefer Google's public Maven Central mirror to avoid transient Maven Central HTTP 429s.
const mavenCentralMirror = "maven { url 'https://maven-central.storage-download.googleapis.com/maven2/' }";
for (const gradlePath of [resolve('android/settings.gradle'), resolve('android/build.gradle')]) {
  let gradleSource = await readFile(gradlePath, 'utf8');
  if (gradleSource.includes('mavenCentral()') && !gradleSource.includes('maven-central.storage-download.googleapis.com')) {
    gradleSource = gradleSource.replace(/mavenCentral\(\)/g, mavenCentralMirror + '\n            mavenCentral()');
    await writeFile(gradlePath, gradleSource, 'utf8');
  }
}

// Debug-only exported trampoline lets the Android 12 emulator smoke test launch the private alarm screen.
const debugJavaDir = resolve('android/app/src/debug/java/com/ronykhan/smart/salary');
await mkdir(debugJavaDir, { recursive: true });
await writeFile(resolve(debugJavaDir, 'PrayerAlarmSmokeTestActivity.java'), `package com.ronykhan.smart.salary;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class PrayerAlarmSmokeTestActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent alarm = new Intent(this, PrayerAlarmActivity.class);
        if (getIntent() != null && getIntent().getExtras() != null) {
            alarm.putExtras(getIntent().getExtras());
        }
        alarm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(alarm);
        finish();
    }
}
`, 'utf8');
const debugManifestDir = resolve('android/app/src/debug');
await mkdir(debugManifestDir, { recursive: true });
await writeFile(resolve(debugManifestDir, 'AndroidManifest.xml'), `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <application>
        <activity
            android:name=".PrayerAlarmSmokeTestActivity"
            android:enabled="true"
            android:exported="true"
            android:excludeFromRecents="true"
            android:theme="@android:style/Theme.Translucent.NoTitleBar" />
    </application>
</manifest>
`, 'utf8');

console.log('Native Downloads bridge, notification settings launcher, and Android 13+ notification permission configured.');
