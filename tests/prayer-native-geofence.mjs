import { readFile } from 'node:fs/promises';

const read = path => readFile(new URL('../' + path, import.meta.url), 'utf8');
const [setup, plugin, receiver, boot] = await Promise.all([
  read('android-wrapper/setup-native-plugins.mjs'),
  read('android-wrapper/native-plugins/MosqueGeofencePlugin.java'),
  read('android-wrapper/native-plugins/MosqueGeofenceReceiver.java'),
  read('android-wrapper/native-plugins/MosqueGeofenceBootReceiver.java')
]);
const checks = [
  ['native plugin registered in MainActivity', setup.includes('registerPlugin(MosqueGeofencePlugin.class)')],
  ['fine and coarse location permissions declared', setup.includes('android.permission.ACCESS_FINE_LOCATION') && setup.includes('android.permission.ACCESS_COARSE_LOCATION')],
  ['background location permission declared', setup.includes('android.permission.ACCESS_BACKGROUND_LOCATION')],
  ['boot completed permission and receiver declared', setup.includes('android.permission.RECEIVE_BOOT_COMPLETED') && setup.includes('MosqueGeofenceBootReceiver')],
  ['Google Play Services geofencing dependency pinned', setup.includes("play-services-location:21.3.0")],
  ['runtime fine location permission enforced', plugin.includes('granted(Manifest.permission.ACCESS_FINE_LOCATION)')],
  ['runtime background permission enforced on Android 10+', plugin.includes('granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)')],
  ['App Settings deep link available', plugin.includes('Settings.ACTION_APPLICATION_DETAILS_SETTINGS')],
  ['mosque geofence radius bounded to 50–1000 metres', plugin.includes('radius < 50 || radius > 1000')],
  ['ENTER and EXIT transitions registered', plugin.includes('Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT')],
  ['geofences persist until explicitly removed', plugin.includes('Geofence.NEVER_EXPIRE')],
  ['initial ENTER transition captured', plugin.includes('GeofencingRequest.INITIAL_TRIGGER_ENTER')],
  ['tracking state and mosque definitions persisted', plugin.includes('.putString("mosques"') && plugin.includes('.putBoolean("tracking", true)')],
  ['entry and exit events persisted with account and timestamp', receiver.includes('"accountId"') && receiver.includes('"timestamp"') && receiver.includes('"transition"')],
  ['event history bounded to 2000 records', receiver.includes('while (events.length() > 2000)')],
  ['boot receiver restores geofences after permission checks', boot.includes('Intent.ACTION_BOOT_COMPLETED') && boot.includes('client.addGeofences(request, pendingIntent)')]
];
for (const [label, ok] of checks) console.log((ok ? 'PASS: ' : 'FAIL: ') + label);
const failed = checks.filter(([, ok]) => !ok);
if (failed.length) {
  console.error('Native geofence static validation failed: ' + failed.map(([label]) => label).join('; '));
  process.exitCode = 1;
} else {
  console.log('PASS: all ' + checks.length + ' native geofence integration checks.');
}
