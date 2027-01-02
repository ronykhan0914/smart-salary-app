package com.ronykhan.smart.salary.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * দৈনিক নামাজের হিসাব — বর্তমান অ্যাপের ডাটা মডেল হুবহু:
 * store.days[date].prayers[prayerId] = {sunnah, fard, nafl, location, method}
 * location: mosque/home/other, method: jamaat/alone (namaz-module.js LOCATIONS/METHODS)।
 * অনুমোদিত Final handoff ডিজাইনের কাঠামো অনুযায়ী স্ক্রিনে সাজানো হয়।
 */
@Entity(tableName = "prayer_records", primaryKeys = ["accountKey", "date", "prayerId"])
data class PrayerRecord(
    val date: String,              // yyyy-MM-dd
    val prayerId: String,          // fajr/dhuhr/asr/maghrib/isha
    val sunnah: Boolean = false,
    val fard: Boolean = false,
    val nafl: Boolean = false,
    val location: String = "",     // mosque/home/other
    val method: String = "",       // jamaat/alone
    val accountKey: String = ""
)

/** কাজা নামাজ — বর্তমান store.qada[] হুবহু: {id, prayerId, prayerName, originalDate, status, completed} */
@Entity(tableName = "qada_records")
data class QadaRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prayerId: String,
    val prayerName: String,
    val originalDate: String,
    val status: String = "pending",       // pending/done
    val completed: String? = null,
    val accountKey: String = ""
)

@Dao
interface PrayerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: PrayerRecord)

    @Query("SELECT * FROM prayer_records WHERE accountKey = :account AND date = :date")
    fun day(date: String, account: String): Flow<List<PrayerRecord>>

    @Query("SELECT * FROM prayer_records WHERE accountKey = :account AND date LIKE :monthPrefix || '%' ORDER BY date")
    fun month(monthPrefix: String, account: String): Flow<List<PrayerRecord>>

    /** সার্বিক সারাংশ/রিপোর্ট/লক্ষ্য: মূল store.days-এর সব তারিখ। */
    @Query("SELECT * FROM prayer_records WHERE accountKey = :account ORDER BY date, prayerId")
    fun all(account: String): Flow<List<PrayerRecord>>

    @Query("SELECT * FROM prayer_records WHERE accountKey = :account AND date >= :from AND date <= :to ORDER BY date, prayerId")
    fun range(from: String, to: String, account: String): Flow<List<PrayerRecord>>

    @Insert
    suspend fun addQada(record: QadaRecord)

    @Query("SELECT * FROM qada_records WHERE accountKey = :account ORDER BY status, originalDate")
    fun qadaAll(account: String): Flow<List<QadaRecord>>

    @Query("UPDATE qada_records SET status = 'done', completed = :completed WHERE id = :id AND accountKey = :account")
    suspend fun completeQada(id: Long, completed: String, account: String)

    @Query("DELETE FROM qada_records WHERE id = :id AND accountKey = :account")
    suspend fun deleteQada(id: Long, account: String)

    @Query("SELECT * FROM prayer_records WHERE accountKey = :account ORDER BY date, prayerId")
    suspend fun allOnce(account: String): List<PrayerRecord>

    @Query("SELECT * FROM qada_records WHERE accountKey = :account ORDER BY status, originalDate")
    suspend fun qadaAllOnce(account: String): List<QadaRecord>

    /** ফোন থেকে account ডিলিট: নামাজ/কাজা রেকর্ড মোছা */
    @Query("DELETE FROM prayer_records WHERE accountKey = :account")
    suspend fun deletePrayerByAccount(account: String)

    @Query("DELETE FROM qada_records WHERE accountKey = :account")
    suspend fun deleteQadaByAccount(account: String)

    @Query("UPDATE prayer_records SET accountKey = :account WHERE accountKey = ''")
    suspend fun claimLegacyPrayer(account: String)

    @Query("UPDATE qada_records SET accountKey = :account WHERE accountKey = ''")
    suspend fun claimLegacyQada(account: String)
}

object PrayerOptions {
    val LOCATIONS = listOf("mosque" to "মসজিদ", "home" to "বাড়ি", "other" to "অন্য স্থান")
    val METHODS = listOf("jamaat" to "জামাতে", "alone" to "একা")
}

/** পুরোনো (account ছাড়া) নামাজ/কাজা রেকর্ড claim — DailyRecordDao.claimLegacy-এর সঙ্গী */
