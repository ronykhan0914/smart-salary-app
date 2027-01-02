package com.ronykhan.smart.salary.ui

/**
 * Back navigation history stack (রনির সংশোধিত নিয়ম, 2027-01-02):
 * প্রতিটি স্ক্রিন থেকে back দিলে ঠিক একধাপ পিছনে আগের স্ক্রিনে;
 * হোমে (মূল স্ক্রিনে) back দিলে বের হওয়ার সতর্কবার্তা —
 * "হ্যাঁ" দিলে অ্যাপ থেকে বের, "না" দিলে অ্যাপেই বহাল।
 * Login/splash-এও সতর্কবার্তা ছাড়া বের নয়, আর login/back দিয়ে
 * unauthenticated home কখনো খুলবে না।
 *
 * দ্রষ্টব্য: মূল ওয়েব index.html-এ বাটন দুটি উল্টানো ছিল
 * (হ্যাঁ=cancelAppExit/থাকা, না=confirmAppExit/বের); রনির
 * সংশোধন অনুযায়ী Native-এ হ্যাঁ=বের, না=থাকা।
 */
object NavHistory {
    enum class BackAction { POP, EXIT_DIALOG, SYSTEM_EXIT, TO_LOGIN, TO_HOME }

    /** সতর্কবার্তায় ব্যবহারকারীর সিদ্ধান্ত */
    enum class ExitDecision { EXIT, STAY }

    const val EXIT_QUESTION = "আপনি কি অ্যাপ থেকে বের হতে চান?"
    const val EXIT_YES = "হ্যাঁ"
    const val EXIT_NO = "না"

    /** হ্যাঁ = বের হওয়া, না = অ্যাপে বহাল থাকা */
    fun exitDecision(yes: Boolean): ExitDecision =
        if (yes) ExitDecision.EXIT else ExitDecision.STAY

    /**
     * নতুন পেজ stack-এ। একই পেজ আবার নয়; আগের কোনো পেজে ফিরলে
     * মাঝের পেজ বাদ দিয়ে সেই পেজেই থামে (back-এ ঘুরপাক নয়);
     * হোমে গেলে হোমই মূল — তার পিছনে আর কোনো পেজ থাকে না।
     */
    fun push(stack: List<String>, route: String): List<String> = when {
        route == "home" -> listOf("home")
        stack.lastOrNull() == route -> stack
        route in stack -> stack.subList(0, stack.indexOf(route) + 1)
        else -> stack + route
    }

    /** back চাপলে কী হবে — সবসময় ঠিক একধাপ */
    fun backAction(stack: List<String>, loggedIn: Boolean): BackAction {
        val screen = stack.lastOrNull() ?: "home"
        return when {
            // মূল স্ক্রিনগুলোতে সতর্কবার্তা: হ্যাঁ=বের, না=থাকা
            screen == "splash" -> BackAction.EXIT_DIALOG
            screen == "login" && !loggedIn -> BackAction.EXIT_DIALOG
            screen == "home" ->
                if (loggedIn) BackAction.EXIT_DIALOG else BackAction.TO_LOGIN
            // লগইন ছাড়া কোনো সুরক্ষিত পেজে back দিয়ে যাওয়া যাবে না
            !loggedIn -> BackAction.TO_LOGIN
            stack.size > 1 -> BackAction.POP
            else -> BackAction.TO_HOME
        }
    }

    /** POP হলে নতুন stack (ঠিক একধাপ পিছনে) */
    fun pop(stack: List<String>): List<String> =
        if (stack.size > 1) stack.dropLast(1) else stack
}
