package com.ronykhan.taqwa.ui

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.ronykhan.taqwa.BuildConfig
import com.ronykhan.taqwa.R
import com.ronykhan.taqwa.data.ShellState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * শুরুর ইন্টারফেস — অনুমোদিত ডেমো v4 হুবহু:
 * বিসমিল্লাহ বাম থেকে, সালাম ডান থেকে, গোল লোগো উপর থেকে পড়ে বাউন্স
 * (মোট ৪.৩৫ সেকেন্ড), রনির অডিও একই মুহূর্তে শুরু ও শেষ, সম্পাদকের
 * ছবি ও নাম নিচে। প্রথমবার শেষে সম্মতির টিক বক্সসহ Google লগইন প্যানেল;
 * পরের বার সরাসরি হোম। "শুরু করুন" বাটন নেই।
 */
@Composable
fun StartScreen(state: ShellState, onFinished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var showPanel by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var legalDoc by remember { mutableStateOf<String?>(null) }

    // রনির অডিও (৪.৩৫ সেকেন্ড) — লোগো অ্যানিমেশনের সঙ্গে একই মুহূর্তে শুরু।
    DisposableEffect(Unit) {
        val player = runCatching {
            MediaPlayer.create(context, R.raw.subhanallah)?.apply { start() }
        }.getOrNull()
        onDispose {
            runCatching {
                if (player?.isPlaying == true) player.stop()
                player?.release()
            }
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 4350, easing = LinearEasing))
        if (state.onboarded) {
            onFinished()
        } else {
            showPanel = true
        }
    }

    // অ্যানিমেশনের মান composition-এ পড়া হয় না — প্রতিটি অংশের
    // graphicsLayer lambda-তে (draw phase) পড়া হয়, তাই ৪.৩৫ সেকেন্ড
    // ধরে পুরো স্ক্রিন প্রতি frame-এ recompose হয় না। দৃশ্য হুবহু একই।
    fun fadeAt(progressValue: Float, start: Float, duration: Float = 1f): Float =
        ((progressValue * 4.35f - start) / duration).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF14532D), Color(0xFF081E11), Color(0xFF04120A)),
                        center = Offset(size.width * 0.5f, size.height * 0.16f),
                        radius = size.maxDimension * 0.8f
                    )
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // বিসমিল্লাহ — বাম থেকে
            Text(
                text = "বিসমিল্লাহির রাহমানির রাহিম",
                color = Color(0xFFF3D98B),
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 31.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val f = fadeAt(progress.value, 0.05f)
                    alpha = f
                    translationX = -120.dp.toPx() * (1f - f)
                }
            )
            Spacer(Modifier.height(6.dp))
            // সালাম — ডান থেকে
            Text(
                text = "আসসালামু আলাইকুম ওয়ারাহমাতুল্লাহি ওয়াবারাকাতুহু",
                color = Color(0xFF7EE2A8),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val f = fadeAt(progress.value, 0.55f)
                    alpha = f
                    translationX = 120.dp.toPx() * (1f - f)
                }
            )
            Spacer(Modifier.height(26.dp))

            // গোল লোগো — drop-bounce (ডেমোর keyframe হুবহু)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val p = progress.value
                        translationY = logoBounceY(p).dp.toPx()
                        alpha = (p / 0.38f).coerceIn(0f, 1f)
                        val scale = 0.85f + 0.15f * (p / 0.38f).coerceIn(0f, 1f)
                        scaleX = scale
                        scaleY = scale
                    }
                    .size(150.dp)
                    .shadow(24.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF0E3A20), Color(0xFF061A0E))
                        )
                    )
                    .border(3.dp, Color(0xFFD9C27A), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.taqwa_logo),
                    contentDescription = "তাকওয়া লোগো",
                    modifier = Modifier.fillMaxWidth(0.88f),
                    contentScale = ContentScale.Fit
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "অন্তরে প্রশান্তি, আল্লাহর সন্তুষ্টি অর্জন",
                color = Color(0xFFD9C27A),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val f = fadeAt(progress.value, 2.6f)
                    alpha = f
                    translationY = 16.dp.toPx() * (1f - f)
                }
            )

            // প্রগ্রেস বার — অডিও/অ্যানিমেশনের সঙ্গে ৪.৩৫ সেকেন্ডে পূর্ণ
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFF123D24))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = progress.value
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF6EE7A0), Color(0xFFD9C27A))
                            )
                        )
                )
            }

            Spacer(Modifier.height(28.dp))
            // সম্পাদক সারি
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer {
                    val f = fadeAt(progress.value, 3.2f)
                    alpha = f
                    translationY = 16.dp.toPx() * (1f - f)
                }
            ) {
                Image(
                    painter = painterResource(R.drawable.editor_roni),
                    contentDescription = "সম্পাদকের ছবি",
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .border(3.dp, Color(0xFF5CD990), CircleShape),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("সম্পাদক", color = Color(0xFF9FD8B4), fontSize = 12.sp)
                    Text(
                        "আব্দুর রহিম খান (রনি)",
                        color = Color(0xFFF3D98B),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (showPanel) {
                Spacer(Modifier.height(30.dp))
                LoginPanel(
                    consent = consent,
                    onConsentChange = { consent = it },
                    message = message,
                    onTerms = { legalDoc = "terms-bn.txt" },
                    onPrivacy = { legalDoc = "privacy-bn.txt" },
                    onGoogle = {
                        scope.launch {
                            message = googleSignIn(context, state)
                            if (message.isEmpty()) {
                                state.markOnboarded()
                                onFinished()
                            }
                        }
                    },
                    onLater = {
                        state.markOnboarded()
                        onFinished()
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    legalDoc?.let { assetName ->
        LegalDialog(assetName = assetName, onClose = { legalDoc = null })
    }
}

/** ডেমোর drop keyframe: 0% -340, 38% 0, 50% -46, 62% 0, 72% -22, 82% 0, 90% -9, 100% 0 (dp)। */
private fun logoBounceY(p: Float): Float {
    val keys = listOf(
        0f to -340f, 0.38f to 0f, 0.50f to -46f, 0.62f to 0f,
        0.72f to -22f, 0.82f to 0f, 0.90f to -9f, 1f to 0f
    )
    for (i in 0 until keys.size - 1) {
        val (x0, y0) = keys[i]
        val (x1, y1) = keys[i + 1]
        if (p in x0..x1) {
            val f = if (x1 == x0) 0f else (p - x0) / (x1 - x0)
            // cubic-bezier(.28,.84,.42,1)-এর কাছাকাছি ease-out
            val eased = 1f - (1f - f) * (1f - f) * (1f - f)
            return y0 + (y1 - y0) * eased
        }
    }
    return 0f
}

@Composable
private fun LoginPanel(
    consent: Boolean,
    onConsentChange: (Boolean) -> Unit,
    message: String,
    onTerms: () -> Unit,
    onPrivacy: () -> Unit,
    onGoogle: () -> Unit,
    onLater: () -> Unit
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        rise.animateTo(1f, tween(durationMillis = 700, easing = LinearEasing))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = rise.value
                translationY = 46.dp.toPx() * (1f - rise.value)
            }
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xD914532D), Color(0xEB081E11))
                )
            )
            .border(1.dp, Color(0xFF2C804F), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(Color(0x29D9C27A))
                .border(1.dp, Color(0xFFD9C27A), RoundedCornerShape(99.dp))
                .padding(horizontal = 12.dp, vertical = 3.dp)
        ) {
            Text(
                "Google লগইন ঐচ্ছিক",
                color = Color(0xFFF3D98B),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(Modifier.height(14.dp))

        // Google দিয়ে শুরু করুন — টিক না দিলে disabled
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (consent) 1f else 0.38f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.verticalGradient(listOf(Color.White, Color(0xFFEEF7F0)))
                )
                .clickable(enabled = consent) { onGoogle() }
                .padding(horizontal = 18.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.ic_google_g),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Google দিয়ে শুরু করুন",
                color = Color(0xFF17301F),
                fontSize = 16.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = consent,
                onCheckedChange = onConsentChange,
                colors = CheckboxDefaults.colors(checkedColor = Color(0xFF16A34A))
            )
            val consentText = buildAnnotatedString {
                append("আপনি ")
                withStyle(
                    SpanStyle(
                        color = Color(0xFF7EE2A8),
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Bold
                    )
                ) { append("Terms & Service") }
                append(" ও ")
                withStyle(
                    SpanStyle(
                        color = Color(0xFF7EE2A8),
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Bold
                    )
                ) { append("Privacy Policy") }
                append(" - সম্মতি দিচ্ছেন।")
            }
            Text(
                text = consentText,
                color = Color(0xFFD8F5E2),
                fontSize = 13.5.sp,
                lineHeight = 22.sp,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            TextButton(onClick = onTerms) {
                Text("Terms & Service পড়ুন", color = Color(0xFF7EE2A8), fontSize = 12.5.sp)
            }
            TextButton(onClick = onPrivacy) {
                Text("Privacy Policy পড়ুন", color = Color(0xFF7EE2A8), fontSize = 12.5.sp)
            }
        }

        // পরে লগইন করুন — টিক না দিলে disabled
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (consent) 1f else 0.35f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.5.dp, Color(0xFF2C804F), RoundedCornerShape(16.dp))
                .clickable(enabled = consent) { onLater() }
                .padding(horizontal = 18.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "পরে লগইন করুন",
                color = Color(0xFF9FD8B4),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                message,
                color = Color(0xFFF3D98B),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Android-এর আসল Google সাইন-ইন (Credential Manager)। Web client ID
 * সেটআপ না থাকলে ভুয়া সাইন-ইন নয় — স্পষ্ট বার্তা ফেরত দেয়।
 * সফল হলে খালি string, ব্যর্থ হলে বাংলা বার্তা।
 */
suspend fun googleSignIn(context: android.content.Context, state: ShellState): String {
    val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
    if (clientId.isBlank()) {
        return "Google লগইন এখনো সেটআপ হয়নি। “পরে লগইন করুন” দিয়ে এখনই শুরু করতে পারবেন; " +
            "লগইন ছাড়াই অ্যাপের সব মূল সুবিধা চলবে।"
    }
    return try {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val result = CredentialManager.create(context).getCredential(context, request)
        val credential = GoogleIdTokenCredential.createFrom(result.credential.data)
        state.setGoogleAccount(
            name = credential.displayName ?: "",
            email = credential.id,
            photoUri = credential.profilePictureUri?.toString() ?: ""
        )
        ""
    } catch (e: GetCredentialException) {
        "Google লগইন সম্পন্ন হয়নি। আবার চেষ্টা করুন, অথবা “পরে লগইন করুন” দিয়ে শুরু করুন।"
    } catch (e: Exception) {
        "Google লগইনে সমস্যা হয়েছে। “পরে লগইন করুন” দিয়ে শুরু করতে পারবেন।"
    }
}

/** শর্তাবলি/গোপনীয়তা নীতি — assets-এর খসড়া লেখা হুবহু দেখায়। */
@Composable
fun LegalDialog(assetName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val text = remember(assetName) {
        runCatching {
            context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse { "লেখাটি এখন পাওয়া যাচ্ছে না।" }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                if (assetName.startsWith("terms")) "Terms & Service" else "Privacy Policy",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Text(
                text,
                fontSize = 13.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier
                    .height(420.dp)
                    .verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text("বন্ধ করুন") }
        }
    )
}
