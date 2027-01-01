package com.ronykhan.smartsalary.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ronykhan.core.brand.AboutScreen
import com.ronykhan.core.brand.Brand

/**
 * Batch 1 navigation খোলস। বিদ্যমান স্ক্রিনগুলো এখনো যৌথ :app মডিউলে চলমান;
 * route ভাগ অনুযায়ী (native/TWO-APPS-SPLIT.md) পরের ব্যাচগুলোতে এখানে বসবে।
 * কোনো ফিচার বাদ দেওয়া হয়নি।
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Shell() } }
    }
}

private val ROUTES = listOf(
        "হোম",
        "হাজিরা",
        "বেতন",
        "পে-স্লিপ",
        "পরিচিতি",
)

@Composable
private fun Shell() {
    var selected by remember { mutableStateOf(ROUTES.first()) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(Brand.SMART_SALARY_NAME, style = MaterialTheme.typography.headlineSmall)
        Row(Modifier.padding(vertical = 12.dp)) {
            ROUTES.forEach { route ->
                Button(
                    onClick = { selected = route },
                    modifier = Modifier.padding(end = 8.dp),
                ) { Text(route) }
            }
        }
        if (selected == "পরিচিতি") {
            AboutScreen(appName = Brand.SMART_SALARY_NAME, tagline = "বেতন হিসাব, হাজিরা, ওভারটাইম ও পে-স্লিপ")
        } else {
            Text(
                "$selected — এই অংশের বিদ্যমান স্ক্রিন পরের ব্যাচে এখানে বসবে; " +
                    "ততদিন যৌথ অ্যাপে আগের মতোই চলবে।",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(Brand.COPYRIGHT, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
