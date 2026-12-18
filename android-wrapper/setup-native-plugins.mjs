import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const appId = 'com.ronykhan.smart.salary';
const javaDir = resolve('android/app/src/main/java', ...appId.split('.'));
await mkdir(javaDir, { recursive: true });

const plugin = `package com.ronykhan.smart.salary;

import android.content.ContentValues;
import android.content.Intent;
import android.content.Context;
import android.content.ClipData;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.AlarmClock;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import android.app.Activity;
import android.app.AlarmManager;
import android.content.SharedPreferences;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;

@CapacitorPlugin(name = "NativeBackup")
public class NativeBackupPlugin extends Plugin {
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
    public void configurePrayerAlarms(PluginCall call) {
        JSObject config = call.getObject("config");
        if (config == null) { call.reject("Prayer alarm configuration is missing"); return; }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager alarmManager = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
            if (alarmManager == null || !alarmManager.canScheduleExactAlarms()) {
                call.reject("EXACT_ALARM_PERMISSION_REQUIRED");
                return;
            }
        }
        getContext().getSharedPreferences("smart_salary_prayer_alarms", Context.MODE_PRIVATE)
            .edit().putString("config", config.toString()).apply();
        PrayerAlarmScheduler.refresh(getContext(), (ok, message) -> {
            JSObject result = new JSObject();
            result.put("saved", true);
            result.put("scheduled", ok);
            result.put("message", message);
            call.resolve(result);
        });
    }

    @PluginMethod
    public void requestPrayerAlarmPermission(PluginCall call) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager alarmManager = (AlarmManager) getContext().getSystemService(Context.ALARM_SERVICE);
                if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getContext().getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    getContext().startActivity(intent);
                }
            }
            call.resolve();
        } catch (Exception error) {
            call.reject("Android exact-alarm permission settings could not be opened", error);
        }
    }

    @PluginMethod
    public void cancelPrayerAlarms(PluginCall call) {
        getContext().getSharedPreferences("smart_salary_prayer_alarms", Context.MODE_PRIVATE)
            .edit().remove("config").apply();
        PrayerAlarmScheduler.cancelAll(getContext());
        call.resolve();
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

const prayerAlarmScheduler = String.raw`package com.ronykhan.smart.salary;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PrayerAlarmScheduler {
    interface Callback { void done(boolean ok, String message); }
    private static final String PREFS = "smart_salary_prayer_alarms";
    private static final String[] IDS = {"fajr","dhuhr","asr","maghrib","isha"};
    private static final String[] KEYS = {"Fajr","Dhuhr","Asr","Maghrib","Isha"};
    private static final String[] BN = {"ফজর","যোহর","আসর","মাগরিব","ইশা"};
    private PrayerAlarmScheduler() {}

    static void refresh(Context context, Callback callback) {
        new Thread(() -> {
            try {
                JSONObject config = readConfig(context);
                if (config == null || !config.optBoolean("enabled", false)) {
                    cancelAll(context);
                    if (callback != null) callback.done(true, "অ্যালার্ম বন্ধ");
                    return;
                }
                requireExactPermission(context);
                Calendar today = Calendar.getInstance();
                Calendar tomorrow = (Calendar) today.clone();
                tomorrow.add(Calendar.DAY_OF_YEAR, 1);
                scheduleDate(context, config, today);
                scheduleDate(context, config, tomorrow);
                if (callback != null) callback.done(true, "আজ ও আগামী দিনের নামাজের অ্যালার্ম নির্ধারিত");
            } catch (Exception e) {
                if (callback != null) callback.done(false, e.getMessage() == null ? "নামাজের সময় পাওয়া যায়নি" : e.getMessage());
            }
        }, "prayer-alarm-refresh").start();
    }

    static void refreshTomorrow(Context context) {
        new Thread(() -> {
            try {
                JSONObject config = readConfig(context);
                if (config == null || !config.optBoolean("enabled", false)) return;
                requireExactPermission(context);
                Calendar tomorrow = Calendar.getInstance();
                tomorrow.add(Calendar.DAY_OF_YEAR, 1);
                scheduleDate(context, config, tomorrow);
            } catch (Exception ignored) {}
        }, "prayer-alarm-next-day").start();
    }

    static void cancelAll(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Calendar day = Calendar.getInstance();
        day.add(Calendar.DAY_OF_YEAR, -1);
        for (int d = 0; d < 35; d++) {
            String date = dateKey(day);
            for (int i = 0; i < 10; i++) {
                int request = requestCode(date, i);
                Intent intent = new Intent(context, PrayerAlarmReceiver.class);
                intent.setAction("com.ronykhan.smart.salary.PRAYER_ALARM." + request);
                PendingIntent pi = PendingIntent.getBroadcast(context, request, intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (pi != null) { manager.cancel(pi); pi.cancel(); }
            }
            day.add(Calendar.DAY_OF_YEAR, 1);
        }
    }

    private static JSONObject readConfig(Context context) {
        try {
            String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("config", null);
            return raw == null ? null : new JSONObject(raw);
        } catch (Exception e) { return null; }
    }

    private static void requireExactPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (manager == null || !manager.canScheduleExactAlarms())
                throw new IllegalStateException("Android-এর Alarms & reminders অনুমতি চালু করুন");
        }
    }

    private static void scheduleDate(Context context, JSONObject config, Calendar date) throws Exception {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) throw new IllegalStateException("Android AlarmManager পাওয়া যায়নি");
        JSONObject prayers = config.optJSONObject("prayers");
        if (prayers == null) return;
        String dateKey = dateKey(date);
        JSONObject timings = fetchTimings(context, config, date);
        cancelDate(context, manager, dateKey);
        JSONObject offsets = config.optJSONObject("offsets");
        for (int i = 0; i < IDS.length; i++) {
            JSONObject setting = prayers.optJSONObject(IDS[i]);
            if (setting == null) continue;
            if (setting.optBoolean("waqtEnabled", false)) {
                int offset = offsets == null ? 0 : offsets.optInt(KEYS[i], 0);
                int advance = setting.optInt("advance", 0);
                scheduleOne(context, manager, date, dateKey, i * 2, IDS[i], BN[i] + " ওয়াক্ত", timings.optString(KEYS[i]), offset - advance);
            }
            if (setting.optBoolean("jamaatEnabled", false)) {
                String jamaat = setting.optString("jamaatTime", "");
                scheduleOne(context, manager, date, dateKey, i * 2 + 1, IDS[i], BN[i] + " জামাত", jamaat, 0);
            }
        }
    }

    private static void scheduleOne(Context context, AlarmManager manager, Calendar day, String dateKey,
                                    int slot, String prayer, String label, String raw, int offsetMinutes) throws Exception {
        Matcher match = Pattern.compile("(\\d{1,2}):(\\d{2})").matcher(raw == null ? "" : raw);
        if (!match.find()) return;
        Calendar at = (Calendar) day.clone();
        at.set(Calendar.HOUR_OF_DAY, Integer.parseInt(match.group(1)));
        at.set(Calendar.MINUTE, Integer.parseInt(match.group(2)));
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        at.add(Calendar.MINUTE, offsetMinutes);
        if (at.getTimeInMillis() <= System.currentTimeMillis()) return;
        int request = requestCode(dateKey, slot);
        Intent intent = new Intent(context, PrayerAlarmReceiver.class);
        intent.setAction("com.ronykhan.smart.salary.PRAYER_ALARM." + request);
        intent.putExtra("prayer", prayer);
        intent.putExtra("label", label);
        intent.putExtra("date", dateKey);
        PendingIntent pi = PendingIntent.getBroadcast(context, request, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), pi);
        else manager.setExact(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), pi);
    }

    private static void cancelDate(Context context, AlarmManager manager, String date) {
        for (int slot = 0; slot < 10; slot++) {
            int request = requestCode(date, slot);
            Intent intent = new Intent(context, PrayerAlarmReceiver.class);
            intent.setAction("com.ronykhan.smart.salary.PRAYER_ALARM." + request);
            PendingIntent pi = PendingIntent.getBroadcast(context, request, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) { manager.cancel(pi); pi.cancel(); }
        }
    }

    private static JSONObject fetchTimings(Context context, JSONObject config, Calendar date) throws Exception {
        double lat = config.getDouble("latitude"), lon = config.getDouble("longitude");
        int method = config.optInt("method", 1), school = config.optInt("school", 1);
        String timezone = config.optString("timezone", TimeZone.getDefault().getID());
        String dateKey = dateKey(date);
        String cacheKey = "timings_" + dateKey + "_" + Math.round(lat * 100000) + "_" + Math.round(lon * 100000) + "_" + method + "_" + school + "_" + timezone.hashCode();
        try {
            String pathDate = new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(date.getTime());
            String url = "https://api.aladhan.com/v1/timings/" + pathDate + "?latitude=" + lat + "&longitude=" + lon
                + "&method=" + method + "&school=" + school + "&timezonestring=" + URLEncoder.encode(timezone, "UTF-8");
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(12000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            try {
                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
                if (stream == null) throw new IllegalStateException("নামাজের সময় API সাড়া দেয়নি");
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
                if (status < 200 || status >= 300) throw new IllegalStateException("নামাজের সময় API HTTP " + status);
                JSONObject root = new JSONObject(body.toString());
                JSONObject data = root.optJSONObject("data");
                JSONObject timings = data == null ? null : data.optJSONObject("timings");
                if (timings == null) throw new IllegalStateException("নামাজের সময়ের তথ্য পাওয়া যায়নি");
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(cacheKey, timings.toString()).apply();
                return timings;
            } finally { connection.disconnect(); }
        } catch (Exception networkError) {
            String cached = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(cacheKey, null);
            if (cached != null) return new JSONObject(cached);
            throw networkError;
        }
    }
        double lat = config.getDouble("latitude"), lon = config.getDouble("longitude");
        int method = config.optInt("method", 1), school = config.optInt("school", 1);
        String timezone = config.optString("timezone", TimeZone.getDefault().getID());
        String pathDate = new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(date.getTime());
        String url = "https://api.aladhan.com/v1/timings/" + pathDate + "?latitude=" + lat + "&longitude=" + lon
            + "&method=" + method + "&school=" + school + "&timezonestring=" + URLEncoder.encode(timezone, "UTF-8");
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(12000);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("Accept", "application/json");
        try {
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IllegalStateException("নামাজের সময় API সাড়া দেয়নি");
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            if (status < 200 || status >= 300) throw new IllegalStateException("নামাজের সময় API HTTP " + status);
            JSONObject root = new JSONObject(body.toString());
            JSONObject data = root.optJSONObject("data");
            JSONObject timings = data == null ? null : data.optJSONObject("timings");
            if (timings == null) throw new IllegalStateException("নামাজের সময়ের তথ্য পাওয়া যায়নি");
            return timings;
        } finally { connection.disconnect(); }
    }

    private static String dateKey(Calendar date) { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(date.getTime()); }
    private static int requestCode(String date, int slot) {
        try { return Integer.parseInt(date) * 10 + slot; }
        catch (Exception e) { return Math.abs((date + slot).hashCode()); }
    }
}
`;
const prayerAlarmReceiver = String.raw`package com.ronykhan.smart.salary;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

public class PrayerAlarmReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "smart_salary_prayer_alarm";
    @Override public void onReceive(Context context, Intent intent) {
        String label = intent == null ? "নামাজের সময়" : intent.getStringExtra("label");
        if (label == null) label = "নামাজের সময়";
        showAlarmNotification(context, label);
        PrayerAlarmScheduler.refreshTomorrow(context);
    }

    private void showAlarmNotification(Context context, String label) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            NotificationChannel channel = new NotificationChannel(CHANNEL, "নামাজের অ্যালার্ম", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("নামাজের ওয়াক্ত ও জামাতের সময়");
            channel.enableVibration(true);
            channel.setSound(sound, android.media.AudioAttributes.DEFAULT);
            manager.createNotificationChannel(channel);
        }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Smart Salary · নামাজের অ্যালার্ম")
            .setContentText(label + " শুরু হয়েছে")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVibrate(new long[]{0, 700, 350, 700});
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O)
            builder.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        manager.notify((int)(System.currentTimeMillis() & 0x7fffffff), builder.build());
    }
}
`;
const prayerAlarmBootReceiver = String.raw`package com.ronykhan.smart.salary;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class PrayerAlarmBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
            Intent.ACTION_TIME_CHANGED.equals(action) ||
            Intent.ACTION_TIMEZONE_CHANGED.equals(action) ||
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(action)) {
            PrayerAlarmScheduler.refresh(context, null);
        }
    }
}
`;
await writeFile(resolve(javaDir, 'PrayerAlarmScheduler.java'), prayerAlarmScheduler, 'utf8');
await writeFile(resolve(javaDir, 'PrayerAlarmReceiver.java'), prayerAlarmReceiver, 'utf8');
await writeFile(resolve(javaDir, 'PrayerAlarmBootReceiver.java'), prayerAlarmBootReceiver, 'utf8');

const mainPath = resolve(javaDir, 'MainActivity.java');
let main = await readFile(mainPath, 'utf8');
if (!main.includes('NativeBackupPlugin.class')) {
  main = main.replace('import com.getcapacitor.BridgeActivity;', `import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.view.View;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;`);
  main = main.replace(/public class MainActivity extends BridgeActivity\s*\{\s*\}/, `public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(NativeBackupPlugin.class);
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
}`);
  if (!main.includes('NativeBackupPlugin.class')) throw new Error('Could not register NativeBackupPlugin in MainActivity');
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
const requiredPermissions = ['android.permission.POST_NOTIFICATIONS', 'android.permission.ACCESS_COARSE_LOCATION', 'android.permission.ACCESS_FINE_LOCATION', 'android.permission.ACCESS_NOTIFICATION_POLICY', 'com.android.alarm.permission.SET_ALARM', 'android.permission.SCHEDULE_EXACT_ALARM', 'android.permission.RECEIVE_BOOT_COMPLETED'];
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
const prayerReceivers = \`
        <receiver android:name=".PrayerAlarmReceiver" android:enabled="true" android:exported="false" />
        <receiver android:name=".PrayerAlarmBootReceiver" android:enabled="true" android:exported="false">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.TIME_SET" />
                <action android:name="android.intent.action.TIMEZONE_CHANGED" />
                <action android:name="android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" />
            </intent-filter>
        </receiver>\`;
if (!manifest.includes('PrayerAlarmBootReceiver')) {
  manifest = manifest.replace('</application>', prayerReceivers + '\\n    </application>');
}
await writeFile(manifestPath, manifest, 'utf8');
console.log('Native Downloads bridge, notification settings launcher, and Android 13+ notification permission configured.');
