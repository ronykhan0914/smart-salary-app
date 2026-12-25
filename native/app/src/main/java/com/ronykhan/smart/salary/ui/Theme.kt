package com.ronykhan.smart.salary.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** থিম পছন্দ (emerald/dark/light) — সেটিংস থেকে বদলালে সব স্ক্রিনে সঙ্গে সঙ্গে কার্যকর।
 *  Bg/Card/Mint ইত্যাদি getter ThemeState.name (snapshot state) পড়ে, তাই
 *  composition-এ পড়া হলেই থিম বদলে recompose হয়। */
object ThemeState {
    var name by mutableStateOf("emerald")
}

data class Palette(val bg: Color, val card: Color, val line: Color,
                   val mint: Color, val mint2: Color,
                   val textMain: Color, val textMuted: Color)

fun paletteFor(name: String): Palette = when (name) {
    // ডার্ক: নিরপেক্ষ কালো-ধূসর
    "dark" -> Palette(Color(0xFF0A0A0A), Color(0xFF1A1A1A), Color(0xFF3A3A3A),
        Color(0xFF39E98B), Color(0xFF28D878), Color(0xFFF5F5F5), Color(0xFFBDBDBD))
    // লাইট: সাদা পটভূমি, গাঢ় সবুজ লেখা
    "light" -> Palette(Color(0xFFF4FAF6), Color(0xFFFFFFFF), Color(0xFFB9D8C4),
        Color(0xFF0B6B3A), Color(0xFF128A4C), Color(0xFF10231A), Color(0xFF4A6355))
    // এমারল্ড (ডিফল্ট): বিদ্যমান থিমের রঙ হুবহু
    // (index.html --bg/--card/--line/--gold/--mint)
    else -> Palette(Color(0xFF030806), Color(0xFF0B1B11), Color(0xFF245B39),
        Color(0xFF39E98B), Color(0xFF28D878), Color(0xFFF7FFF9), Color(0xFFB7D5C1))
}

val Bg: Color get() = paletteFor(ThemeState.name).bg
val Card: Color get() = paletteFor(ThemeState.name).card
val Line: Color get() = paletteFor(ThemeState.name).line
val Mint: Color get() = paletteFor(ThemeState.name).mint
val Mint2: Color get() = paletteFor(ThemeState.name).mint2
val TextMain: Color get() = paletteFor(ThemeState.name).textMain
val TextMuted: Color get() = paletteFor(ThemeState.name).textMuted

@Composable
fun SmartSalaryTheme(content: @Composable () -> Unit) {
    val p = paletteFor(ThemeState.name)
    val scheme = if (ThemeState.name == "light") lightColorScheme(
        primary = p.mint, secondary = p.mint2, background = p.bg,
        surface = p.card, onBackground = p.textMain, onSurface = p.textMain,
        outline = p.line
    ) else darkColorScheme(
        primary = p.mint, secondary = p.mint2, background = p.bg,
        surface = p.card, onBackground = p.textMain, onSurface = p.textMain,
        outline = p.line
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
