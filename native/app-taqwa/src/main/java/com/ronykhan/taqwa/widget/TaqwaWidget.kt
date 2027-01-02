package com.ronykhan.taqwa.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.ronykhan.taqwa.MainActivity
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.feature.Hijri
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.TaqwaStore

/**
 * তাকওয়া হোম স্ক্রিন উইজেট (মালিকের নির্দেশ 2027-01-02)।
 *
 * যা দেখায়: উপরের কর্নারে তাকওয়া লোগো, বড় হিজরি তারিখ, বাংলা তারিখ
 * ও ঋতু, ইংরেজি তারিখ, সূর্যোদয়–সূর্যাস্ত, পাঁচ ওয়াক্তের আইকনসহ
 * সময়ের পরিসর এবং চলমান ওয়াক্তের বাকি সময়। উইজেটে চাপ দিলে
 * তাকওয়া অ্যাপ খোলে।
 *
 * অফলাইন: বিদ্যমান নামাজের সময় হিসাব (PrayerTimes) ও সংরক্ষিত অবস্থান
 * (TaqwaStore) দিয়েই সব হয়, ইন্টারনেট লাগে না।
 *
 * হালনাগাদ: updatePeriodMillis-এর সর্বনিম্ন সীমা ৩০ মিনিট, তাই সেটা
 * শুধু ব্যাকআপ। আসল ছন্দ AlarmManager-এর একবারের non-wakeup (RTC)
 * অ্যালার্ম প্রতি মিনিট-সীমানায় — ফোন ঘুমিয়ে থাকলে ডিভাইস জাগানো
 * হয় না (ব্যাটারি-বান্ধব), স্ক্রিন জ্বললেই হালনাগাদ পৌঁছায়; প্রতিবার
 * পরের মিনিটের অ্যালার্ম বসানো হয়। ওয়াক্ত বদলও এই ছন্দেই ধরা পড়ে।
 * সময়/তারিখ/টাইমজোন বদল ও ফোন চালু হলেও হালনাগাদ হয়।
 *
 * চালু/বন্ধ: অ্যাপের বিদ্যমান সেটিংস ("আমি → সেটিংস") থেকে। বন্ধ
 * থাকলে অ্যালার্ম বাতিল ও উইজেটে বার্তা; চালু করলে হালনাগাদ শুরু।
 * হোম স্ক্রিনে যোগ করা ফোনের উইজেট তালিকা থেকে (appwidget-provider
 * XML-এ নাম/বিবরণ/preview/আকার দেওয়া আছে)।
 */
class TaqwaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context, manager: AppWidgetManager, ids: IntArray
    ) {
        TaqwaWidgetControl.updateWidgets(context, ids)
        TaqwaWidgetControl.scheduleNext(context)
    }

    override fun onEnabled(context: Context) {
        // প্রথম উইজেট যোগ হলো: সঙ্গে সঙ্গে তথ্য ও মিনিট-ছন্দ শুরু।
        TaqwaWidgetControl.refresh(context)
    }

    override fun onDisabled(context: Context) {
        // শেষ উইজেট সরানো হলো: আর কোনো অ্যালার্ম নয়।
        TaqwaWidgetControl.cancelSchedule(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED ->
                TaqwaWidgetControl.refresh(context)
        }
    }

    companion object {
        const val ACTION_TICK = "com.ronykhan.taqwa.widget.TICK"
    }
}

object TaqwaWidgetControl {

    private const val PREFS_NAME = "taqwa_widget"
    private const val KEY_ENABLED = "widget_enabled"
    private const val REQUEST_TICK = 7101
    private const val REQUEST_OPEN = 7102

    /** সেটিংসের চালু/বন্ধ অবস্থা; ডিফল্ট চালু (উইজেট যোগ করলেই চলবে)। */
    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    /** সেটিংস বাটন থেকে: বন্ধ হলে হালনাগাদ বন্ধ + বার্তা, চালু হলে শুরু। */
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) {
            refresh(context)
        } else {
            cancelSchedule(context)
            updateWidgets(context, widgetIds(context))
        }
    }

    /** সব উইজেট এখনই হালনাগাদ করে পরের মিনিটের ছন্দ বসায়। */
    fun refresh(context: Context) {
        val ids = widgetIds(context)
        if (ids.isEmpty()) {
            cancelSchedule(context)
            return
        }
        updateWidgets(context, ids)
        scheduleNext(context)
    }

    fun updateWidgets(context: Context, ids: IntArray) {
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val views = buildViews(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    /**
     * পরের মিনিট-সীমানায় একবারের non-wakeup অ্যালার্ম। বন্ধ থাকলে বা
     * হোম স্ক্রিনে উইজেট না থাকলে অ্যালার্ম বসে না (ব্যাটারি সাশ্রয়)।
     */
    fun scheduleNext(context: Context) {
        if (!isEnabled(context) || widgetIds(context).isEmpty()) {
            cancelSchedule(context)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val trigger = System.currentTimeMillis() +
            TaqwaWidgetLogic.millisUntilNextMinute(TaqwaCalendar.now())
        // RTC (wakeup নয়) + ৩০ সেকেন্ড window: সিস্টেম ব্যাচ করতে পারে,
        // তবু মিনিটের মধ্যে পৌঁছায়; exact alarm অনুমতি লাগে না।
        am.setWindow(AlarmManager.RTC, trigger, 30_000L, tickPendingIntent(context))
    }

    fun cancelSchedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        am.cancel(tickPendingIntent(context))
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun widgetIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(
            ComponentName(context, TaqwaWidgetProvider::class.java)
        )

    private fun tickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TaqwaWidgetProvider::class.java)
            .setAction(TaqwaWidgetProvider.ACTION_TICK)
        return PendingIntent.getBroadcast(
            context, REQUEST_TICK, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_taqwa)

        // উইজেটে চাপ দিলে তাকওয়া অ্যাপ খুলবে।
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context, REQUEST_OPEN, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        if (!isEnabled(context)) {
            showMessage(views,
                "উইজেট বন্ধ আছে।\nচালু করতে তাকওয়া অ্যাপের সেটিংসে যান।")
            return views
        }

        val filled = runCatching { fillData(context, views) }.isSuccess
        if (!filled) {
            showMessage(views,
                "নামাজের সময় হিসাব করা যায়নি।\nঅ্যাপ খুলে অবস্থান যাচাই করুন।")
        }
        return views
    }

    private fun showMessage(views: RemoteViews, message: String) {
        views.setViewVisibility(R.id.widget_dates, View.GONE)
        views.setViewVisibility(R.id.widget_content, View.GONE)
        views.setViewVisibility(R.id.widget_disabled, View.VISIBLE)
        views.setTextViewText(R.id.widget_disabled, message)
    }

    private fun fillData(context: Context, views: RemoteViews) {
        val store = TaqwaStore(context)
        val today = TaqwaCalendar.today()
        val timings = store.timings(today)
        val tomorrowFajr = store.timings(today.plusDays(1)).fajr
        val snapshot = TaqwaWidgetLogic.snapshot(
            timings, tomorrowFajr, TaqwaCalendar.now()
        )
        val hijri = Hijri.fromGregorian(today)

        views.setViewVisibility(R.id.widget_dates, View.VISIBLE)
        views.setViewVisibility(R.id.widget_content, View.VISIBLE)
        views.setViewVisibility(R.id.widget_disabled, View.GONE)

        // তিন তারিখই অফলাইন হিসাব থেকে: হিজরি বড়, বাংলা ও ইংরেজি।
        views.setTextViewText(R.id.widget_hijri,
            "${TaqwaCalendar.bn(hijri.day)} ${hijri.monthName} " +
                "${TaqwaCalendar.bn(hijri.year)} হিজরি")
        views.setTextViewText(R.id.widget_bangla,
            "বাংলা: ${TaqwaCalendar.banglaDate(today)} বঙ্গাব্দ · " +
                TaqwaCalendar.season(today))
        views.setTextViewText(R.id.widget_english,
            "ইংরেজি: ${TaqwaCalendar.fmtDate(today)}")

        views.setTextViewText(R.id.widget_sunrise,
            "সূর্যোদয় ${TaqwaCalendar.clock(timings.sunrise)}")
        views.setTextViewText(R.id.widget_sunset,
            "সূর্যাস্ত ${TaqwaCalendar.clock(timings.sunset)}")
        views.setTextViewText(R.id.widget_remaining, snapshot.headline)

        val rowIds = intArrayOf(
            R.id.widget_row_fajr, R.id.widget_row_dhuhr, R.id.widget_row_asr,
            R.id.widget_row_maghrib, R.id.widget_row_isha
        )
        val nameIds = intArrayOf(
            R.id.widget_name_fajr, R.id.widget_name_dhuhr, R.id.widget_name_asr,
            R.id.widget_name_maghrib, R.id.widget_name_isha
        )
        val rangeIds = intArrayOf(
            R.id.widget_range_fajr, R.id.widget_range_dhuhr, R.id.widget_range_asr,
            R.id.widget_range_maghrib, R.id.widget_range_isha
        )
        snapshot.waqts.forEachIndexed { i, waqt ->
            val current = waqt.id == snapshot.currentId
            views.setTextViewText(nameIds[i],
                if (current) "${waqt.name} (চলমান)" else waqt.name)
            views.setTextViewText(rangeIds[i],
                "${TaqwaCalendar.clock(waqt.start)} – ${TaqwaCalendar.clock(waqt.end)}")
            views.setInt(rowIds[i], "setBackgroundResource",
                if (current) R.drawable.widget_row_current
                else R.drawable.widget_row_normal)
            views.setTextColor(nameIds[i],
                if (current) Color.parseColor("#F3D97B") else Color.WHITE)
            views.setTextColor(rangeIds[i],
                if (current) Color.WHITE else Color.parseColor("#D7E8DE"))
        }
    }
}
