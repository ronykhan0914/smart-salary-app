package com.ronykhan.smart.salary.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ronykhan.smart.salary.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** থিম পছন্দ — Theme Studio-র ১২টি (AccountScreens.APP_THEME_CHOICES) +
 *  পুরোনো dark/light। সেটিংস থেকে বদলালে সব স্ক্রিনে সঙ্গে সঙ্গে কার্যকর।
 *  Bg/Card/Mint ইত্যাদি getter ThemeState.name (snapshot state) পড়ে, তাই
 *  composition-এ পড়া হলেই থিম বদলে recompose হয়। */
object ThemeState {
    var name by mutableStateOf("emerald")
}

data class Palette(val bg: Color, val card: Color, val line: Color,
                   val mint: Color, val mint2: Color,
                   val textMain: Color, val textMuted: Color)

/* paletteFor প্রতিটি রঙ-getter-এ ডাকা হয় (Bg/Card/Mint…), তাই শেষ ফল
 * cache করা — নইলে প্রতিটি recompose-এ শত শত Palette/Color তৈরি হয়।
 * শুধু main thread থেকে ডাকা হয় (composition)। */
private var cachedPaletteName: String? = null
private var cachedPalette: Palette? = null

fun paletteFor(name: String): Palette {
    cachedPalette?.let { if (cachedPaletteName == name) return it }
    val palette = buildPalette(name)
    cachedPaletteName = name
    cachedPalette = palette
    return palette
}

private fun buildPalette(name: String): Palette = when (name) {
    // ডার্ক: নিরপেক্ষ কালো-ধূসর
    "dark" -> Palette(Color(0xFF0A0A0A), Color(0xFF1A1A1A), Color(0xFF3A3A3A),
        Color(0xFF39E98B), Color(0xFF28D878), Color(0xFFF5F5F5), Color(0xFFBDBDBD))
    // লাইট: সাদা পটভূমি, গাঢ় সবুজ লেখা
    "light" -> Palette(Color(0xFFF4FAF6), Color(0xFFFFFFFF), Color(0xFFB9D8C4),
        Color(0xFF0B6B3A), Color(0xFF128A4C), Color(0xFF10231A), Color(0xFF4A6355))
    // ===== Theme Studio-র ১২টি থিম (APP_THEME_CHOICES-এর রঙ হুবহু) =====
    // ওখানে gold ক্ষেত্র = মূল --gold (এখানে mint), mint ক্ষেত্র = mint2,
    // tx = textMain, mt = textMuted।
    "ocean" -> Palette(Color(0xFF03090C), Color(0xFF0B2024), Color(0xFF24515A),
        Color(0xFF4FD5BD), Color(0xFF32BBA4), Color(0xFFF4FFFD), Color(0xFFB8D8D2))
    "amethyst" -> Palette(Color(0xFF08050D), Color(0xFF1A1025), Color(0xFF50376A),
        Color(0xFFB38BE0), Color(0xFF9B77CB), Color(0xFFFCF8FF), Color(0xFFC9BDD5))
    "ruby" -> Palette(Color(0xFF0D0507), Color(0xFF281016), Color(0xFF69313E),
        Color(0xFFDB6A80), Color(0xFFC64D68), Color(0xFFFFF8F9), Color(0xFFD9C0C5))
    "arctic" -> Palette(Color(0xFF030B0C), Color(0xFF0D2224), Color(0xFF286064),
        Color(0xFF59C9C1), Color(0xFF39B7AA), Color(0xFFF4FFFF), Color(0xFFB9D4D2))
    "sapphire" -> Palette(Color(0xFF04070E), Color(0xFF101A2C), Color(0xFF344E78),
        Color(0xFF679DE0), Color(0xFF4F86CE), Color(0xFFF7FAFF), Color(0xFFBDC8D8))
    "crimson" -> Palette(Color(0xFF0C0507), Color(0xFF251016), Color(0xFF62303A),
        Color(0xFFD45E6E), Color(0xFFB94A5B), Color(0xFFFFF8F8), Color(0xFFD8C0C2))
    "forest" -> Palette(Color(0xFF030906), Color(0xFF102016), Color(0xFF31583C),
        Color(0xFF62B87A), Color(0xFF4B9C66), Color(0xFFF7FFF8), Color(0xFFBFD0C1))
    "copper" -> Palette(Color(0xFF0A0705), Color(0xFF24170F), Color(0xFF68442B),
        Color(0xFFC98250), Color(0xFFA9673C), Color(0xFFFFFAF5), Color(0xFFD7C7B7))
    "glacier" -> Palette(Color(0xFF03080D), Color(0xFF101E2A), Color(0xFF31516B),
        Color(0xFF71B5DC), Color(0xFF4C91B9), Color(0xFFF7FBFF), Color(0xFFC1CED8))
    "plum" -> Palette(Color(0xFF09050C), Color(0xFF211327), Color(0xFF5C3B67),
        Color(0xFFB28BC8), Color(0xFF936CA8), Color(0xFFFFF9FF), Color(0xFFD0C0D4))
    "graphite" -> Palette(Color(0xFF050809), Color(0xFF111A1B), Color(0xFF344B49),
        Color(0xFF8BD8BD), Color(0xFF56B99B), Color(0xFFF4FBF8), Color(0xFFB9D1C9))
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
    MaterialTheme(colorScheme = scheme) {
        // মূল অ্যাপের মতো সব সাধারণ লেখায় Noto Sans Bengali; যেখানে
        // fontFamily স্পষ্ট দেওয়া আছে (SerifBn) সেটাই প্রাধান্য পাবে।
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = SansBn),
            content = content)
    }
}

/* ===== মূল অ্যাপের (index.html) নির্দিষ্ট রঙ — হোম/splash হুবহু রাখতে =====
 * পরিচিতি কার্ড: আরবি #96eebb, বাংলা বিসমিল্লাহ #78e9a7, সালাম #9eefc0,
 * নামের গ্রেডিয়েন্ট #cbf6dd→#5de596→#c6f6da, পদবি #8bc8a4, নির্দেশ #6eb58c।
 * টাইল আইকন #73e8a4, শিরোনাম #75e8a5, গ্রাফ #5be494/#74e8a4/#8decb5,
 * সোনালি #d6ad54 / #f1d58a (Admin Support সীমানা #a98135)। */
val Gold = Color(0xFFD6AD54)
val GoldLight = Color(0xFFF1D58A)
val ArabicGreen = Color(0xFF96EEBB)
val BismillahGreen = Color(0xFF78E9A7)
val SalamGreen = Color(0xFF9EEFC0)
val NameGreenMid = Color(0xFF5DE596)
val TileIconGreen = Color(0xFF73E8A4)
val HeadingGreen = Color(0xFF75E8A5)

/** মূল অ্যাপে শিরোনাম/আরবি-বাংলা লাইনে 'Noto Serif Bengali', বাকিতে
 *  'Noto Sans Bengali'। ফন্ট ফাইল res/font-এ আছে (Noto, OFL লাইসেন্স,
 *  Regular+Bold)। আরবি অক্ষর এই ফন্টে নেই — Android নিজে সিস্টেম
 *  ফন্টে fallback করে। */
val SerifBn = FontFamily(
    Font(R.font.noto_serif_bengali_regular),
    Font(R.font.noto_serif_bengali_bold, FontWeight.Bold))
val SansBn = FontFamily(
    Font(R.font.noto_sans_bengali_regular),
    Font(R.font.noto_sans_bengali_bold, FontWeight.Bold))

/** হোমের radial পটভূমি হুবহু:
 *  radial-gradient(ellipse at 50% -15%, #17482c, #07180e 42%, #030806 82%) */
private val HOME_RADIAL_STOPS = arrayOf(
    0.0f to Color(0xFF17482C),
    0.42f to Color(0xFF07180E),
    0.82f to Color(0xFF030806),
    1.0f to Color(0xFF030806)
)

fun Modifier.homeRadialBackground(): Modifier = drawBehind {
    drawRect(
        Brush.radialGradient(
            colorStops = HOME_RADIAL_STOPS,
            center = Offset(size.width * 0.5f, size.height * -0.15f),
            radius = size.width * 1.35f
        )
    )
}

/** ব্যাকগ্রাউন্ড pattern/design পছন্দ (মূল ss_background_pattern_<account>
 *  + ss-bg-design)। Settings বদলালে ThemeState বদলায়, ফলে appBackground
 *  সঙ্গে সঙ্গে নতুন নকশায় recompose হয় — শুধু সংরক্ষণ নয়, রেন্ডারেও প্রয়োগ। */
object BackgroundState {
    var pattern by mutableStateOf("emerald")
    var design by mutableStateOf("emerald")
}


/**
 * মূল body[data-ss-bg-pattern] + body[data-bg-design] রেন্ডার:
 * pattern অনুযায়ী radial glow (emerald/gold/arch) বা তারার বিন্দু (night),
 * design অনুযায়ী নিচের mosque glow রঙ। থিমের bg/card রঙ অনুসরণ করে।
 */
fun Modifier.appBackground(): Modifier = drawBehind {
    val p = paletteFor(ThemeState.name)
    drawRect(Brush.linearGradient(listOf(p.bg, p.card, p.bg)))
    val glow = when (validBgDesign(BackgroundState.design)) {
        "gold" -> Color(0xFFD4AF37)
        "night" -> Color(0xFF3B82F6)
        "teal" -> Color(0xFF14B8A6)
        "violet" -> Color(0xFFA855F7)
        else -> Color(0xFF22C55E)
    }
    // design: নিচে হালকা mosque glow (মূল ::before, opacity ~.12-.16)
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, glow.copy(alpha = 0.16f)),
            startY = size.height * 0.68f, endY = size.height))
    when (validBgPattern(BackgroundState.pattern)) {
        "gold" -> drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFD6AD54).copy(alpha = 0.20f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height),
                radius = size.width * 0.9f),
            radius = size.width * 0.9f,
            center = Offset(size.width * 0.5f, size.height))
        "night" -> {
            // মূল night pattern: দুই তারা-বিন্দু + গাঢ় আভা
            drawCircle(Color(0xFFD6AD54).copy(alpha = 0.55f), 2.2f,
                Offset(size.width * 0.15f, size.height * 0.15f))
            drawCircle(p.mint.copy(alpha = 0.45f), 2.2f,
                Offset(size.width * 0.78f, size.height * 0.30f))
            drawCircle(Color.White.copy(alpha = 0.35f), 1.6f,
                Offset(size.width * 0.55f, size.height * 0.08f))
            drawCircle(Color.White.copy(alpha = 0.30f), 1.6f,
                Offset(size.width * 0.32f, size.height * 0.42f))
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF1D4C83).copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width),
                radius = size.width, center = Offset(size.width * 0.5f, 0f))
        }
        "arch" -> {
            // মূল arch: নিচে gold + উপরে mint ellipse আভা
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFD6AD54).copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 1.15f),
                    radius = size.width),
                radius = size.width,
                center = Offset(size.width * 0.5f, size.height * 1.15f))
            drawCircle(
                Brush.radialGradient(
                    listOf(p.mint.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.5f, -size.height * 0.15f),
                    radius = size.width),
                radius = size.width,
                center = Offset(size.width * 0.5f, -size.height * 0.15f))
        }
        else -> drawCircle(
            Brush.radialGradient(
                listOf(p.mint.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height),
                radius = size.width * 0.9f),
            radius = size.width * 0.9f,
            center = Offset(size.width * 0.5f, size.height))
    }
}

/**
 * ছোট/বড় স্ক্রিনে গ্রিড কলাম (WindowSizeClass): খুব সরু ফোনে ১,
 * সাধারণ ফোনে (Compact) মূল ওয়েবের মতো ২, Medium-এ ৩, Expanded-এ ৪।
 * নির্দিষ্ট chunked(2) সব প্রস্থে চাপা/ফাঁকা হতো (parity audit 7.2)।
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
fun adaptiveGridColumns(width: Dp, height: Dp = 800.dp): Int {
    if (width < 300.dp) return 1
    val safeHeight = if (height.value.isInfinite()) 800.dp else height
    return when (WindowSizeClass.calculateFromSize(
        DpSize(width, safeHeight)).widthSizeClass) {
        WindowWidthSizeClass.Compact -> 2
        WindowWidthSizeClass.Medium -> 3
        else -> 4
    }
}

/** বর্তমান জায়গার প্রস্থ অনুযায়ী কলাম সংখ্যা দিয়ে content আঁকে। */
@Composable
fun AdaptiveGrid(spacing: Dp = 10.dp,
                 content: @Composable (columns: Int) -> Unit) {
    BoxWithConstraints {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            content(adaptiveGridColumns(maxWidth, maxHeight))
        }
    }
}
