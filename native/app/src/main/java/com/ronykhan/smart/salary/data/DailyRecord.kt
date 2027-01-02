package com.ronykhan.smart.salary.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * বর্তমান অ্যাপের দৈনিক রেকর্ড {d, st, sh, oh, ti, ni} হুবহু।
 * st: কাজ/ছুটি/সরকারি ছুটি/অনুপস্থিত/সাপ্তাহিক ছুটি (DAY_ST)
 * sh: A/B/Off/General (DAY_SH), oh: ওভারটাইম ঘণ্টা (DAY_HR 0..12, 0.5 ধাপে)
 * leaveType: ছুটি হলে ধরন (LEAVE_TYPES) — illness/leave/compensatory/earned/unpaid/umrah/special
 */
@Entity(tableName = "daily_records", primaryKeys = ["accountKey", "date"])
data class DailyRecord(
    val date: String,                      // yyyy-MM-dd (বর্তমান e.d)
    val status: String,                    // e.st
    val shift: String,                     // e.sh
    val overtimeHours: Double,             // e.oh
    val tiffin: Double,                    // e.ti
    val night: Double,                     // e.ni
    val leaveType: String? = null,
    val accountKey: String = ""            // সক্রিয় account (username); পুরোনো রেকর্ডে ""
)

@Dao
interface DailyRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DailyRecord)

    @Query("DELETE FROM daily_records WHERE date = :date AND accountKey = :account")
    suspend fun delete(date: String, account: String)

    /** ব্যাকআপ Restore: দৈনিক রেকর্ড প্রতিস্থাপন (মূল applyBk) */
    @Query("DELETE FROM daily_records WHERE accountKey = :account")
    suspend fun deleteAll(account: String)

    @Query("SELECT * FROM daily_records WHERE accountKey = :account AND date LIKE :monthPrefix || '%' ORDER BY date")
    fun month(monthPrefix: String, account: String): Flow<List<DailyRecord>>

    @Query("SELECT * FROM daily_records WHERE accountKey = :account ORDER BY date")
    fun all(account: String): Flow<List<DailyRecord>>

    @Query("SELECT * FROM daily_records WHERE date = :date AND accountKey = :account")
    suspend fun byDate(date: String, account: String): DailyRecord?

    /** ফোন থেকে account ডিলিট: ওই account-এর সব দৈনিক রেকর্ড মোছা */
    @Query("DELETE FROM daily_records WHERE accountKey = :account")
    suspend fun deleteByAccount(account: String)

    /** পুরোনো (account ছাড়া) রেকর্ড প্রথম সক্রিয় account-এর নামে নেওয়া */
    @Query("UPDATE daily_records SET accountKey = :account WHERE accountKey = ''")
    suspend fun claimLegacy(account: String)
}

@Database(entities = [DailyRecord::class, PrayerRecord::class, QadaRecord::class],
    version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dailyRecordDao(): DailyRecordDao
    abstract fun prayerDao(): PrayerDao

    companion object {
        /** ধাপ ৫: নামাজ/কাজা টেবিল যোগ (পুরোনো ডাটা অক্ষত) */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS prayer_records (" +
                        "date TEXT NOT NULL, prayerId TEXT NOT NULL, " +
                        "sunnah INTEGER NOT NULL, fard INTEGER NOT NULL, nafl INTEGER NOT NULL, " +
                        "location TEXT NOT NULL, method TEXT NOT NULL, " +
                        "PRIMARY KEY(date, prayerId))")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS qada_records (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "prayerId TEXT NOT NULL, prayerName TEXT NOT NULL, " +
                        "originalDate TEXT NOT NULL, status TEXT NOT NULL, completed TEXT)")
            }
        }

        /** v3: account অনুযায়ী তথ্য আলাদা (পুরোনো রেকর্ড accountKey='' থেকে
         *  প্রথম সক্রিয় account claim করবে; কোনো তথ্য মোছা হয় না) */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE daily_records_new (accountKey TEXT NOT NULL, " +
                    "date TEXT NOT NULL, status TEXT NOT NULL, shift TEXT NOT NULL, " +
                    "overtimeHours REAL NOT NULL, tiffin REAL NOT NULL, night REAL NOT NULL, " +
                    "leaveType TEXT, PRIMARY KEY(accountKey, date))")
                db.execSQL("INSERT INTO daily_records_new SELECT '', date, status, shift, " +
                    "overtimeHours, tiffin, night, leaveType FROM daily_records")
                db.execSQL("DROP TABLE daily_records")
                db.execSQL("ALTER TABLE daily_records_new RENAME TO daily_records")
                db.execSQL("CREATE TABLE prayer_records_new (accountKey TEXT NOT NULL, " +
                    "date TEXT NOT NULL, prayerId TEXT NOT NULL, sunnah INTEGER NOT NULL, " +
                    "fard INTEGER NOT NULL, nafl INTEGER NOT NULL, location TEXT NOT NULL, " +
                    "method TEXT NOT NULL, PRIMARY KEY(accountKey, date, prayerId))")
                db.execSQL("INSERT INTO prayer_records_new SELECT '', date, prayerId, " +
                    "sunnah, fard, nafl, location, method FROM prayer_records")
                db.execSQL("DROP TABLE prayer_records")
                db.execSQL("ALTER TABLE prayer_records_new RENAME TO prayer_records")
                db.execSQL("ALTER TABLE qada_records ADD COLUMN accountKey TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}

object DayOptions {
    // মূল অ্যাপের DAY_ST / DAY_SH / DAY_HR / LEAVE_TYPES হুবহু ক্রমে
    val STATUSES = listOf("কাজ", "ছুটি", "সরকারি ছুটি", "অনুপস্থিত", "সাপ্তাহিক ছুটি")
    val SHIFTS = listOf("A", "B", "Off", "General")
    val OT_HOURS = (0..24).map { it * 0.5 }
    val LEAVE_TYPES = listOf(
        "government" to "সরকারি ছুটি", "other" to "অন্যান্য ছুটি",
        "illness" to "অসুস্থতা ছুটি", "leave" to "নৈমিত্তিক ছুটি",
        "compensatory" to "কম্পেনসেটরি ছুটি", "earned" to "অর্জিত ছুটি",
        "unpaid" to "বিনা বেতন ছুটি", "umrah" to "উমরাহ হজ্জ্ব ছুটি",
        "special" to "স্পেশাল ছুটি"
    )
    val WEEKDAYS = listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি")
}
