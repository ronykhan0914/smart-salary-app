package com.ronykhan.taqwa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.ronykhan.taqwa.data.ShellState
import com.ronykhan.taqwa.feature.PrayerAlarmScheduler
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import com.ronykhan.taqwa.ui.StartScreen
import com.ronykhan.taqwa.ui.TaqwaShell
import com.ronykhan.taqwa.ui.TaqwaShellTheme

/**
 * তাকওয়া — সম্পূর্ণ আলাদা Native Android অ্যাপের entry point।
 * মালিক ও ট্রেডমার্ক: আব্দুর রহিম খান। মূল যৌথ অ্যাপ অক্ষত।
 *
 * প্রবাহ: শুরুর ইন্টারফেস v4 (৪.৩৫ সেকেন্ড, অডিওসহ) -> প্রথমবার সম্মতি +
 * Google/পরে লগইন প্যানেল -> হোম v6। পরের বার সরাসরি হোম।
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shellState = ShellState(this)
        val store = TaqwaStore(this)
        val db = TaqwaDatabase.getInstance(this)
        // নামাজের অ্যালার্ম হালনাগাদ রাখা (feature scheduler)
        runCatching { PrayerAlarmScheduler.scheduleAll(this) }

        setContent {
            var showStart by remember { mutableStateOf(true) }
            var resetKey by remember { mutableStateOf(0) }

            TaqwaShellTheme(mode = shellState.themeMode) {
                if (showStart) {
                    StartScreen(
                        state = shellState,
                        onFinished = { showStart = false }
                    )
                } else {
                    // ব্যবহারকারীর লেখার আকার (৯০–১২০%)
                    val density = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = density.density,
                            fontScale = density.fontScale *
                                shellState.fontScalePercent / 100f
                        )
                    ) {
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
}
