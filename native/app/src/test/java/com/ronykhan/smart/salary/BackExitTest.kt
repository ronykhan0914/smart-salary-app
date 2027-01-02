package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.ui.NavHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** রনির সংশোধন: একধাপ পিছনে; হোমে সতর্কবার্তা, হ্যাঁ=বের, না=থাকা। */
class BackExitTest {

    @Test fun yesExitsNoStays() {
        assertEquals("আপনি কি অ্যাপ থেকে বের হতে চান?",
            NavHistory.EXIT_QUESTION)
        assertEquals("হ্যাঁ", NavHistory.EXIT_YES)
        assertEquals("না", NavHistory.EXIT_NO)
        assertEquals(NavHistory.ExitDecision.EXIT,
            NavHistory.exitDecision(true))
        assertEquals(NavHistory.ExitDecision.STAY,
            NavHistory.exitDecision(false))
    }

    @Test fun eachScreenGoesBackExactlyOneStep() {
        var stack = listOf("home")
        stack = NavHistory.push(stack, "history")
        stack = NavHistory.push(stack, "report")
        stack = NavHistory.push(stack, "input")
        assertEquals(NavHistory.BackAction.POP,
            NavHistory.backAction(stack, loggedIn = true))
        stack = NavHistory.pop(stack)
        assertEquals("report", stack.last())
        stack = NavHistory.pop(stack)
        assertEquals("history", stack.last())
        stack = NavHistory.pop(stack)
        assertEquals(listOf("home"), stack)
        // হোমে পৌঁছালে পরের back-এ সতর্কবার্তা, আগের পেজে নয়
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(stack, loggedIn = true))
    }

    @Test fun homeIsRootEvenWithStaleStack() {
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("home", "settings", "home"),
                loggedIn = true))
        assertEquals(listOf("home"),
            NavHistory.push(listOf("home", "settings"), "home"))
        // আগের পেজে ফিরলে ঘুরপাক stack তৈরি হয় না
        assertEquals(listOf("home", "settings"),
            NavHistory.push(
                listOf("home", "settings", "notifications"), "settings"))
    }

    @Test fun loginAndSplashWarnAndNeverOpenUnauthenticatedHome() {
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("login"), loggedIn = false))
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("splash"), loggedIn = false))
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("splash"), loggedIn = true))
        // সেশন শেষ হলে সুরক্ষিত পেজ থেকে back সরাসরি লগইনে
        assertEquals(NavHistory.BackAction.TO_LOGIN,
            NavHistory.backAction(listOf("home", "settings"),
                loggedIn = false))
        assertEquals(NavHistory.BackAction.TO_LOGIN,
            NavHistory.backAction(listOf("home"), loggedIn = false))
        assertEquals(NavHistory.BackAction.TO_LOGIN,
            NavHistory.backAction(listOf("settings"), loggedIn = false))
    }

    @Test fun mainWiresYesToExitAndNoToStay() {
        val main = File(
            "src/main/java/com/ronykhan/smart/salary/MainActivity.kt")
            .readText()
        assertTrue(main.contains("finishAndRemoveTask()"))
        assertTrue(main.contains("NavHistory.EXIT_YES"))
        assertTrue(main.contains("NavHistory.EXIT_NO"))
        assertTrue(main.contains("ExitDecision.STAY"))
        // splash-এও সতর্কবার্তা ছাড়া সরাসরি বের নয়
        assertTrue(!main.contains("BackHandler(enabled = screen"))
    }

    @Test fun nestedScreensConsumeBackOneStep() {
        fun src(name: String) = File(
            "src/main/java/com/ronykhan/smart/salary/ui/$name").readText()
        assertTrue(src("Stage4Screens.kt")
            .contains("BackHandler(enabled = tab != \"login\")"))
        assertTrue(src("Stage4Screens.kt")
            .contains("BackHandler(enabled = step > 1)"))
        assertTrue(src("Stage6Screens.kt")
            .contains("page != \"overview\""))
        assertTrue(src("Stage6Screens.kt")
            .contains("BackHandler(enabled = open >= 0)"))
        assertTrue(src("DailyInputScreen.kt")
            .contains("BackHandler(enabled = calendarOpen)"))
        assertTrue(src("Stage3Screens.kt")
            .contains("BackHandler(enabled = calendarOpen)"))
    }
}
