package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.ui.NavHistory
import com.ronykhan.smart.salary.ui.ParityUiLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity 2 UI: splash ক্রম/ট্যাপ, exit grace + সঙ্গে সঙ্গে বের, একাউন্ট শিট,
 * রিলিজ পূর্ণ স্ক্রিন, বাড়তি বাটন অপসারণ, admin drawer, হোম আইকন,
 * Lazy/WindowSizeClass, contentDescription, orientation।
 */
class Parity2UiTest {
    private fun src(rel: String): String {
        val f = File("src/main/java/com/ronykhan/smart/salary/$rel")
        assertTrue("missing " + f.path, f.exists())
        return f.readText()
    }

    @Test fun exitGraceTenMinutes() {
        val now = 1_700_000_000_000L
        assertEquals(now + 600_000L, ParityUiLogic.exitGraceExpiry(now))
        assertTrue(ParityUiLogic.isExitGraceValid(now + 600_000L, now + 599_999L))
        assertFalse(ParityUiLogic.isExitGraceValid(now + 600_000L, now + 600_000L))
    }

    @Test fun releaseSkinAndBuild() {
        // FNV-1a: খালি seed-এর hash = offset basis 2166136261, %4 = 1
        assertEquals(1, ParityUiLogic.releaseSkin(""))
        assertTrue(ParityUiLogic.releaseSkin("কী বদলেছে বিবরণ") in 0..3)
        assertEquals("2656", ParityUiLogic.releaseBuildNumber("1.0.2656"))
        assertEquals("0", ParityUiLogic.releaseBuildNumber("1.0.x"))
    }

    @Test fun splashPortraitClamp() {
        assertEquals(62f, ParityUiLogic.splashPortraitDp(480f, 360f), 0.01f)
        // ≤650: clamp(82, 15vh=90, 116), 34vw=122.4
        assertEquals(90f, ParityUiLogic.splashPortraitDp(600f, 360f), 0.01f)
        // স্বাভাবিক: clamp(108, 19vh=152, 158)
        assertEquals(152f, ParityUiLogic.splashPortraitDp(800f, 500f), 0.01f)
        // সরু প্রস্থে 34vw সীমা
        assertEquals(102f, ParityUiLogic.splashPortraitDp(800f, 300f), 0.01f)
    }

    @Test fun gridColumnsBreakpoints() {
        assertEquals(1, ParityUiLogic.gridColumns(280f))
        assertEquals(2, ParityUiLogic.gridColumns(360f))
        assertEquals(3, ParityUiLogic.gridColumns(700f))
        assertEquals(4, ParityUiLogic.gridColumns(1000f))
    }

    @Test fun splashOrderAndNoEnterButton() {
        val home = src("ui/HomeScreens.kt")
        val splash = home.substringBefore("fun HomeScreen(")
        val portrait = splash.indexOf("splash_portrait")
        val bismillah = splash.indexOf("বিসমিল্লাহির রাহমানির রাহিম")
        val salam = splash.indexOf("আসসালামু আলাইকুম")
        val tagline = splash.indexOf("আপনার বেতনের হিসাব, সহজে ও নিরাপদে")
        val owner = splash.indexOf("আব্দুর রহিম খান (রনি)")
        assertTrue(portrait in 0 until bismillah)
        assertTrue(bismillah < salam && salam < tagline && tagline < owner)
        assertFalse(splash.contains("প্রবেশ করুন"))
        assertTrue(splash.contains("verticalScroll"))
        assertTrue(splash.contains("ভার্সন"))
    }

    @Test fun homeLazyAdaptiveIcons() {
        val home = src("ui/HomeScreens.kt")
        assertTrue(home.contains("LazyColumn"))
        assertTrue(home.contains("adaptiveGridColumns"))
        // মূল SVG path (দৈনিক ইনপুট ও অ্যাডমিন shield)
        assertTrue(home.contains("M8 3v4m8-4v4M4 10h16"))
        assertTrue(home.contains("M12 3 20 6v5c0 5-3.5 8-8 10"))
        assertTrue(home.contains("contentDescription"))
    }

    @Test fun backOneStepPreviousRule() {
        // একধাপ পিছনে: nested পেজ থেকে ঠিক আগের পেজে
        val stack = listOf("home", "hub", "salary")
        assertEquals(NavHistory.BackAction.POP,
            NavHistory.backAction(stack, loggedIn = true))
        assertEquals(listOf("home", "hub"), NavHistory.pop(stack))
        assertEquals(listOf("home"),
            NavHistory.pop(NavHistory.pop(stack)))
        // হোমে ব্যাক = বের হওয়ার সতর্কবার্তা, সরাসরি বন্ধ নয়
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("home"), loggedIn = true))
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("login"), loggedIn = false))
    }

    @Test fun exitImmediateAndAccountSheet() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("saveExitGraceSession"))
        // রনির নিয়ম (PR #171): হ্যাঁ = সঙ্গে সঙ্গে বের
        // (finishAndRemoveTask, closing screen/অপেক্ষা নয়),
        // না = অ্যাপে বহাল
        // সতর্কবার্তার লেখা NavHistory ধ্রুবকে (PR #171); মান হুবহু
        assertEquals("আপনি কি অ্যাপ থেকে বের হতে চান?",
            NavHistory.EXIT_QUESTION)
        assertEquals("হ্যাঁ", NavHistory.EXIT_YES)
        assertEquals("না", NavHistory.EXIT_NO)
        assertTrue(main.contains("Text(NavHistory.EXIT_QUESTION)"))
        assertTrue(main.contains("finishAndRemoveTask()"))
        assertTrue(main.contains("Text(NavHistory.EXIT_YES)"))
        assertTrue(main.contains("Text(NavHistory.EXIT_NO)"))
        assertFalse(main.contains("ClosingScreen"))
        assertFalse(main.contains("showClosing"))
        assertFalse(main.contains("অ্যাপ বন্ধ করা হচ্ছে"))
        assertTrue(main.contains("ModalBottomSheet"))
        assertTrue(main.contains("ReleaseNoticeScreen"))
        assertTrue(main.contains("ড্যাশবোর্ডে প্রবেশ করুন"))
        val acct = src("ui/AccountScreens.kt")
        assertTrue(acct.contains("একাউন্ট পরিচালনা"))
        assertTrue(acct.contains("ফোনে যোগ করা হিসাব পরিবর্তন বা শুধু এই ফোন থেকে"))
        assertTrue(acct.contains("ফোন থেকে ডিলিট"))
    }

    @Test fun extraButtonsRemoved() {
        val stage4 = src("ui/Stage4Screens.kt")
        assertFalse(stage4.contains("অ্যাকাউন্ট পরিচালনা / পরিবর্তন"))
        val hub = src("ui/SalaryHubScreens.kt")
        assertTrue(hub.contains("PDF / প্রিন্ট সংরক্ষণ"))
        assertFalse(hub.contains("▤ প্রিন্ট করুন"))
        assertFalse(hub.contains("▤ PDF"))
    }

    @Test fun adminDrawerAndOrientation() {
        val admin = src("ui/Stage6Screens.kt")
        assertTrue(admin.contains("ModalNavigationDrawer"))
        assertTrue(admin.contains("☰"))
        assertTrue(admin.contains("মেনু খুলুন"))
        assertTrue(admin.contains("ডাইনামিক মেনু"))
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:screenOrientation=\"portrait\""))
    }

    @Test fun forecastOnlyAmountNoDetails() {
        val home = src("ui/HomeScreens.kt")
        val forecast = home.substringAfter("মাসিক সম্ভাব্য বেতন")
            .substringBefore("৩. প্রধান মেন্যু")
        assertTrue(forecast.contains("BnFormat.tk(forecast.total)"))
        assertFalse(forecast.contains("forecast.base"))
        assertFalse(forecast.contains("forecast.progress"))
        assertFalse(forecast.contains("SalaryRow"))
        assertFalse(forecast.contains("আনুমানিক হিসাব"))
    }

    @Test fun compactCalendarClosesOnSelect() {
        val stage4 = src("ui/Stage4Screens.kt")
        // বড় Material DatePickerDialog নয়; main-এর ছোট ডায়নামিক
        // CompactDatePickerDialog (রনির সংশোধন), তারিখে চাপ দিলেই
        // নির্বাচন + বন্ধ
        assertFalse(stage4.contains("rememberDatePickerState"))
        assertTrue(stage4.contains("CompactDatePickerDialog("))
        assertTrue(stage4.contains("নির্বাচন করলেই বন্ধ"))
        val picker = src("ui/CompactDatePicker.kt")
        assertTrue(picker.contains("ym.minusMonths(1)"))
        assertTrue(picker.contains("ym.plusMonths(1)"))
        assertTrue(picker.contains("onPick(date)"))
        assertTrue(picker.contains("onDismiss()"))
    }

    @Test fun originalIconUnchanged() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
        assertTrue(manifest.contains(
            "android:roundIcon=\"@mipmap/ic_launcher_round\""))
    }

    @Test fun windowSizeClassWired() {
        val theme = src("ui/Theme.kt")
        assertTrue(theme.contains("WindowSizeClass.calculateFromSize"))
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("material3-window-size-class"))
    }
}
