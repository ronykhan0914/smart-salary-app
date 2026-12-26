package com.rony.khan.smart.salary.nativepreview.data.local

import com.rony.khan.smart.salary.nativepreview.data.migration.EncryptedLegacyValue
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageCipher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DailyAttendanceRepositoryTest {
    @Test
    fun savesAndReadsAccountScopedRowsWithoutDroppingDuplicateDates() = runBlocking {
        val dao = FakeAttendanceDao()
        val repository = DailyAttendanceRepository(dao, PlainTestCipher())
        repository.save("101", NativeAttendanceRecord("2026-12-26", "উপস্থিত", "General", overtimeHours = 2.0))
        repository.save("101", NativeAttendanceRecord("2026-12-26", "ছুটি", "A"))
        repository.save("202", NativeAttendanceRecord("2026-12-26", "উপস্থিত", "B"))

        val firstAccount = repository.readDate("101", "2026-12-26")
        val secondAccount = repository.readDate("202", "2026-12-26")
        assertEquals(2, firstAccount.size)
        assertEquals(listOf(0, 1), firstAccount.map { it.rowOrdinal })
        assertEquals(1, secondAccount.size)
        assertEquals("B", secondAccount.single().shift)
    }

    @Test
    fun deleteRemovesOnlySelectedAccountDateOrdinal() = runBlocking {
        val dao = FakeAttendanceDao()
        val repository = DailyAttendanceRepository(dao, PlainTestCipher())
        repository.save("101", NativeAttendanceRecord("2026-12-26", "উপস্থিত", "General"))
        repository.save("101", NativeAttendanceRecord("2026-12-26", "অনুপস্থিত", "A"))
        repository.delete("101", "2026-12-26", 0)

        val rows = repository.readDate("101", "2026-12-26")
        assertEquals(1, rows.size)
        assertEquals("অনুপস্থিত", rows.single().status)
    }

    @Test
    fun rejectsInvalidShiftAndNegativeOvertime() = runBlocking {
        val repository = DailyAttendanceRepository(FakeAttendanceDao(), PlainTestCipher())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.save("101", NativeAttendanceRecord("2026-12-26", "উপস্থিত", "C")) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.save("101", NativeAttendanceRecord("2026-12-26", "উপস্থিত", "A", overtimeHours = -1.0)) }
        }
        Unit
    }

    private class PlainTestCipher : LegacyStorageCipher {
        override fun encrypt(plaintext: String) = EncryptedLegacyValue(plaintext, "test-iv")
        override fun decrypt(ciphertextBase64: String, ivBase64: String) = ciphertextBase64
    }

    private class FakeAttendanceDao : DailyAttendanceDao {
        private val rows = mutableMapOf<Triple<String, String, Int>, DailyAttendanceEntity>()

        override suspend fun readAccount(accountKey: String) =
            rows.values.filter { it.accountKey == accountKey }.sortedWith(compareBy({ it.date }, { it.rowOrdinal }))

        override suspend fun readDate(accountKey: String, date: String) =
            rows.values.filter { it.accountKey == accountKey && it.date == date }.sortedBy { it.rowOrdinal }

        override suspend fun nextRowOrdinal(accountKey: String, date: String) =
            (rows.values.filter { it.accountKey == accountKey && it.date == date }.maxOfOrNull { it.rowOrdinal } ?: -1) + 1

        override suspend fun insertAll(rowsToInsert: List<DailyAttendanceEntity>) {
            rowsToInsert.forEach { rows[Triple(it.accountKey, it.date, it.rowOrdinal)] = it }
        }

        override suspend fun upsert(row: DailyAttendanceEntity) {
            rows[Triple(row.accountKey, row.date, row.rowOrdinal)] = row
        }

        override suspend fun deleteRow(accountKey: String, date: String, rowOrdinal: Int) {
            rows.remove(Triple(accountKey, date, rowOrdinal))
        }

        override suspend fun clearAccount(accountKey: String) {
            rows.keys.removeAll { it.first == accountKey }
        }

        override suspend fun countForAccount(accountKey: String) =
            rows.values.count { it.accountKey == accountKey }
    }
}
