package com.ronykhan.smart.salary.taqwa

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.ronykhan.smart.salary.MainActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * নামাজের অ্যালার্ম — AlarmManager exact alarm + notification।
 * ফোন restart হলে BootReceiver আবার নির্ধারণ করে।
 * বর্তমান অ্যাপের নিয়ম: ওয়াক্তের অ্যালার্ম ডিফল্ট চালু, ওয়াক্তের ৫ মিনিট পরে
 * (ব্যবহারকারী ০/৫/১০/১৫ মিনিট বেছে নিতে পারেন)।
 */
object PrayerAlarmScheduler {
    private const val CHANNEL = "prayer_alarm"

    fun scheduleAll(context: Context) {
        val store = TaqwaStore(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = LocalDate.now()
        for (dayOffset in 0..1) {
            val date = today.plusDays(dayOffset.toLong())
            val timings = PrayerTimes.calculate(date, store.lat, store.lon,
                store.method, store.school, store.offsets())
            for ((id, name) in PrayerTimes.PRAYERS) {
                val requestCode = id.hashCode() * 10 + dayOffset
                val intent = Intent(context, PrayerAlarmReceiver::class.java)
                    .putExtra("prayerId", id).putExtra("prayerName", name)
                val pi = PendingIntent.getBroadcast(context, requestCode, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                if (!store.alarmEnabled(id)) { am.cancel(pi); continue }
                val mins = PrayerTimings.minutes(timings.byId(id)) + store.alarmDelayAfter
                val at = LocalDateTime.of(date, java.time.LocalTime.of(
                    (mins / 60) % 24, mins % 60))
                val trigger = at.atZone(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
                if (trigger <= System.currentTimeMillis()) continue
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
        }
    }

    fun showNotification(context: Context, prayerName: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "নামাজের অ্যালার্ম",
                NotificationManager.IMPORTANCE_HIGH).apply {
                description = "ওয়াক্তের নামাজের স্মরণ"
            })
        }
        val open = PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$prayerName নামাজের সময় হয়েছে")
            .setContentText("তাকওয়া — দৈনিক নামাজের হিসাব খুলুন")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(prayerName.hashCode(), notification)
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("prayerName") ?: "নামাজ"
        PrayerAlarmScheduler.showNotification(context, name)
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
