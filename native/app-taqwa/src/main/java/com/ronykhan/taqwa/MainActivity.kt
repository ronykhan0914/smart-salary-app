package com.ronykhan.taqwa

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.ronykhan.taqwa.data.ShellState
import com.ronykhan.taqwa.feature.applock.AppLockStore
import com.ronykhan.taqwa.feature.applock.shouldLockOnReturn
import com.ronykhan.taqwa.feature.PrayerAlarmScheduler
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import com.ronykhan.taqwa.ui.AppLockGateScreen
import com.ronykhan.taqwa.ui.StartScreen
import com.ronykhan.taqwa.ui.TaqwaShell
import com.ronykhan.taqwa.ui.TaqwaShellTheme
import com.ronykhan.taqwa.widget.TaqwaWidgetControl

/**
 * তাকওয়া — সম্পূর্ণ আলাদা Native Android অ্যাপের entry point।
 * মালিক ও ট্রেডমার্ক: আব্দুর রহিম খান। মূল যৌথ অ্যাপ অক্ষত।
 *
 * প্রবাহ: শুরুর ইন্টারফেস v4 (৪.৩৫ সেকেন্ড, অডিওসহ) -> প্রথমবার সম্মতি +
 * Google/পরে লগইন প্যানেল -> হোম v6। পরের বার সরাসরি হোম।
 */
// FragmentActivity: ঐচ্ছিক অ্যাপ লকের BiometricPrompt-এর জন্য দরকার
// (ComponentActivity-রই উত্তরসূরি, বাকি প্রবাহ অপরিবর্তিত)।
class MainActivity : FragmentActivity() {

    private lateinit var appLock: AppLockStore
    private var backgroundedAtMillis = 0L
    private val lockedState = mutableStateOf(false)

    override fun onStop() {
        super.onStop()
        if (::appLock.isInitialized && appLock.enabled) {
            backgroundedAtMillis = System.currentTimeMillis()
        }
    }

    override fun onStart() {
        super.onStart()
        if (::appLock.isInitialized) {
            appLock.refresh()
            // ঐচ্ছিক লক: বন্ধ থাকলে কখনো লক পর্দা নয়; চালু থাকলে
            // ব্যবহারকারীর বেছে নেওয়া সময় অনুযায়ী ফেরার সময় লক।
            if (shouldLockOnReturn(
                    appLock.enabled, backgroundedAtMillis,
                    System.currentTimeMillis(), appLock.timing
                )
            ) {
                lockedState.value = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shellState = ShellState(this)
        val store = TaqwaStore(this)
        val db = TaqwaDatabase.getInstance(this)
        appLock = AppLockStore.getInstance(this)
        // অ্যাপ পুরোপুরি বন্ধ করে খুললে লক চালু থাকলে PIN লাগবে;
        // লক বন্ধ (ডিফল্ট) থাকলে আগের মতোই সরাসরি শুরুর পর্দা।
        lockedState.value = appLock.enabled
        // নামাজের অ্যালার্ম হালনাগাদ রাখা (feature scheduler)
        runCatching { PrayerAlarmScheduler.scheduleAll(this) }
        // হোম স্ক্রিন উইজেট সংরক্ষিত অবস্থান/সেটিংসের সঙ্গে মিলিয়ে নেওয়া
        runCatching { TaqwaWidgetControl.refresh(this) }

        setContent {
            var showStart by remember { mutableStateOf(true) }
            var resetKey by remember { mutableStateOf(0) }

            TaqwaShellTheme(mode = shellState.themeMode) {
                // লক চালু থাকলে সাম্প্রতিক-অ্যাপের ছবি/স্ক্রিনশটে ভিতরের
                // তথ্য দেখা যাবে না।
                androidx.compose.runtime.SideEffect {
                    if (appLock.enabled) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                if (lockedState.value && appLock.enabled) {
                    AppLockGateScreen(
                        store = appLock,
                        onUnlocked = { lockedState.value = false },
                        onWipeAllAndRestart = {
                            // PIN ভুলে গেলে পুনরুদ্ধার: তথ্য বের করে
                            // দেওয়া হয় না, সতর্কতাসহ সব মুছে নতুন শুরু।
                            Thread {
                                runCatching { db.clearAllTables() }
                                runOnUiThread {
                                    shellState.clearAll()
                                    getSharedPreferences(
                                        TaqwaStore.PREFS_NAME, MODE_PRIVATE
                                    ).edit().clear().apply()
                                    appLock.disable()
                                    lockedState.value = false
                                    resetKey++
                                    showStart = true
                                    runCatching {
                                        PrayerAlarmScheduler.scheduleAll(this@MainActivity)
                                    }
                                }
                            }.start()
                        }
                    )
                } else if (showStart) {
                    StartScreen(
                        state = shellState,
                        onFinished = { showStart = false }
                    )
                } else {
                    androidx.compose.runtime.key(resetKey) {
                        TaqwaShell(
                            state = shellState,
                            store = store,
                            db = db,
                            onResetAll = {
                                shellState.clearAll()
                                resetKey++
                                showStart = true
                            }
                        )
                    }
                }
            }
        }
    }
}
