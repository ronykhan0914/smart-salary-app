package com.ronykhan.smart.salary

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** Batch 1 parity: মূল লোগো/splash প্রতিকৃতি asset ও placeholder অপসারণ। */
class ParityBatch1Test {
    private fun asset(rel: String): ByteArray {
        val f = File("assets-src/res__" + rel.replace("/", "__") + ".b64")
        assertTrue("missing asset " + f.path, f.exists())
        return Base64.getMimeDecoder().decode(f.readText())
    }
    private fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    @Test fun originalLogoHash() {
        assertTrue(sha(asset("drawable-nodpi/smart_salary_logo.png")) ==
            "7b047463716f1c5ec26baa936a3ab608dc28aa2584bfaae6f4233f8f61816e32")
    }
    @Test fun originalSplashPortraitHash() {
        assertTrue(sha(asset("drawable-nodpi/splash_portrait.png")) ==
            "407551489e81dd8fc80f455afa0f60b402f466131dd6f6b8f3bd793d7f72330e")
    }
    @Test fun launcherAndNotificationAreSeparate() {
        assertNotEquals(R.mipmap.ic_launcher, R.drawable.ic_stat_notification)
        assertTrue(File("src/main/res/mipmap-anydpi-v26/ic_launcher.xml").exists())
        assertTrue(File("src/main/res/drawable/ic_stat_notification.xml").exists())
        // placeholder vector সরানো হয়েছে
        assertTrue(!File("src/main/res/drawable/ic_launcher.xml").exists())
    }
}
