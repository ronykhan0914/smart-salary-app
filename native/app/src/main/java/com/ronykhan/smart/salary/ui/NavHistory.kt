package com.ronykhan.smart.salary.ui

/**
 * Back navigation history stack (মূল index.html history/popstate আচরণ):
 * nested পেজ থেকে back দিলে আগের পেজে, হোমে back দিলে exit
 * নিশ্চিতকরণ, login-এ back দিয়ে unauthenticated home নয়।
 */
object NavHistory {
    enum class BackAction { POP, EXIT_DIALOG, SYSTEM_EXIT, TO_LOGIN, TO_HOME }

    /** নতুন পেজ stack-এ; একই পেজ আবার নয় */
    fun push(stack: List<String>, route: String): List<String> =
        if (stack.lastOrNull() == route) stack else stack + route

    /** back চাপলে কী হবে */
    fun backAction(stack: List<String>, loggedIn: Boolean): BackAction {
        val screen = stack.lastOrNull() ?: "home"
        return when {
            screen == "splash" -> BackAction.SYSTEM_EXIT
            screen == "login" && !loggedIn -> BackAction.EXIT_DIALOG
            stack.size > 1 -> {
                val target = stack[stack.size - 2]
                if (!loggedIn && target != "login" && target != "splash")
                    BackAction.TO_LOGIN
                else BackAction.POP
            }
            screen == "home" ->
                if (loggedIn) BackAction.EXIT_DIALOG else BackAction.TO_LOGIN
            loggedIn -> BackAction.TO_HOME
            else -> BackAction.TO_LOGIN
        }
    }

    /** POP হলে নতুন stack */
    fun pop(stack: List<String>): List<String> =
        if (stack.size > 1) stack.dropLast(1) else stack
}
