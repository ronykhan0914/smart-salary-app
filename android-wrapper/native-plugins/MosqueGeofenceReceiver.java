package com.ronykhan.smart.salary;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingEvent;
import org.json.JSONArray;
import org.json.JSONObject;

public class MosqueGeofenceReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        GeofencingEvent event = GeofencingEvent.fromIntent(intent);
        if (event == null || event.hasError()) return;
        int transition = event.getGeofenceTransition();
        if (transition != Geofence.GEOFENCE_TRANSITION_ENTER && transition != Geofence.GEOFENCE_TRANSITION_EXIT) return;
        SharedPreferences prefs = context.getSharedPreferences("ss_mosque_geofence", 0);
        JSONArray events;
        try { events = new JSONArray(prefs.getString("events", "[]")); }
        catch (Exception error) { events = new JSONArray(); }
        long now = System.currentTimeMillis();
        for (Geofence geofence : event.getTriggeringGeofences()) {
            try {
                JSONObject row = new JSONObject();
                row.put("mosqueId", geofence.getRequestId());
                row.put("accountId", prefs.getString("accountId", "guest"));
                row.put("transition", transition == Geofence.GEOFENCE_TRANSITION_ENTER ? "ENTER" : "EXIT");
                row.put("timestamp", now);
                events.put(row);
            } catch (Exception ignored) { }
        }
        while (events.length() > 2000) events.remove(0);
        prefs.edit().putString("events", events.toString()).apply();
    }
}
