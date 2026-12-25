package com.rony.khan.smart.salary.nativepreview.data.local

import android.content.Context
import androidx.room.Room

/** Central Room factory. All schema upgrades are explicit and non-destructive. */
object SmartSalaryDatabaseProvider {
    @Volatile
    private var instance: SmartSalaryDatabase? = null

    fun get(context: Context): SmartSalaryDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                SmartSalaryDatabase::class.java,
                "smart_salary_native.db"
            )
                .addMigrations(SmartSalaryDatabase.MIGRATION_1_2, SmartSalaryDatabase.MIGRATION_2_3, SmartSalaryDatabase.MIGRATION_3_4, SmartSalaryDatabase.MIGRATION_4_5)
                .build()
                .also { instance = it }
        }
}
