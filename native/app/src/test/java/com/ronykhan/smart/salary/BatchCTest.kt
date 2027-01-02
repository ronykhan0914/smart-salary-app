package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.ui.adminActivityLabel
import com.ronykhan.smart.salary.ui.adminParseNumber
import org.junit.Assert.assertEquals
import org.junit.Test

/** ব্যাচ C: অ্যাডমিন বাকি পেজের helper। */
class BatchCTest {

    @Test fun adminHelpers() {
        assertEquals(1500.0, adminParseNumber("১৫০০")!!, 0.0)
        assertEquals(0.5, adminParseNumber("0.50")!!, 0.0)
        assertEquals(null, adminParseNumber("abc"))
        assertEquals("নতুন Admin তৈরি", adminActivityLabel("admin_created"))
        assertEquals("নিজের Admin পাসওয়ার্ড পরিবর্তন",
            adminActivityLabel("admin_own_password_changed"))
        assertEquals("unknown_action", adminActivityLabel("unknown_action"))
    }
}
