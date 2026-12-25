package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.ui.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class Stage6Test {
    @Test fun deletedKeysExcludeReadded() {
        // মোছা ২ দিনের একটি আবার যোগ হলে শুধু অন্যটি deletedKeys-এ যাবে
        val send = SyncManager.deletedKeysToSend(
            setOf("2026-12-01", "2026-12-02"), setOf("2026-12-02", "2026-12-03"))
        assertEquals(listOf("2026-12-01"), send)
    }

    @Test fun deletedKeysEmptyWhenNothingDeleted() {
        assertEquals(emptyList<String>(),
            SyncManager.deletedKeysToSend(emptySet(), setOf("2026-12-01")))
    }

    @Test fun palettesDifferAndDefaultIsEmerald() {
        assertNotEquals(paletteFor("light").bg, paletteFor("emerald").bg)
        assertNotEquals(paletteFor("dark").card, paletteFor("emerald").card)
        assertEquals(paletteFor("emerald"), paletteFor("unknown"))
    }
}
