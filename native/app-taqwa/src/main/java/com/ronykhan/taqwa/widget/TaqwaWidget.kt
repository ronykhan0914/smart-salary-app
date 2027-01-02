package com.ronykhan.taqwa.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.ronykhan.taqwa.MainActivity
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.feature.Hijri
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.TemperatureLogic
import com.ronykhan.taqwa.feature.TemperatureRepository
import java.util.concurrent.atomic.AtomicBoolean

/**
 * তাকওয়া হোম স্ক্রিন উইজেট (মালিকের নির্দেশ 2027-01-02)।
 *
 * যা দেখায়: লোগো, অবস্থান, বড় হিজরি তারিখ, বাংলা তারিখ ও ঋতু, তাপমাত্রা,
 * বারসহ ইংরেজি তারিখ, সূর্যোদয়–সূর্যাস্ত ও দিনের দৈর্ঘ্য, পাঁচ
 * ওয়াক্তের আইকনসহ সময়ের পরিসর, চলমান ওয়াক্তের বাকি সময়, নফল
 * ও নিষিদ্ধ সময় — অল্প জায়গায় ঘন কিন্তু পরিষ্কার। উইজেটে চাপ
 * দিলে তাকওয়া অ্যাপ খোলে।
 *
 * পটভূমি সম্পূর্ণ স্বচ্ছ (কোনো কার্ড নয়), ওয়ালপেপারের উপরেই লেখা,
 * ফোনের নিজের উইজেটের মতো মিশে যায়। রঙ সেটিংস অনুযায়ী: অ্যাপের
 * থিম (লাইট/ডার্ক/সিস্টেম, ShellState-এর theme_mode) — সিস্টেম
 * বাছলে ফোনের ডার্ক সেটিংস (uiMode / values-night) অনুসরণ করে।
 * লেখায় হালকা ছায়া, যাতে দুই মোডেই স্পষ্ট পড়া যায়।
 *
 * নামাজের সময় অফলাইন হিসাব (PrayerTimes) ও সংরক্ষিত অবস্থান
 * (TaqwaStore) দিয়ে হয়। একমাত্র অনলাইন অংশ তাপমাত্রা (Open-Meteo,
 * API key ছাড়া): সংরক্ষিত স্থানাঙ্কে সর্বোচ্চ প্রতি ৩০ মিনিটে একবার
 * হালনাগাদ (প্রতি মিনিটের ছন্দে নয়); অফলাইনে শেষ মান পুরোনো
 * চিহ্নসহ ("৩ ঘণ্টা আগের"), তথ্য না থাকলে স্পষ্ট বার্তা — অনুমানী
 * তাপমাত্রা কখনো নয় (TemperatureRepository)।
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
        updateWidgets(context, ids, allowTemperatureRefresh = true)
    }

    private fun updateWidgets(
        context: Context, ids: IntArray, allowTemperatureRefresh: Boolean
    ) {
        if (ids.isEmpty()) return
        val manager = AppWidgetManager.getInstance(context)
        val views = buildViews(context)
        ids.forEach { manager.updateAppWidget(it, views) }
        if (allowTemperatureRefresh) maybeRefreshTemperature(context, ids)
    }

    private val temperatureRefreshing = AtomicBoolean(false)

    /**
     * তাপমাত্রা ৩০ মিনিটের বেশি পুরোনো হলে background thread-এ
     * হালনাগাদ করে উইজেট আবার আঁকে। প্রতি মিনিটের tick-এ নেটওয়ার্ক
     * নয় — TemperatureRepository-এর ছন্দই ঠিক করে কখন যাবে, ব্যর্থ
     * হলে ১৫ মিনিটের আগে আবার চেষ্টা নয়। একসঙ্গে একটাই চেষ্টা।
     */
    private fun maybeRefreshTemperature(context: Context, ids: IntArray) {
        if (!isEnabled(context)) return
        val appContext = context.applicationContext
        val store = TaqwaStore(appContext)
        val lat = store.lat
        val lon = store.lon
        val current = TemperatureRepository.load(appContext)
        if (!TemperatureLogic.needsRefresh(
                current, System.currentTimeMillis(), lat, lon)) return
        if (!temperatureRefreshing.compareAndSet(false, true)) return
        Thread {
            try {
                TemperatureRepository.refreshIfNeeded(appContext, lat, lon)
                updateWidgets(appContext, ids, allowTemperatureRefresh = false)
            } finally {
                temperatureRefreshing.set(false)
            }
        }.apply { isDaemon = true }.start()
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

        val dark = isDark(context)
        applyColors(views, dark)

        if (!isEnabled(context)) {
            showMessage(views,
                "উইজেট বন্ধ আছে।\nচালু করতে তাকওয়া অ্যাপের সেটিংসে যান।")
            return views
        }

        val filled = runCatching { fillData(context, views, dark) }.isSuccess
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

    private fun fillData(context: Context, views: RemoteViews, dark: Boolean) {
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
        views.setTextViewText(R.id.widget_location, store.locationSummary())
        views.setTextViewText(R.id.widget_english,
            "${TaqwaWidgetLogic.weekdayBn(today)} · " +
                "ইংরেজি: ${TaqwaCalendar.fmtDate(today)}")
        // তাপমাত্রা: সংরক্ষিত মান (তাজা হলে শুধু মান, পুরোনো হলে
        // চিহ্নসহ, না থাকলে স্পষ্ট বার্তা); হালনাগাদ background-এ।
        views.setTextViewText(R.id.widget_temperature,
            TemperatureLogic.displayText(
                TemperatureRepository.load(context),
                System.currentTimeMillis(), store.lat, store.lon))

        views.setTextViewText(R.id.widget_sunrise,
            "সূর্যোদয় ${TaqwaCalendar.clock(timings.sunrise)}")
        views.setTextViewText(R.id.widget_sunset,
            "সূর্যাস্ত ${TaqwaCalendar.clock(timings.sunset)}")
        views.setTextViewText(R.id.widget_daylength,
            "দিন ${TaqwaWidgetLogic.dayLength(timings.sunrise, timings.sunset)}")
        views.setTextViewText(R.id.widget_remaining, snapshot.headline)

        // নফল ও নিষিদ্ধ সময়: বিদ্যমান অ্যাপের হিসাব হুবহু।
        val nafl = TaqwaCalendar.naflTimes(timings)
        views.setTextViewText(R.id.widget_nafl,
            "নফল: তাহাজ্জুদ ${nafl.tahajjud} · ইশরাক ${nafl.ishraq} · " +
                "চাশত ${nafl.chasht} · আওয়াবিন ${nafl.awwabin}")
        val forb = TaqwaCalendar.forbiddenTimes(timings)
        views.setTextViewText(R.id.widget_forbidden,
            "নিষিদ্ধ: সূর্যোদয় ${forb.sunrise} · দ্বিপ্রহর ${forb.zenith} · " +
                "সূর্যাস্ত ${forb.sunset}")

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
            views.setInt(rowIds[i], "setBackgroundResource", when {
                !current -> R.drawable.widget_row_normal
                dark -> R.drawable.widget_row_current_dark
                else -> R.drawable.widget_row_current_light
            })
            views.setTextColor(nameIds[i],
                if (current) accent(dark) else ink(dark))
            views.setTextColor(rangeIds[i],
                if (current) ink(dark) else muted(dark))
        }
    }

    // ---------- লাইট/ডার্ক রঙ (স্বচ্ছ পটভূমিতে স্পষ্ট লেখা) ----------

    /**
     * ডার্ক কি না: অ্যাপের থিম সেটিংস (taqwa_shell-এর theme_mode,
     * ShellState) আগে; "SYSTEM" হলে ফোনের ডার্ক সেটিংস (uiMode)।
     * থিম বদলালে পরের মিনিটের হালনাগাদেই নতুন রঙ বসে।
     */
    private fun isDark(context: Context): Boolean {
        val mode = context.applicationContext
            .getSharedPreferences("taqwa_shell", Context.MODE_PRIVATE)
            .getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        return when (mode) {
            "LIGHT" -> false
            "DARK" -> true
            else -> (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun ink(dark: Boolean) =
        if (dark) Color.WHITE else Color.parseColor("#0B2E23")

    private fun muted(dark: Boolean) =
        if (dark) Color.parseColor("#D7E8DE") else Color.parseColor("#2F5747")

    private fun accent(dark: Boolean) =
        if (dark) Color.parseColor("#F3D97B") else Color.parseColor("#065F46")

    private fun gold(dark: Boolean) =
        if (dark) Color.parseColor("#F3D97B") else Color.parseColor("#7A5C14")

    /** সব লেখা, চিপ ও আইকনের রঙ মোড অনুযায়ী বসায়। */
    private fun applyColors(views: RemoteViews, dark: Boolean) {
        views.setTextColor(R.id.widget_title, gold(dark))
        views.setTextColor(R.id.widget_location, muted(dark))
        views.setTextColor(R.id.widget_hijri, ink(dark))
        views.setTextColor(R.id.widget_bangla, muted(dark))
        views.setTextColor(R.id.widget_english, muted(dark))
        views.setTextColor(R.id.widget_temperature, accent(dark))
        views.setTextColor(R.id.widget_sunrise, ink(dark))
        views.setTextColor(R.id.widget_sunset, ink(dark))
        views.setTextColor(R.id.widget_daylength, muted(dark))
        views.setTextColor(R.id.widget_remaining, accent(dark))
        views.setTextColor(R.id.widget_nafl, muted(dark))
        views.setTextColor(R.id.widget_forbidden, muted(dark))
        views.setTextColor(R.id.widget_disabled, ink(dark))
        views.setInt(R.id.widget_remaining, "setBackgroundResource",
            if (dark) R.drawable.widget_banner_dark
            else R.drawable.widget_banner_light)
        // আইকন একরঙা টিন্ট: লাইটে সবুজ, ডার্কে সোনালি — দুই
        // ওয়ালপেপারেই স্পষ্ট (আইকনের সাদা অংশ হালকায় হারাত)।
        val iconIds = intArrayOf(
            R.id.widget_icon_sunrise, R.id.widget_icon_sunset,
            R.id.widget_icon_fajr, R.id.widget_icon_dhuhr,
            R.id.widget_icon_asr, R.id.widget_icon_maghrib,
            R.id.widget_icon_isha
        )
        iconIds.forEach { views.setInt(it, "setColorFilter", accent(dark)) }
    }
}
