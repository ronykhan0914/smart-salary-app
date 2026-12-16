package com.ronykhan.smart.salary;

import android.Manifest;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class MosqueGeofenceBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences prefs = context.getSharedPreferences("ss_mosque_geofence", 0);
        if (!prefs.getBoolean("tracking", false)) return;
        try {
            JSONArray saved = new JSONArray(prefs.getString("mosques", "[]"));
            List<Geofence> geofences = new ArrayList<>();
            for (int i = 0; i < saved.length(); i++) {
                JSONObject row = saved.getJSONObject(i);
                geofences.add(new Geofence.Builder()
                    .setRequestId(row.getString("id"))
                    .setCircularRegion(row.getDouble("latitude"), row.getDouble("longitude"), (float)row.getDouble("radiusMeters"))
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setNotificationResponsiveness(5000)
                    .build());
            }
            if (geofences.isEmpty()) return;
            GeofencingRequest request = new GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofences(geofences)
                .build();
            Intent receiverIntent = new Intent(context, MosqueGeofenceReceiver.class);
            receiverIntent.setAction(context.getPackageName() + ".MOSQUE_GEOFENCE_EVENT");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pendingIntent = PendingIntent.getBroadcast(context, 8419, receiverIntent, flags);
            GeofencingClient client = LocationServices.getGeofencingClient(context);
            client.addGeofences(request, pendingIntent);
        } catch (Exception ignored) { }
    }
}
