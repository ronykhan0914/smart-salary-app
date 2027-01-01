package com.ronykhan.core.brand

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandTest {
    @Test fun copyrightFooterIsOwner() {
        assertEquals("© আব্দুর রহিম খান", Brand.COPYRIGHT)
    }
    @Test fun smartSalaryIdentityUnchanged() {
        assertEquals("com.ronykhan.smart.salary", Brand.SMART_SALARY_APPLICATION_ID)
    }
    @Test fun ownershipLineNamesOwner() {
        assertTrue(Brand.ownershipLine("তাকওয়া").contains("আব্দুর রহিম খান"))
    }
}
