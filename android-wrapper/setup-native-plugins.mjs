import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const appId = 'com.ronykhan.smart.salary';
const javaDir = resolve('android/app/src/main/java', ...appId.split('.'));
await mkdir(javaDir, { recursive: true });

const plugin = `package com.ronykhan.smart.salary;

import android.content.ContentValues;
import android.content.Intent;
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
const requiredPermissions = ['android.permission.POST_NOTIFICATIONS', 'android.permission.ACCESS_COARSE_LOCATION', 'android.permission.ACCESS_FINE_LOCATION', 'android.permission.ACCESS_NOTIFICATION_POLICY', 'com.android.alarm.permission.SET_ALARM'];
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
await writeFile(manifestPath, manifest, 'utf8');
console.log('Native Downloads bridge, notification settings launcher, and Android 13+ notification permission configured.');
