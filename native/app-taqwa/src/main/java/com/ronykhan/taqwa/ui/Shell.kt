package com.ronykhan.taqwa.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ronykhan.taqwa.BuildConfig
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.data.ShellState
import com.ronykhan.taqwa.feature.TaqwaCalendar
import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import com.ronykhan.taqwa.feature.ui.AlarmScreen
import com.ronykhan.taqwa.feature.ui.FeaturePanelScreen
import com.ronykhan.taqwa.feature.ui.GoalsScreen
import com.ronykhan.taqwa.feature.ui.MosquesScreen
import com.ronykhan.taqwa.feature.ui.NaflScreen
import com.ronykhan.taqwa.feature.ui.PrayerCalendarScreen
import com.ronykhan.taqwa.feature.ui.PrayerSettingsScreen
import com.ronykhan.taqwa.feature.ui.QuranScreen
import com.ronykhan.taqwa.feature.ui.RamadanScreen
import com.ronykhan.taqwa.feature.ui.TalimScreen
import com.ronykhan.taqwa.feature.ui.TaqwaScreen
import com.ronykhan.taqwa.feature.ui.TimetableScreen
import com.ronykhan.taqwa.feature.ui.WarningsScreen
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * খোলসের navigation কাঠামো।
 *
 * গন্তব্য (destination key):
 * - "tab:home" / "tab:goal" / "tab:profile" — বটম বারের তিন পেজ
 * - "tile:<routeId>" — হোম মেন্যুর ১২ টাইল (namaz, amal, qada, talim, quran,
 *   calendar, ramadan, qibla, mosque, report, alarm, settings)
 * - "sub:<featureRoute>" — feature স্ক্রিনের ভিতরের route
 *   (alarm:fajr, prayer-settings, prayer-calendar, prayer-nafl, warnings,
 *   timetable, mosques, messages, history ইত্যাদি)
 *
 * Feature composable মিল: talim→TalimScreen, quran→QuranScreen,
 * ramadan→RamadanScreen, mosque→MosquesScreen, alarm→TimetableScreen
 * (সেখান থেকে alarm:<ওয়াক্ত>→AlarmScreen), qibla→খোলসের QiblaScreen,
 * settings→PrayerSettingsScreen (মূল নামাজ সময় ও হিসাব সেটিংস)।
 * namaz/amal/qada/calendar/report টাইল
 * TaqwaScreen(db, store, initialRoute, onBack)-এর initialRoute দিয়ে
 * সরাসরি নিজ নিজ পেজে যায় (namaz/amal→daily, qada→qada,
 * calendar→calendar, report→summary); মাঝখানে feature home আসে না।
 * দৈনিক আমলের Final handoff পেজ এখনো Native-এ নেই বলে amal টাইল
 * আপাতত daily (দৈনিক নামাজের হিসাব) পেজেই যায় — ঘাটতি তালিকায় আছে।
 */
@Composable
fun TaqwaShell(
    state: ShellState,
    store: TaqwaStore,
    db: TaqwaDatabase,
    onResetAll: () -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    val stack = remember { mutableStateListOf("tab:home") }
    val destination = stack.last()
    var showLocation by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }

    fun showMessage(message: String) {
        toast = message
    }
    LaunchedEffect(toast) {
        if (toast.isNotBlank()) {
            delay(2600)
            toast = ""
        }
    }

    // নোটিফিকেশন অনুমতি (নামাজের অ্যালার্ম/দৈনিক বার্তার জন্য) — একবার চাওয়া
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun go(dest: String) {
        if (dest != destination) stack.add(dest)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    fun goTab(tab: String) {
        stack.clear()
        stack.add("tab:$tab")
    }
    fun onTile(routeId: String) {
        // সেটিংস টাইল মূল অ্যাপের নামাজ সময় ও হিসাব সেটিংসেই যায়;
        // "আমি" ট্যাব আলাদা (প্রোফাইল/ব্যাকআপ/থিম)।
        go("tile:$routeId")
    }
    fun onFeatureRoute(route: String) {
        when {
            route == "location" -> showLocation = true
            route == "prayer-qibla" -> go("tile:qibla")
            route == "daily" -> go("tile:namaz")
            route == "qada" -> go("tile:qada")
            route == "calendar" -> go("tile:calendar")
            route == "summary" || route == "reports" -> go("tile:report")
            route == "goals" -> goTab("goal")
            route == "settings" -> go("tile:settings")
            else -> go("sub:$route")
        }
    }

    BackHandler(enabled = stack.size > 1) { back() }

    val activeTab = when {
        destination == "tab:goal" -> "goal"
        destination == "tab:profile" -> "profile"
        else -> "home"
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                key(destination) {
                    ScreenTransition {
                        when {
                            destination == "tab:home" -> HomeScreen(
                                state = state, store = store, db = db,
                                onTile = ::onTile,
                                onAvatar = { goTab("profile") },
                                onLocation = { showLocation = true }
                            )
                            destination == "tab:goal" -> {
                                // লক্ষ্য: মূল অ্যাপের লক্ষ্য নির্ধারণই
                                // (featureView('goals')) — খোলসের আলাদা
                                // নিজের লক্ষ্য-কাজ সরানো হয়েছে।
                                var goalDate by remember {
                                    mutableStateOf(LocalDate.now())
                                }
                                GoalsScreen(
                                    db = db, store = store,
                                    selectedDate = goalDate,
                                    onDate = { goalDate = it },
                                    go = ::onFeatureRoute,
                                    back = { goTab("home") }
                                )
                            }
                            destination == "tab:profile" -> ProfileScreen(
                                state = state, store = store, db = db,
                                onTile = ::onTile,
                                onLocation = { showLocation = true },
                                onGoal = { goTab("goal") },
                                onResetAll = onResetAll,
                                showMessage = ::showMessage
                            )
                            destination.startsWith("tile:") -> FeatureTileScreen(
                                routeId = destination.removePrefix("tile:"),
                                store = store, db = db,
                                back = ::back,
                                onFeatureRoute = ::onFeatureRoute,
                                onLocation = { showLocation = true }
                            )
                            destination.startsWith("sub:") -> FeatureSubScreen(
                                route = destination.removePrefix("sub:"),
                                store = store, db = db,
                                back = ::back,
                                onFeatureRoute = ::onFeatureRoute
                            )
                            else -> HomeScreen(
                                state = state, store = store, db = db,
                                onTile = ::onTile,
                                onAvatar = { goTab("profile") },
                                onLocation = { showLocation = true }
                            )
                        }
                    }
                }
            }
            BottomBar(activeTab = activeTab, onTab = ::goTab)
        }

        if (toast.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 110.dp, start = 24.dp, end = 24.dp)
                    .shadow(10.dp, RoundedCornerShape(999.dp))
                    .background(Color(0xFF064E3B), RoundedCornerShape(999.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    toast, color = Color.White, fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showLocation) {
        LocationSheet(
            store = store,
            onClose = { showLocation = false },
            showMessage = ::showMessage
        )
    }
}

/** স্ক্রিন বদলের অ্যানিমেশন: fade + নিচ থেকে ৮dp ওঠা, ০.৩৫ সেকেন্ড (ডেমো হুবহু)। */
@Composable
private fun ScreenTransition(content: @Composable () -> Unit) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        anim.animateTo(1f, tween(durationMillis = 350))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // অ্যানিমেশনের মান draw phase-এ পড়া হয়: প্রতি frame-এ
            // পুরো স্ক্রিন recompose হয় না, দৃশ্য হুবহু একই।
            .graphicsLayer {
                alpha = anim.value
                translationY = (1f - anim.value) * 8.dp.toPx()
            }
    ) {
        content()
    }
}

/** বটম নেভিগেশন + ট্রেডমার্ক লাইন — সব স্ক্রিনে স্থায়ী (ডেমো হুবহু)। */
@Composable
private fun BottomBar(activeTab: String, onTab: (String) -> Unit) {
    val palette = shellPalette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp)
            .background(Brush.verticalGradient(listOf(palette.nav, palette.chip)))
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 30.dp, vertical = 6.dp)
        ) {
            BottomItem("home", "হোম", R.drawable.ic_nav_home, activeTab, Modifier.weight(1f), onTab)
            BottomItem("goal", "লক্ষ্য", R.drawable.ic_nav_goal, activeTab, Modifier.weight(1f), onTab)
            BottomItem("profile", "আমি", R.drawable.ic_nav_profile, activeTab, Modifier.weight(1f), onTab)
        }
        Text(
            // সংস্করণ build থেকে স্বয়ংক্রিয় (versionName 1.0.1 -> ১.০.১)
            "©আব্দুর রহিম খান • সংস্করণ ${bnVersion(BuildConfig.VERSION_NAME)}",
            color = palette.active,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp, bottom = 5.dp)
        )
    }
}

@Composable
private fun BottomItem(
    tab: String,
    label: String,
    iconRes: Int,
    activeTab: String,
    modifier: Modifier = Modifier,
    onTab: (String) -> Unit
) {
    val palette = shellPalette
    val active = tab == activeTab
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onTab(tab) }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = if (active) palette.active else palette.mut,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = if (active) palette.active else palette.mut,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** হোম মেন্যুর টাইল অনুযায়ী feature পেজ। */
@Composable
private fun FeatureTileScreen(
    routeId: String,
    store: TaqwaStore,
    db: TaqwaDatabase,
    back: () -> Unit,
    onFeatureRoute: (String) -> Unit,
    onLocation: () -> Unit
) {
    val today = TaqwaCalendar.today()
    when (routeId) {
        "talim" -> TalimScreen(store, today, {}, back)
        "quran" -> QuranScreen(store, today, {}, back)
        "ramadan" -> RamadanScreen(store, today, {}, back)
        "mosque" -> MosquesScreen(store, back)
        "qibla" -> QiblaScreen(store, back, onLocation)
        "alarm" -> TimetableScreen(store, onFeatureRoute, back)
        "settings" -> PrayerSettingsScreen(store, onFeatureRoute, back)
        // namaz / amal / qada / calendar / report — initialRoute দিয়ে
        // সরাসরি নিজ পেজে (শুধু route; নামাজ মেনুতে নতুন কাজ নয়)
        "namaz", "amal" -> TaqwaScreen(db, store, "daily", back)
        "qada" -> TaqwaScreen(db, store, "qada", back)
        "calendar" -> TaqwaScreen(db, store, "calendar", back)
        "report" -> TaqwaScreen(db, store, "summary", back) // সারাংশ থেকে বিস্তারিত রিপোর্ট (reports) যাওয়া যায়
        else -> TaqwaScreen(db, store, "home", back)
    }
}

/** Feature স্ক্রিনের ভিতরের route অনুযায়ী পেজ। */
@Composable
private fun FeatureSubScreen(
    route: String,
    store: TaqwaStore,
    db: TaqwaDatabase,
    back: () -> Unit,
    onFeatureRoute: (String) -> Unit
) {
    when {
        route.startsWith("alarm:") ->
            AlarmScreen(store, route.removePrefix("alarm:"), back)
        route == "prayer-settings" -> PrayerSettingsScreen(store, onFeatureRoute, back)
        route == "prayer-calendar" -> PrayerCalendarScreen(store, back)
        route == "prayer-nafl" -> NaflScreen(store, onFeatureRoute, back)
        route == "warnings" -> WarningsScreen(store, back)
        route == "timetable" -> TimetableScreen(store, onFeatureRoute, back)
        route == "mosques" -> MosquesScreen(store, back)
        route in listOf("messages", "history", "settings") ->
            FeaturePanelScreen(route, back)
        else -> TaqwaScreen(db, store, "home", back)
    }
}
