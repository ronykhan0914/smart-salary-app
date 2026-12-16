package com.ronykhan.smart.salary;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

@CapacitorPlugin(name = "MosqueGeofence")
public class MosqueGeofencePlugin extends Plugin {
    private static final String PREFS = "ss_mosque_geofence";
    private static final int REQUEST_CODE = 8419;

    private PendingIntent geofencePendingIntent() {
        Intent intent = new Intent(getContext(), MosqueGeofenceReceiver.class);
        intent.setAction(getContext().getPackageName() + ".MOSQUE_GEOFENCE_EVENT");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
        return PendingIntent.getBroadcast(getContext(), REQUEST_CODE, intent, flags);
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(getContext(), permission) == PackageManager.PERMISSION_GRANTED;
    }

    @PluginMethod
    public void getPermissionStatus(PluginCall call) {
        JSObject result = new JSObject();
        result.put("fine", granted(Manifest.permission.ACCESS_FINE_LOCATION));
        result.put("coarse", granted(Manifest.permission.ACCESS_COARSE_LOCATION));
        result.put("background", Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION));
        call.resolve(result);
    }

    @PluginMethod
    public void openAppSettings(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getContext().getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception error) {
            call.reject("অ্যাপের Location permission settings খোলা যায়নি", error);
        }
    }

    @PluginMethod
    public void startTracking(PluginCall call) {
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            call.reject("মসজিদ জিওফেন্সের জন্য Location permission প্রয়োজন।");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
            call.reject("Background location permission প্রয়োজন। App Settings-এ গিয়ে Allow all the time নির্বাচন করুন।");
            return;
        }
        String accountId = call.getString("accountId", "guest");
        JSArray input = call.getArray("mosques");
        if (input == null || input.length() == 0) {
            call.reject("আগে অন্তত একটি মসজিদের GPS অবস্থান যোগ করুন।");
            return;
        }
        try {
            List<Geofence> geofences = new ArrayList<>();
            JSONArray savedMosques = new JSONArray();
            for (int i = 0; i < input.length(); i++) {
                JSONObject mosque = input.getJSONObject(i);
                String id = mosque.getString("id");
                String name = mosque.has("name") ? mosque.getString("name") : "মসজিদ";
                double lat = mosque.getDouble("latitude");
                double lon = mosque.getDouble("longitude");
                float radius = mosque.has("radiusMeters") ? (float) mosque.getDouble("radiusMeters") : 100f;
                if (id == null || id.trim().isEmpty() || !Double.isFinite(lat) || !Double.isFinite(lon) ||
                    lat < -90 || lat > 90 || lon < -180 || lon > 180 || radius < 50 || radius > 1000) {
                    throw new IllegalArgumentException("মসজিদের নাম, স্থানাঙ্ক বা ৫০–১০০০ মিটারের ব্যাসার্ধ সঠিক নয়।");
                }
                Geofence geofence = new Geofence.Builder()
                    .setRequestId(id)
                    .setCircularRegion(lat, lon, radius)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setNotificationResponsiveness(5000)
                    .build();
                geofences.add(geofence);
                JSONObject row = new JSONObject();
                row.put("id", id);
                row.put("name", name);
                row.put("latitude", lat);
                row.put("longitude", lon);
                row.put("radiusMeters", radius);
                savedMosques.put(row);
            }
            GeofencingRequest request = new GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofences(geofences)
                .build();
            GeofencingClient client = LocationServices.getGeofencingClient(getContext());
            client.addGeofences(request, geofencePendingIntent())
                .addOnSuccessListener(unused -> {
                    getContext().getSharedPreferences(PREFS, 0).edit()
                        .putString("mosques", savedMosques.toString())
                        .putString("accountId", accountId)
                        .putBoolean("tracking", true)
                        .apply();
                    JSObject result = new JSObject();
                    result.put("active", true);
                    result.put("count", geofences.size());
                    call.resolve(result);
                })
                .addOnFailureListener(error -> call.reject("Android Geofencing চালু হয়নি: " + error.getMessage(), error));
        } catch (Exception error) {
            call.reject("মসজিদ জিওফেন্স সেটআপ ব্যর্থ: " + error.getMessage(), error);
        }
    }

    @PluginMethod
    public void stopTracking(PluginCall call) {
        LocationServices.getGeofencingClient(getContext()).removeGeofences(geofencePendingIntent())
            .addOnSuccessListener(unused -> {
                getContext().getSharedPreferences(PREFS, 0).edit().putBoolean("tracking", false).apply();
                JSObject result = new JSObject();
                result.put("active", false);
                call.resolve(result);
            })
            .addOnFailureListener(error -> call.reject("মসজিদ জিওফেন্স বন্ধ করা যায়নি: " + error.getMessage(), error));
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS, 0);
        JSObject result = new JSObject();
        result.put("active", prefs.getBoolean("tracking", false));
        result.put("accountId", prefs.getString("accountId", "guest"));
        result.put("mosques", prefs.getString("mosques", "[]"));
        call.resolve(result);
    }

    @PluginMethod
    public void getEvents(PluginCall call) {
        try {
            SharedPreferences prefs = getContext().getSharedPreferences(PREFS, 0);
            JSONArray source = new JSONArray(prefs.getString("events", "[]"));
            JSArray events = new JSArray();
            for (int i = 0; i < source.length(); i++) events.put(source.getJSONObject(i));
            JSObject result = new JSObject();
            result.put("events", events);
            call.resolve(result);
        } catch (Exception error) {
            call.reject("মসজিদ প্রবেশ/বের হওয়ার রেকর্ড পড়া যায়নি", error);
        }
    }

    @PluginMethod
    public void clearEvents(PluginCall call) {
        getContext().getSharedPreferences(PREFS, 0).edit().putString("events", "[]").apply();
        call.resolve();
    }
}
