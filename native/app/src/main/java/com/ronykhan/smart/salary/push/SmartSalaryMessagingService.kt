package com.ronykhan.smart.salary.push

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ronykhan.smart.salary.MainActivity
import com.ronykhan.smart.salary.R

/**
 * FCM বার্তা গ্রহণ।
 *
 * সার্ভার notification+data দুটোই পাঠায় (server.js deliverPush):
 * অ্যাপ বন্ধ/background-এ থাকলে Android নিজে ব্যানার দেখায়
 * (channel daily-islamic, manifest meta-data); অ্যাপ খোলা (foreground)
 * থাকলে এই onMessageReceived-ই ব্যানার দেখায় — আগের WebView সংস্করণে
 * foreground ব্যানার না থাকার ঘাটতি এখানে নেই।
 *
 * TTL: সার্ভারের দেওয়া মেয়াদ (RemoteMessage.ttl) পেরিয়ে গেলে বার্তা
 * ফেলে দেওয়া হয়; ব্যানারেও setTimeoutAfter দিয়ে একই মেয়াদ থাকে।
 */
class SmartSalaryMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        PushNotifications.onToken(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val now = System.currentTimeMillis()
        if (PushMessageRules.isExpired(message.sentTime, message.ttl, now)) return

        val data = message.data
        val title = message.notification?.title ?: data["title"]
            ?: "Smart Salary App"
        val body = message.notification?.body ?: data["body"] ?: ""
        if (title.isBlank() && body.isBlank()) return

        PushNotifications.ensureChannel(this)
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_PUSH_KIND, data["kind"] ?: "")
            putExtra(EXTRA_PUSH_DATE, data["date"] ?: "")
            putExtra(EXTRA_PUSH_URL, data["url"] ?: "")
        }
        val pending = PendingIntent.getActivity(
            this,
            PushMessageRules.notificationId(data["tag"], data["kind"], data["date"]),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val remaining = PushMessageRules.remainingMs(message.sentTime, message.ttl, now)
        val builder = NotificationCompat.Builder(this, PushMessageRules.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or
                NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(pending)
        if (remaining > 0) builder.setTimeoutAfter(remaining)

        try {
            NotificationManagerCompat.from(this).notify(
                PushMessageRules.notificationId(data["tag"], data["kind"], data["date"]),
                builder.build())
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS অনুমতি নেই — সেটিংস থেকে চালু করতে হবে
        }
    }

    companion object {
        const val EXTRA_PUSH_KIND = "push_kind"
        const val EXTRA_PUSH_DATE = "push_date"
        const val EXTRA_PUSH_URL = "push_url"
    }
}
