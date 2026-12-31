package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.Profile
import com.ronykhan.smart.salary.data.ProfileStore
import com.ronykhan.smart.salary.salary.PayslipDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage4Test {
    @Test fun gradeTotalsMatchCurrentApp() {
        // বর্তমান অ্যাপের DEFAULT_SALARY_CALC.grades হুবহু
        assertEquals(21500.0, Profile.GRADE_TOTALS[1]!!, 0.001)
        assertEquals(20000.0, Profile.GRADE_TOTALS[2]!!, 0.001)
        assertEquals(19200.0, Profile.GRADE_TOTALS[3]!!, 0.001)
        assertEquals(17000.0, Profile.GRADE_TOTALS[4]!!, 0.001)
        assertEquals(9875.0, Profile.GRADE_TOTALS[5]!!, 0.001)
        assertEquals(19200.0, Profile().monthlyTotal, 0.001) // ডিফল্ট গ্রেড ৩
    }

    @Test fun accountScopedKeysIsolated() {
        // account-নির্দিষ্ট: profile/token/offline/recovery/deleted-days
        for (key in listOf("name", "username", "token_iv", "token_enc",
                "offline_hash", "rq_h", "deleted_days", "theme",
                "pending_restore_days", "sess_exp"))
            assertTrue(key, ProfileStore.isAccountScopedKey(key))
        // বৈশ্বিক: account তালিকা, সক্রিয় account, snapshot নিজে
        for (key in listOf("known_accounts", "active_account",
                "account_snapshot_roni", "taqwa_legacy_claimed_by"))
            assertFalse(key, ProfileStore.isAccountScopedKey(key))
    }

    @Test fun payslipAllDeductions() {
        // ধাপ ৩-এর নমুনা + বাকি কর্তন: gross 20258.86 অপরিবর্তিত,
        // কর্তন = 600+210 + স্বজন 100 + QS 50 + মাতৃত্ব 0 + অনুপস্থিতি 200
        //        + আয়কর 150 + স্ট্যাম্প 10 + বিনা বেতন 300 = 1620
        val records = listOf(
            DailyRecord("2026-12-01", "কাজ", "General", 5.0, 22.0, 0.0))
        val d = PayslipDetail.build(records, 19200.0, PayslipDetail.Inputs(
            bonus = 500.0, fund = 600.0, bus = 210.0, relativeDed = 100.0,
            qsDed = 50.0, absenceDed = 200.0, tax = 150.0, stamp = 10.0,
            unpaidDed = 300.0))
        assertEquals(20258.86, d.gross, 0.01)
        assertEquals(1620.0, d.deductions, 0.01)
        assertEquals(18638.86, d.net, 0.01)
    }
}
