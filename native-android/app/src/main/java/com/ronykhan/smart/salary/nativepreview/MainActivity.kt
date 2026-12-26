package com.ronykhan.smart.salary.nativepreview

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageMigrationRunner
import com.rony.khan.smart.salary.nativepreview.data.remote.NativeApiDependencies
import com.rony.khan.smart.salary.nativepreview.data.remote.SyncOutboxWorkScheduler
import com.rony.khan.smart.salary.nativepreview.ui.SmartSalaryAuthScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val apiDependencies by lazy { NativeApiDependencies(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmartSalaryAuthScreen(
                repository = apiDependencies.authRepository,
                attendanceRepository = apiDependencies.attendanceRepository
            )
        }
        SyncOutboxWorkScheduler.schedulePeriodic(applicationContext)
        SyncOutboxWorkScheduler.scheduleNow(applicationContext)
        lifecycleScope.launch {
            runCatching {
                LegacyStorageMigrationRunner.from(applicationContext).runIfAvailable()
            }.onSuccess { outcome ->
                Log.i("SmartSalaryMigration", "Legacy storage migration state: $outcome")
            }.onFailure { error ->
                Log.e(
                    "SmartSalaryMigration",
                    "Legacy storage migration is not verified; source snapshot is retained.",
                    error
                )
            }
        }
    }
}
