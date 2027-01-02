package com.ronykhan.smart.salary.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.net.ApiClient
import java.util.concurrent.Executors

/**
 * FCM push-এর বিশুদ্ধ নিয়ম (unit test চলে) — সার্ভার server.js
 * deliverPush() হুবহু: channel daily-islamic, TTL সার্ভার ঠিক করে
 * (দৈনিক কুরআন/হাদিস ও আপডেট ৮৬৪০০ সেকেন্ড, test ৬০ সেকেন্ড,
 * সর্বোচ্চ ২৮ দিন)। মেয়াদ পেরোনো বার্তা ফোনে দেখানো হবে না।
 */
object PushMessageRules {
    const val CHANNEL_ID = "daily-islamic"

    /** ttl<=0 মানে সার্ভার মেয়াদ দেয়নি — তখন ফেলে দেওয়া হবে না */
    fun isExpired(sentTimeMs: Long, ttlSeconds: Int, nowMs: Long): Boolean =
        ttlSeconds > 0 && sentTimeMs > 0 &&
            nowMs > sentTimeMs + ttlSeconds * 1000L

    /** ব্যানার কতক্ষণ থাকবে (setTimeoutAfter); মেয়াদ না থাকলে 0 */
    fun remainingMs(sentTimeMs: Long, ttlSeconds: Int, nowMs: Long): Long {
        if (ttlSeconds <= 0 || sentTimeMs <= 0) return 0L
        return (sentTimeMs + ttlSeconds * 1000L - nowMs).coerceAtLeast(0L)
    }

    /** একই tag/kind/date-এর বার্তা আগেরটার জায়গা নেবে (collapseKey হুবহু) */
    fun notificationId(tag: String?, kind: String?, date: String?): Int {
        val key = listOf(tag, kind, date).firstOrNull { !it.isNullOrBlank() }
            ?: "smart-salary"
        return key.hashCode() and 0x7fffffff
    }
}

/**
 * FCM token নিবন্ধন ও channel।
 *
 * google-services.json (native/app/) না থাকলে FirebaseApp init হয় না;
 * তখন register() নীরবে ফিরে আসে — অ্যাপের বাকি কাজে কোনো প্রভাব নেই।
 * ফাইল বসালেই (package com.ronykhan.smart.salary) push চালু হবে।
 *
 * নিবন্ধন idempotent: সার্ভারে একই token আবার গেলে user_id হালনাগাদ
 * হয়, তাই অ্যাপ খোলা, লগইন ও অনুমতি দেওয়ার পর register() ডাকলেই
 * অ্যাকাউন্ট বদল/ token বদল দুটোই ঠিক হয়ে যায়। লগইন না থাকলে
 * token ফোনে জমা থাকে, পরের লগইনে পাঠানো হয়।
 */
object PushNotifications {
    private const val PREFS = "smart_salary_push"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private val io = Executors.newSingleThreadExecutor()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        if (nm.getNotificationChannel(PushMessageRules.CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            PushMessageRules.CHANNEL_ID,
            "দৈনিক কুরআন ও হাদিস",
            NotificationManager.IMPORTANCE_HIGH)
        channel.description = "প্রতিদিনের কুরআনের আয়াত, হাদিস ও অ্যাপের আপডেট"
        channel.enableVibration(true)
        nm.createNotificationChannel(channel)
    }

    /** Firebase সেটিং (google-services.json) এই build-এ আছে কি না */
    fun isConfigured(context: Context): Boolean =
        FirebaseApp.getApps(context).isNotEmpty()

    fun register(context: Context) {
        ensureChannel(context)
        if (!isConfigured(context)) return
        val appContext = context.applicationContext
        try {
            FirebaseMessaging.getInstance().token
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        task.result?.takeIf { it.isNotBlank() }
                            ?.let { onToken(appContext, it) }
                    }
                }
        } catch (e: Exception) {
            // Play services না থাকা ফোনে push হবে না; অ্যাপ চলবে স্বাভাবিক
        }
    }

    /** নতুন/বদলানো token: ফোনে রাখা + লগইন থাকলে সার্ভারে পাঠানো */
    fun onToken(context: Context, fcmToken: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_FCM_TOKEN, fcmToken).apply()
        upload(context, fcmToken)
    }

    private fun upload(context: Context, fcmToken: String) {
        val store = ProfileStore(context)
        // "এই ফোনে সব বন্ধ" থাকলে অ্যাপ খোলা/লগইনে token আবার
        // সার্ভারে উঠবে না (বন্ধের সিদ্ধান্ত অক্ষত থাকে)।
        if (!store.quranNotif && !store.hadithNotif) return
        val authToken = store.token() ?: return
        io.execute {
            try {
                ApiClient.nativePushSubscribe(authToken, fcmToken)
            } catch (e: Exception) {
                // অফলাইন/সার্ভার ব্যস্ত: পরের অ্যাপ খোলা বা লগইনে আবার যাবে
            }
        }
    }

    /**
     * এই ফোনে push বন্ধ: সার্ভার থেকে এই ফোনের token সরানো + FCM
     * token মোছা (মূল push unregister হুবহু)। সংরক্ষিত token না
     * থাকলে Firebase থেকে বর্তমান token এনে সেটাই সরানো হয়।
     * 401 হলে ApiClient refresh দিয়ে নবায়ন করে আবার চেষ্টা করে।
     */
    fun unregister(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_FCM_TOKEN, null)
        prefs.edit().remove(KEY_FCM_TOKEN).apply()
        fun removeFromServer(fcmToken: String?) {
            if (fcmToken.isNullOrBlank()) return
            val authToken = ProfileStore(appContext).token() ?: return
            io.execute {
                try {
                    ApiClient.nativePushUnsubscribe(authToken, fcmToken)
                } catch (e: Exception) { /* সার্ভারে মেয়াদোত্তীর্ণ token নিজে মুছবে */ }
            }
        }
        if (!stored.isNullOrBlank()) {
            removeFromServer(stored)
            if (isConfigured(appContext)) {
                try { FirebaseMessaging.getInstance().deleteToken() }
                catch (e: Exception) { }
            }
        } else if (isConfigured(appContext)) {
            try {
                FirebaseMessaging.getInstance().token
                    .addOnCompleteListener { task ->
                        if (task.isSuccessful) removeFromServer(task.result)
                        try { FirebaseMessaging.getInstance().deleteToken() }
                        catch (e: Exception) { }
                    }
            } catch (e: Exception) { }
        }
    }
}
