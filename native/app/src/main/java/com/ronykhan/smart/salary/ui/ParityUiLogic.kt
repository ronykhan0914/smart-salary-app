package com.ronykhan.smart.salary.ui

/**
 * Parity UI-র বিশুদ্ধ (pure) হিসাব — মূল ওয়েবের নিয়ম হুবহু,
 * unit test-এ যাচাইযোগ্য (Parity2UiTest)।
 */
object ParityUiLogic {
    /** মূল confirmAppExit: sessSave(account, 10*60*1000) */
    const val EXIT_GRACE_MINUTES = 10L

    fun exitGraceExpiry(nowMs: Long,
                        minutes: Long = EXIT_GRACE_MINUTES): Long =
        nowMs + minutes * 60_000L

    fun isExitGraceValid(expiryMs: Long, nowMs: Long): Boolean =
        expiryMs > nowMs

    /**
     * মূল releaseNoticeView skin: FNV-1a hash % 4
     * (seed = notes-এর "title detail" "|" দিয়ে জোড়া, খালি হলে version)।
     */
    fun releaseSkin(seed: String): Int {
        var hash = 2166136261L
        for (c in seed) {
            hash = hash xor c.code.toLong()
            hash = (hash * 16777619L) and 0xFFFFFFFFL
        }
        return (hash % 4).toInt()
    }

    /** মূল releaseNoticeView BUILD নম্বর: version-এর শেষ সংখ্যা-অংশ */
    fun releaseBuildNumber(version: String): String =
        Regex("\\d+$").find(version)?.value ?: "0"

    /**
     * মূল splash ছবির clamp আকার (dp):
     * স্বাভাবিক clamp(108,19vh,158), উচ্চতা ≤650 clamp(82,15vh,116),
     * ≤500 হলে 62; সবসময় সর্বোচ্চ 34vw।
     */
    fun splashPortraitDp(heightDp: Float, widthDp: Float): Float {
        val base = when {
            heightDp <= 500f -> 62f
            heightDp <= 650f -> (heightDp * 0.15f).coerceIn(82f, 116f)
            else -> (heightDp * 0.19f).coerceIn(108f, 158f)
        }
        return minOf(base, widthDp * 0.34f)
    }

    /**
     * গ্রিড কলাম WindowSizeClass breakpoint অনুযায়ী:
     * <300dp সরু ফোনে ১, Compact (<600) ২, Medium (<840) ৩, Expanded ৪।
     * Theme.adaptiveGridColumns আসল WindowSizeClass দিয়ে একই সিদ্ধান্ত নেয়।
     */
    fun gridColumns(widthDp: Float): Int = when {
        widthDp < 300f -> 1
        widthDp < 600f -> 2
        widthDp < 840f -> 3
        else -> 4
    }
}
