package com.ronykhan.core.brand

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** দুই অ্যাপের মালিকানা/ট্রেডমার্ক পরিচিতি — এক জায়গা থেকে, যাতে লেখা না বদলায়। */
object Brand {
    const val OWNER_NAME = "আব্দুর রহিম খান"
    const val OWNER_NAME_EN = "Abdur Rahim Khan (Roni)"
    const val COPYRIGHT = "© আব্দুর রহিম খান"
    const val SMART_SALARY_NAME = "Smart Salary"
    const val SMART_SALARY_APPLICATION_ID = "com.ronykhan.smart.salary"
    const val TAQWA_NAME = "তাকওয়া"
    // প্রস্তাবিত — মালিকের চূড়ান্ত নিশ্চিতকরণ বাকি।
    const val TAQWA_APPLICATION_ID_PROPOSED = "com.ronykhan.taqwa"

    fun ownershipLine(appName: String): String =
        "$appName — মালিক ও ট্রেডমার্ক ধারক: $OWNER_NAME ($OWNER_NAME_EN)"
}

/** About/পরিচিতি স্ক্রিন খসড়া — দুই অ্যাপেই একই কাঠামো, নিজ নিজ নামসহ। */
@Composable
fun AboutScreen(appName: String, tagline: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        Text(appName, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(tagline, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Text(Brand.ownershipLine(appName), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "এই অ্যাপের নাম, লোগো ও ট্রেডমার্ক মালিকের সম্পত্তি; " +
                "অনুমতি ছাড়া ব্যবহার করা যাবে না।",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
        Text(Brand.COPYRIGHT, style = MaterialTheme.typography.bodyMedium)
    }
}
