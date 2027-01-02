package com.ronykhan.taqwa.feature

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ronykhan.taqwa.MainActivity
import com.ronykhan.taqwa.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * নামাজের অ্যালার্ম — মূল main 01d615e-এর PrayerAlarmScheduler /
 * PrayerAlarmReceiver (android-wrapper/setup-native-plugins.mjs) হুবহু:
 * exact অনুমতি থাকলে setAlarmClock, না থাকলে inexact fallback;
 * channel taqwa_prayer_alarm_channel_v1 (কাস্টম রিংটোনে hash
 * suffix), IMPORTANCE_HIGH, vibration {0,650,350,650,900}, lockscreen
 * public, sound = ডিফল্ট alarm / নির্বাচিত রিংটোন (USAGE_ALARM);
 * notification CATEGORY_ALARM, PRIORITY_MAX, full-screen intent।
 * যোহর নির্দিষ্ট ১২:৪৫, শুক্রবার জুম্মা ১২:৩০ (PrayerAlarmRules)।
 * আজ থেকে ৭ দিনের অ্যালার্ম নির্ধারিত থাকে; প্রতিটি অ্যালার্ম ও boot-এ
 * আবার নির্ধারণ হয়।
 */
object PrayerAlarmScheduler {

    fun scheduleAll(context: Context) {
        val store = TaqwaStore(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val today = TaqwaCalendar.today()
        for (dayOffset in 0..6) {
            val date = today.plusDays(dayOffset.toLong())
            val timings = store.timings(date)
            for ((id, _) in PrayerTimes.PRAYERS) {
                val waqtMins = PrayerAlarmRules.waqtMinutes(
                    id, date, timings.byId(id), store.alarmManual(id),
                    store.alarmManualTime(id), store.alarmDelay(id))
                schedule(context, am, date, waqtMins, id, "waqt",
                    store.alarmEnabled(id), dayOffset)
                val jamaatMins = PrayerAlarmRules.manualMinutes(store.jamaatTime(id))
                    ?: -1
                schedule(context, am, date, jamaatMins, id, "jamaat",
                    store.jamaatEnabled(id) && jamaatMins >= 0, dayOffset)
            }
        }
    }

    private fun schedule(context: Context, am: AlarmManager, date: LocalDate,
                         mins: Int, id: String, kind: String,
                         enabled: Boolean, dayOffset: Int) {
        val alarmId = "${date}_${id}_$kind"
        val requestCode = alarmId.hashCode() and 0x7fffffff
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
            .setAction("com.ronykhan.taqwa.PRAYER_ALARM.$alarmId")
            .putExtra("alarm_id", alarmId)
            .putExtra("prayerId", id).putExtra("kind", kind)
            .putExtra("date", date.toString())
            .putExtra("title", PrayerAlarmRules.title(id, kind, date))
            .putExtra("body", PrayerAlarmRules.body(id, kind, date))
        val pi = PendingIntent.getBroadcast(context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!enabled || mins < 0) { am.cancel(pi); return }
        val at = LocalDateTime.of(date, LocalTime.of((mins / 60) % 24, mins % 60))
        val trigger = at.atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
        if (trigger <= System.currentTimeMillis()) return
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) {
                // মূল অ্যাপ হুবহু: setAlarmClock (ঘড়ির অ্যালার্ম হিসেবে দেখায়)
                val show = PendingIntent.getActivity(context,
                    (requestCode + 1) and 0x7fffffff,
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE)
                am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, show), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    fun showNotification(context: Context, prayerId: String, kind: String,
                         date: LocalDate) {
        val store = TaqwaStore(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        val ringtoneUri = store.alarmRingtoneUri
        val channelId = PrayerAlarmRules.channelId(ringtoneUri)
        if (Build.VERSION.SDK_INT >= 26 &&
            nm.getNotificationChannel(channelId) == null) {
            // মূল channel defaults হুবহু; v3 id থাকায় পুরোনো channel-এর
            // বদলে যাওয়া defaults এখানে প্রযোজ্য হয় না
            val ch = NotificationChannel(channelId, "নামাজের অ্যালার্ম",
                NotificationManager.IMPORTANCE_HIGH)
            ch.description = "নামাজের ওয়াক্ত ও জামাতের সময়ের অ্যালার্ম"
            ch.enableVibration(true)
            ch.vibrationPattern = longArrayOf(0, 650, 350, 650, 900)
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            val sound = if (ringtoneUri.isEmpty())
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            else Uri.parse(ringtoneUri)
            ch.setSound(sound, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM).build())
            nm.createNotificationChannel(ch)
        }
        val title = PrayerAlarmRules.title(prayerId, kind, date)
        val body = PrayerAlarmRules.body(prayerId, kind, date)
        val launch = Intent(context, MainActivity::class.java)
            .setAction("com.ronykhan.taqwa.OPEN_PRAYER_TIMETABLE")
            .putExtra("openPrayerTimetable", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val content = PendingIntent.getActivity(context,
            (prayerId + kind).hashCode() and 0x7fffffff, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val fullScreen = PendingIntent.getActivity(context,
            ((prayerId + kind).hashCode() + 1) and 0x7fffffff, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // পূর্ণাঙ্গ ছবিসহ অ্যালার্ম — মূল অ্যাপের BigPictureStyle বহাল
        val alarmPicture = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.mosque_bg)
        } catch (e: Exception) { null }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(
                if (alarmPicture != null)
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(alarmPicture)
                        .bigLargeIcon(null as android.graphics.Bitmap?)
                        .setBigContentTitle(title)
                        .setSummaryText(body)
                else NotificationCompat.BigTextStyle().bigText(body)
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .apply { if (alarmPicture != null) setLargeIcon(alarmPicture) }
            .setDefaults(NotificationCompat.DEFAULT_SOUND or
                NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(content)
            // USE_FULL_SCREEN_INTENT manifest-এ না থাকলে Android 14+-এ
            // full-screen দেখাবে না, সাধারণ heads-up notification থাকবে
            .setFullScreenIntent(fullScreen, true)
        try {
            NotificationManagerCompat.from(context).notify(
                ("${date}_${prayerId}_$kind").hashCode() and 0x7fffffff,
                builder.build())
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS অনুমতি নেই — অ্যালার্ম নির্ধারণ অক্ষত থাকে
        }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("prayerId") ?: "isha"
        val kind = intent.getStringExtra("kind") ?: "waqt"
        val date = try {
            LocalDate.parse(intent.getStringExtra("date"))
        } catch (e: Exception) { TaqwaCalendar.today() }
        PrayerAlarmScheduler.showNotification(context, id, kind, date)
        PrayerAlarmScheduler.scheduleAll(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            PrayerAlarmScheduler.scheduleAll(context)
            // মসজিদ পর্যবেক্ষণ চালু থাকলে foreground service ফেরত আনা
            // (manifest-এ service ঘোষণা থাকলেই; না থাকলে নীরবে বাদ)
            if (TaqwaStore(context).mosqueMonitoring)
                MosqueMonitor.start(context)
        }
    }
}

/**
 * মসজিদ foreground service — জিওফেন্সে প্রবেশ/বাহির রেকর্ড, ভেতরে থাকলে
 * DND (আগের filter মনে রেখে বাহিরে ফেরত), স্থায়ী notification 9137,
 * channel taqwa_mosque_monitor (IMPORTANCE_LOW)।
 *
 * অবস্থান একমাত্র shared engine (PreciseLocation.startContinuous:
 * Fused প্রাথমিক, Play services না থাকলে LocationManager), ৩০
 * সেকেন্ড/১০ মিটার। দ্বৈত polling নেই — স্ক্রিন আলাদা করে GPS টানে না।
 * প্রতিটি পাঠে accuracy gate + hysteresis
 * (PreciseLocationScoring.mosqueInside): mock/অজানা/>±৫০মি পাঠে
 * সিদ্ধান্ত বদলায় না, সীমানার কাছে কাঁপুনিতে দ্বৈত রেকর্ড হয় না।
 */
class MosqueMonitorService : Service() {
    private var watch: PreciseLocation.LocationWatch? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm != null &&
            nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(
                CHANNEL, "মসজিদ মোড GPS", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, CHANNEL) else Notification.Builder(this)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("তাকওয়া · মসজিদ মোড")
            .setContentText("মসজিদের অবস্থান ও Silent mode পর্যবেক্ষণ চলছে")
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(9137, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(9137, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int,
                                startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (checkSelfPermission(android.Manifest.permission
                .ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stopSelf(); return START_NOT_STICKY
        }
        // আগের watch বন্ধ করে একটাই polling (দ্বৈত নয়)।
        watch?.close()
        watch = PreciseLocation.startContinuous(
            this, intervalMs = 30_000L, minDistanceMeters = 10f
        ) { fix -> onFix(fix) }
        if (watch == null) { stopSelf(); return START_NOT_STICKY }
        // আগের প্রবেশ অবস্থা থাকলে Silent ফেরত
        if (TaqwaStore(this).mosques().any { it.enteredAt != null })
            setSilent(true)
        return START_STICKY
    }

    private fun onFix(fix: PreciseFix) {
        val store = TaqwaStore(this)
        val now = System.currentTimeMillis()
        // রেকর্ডের সময় fix-এর নিজের সময় (ভবিষ্যতের হলে এখনকার ঘড়ি)।
        val fixTime = if (fix.timeMs in 1..now) fix.timeMs else now
        var changed = false
        var anyDecision = false
        val updated = store.mosques().map { m ->
            val distance = PreciseLocationScoring.distanceMeters(
                fix.latitude, fix.longitude, m.lat, m.lon)
            val inside = PreciseLocationScoring.mosqueInside(
                distanceMeters = distance,
                radiusMeters = m.radius,
                accuracyMeters = fix.accuracyMeters,
                isMock = fix.isMock,
                wasInside = m.enteredAt != null
            ) ?: return@map m // gate-এ আটকানো পাঠ: অবস্থা অপরিবর্তিত
            anyDecision = true
            when {
                inside && m.enteredAt == null -> {
                    changed = true
                    m.copy(enteredAt = fixTime,
                        enterDate = TaqwaCalendar.today().toString())
                }
                !inside && m.enteredAt != null -> {
                    changed = true
                    m.copy(
                        enteredAt = null, enterDate = null,
                        sessions = m.sessions + TaqwaStore.MosqueSession(
                            m.enterDate ?: TaqwaCalendar.today().toString(),
                            m.enteredAt, fixTime,
                            maxOf(0L, fixTime - m.enteredAt)))
                }
                else -> m
            }
        }
        if (!anyDecision) return
        if (changed) store.saveMosques(updated)
        setSilent(updated.any { it.enteredAt != null })
    }

    override fun onDestroy() {
        watch?.close()
        watch = null
        setSilent(false)
        super.onDestroy()
    }

    /** মূল setSilent হুবহু: আগের DND filter মনে রেখে বাহিরে ফেরত */
    private fun setSilent(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < 23) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) return
        val p = getSharedPreferences(DND_PREFS, Context.MODE_PRIVATE)
        try {
            if (enabled) {
                if (!p.getBoolean("active", false)) {
                    p.edit().putInt("previous_filter",
                        nm.currentInterruptionFilter)
                        .putBoolean("active", true).apply()
                }
                nm.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_NONE)
            } else if (p.getBoolean("active", false)) {
                nm.setInterruptionFilter(p.getInt("previous_filter",
                    NotificationManager.INTERRUPTION_FILTER_ALL))
                p.edit().remove("previous_filter")
                    .putBoolean("active", false).apply()
            }
        } catch (e: Exception) { /* DND access বদলে গেলে নীরব */ }
    }

    companion object {
        const val CHANNEL = "taqwa_mosque_monitor"
        private const val DND_PREFS = "taqwa_mosque_dnd"
    }
}

object MosqueMonitor {
    /** manifest-এ service ঘোষণা আছে কি না (না থাকলে চালু করা যাবে না) */
    fun isDeclared(context: Context): Boolean = try {
        context.packageManager.getServiceInfo(
            ComponentName(context, MosqueMonitorService::class.java), 0)
        true
    } catch (e: Exception) { false }

    /** ঘোষণা থাকলেই foreground service চালু; ফেরত সফল কি না */
    fun start(context: Context): Boolean {
        if (!isDeclared(context)) return false
        return try {
            val intent = Intent(context, MosqueMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
            true
        } catch (e: Exception) { false }
    }

    fun stop(context: Context) {
        try {
            context.stopService(Intent(context, MosqueMonitorService::class.java))
        } catch (e: Exception) { /* ঘোষণা না থাকলে কিছু করার নেই */ }
    }
}
