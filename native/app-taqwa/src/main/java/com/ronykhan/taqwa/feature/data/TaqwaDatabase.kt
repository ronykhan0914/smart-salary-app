package com.ronykhan.taqwa.feature.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * তাকওয়ার নিজস্ব Room ডাটাবেস — শুধু নামাজ ও কাজা রেকর্ড।
 * যৌথ অ্যাপের AppDatabase (বেতনের DailyRecordসহ) থেকে আলাদা;
 * মূল অ্যাপের ডাটাবেসে কোনো হাত দেওয়া হয়নি।
 */
@Database(
    entities = [PrayerRecord::class, QadaRecord::class],
    version = 1,
    exportSchema = false
)
abstract class TaqwaDatabase : RoomDatabase() {
    abstract fun prayerDao(): PrayerDao

    companion object {
        const val DB_NAME = "taqwa.db"

        @Volatile
        private var instance: TaqwaDatabase? = null

        fun getInstance(context: Context): TaqwaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TaqwaDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
