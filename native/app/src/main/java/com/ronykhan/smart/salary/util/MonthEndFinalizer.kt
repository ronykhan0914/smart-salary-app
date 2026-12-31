package com.ronykhan.smart.salary.util

import java.time.YearMonth

/**
 * মাস শেষে স্বয়ংক্রিয় চূড়ান্তকরণের সিদ্ধান্ত-যুক্তি (pure, unit test চলে)।
 *
 * বর্তমান অবস্থা: Native অ্যাপে auto-finalize এখনো wiring করা নেই —
 * MonthlyRecord শুধু হাতে/আমদানিতে তৈরি হয়। এই object শুধু বলে দেয়
 * কোন মাসগুলো চূড়ান্ত করা বাকি; আসল সংরক্ষণ SalaryStore-এর কাজ
 * (salary/ ফোল্ডার অন্য worker-এর)।
 *
 * নিয়ম: চলতি মাস কখনো নয়; শুধু পুরোপুরি শেষ হওয়া মাস, যার দৈনিক
 * রেকর্ড আছে কিন্তু সংরক্ষিত MonthlyRecord নেই। সবচেয়ে পুরোনো আগে,
 * একবারে সর্বোচ্চ [MAX_PER_RUN] মাস (প্রথম চালুতে বড় backlog এড়াতে)।
 */
object MonthEndFinalizer {
    const val MAX_PER_RUN = 12

    fun pendingMonths(
        today: YearMonth,
        monthsWithDailyRecords: Set<YearMonth>,
        finalizedMonths: Set<YearMonth>
    ): List<YearMonth> = monthsWithDailyRecords
        .filter { it.isBefore(today) && it !in finalizedMonths }
        .sorted()
        .take(MAX_PER_RUN)
}
