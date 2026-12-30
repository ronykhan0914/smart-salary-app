package com.ronykhan.smart.salary.taqwa

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.ronykhan.smart.salary.MainActivity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * নামাজের অ্যালার্ম — AlarmManager exact alarm + notification।
 * ফোন restart হলে BootReceiver আবার নির্ধারণ করে।
 * মূল অ্যাপের নিয়ম হুবহু (ss_prayer05_alarm_v1): ওয়াক্তের অ্যালার্ম ডিফল্ট চালু,
 * ব্যবধান ঠিক ওয়াক্তে/৫ (ডিফল্ট)/১০/১৫ মিনিট পরে; নিজে সময় নির্ধারণ করা যায়;
 * যোহর/জুম্মা নির্দিষ্ট — সাধারণ দিন ১২:৪৫, শুক্রবার ১২:৩০;
 * জামাতের অ্যালার্ম আলাদা (ডিফল্ট বন্ধ, মসজিদের জামাতের সময়)।
 */
object PrayerAlarmScheduler {
    private const val CHANNEL = "prayer_alarm_v2"

    fun scheduleAll(context: Context) {
        val store = TaqwaStore(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = TaqwaCalendar.today()
        for (dayOffset in 0..1) {
            val date = today.plusDays(dayOffset.toLong())
            val timings = store.timings(date)
            for ((id, name) in PrayerTimes.PRAYERS) {
                // ওয়াক্তের অ্যালার্ম
                val waqtMins = when {
                    id == "dhuhr" -> if (date.dayOfWeek == DayOfWeek.FRIDAY) 12 * 60 + 30
                                     else 12 * 60 + 45
                    store.alarmManual(id) && store.alarmManualTime(id).isNotBlank() ->
                        PrayerTimings.minutes(store.alarmManualTime(id))
                    else -> PrayerTimings.minutes(timings.byId(id)) + store.alarmDelay(id)
                }
                schedule(context, am, date, waqtMins, id, name, "waqt",
                    store.alarmEnabled(id), dayOffset)
                // জামাতের অ্যালার্ম
                val jamaatMins = if (store.jamaatTime(id).isNotBlank())
                    PrayerTimings.minutes(store.jamaatTime(id)) else -1
                schedule(context, am, date, jamaatMins, id, name, "jamaat",
                    store.jamaatEnabled(id) && jamaatMins >= 0, dayOffset)
            }
        }
    }

    private fun schedule(context: Context, am: AlarmManager, date: LocalDate,
                         mins: Int, id: String, name: String, kind: String,
                         enabled: Boolean, dayOffset: Int) {
        // পুরোনো dayOffset-ভিত্তিক PendingIntent বাতিল; ২:৩৫-এর মতো পুরোনো schedule যেন না বাজে।
        val legacyCode = (id + kind).hashCode() * 10 + dayOffset
        val legacyIntent = Intent(context, PrayerAlarmReceiver::class.java)
            .putExtra("prayerId", id).putExtra("prayerName", name).putExtra("kind", kind)
        val legacyPi = PendingIntent.getBroadcast(context, legacyCode, legacyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(legacyPi)
        val requestCode = "$id:$kind:$date".hashCode()
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
            .putExtra("prayerId", id).putExtra("prayerName", name)
            .putExtra("kind", kind)
        val pi = PendingIntent.getBroadcast(context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (!enabled || mins < 0) { am.cancel(pi); return }
        if (mins !in 0..1439) { am.cancel(pi); return }
        val at = LocalDateTime.of(date, LocalTime.of(mins / 60, mins % 60))
        val trigger = at.atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
        if (trigger <= System.currentTimeMillis()) return
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                // অনুমতি না থাকলে আনুমানিক অ্যালার্ম (সেটিংস থেকে অনুমতি দিলে exact হবে)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    fun showNotification(context: Context, prayerName: String, kind: String = "waqt") {
        val store = TaqwaStore(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "নামাজের অ্যালার্ম",
                NotificationManager.IMPORTANCE_HIGH).apply {
                description = "ওয়াক্তের নামাজের স্মরণ"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800)
                if (store.alarmRingtoneUri.isNotBlank()) {
                    setSound(Uri.parse(store.alarmRingtoneUri), null)
                }
            })
        }
        val open = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).putExtra("openRoute", "taqwa")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val fullScreen = PendingIntent.getActivity(context, 1,
            Intent(context, PrayerAlarmActivity::class.java)
                .putExtra("prayerName", prayerName).putExtra("kind", kind)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = if (kind == "jamaat") "$prayerName জামাতের সময় হয়েছে"
                    else "$prayerName নামাজের সময় হয়েছে"
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("তাকওয়া — দৈনিক নামাজের হিসাব খুলুন")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setFullScreenIntent(fullScreen, true)
            .setVibrate(longArrayOf(0, 500, 250, 500, 250, 800))
        if (store.alarmRingtoneUri.isNotBlank()) {
            builder.setSound(Uri.parse(store.alarmRingtoneUri))
        }
        nm.notify((prayerName + kind).hashCode(), builder.build())
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("prayerName") ?: "নামাজ"
        val kind = intent.getStringExtra("kind") ?: "waqt"
        PrayerAlarmScheduler.showNotification(context, name, kind)
        // পরের দিনের অ্যালার্মসহ আবার নির্ধারণ
        PrayerAlarmScheduler.scheduleAll(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            PrayerAlarmScheduler.scheduleAll(context)
        }
    }
}
