package com.ronykhan.smart.salary.nativepreview

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageMigrationRunner
import com.rony.khan.smart.salary.nativepreview.data.remote.SyncOutboxWorkScheduler
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmartSalaryNativePreview() }
        SyncOutboxWorkScheduler.schedulePeriodic(applicationContext)
        SyncOutboxWorkScheduler.scheduleNow(applicationContext)
        lifecycleScope.launch {
            runCatching {
                LegacyStorageMigrationRunner.from(applicationContext).runIfAvailable()
            }.onSuccess { outcome ->
                Log.i("SmartSalaryMigration", "Legacy storage migration state: $outcome")
            }.onFailure { error ->
                Log.e("SmartSalaryMigration", "Legacy storage migration is not verified; source snapshot is retained.", error)
            }
        }
    }
}

private data class MigrationArea(val title: String, val detail: String)

private val migrationAreas = listOf(
    MigrationArea("বেতন হিসাব", "বর্তমান হিসাবের সূত্র ও রেকর্ড যাচাই সাপেক্ষে Native migration"),
    MigrationArea("পে-স্লিপ", "বিদ্যমান PDF, শেয়ার ও থিমের সমতা যাচাই সাপেক্ষে"),
    MigrationArea("নামাজ ও অ্যালার্ম", "GPS, সঠিক সময়, Full-screen alarm ও permission আলাদা করে যাচাই সাপেক্ষে"),
    MigrationArea("ডেটাবেজ ও ব্যাকএন্ড", "বর্তমান Render API ও ব্যবহারকারীর ডেটা অক্ষত রেখে সংযোগ"),
    MigrationArea("সেটিংস ও থিম", "অনুমোদিত মূল ডিজাইন এবং ব্যবহারকারীর পছন্দ সংরক্ষণ")
)

@Composable
private fun SmartSalaryNativePreview() {
    val forest = Color(0xFF0B2117)
    val gold = Color(0xFFE5C15B)
    MaterialTheme(colorScheme = darkColorScheme(
        primary = gold,
        background = forest,
        surface = Color(0xFF153626),
        onPrimary = Color(0xFF102015),
        onBackground = Color(0xFFF5F2E8),
        onSurface = Color(0xFFF5F2E8)
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = forest) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 28.dp)) {
                    Text("SMART SALARY", color = gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Native Android Preview",
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        "Kotlin • Jetpack Compose",
                        color = Color(0xFFC7D3C9),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF3B321C))
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("মাইগ্রেশন ভিত্তি তৈরি", color = gold, fontWeight = FontWeight.Bold)
                                Text(
                                    "এটি Native UI ও Build Pipeline-এর প্রাথমিক প্রিভিউ। পূর্ণ অ্যাপের ফিচার এখনো যুক্ত হয়নি।",
                                    color = Color.White,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                    items(migrationAreas) { area ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF153626))
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(area.title, color = gold, fontWeight = FontWeight.SemiBold)
                                Text(area.detail, color = Color(0xFFE3E9E3), modifier = Modifier.padding(top = 5.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
