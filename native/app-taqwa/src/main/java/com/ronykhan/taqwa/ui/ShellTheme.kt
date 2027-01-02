package com.ronykhan.taqwa.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.ronykhan.taqwa.data.ThemeMode
import com.ronykhan.taqwa.feature.ui.SansBn
import com.ronykhan.taqwa.feature.ui.ThemeState

/**
 * অনুমোদিত হোম ডেমো v6-এর emerald/gold রঙ হুবহু (design spec §১)।
 * লাইট/ডার্ক দুটোতেই প্রধান emerald/gold একই, পটভূমি/কার্ড/লেখা বদলায়।
 */
data class ShellPalette(
    val dark: Boolean,
    val em: Color = Color(0xFF065F46),
    val em2: Color = Color(0xFF047857),
    val em3: Color = Color(0xFF10B981),
    val gold: Color = Color(0xFFD4AF37),
    val gold2: Color = Color(0xFFF3D97B),
    val bg: Color,
    val card: Color,
    val ink: Color,
    val mut: Color,
    val line: Color,
    val chip: Color,
    val nav: Color
) {
    /** সক্রিয় nav/ট্রেডমার্ক/বড় সংখ্যার রঙ: light-এ em2, dark-এ gold2। */
    val active: Color get() = if (dark) gold2 else em2
}

val LightPalette = ShellPalette(
    dark = false,
    bg = Color(0xFFEEF6F1), card = Color(0xFFFFFFFF), ink = Color(0xFF0B2E23),
    mut = Color(0xFF5B7A6E), line = Color(0xFFDCEBE2), chip = Color(0xFFE3F2E9),
    nav = Color(0xFFFFFFFF)
)

val DarkPalette = ShellPalette(
    dark = true,
    bg = Color(0xFF04150F), card = Color(0xFF0A241B), ink = Color(0xFFE8F5EE),
    mut = Color(0xFF9FC4B2), line = Color(0xFF173D2E), chip = Color(0xFF103527),
    nav = Color(0xFF071C14)
)

val LocalShellPalette = staticCompositionLocalOf { LightPalette }

/** বর্তমান প্যালেট (composition-এর ভিতরে)। */
val shellPalette: ShellPalette
    @Composable get() = LocalShellPalette.current

/**
 * খোলসের থিম। Feature স্ক্রিনগুলো তাদের নিজস্ব ThemeState প্যালেট ব্যবহার করে,
 * তাই লাইট/ডার্ক অনুযায়ী সেটাও মিলিয়ে দেওয়া হয় (light / emerald-dark),
 * যাতে feature পেজে গেলে থিম উল্টে না যায়।
 */
@Composable
fun TaqwaShellTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (dark) DarkPalette else LightPalette
    androidx.compose.runtime.SideEffect {
        ThemeState.name = if (dark) "emerald" else "light"
    }
    val scheme = if (dark) darkColorScheme(
        primary = palette.em3, secondary = palette.gold, background = palette.bg,
        surface = palette.card, onBackground = palette.ink, onSurface = palette.ink,
        outline = palette.line
    ) else lightColorScheme(
        primary = palette.em2, secondary = palette.gold, background = palette.bg,
        surface = palette.card, onBackground = palette.ink, onSurface = palette.ink,
        outline = palette.line
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalShellPalette provides palette,
            LocalTextStyle provides TextStyle(fontFamily = SansBn),
            content = content
        )
    }
}
