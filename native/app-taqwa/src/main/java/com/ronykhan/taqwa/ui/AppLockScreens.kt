package com.ronykhan.taqwa.ui

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.ronykhan.taqwa.feature.applock.AppLockStore
import com.ronykhan.taqwa.feature.applock.AttemptPolicy
import com.ronykhan.taqwa.feature.applock.LockTiming
import com.ronykhan.taqwa.feature.applock.PinHasher
import com.ronykhan.taqwa.feature.applock.PinVerifyResult
import kotlinx.coroutines.delay

/**
 * ঐচ্ছিক অ্যাপ লকের পর্দা — মালিকের নির্দেশ (2027-01-02):
 * "অ্যাপসে লক করা অপশনটা বাধ্যতামূলক রাইখো না, এটাকে স্বাধীনভাবে রাখো।
 *  ব্যবহারকারী প্রয়োজন মনে করলে এটা ব্যবহার করতে পারবে।"
 *
 * তাই: ডিফল্ট বন্ধ; "আমি" মেন্যুর সেটিংস থেকে ব্যবহারকারী নিজে চালু
 * করলেই কেবল লক পর্দা আসে। PIN সবসময় মূল বিকল্প, ফিঙ্গারপ্রিন্ট/
 * মুখ শনাক্তকরণ ঐচ্ছিক অতিরিক্ত। নামাজের অ্যালার্ম/নোটিফিকেশন এই
 * পর্দার বাইরে চলে, লকে আটকায় না।
 */

// ------------------------------------------------------------ বায়োমেট্রিক

/** ফোনে বায়োমেট্রিক ব্যবহারযোগ্য কি না; না হলে স্পষ্ট বাংলা কারণ। */
fun biometricUnavailableReason(context: android.content.Context): String? =
    when (BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    )) {
        BiometricManager.BIOMETRIC_SUCCESS -> null
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
            "এই ফোনে ফিঙ্গারপ্রিন্ট/মুখ শনাক্তকরণের সেন্সর নেই। PIN দিয়েই লক খুলতে হবে।"
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            "ফোনে এখনো ফিঙ্গারপ্রিন্ট/মুখ সেট করা নেই। ফোনের সেটিংস থেকে যোগ করে " +
                "আবার চেষ্টা করুন, অথবা PIN ব্যবহার করুন।"
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
            "বায়োমেট্রিক সেন্সর এখন পাওয়া যাচ্ছে না। PIN ব্যবহার করুন।"
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
            "ফোনের নিরাপত্তা হালনাগাদ দরকার বলে বায়োমেট্রিক চলছে না। PIN ব্যবহার করুন।"
        else -> "বায়োমেট্রিক এখন ব্যবহার করা যাচ্ছে না। PIN ব্যবহার করুন।"
    }

/** সিস্টেমের BiometricPrompt দেখানো; ব্যর্থ/বাতিল হলে PIN-এর পথ খোলা থাকে। */
fun showBiometricPrompt(
    activity: FragmentActivity,
    titleBn: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(
                result: BiometricPrompt.AuthenticationResult
            ) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // ব্যবহারকারী নিজে বাতিল করলে/“PIN ব্যবহার করুন” চাপলে বার্তা নয়।
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    onError("বায়োমেট্রিক যাচাই হয়নি। PIN দিয়ে খুলুন।")
                }
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(titleBn)
        .setSubtitle("ফিঙ্গারপ্রিন্ট বা মুখ দিয়ে যাচাই করুন")
        .setNegativeButtonText("PIN ব্যবহার করুন")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        .build()
    prompt.authenticate(info)
}

// ------------------------------------------------------------ PIN প্যাড

@Composable
private fun PinDots(length: Int) {
    val palette = shellPalette
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(PinHasher.MAX_PIN_LENGTH) { index ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                        if (index < length) palette.em2 else Color.Transparent
                    )
                    .border(1.5.dp, palette.em2, CircleShape)
            )
        }
    }
}

@Composable
private fun PinPad(
    pin: String,
    enabled: Boolean,
    onPinChange: (String) -> Unit
) {
    val palette = shellPalette
    val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "⌫")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        keys.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                if (key.isEmpty()) Color.Transparent else palette.card
                            )
                            .then(
                                if (key.isEmpty()) Modifier
                                else Modifier.border(1.5.dp, palette.line, CircleShape)
                            )
                            .clickable(enabled = enabled && key.isNotEmpty()) {
                                when (key) {
                                    "⌫" -> onPinChange(pin.dropLast(1))
                                    else -> if (pin.length < PinHasher.MAX_PIN_LENGTH) {
                                        onPinChange(pin + key)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (key == "⌫" || key.isEmpty()) key else bnDigits(key),
                            color = palette.ink,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ লক পর্দা

/**
 * লক চালু থাকলে অ্যাপ খোলার সময় এই পর্দা। PIN অথবা (চালু থাকলে)
 * বায়োমেট্রিক দিয়ে খোলে। PIN ভুলে গেলে পুনরুদ্ধার: সতর্কতাসহ সব
 * তথ্য মুছে নতুন শুরু — তথ্য ফাঁসের কোনো পথ নেই (নিচে দেখুন)।
 */
@Composable
fun AppLockGateScreen(
    store: AppLockStore,
    onUnlocked: () -> Unit,
    onWipeAllAndRestart: () -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var lockoutRemaining by remember { mutableStateOf(store.lockoutRemainingMillis()) }
    var showRecovery by remember { mutableStateOf(false) }
    var biometricTried by remember { mutableStateOf(false) }

    LaunchedEffect(lockoutRemaining) {
        if (lockoutRemaining > 0) {
            delay(500)
            lockoutRemaining = store.lockoutRemainingMillis()
        }
    }

    fun tryBiometric() {
        val reason = biometricUnavailableReason(context)
        val activity = context as? FragmentActivity
        when {
            reason != null -> message = reason
            activity == null -> message = "বায়োমেট্রিক এখন খোলা যাচ্ছে না। PIN ব্যবহার করুন।"
            else -> showBiometricPrompt(
                activity = activity,
                titleBn = "তাকওয়া খুলুন",
                onSuccess = {
                    store.onBiometricSuccess()
                    onUnlocked()
                },
                onError = { message = it }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (store.biometricEnabled && !biometricTried) {
            biometricTried = true
            tryBiometric()
        }
    }

    fun submitPin() {
        when (store.verifyPin(pin)) {
            PinVerifyResult.SUCCESS -> onUnlocked()
            PinVerifyResult.WRONG -> {
                val left = AttemptPolicy.FREE_ATTEMPTS - store.failedAttempts()
                message = "PIN মেলেনি। আবার চেষ্টা করুন।" +
                    if (left in 1..2) " আর ${bnNum(left)} বার ভুল হলে কিছুক্ষণ অপেক্ষা করতে হবে।"
                    else ""
                pin = ""
            }
            PinVerifyResult.LOCKED_OUT -> {
                lockoutRemaining = store.lockoutRemainingMillis()
                message = ""
                pin = ""
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(palette.bg, palette.chip))
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("🔒", fontSize = 44.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                "তাকওয়া লক করা আছে",
                color = palette.ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "আপনার PIN দিন" +
                    if (store.biometricEnabled) " অথবা ফিঙ্গারপ্রিন্ট/মুখ দিয়ে খুলুন" else "",
                color = palette.mut, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            PinDots(pin.length)
            Spacer(Modifier.height(14.dp))
            if (lockoutRemaining > 0) {
                val seconds = ((lockoutRemaining + 999) / 1000).toInt()
                Text(
                    "অনেকবার ভুল PIN হয়েছে। ${bnNum(seconds)} সেকেন্ড পর আবার চেষ্টা করুন।",
                    color = Color(0xFFB91C1C), fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            } else if (message.isNotBlank()) {
                Text(
                    message, color = Color(0xFFB91C1C), fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(14.dp))
            PinPad(
                pin = pin,
                enabled = lockoutRemaining <= 0,
                onPinChange = { pin = it; message = "" }
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                "খুলুন",
                modifier = Modifier.fillMaxWidth()
            ) {
                if (pin.length >= PinHasher.MIN_PIN_LENGTH) submitPin()
                else message = "PIN অন্তত ${bnNum(PinHasher.MIN_PIN_LENGTH)} অঙ্কের হতে হবে।"
            }
            if (store.biometricEnabled) {
                Spacer(Modifier.height(10.dp))
                OutlineButton(
                    "👆 ফিঙ্গারপ্রিন্ট / মুখ দিয়ে খুলুন",
                    modifier = Modifier.fillMaxWidth()
                ) { tryBiometric() }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "PIN ভুলে গেছেন?",
                color = palette.active, fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { showRecovery = true }
                    .padding(8.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "নামাজের অ্যালার্ম ও নোটিফিকেশন লক থাকলেও আসবে।",
                color = palette.mut, fontSize = 12.5.sp, textAlign = TextAlign.Center
            )
        }
    }

    if (showRecovery) {
        RecoveryDialog(
            biometricEnabled = store.biometricEnabled,
            onDismiss = { showRecovery = false },
            onTryBiometric = {
                showRecovery = false
                tryBiometric()
            },
            onWipe = {
                showRecovery = false
                onWipeAllAndRestart()
            }
        )
    }
}

/**
 * পুনরুদ্ধার পথ: PIN ভুলে গেলে তথ্য বের করে দেওয়ার কোনো পথ নেই
 * (তাহলে লকের মানে থাকত না)। বায়োমেট্রিক চালু থাকলে তা দিয়ে খুলে
 * সেটিংস থেকে PIN বদলানো যায়। নইলে একমাত্র পথ সতর্কতাসহ সব তথ্য
 * মুছে নতুন করে শুরু — কেউ ফোন হাতে পেলেও তথ্য পড়তে পারবে না,
 * শুধু মুছতে পারবে (এই সীমা ব্যবহারকারীকে স্পষ্ট জানানো হয়)।
 */
@Composable
private fun RecoveryDialog(
    biometricEnabled: Boolean,
    onDismiss: () -> Unit,
    onTryBiometric: () -> Unit,
    onWipe: () -> Unit
) {
    var countdown by remember { mutableStateOf(5) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PIN ভুলে গেছেন?", fontWeight = FontWeight.ExtraBold) },
        text = {
            Text(
                (if (biometricEnabled)
                    "ফিঙ্গারপ্রিন্ট/মুখ দিয়ে খুলে “আমি → সেটিংস → অ্যাপ লক” থেকে " +
                        "নতুন PIN বসাতে পারবেন।\n\n"
                else "") +
                    "PIN ছাড়া ভিতরের তথ্য বের করার কোনো পথ রাখা হয়নি — " +
                    "তাহলে লক নিরাপদ থাকত না। একমাত্র পথ: সব তথ্য মুছে " +
                    "নতুন করে শুরু করা। এতে প্রোফাইল, নামাজের হিসাব, লক্ষ্য — " +
                    "সব মুছে যাবে এবং ফেরানো যাবে না। আগে ব্যাকআপ থাকলে " +
                    "নতুন শুরুর পর তা ফিরিয়ে আনা যাবে।",
                fontSize = 14.sp, lineHeight = 21.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = onWipe,
                enabled = countdown <= 0
            ) {
                Text(
                    if (countdown > 0) "সব মুছে নতুন শুরু (${bnNum(countdown)})"
                    else "সব মুছে নতুন শুরু করুন",
                    color = if (countdown > 0) Color.Gray else Color(0xFFB91C1C),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            Row {
                if (biometricEnabled) {
                    TextButton(onClick = onTryBiometric) {
                        Text("ফিঙ্গারপ্রিন্ট দিয়ে খুলুন")
                    }
                }
                TextButton(onClick = onDismiss) { Text("বাতিল") }
            }
        }
    )
}

// ------------------------------------------------------------ সেটিংস পর্দা

private enum class AppLockMode {
    IDLE,          // মূল সেটিংস তালিকা
    SET_PIN,       // নতুন PIN বসানো (চালু করা)
    CONFIRM_PIN,   // নতুন PIN আবার দিয়ে মেলানো
    VERIFY,        // সংবেদনশীল কাজের আগে যাচাই
    CHANGE_PIN,    // যাচাইয়ের পর নতুন PIN
    CONFIRM_CHANGE // নতুন PIN আবার দিয়ে মেলানো
}

private enum class PendingAction { DISABLE, CHANGE_PIN, BIOMETRIC_ON, BIOMETRIC_OFF, TIMING }

/**
 * “আমি” মেন্যুর সেটিংস থেকে খোলা অ্যাপ লক সেটিংস। চালু/বন্ধ, PIN বদল,
 * বায়োমেট্রিক ও লকের সময় — সংবেদনশীল বদলে PIN/বায়োমেট্রিক যাচাই লাগে।
 */
@Composable
fun AppLockSettingsScreen(
    onClose: () -> Unit,
    showMessage: (String) -> Unit
) {
    val palette = shellPalette
    val context = LocalContext.current
    val store = remember { AppLockStore.getInstance(context) }
    var mode by remember { mutableStateOf(AppLockMode.IDLE) }
    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    var pendingTiming by remember { mutableStateOf<LockTiming?>(null) }
    val biometricReason = remember { biometricUnavailableReason(context) }


    fun resetToIdle() {
        mode = AppLockMode.IDLE
        pin = ""; firstPin = ""; message = ""
        pending = null; pendingTiming = null
    }

    BackHandler {
        if (mode == AppLockMode.IDLE) onClose() else resetToIdle()
    }

    fun runPending() {
        when (pending) {
            PendingAction.DISABLE -> {
                store.disable()
                showMessage("অ্যাপ লক বন্ধ করা হয়েছে।")
                resetToIdle()
            }
            PendingAction.CHANGE_PIN -> {
                mode = AppLockMode.CHANGE_PIN; pin = ""; firstPin = ""; message = ""
            }
            PendingAction.BIOMETRIC_ON -> {
                store.setBiometricEnabled(true)
                showMessage("ফিঙ্গারপ্রিন্ট/মুখ দিয়ে খোলা চালু হয়েছে।")
                resetToIdle()
            }
            PendingAction.BIOMETRIC_OFF -> {
                store.setBiometricEnabled(false)
                showMessage("ফিঙ্গারপ্রিন্ট/মুখ দিয়ে খোলা বন্ধ হয়েছে। PIN দিয়ে খুলতে হবে।")
                resetToIdle()
            }
            PendingAction.TIMING -> {
                pendingTiming?.let { store.setTiming(it) }
                showMessage("লকের সময় বদলানো হয়েছে।")
                resetToIdle()
            }
            null -> resetToIdle()
        }
    }

    fun askVerify(action: PendingAction, timing: LockTiming? = null) {
        pending = action
        pendingTiming = timing
        pin = ""; message = ""
        mode = AppLockMode.VERIFY
    }

    fun tryBiometricVerify() {
        val activity = context as? FragmentActivity
        when {
            biometricReason != null -> message = biometricReason
            activity == null -> message = "বায়োমেট্রিক এখন খোলা যাচ্ছে না। PIN দিন।"
            else -> showBiometricPrompt(
                activity = activity,
                titleBn = "যাচাই করুন",
                onSuccess = {
                    store.onBiometricSuccess()
                    runPending()
                },
                onError = { message = it }
            )
        }
    }

    fun submitPin() {
        when (mode) {
            AppLockMode.SET_PIN, AppLockMode.CHANGE_PIN -> {
                if (!PinHasher.isValidPin(pin)) {
                    message = "PIN ${bnNum(PinHasher.MIN_PIN_LENGTH)}–" +
                        "${bnNum(PinHasher.MAX_PIN_LENGTH)} অঙ্কের হতে হবে।"
                    return
                }
                firstPin = pin; pin = ""; message = ""
                mode = if (mode == AppLockMode.SET_PIN) AppLockMode.CONFIRM_PIN
                else AppLockMode.CONFIRM_CHANGE
            }
            AppLockMode.CONFIRM_PIN, AppLockMode.CONFIRM_CHANGE -> {
                if (pin != firstPin) {
                    message = "দুইবারের PIN মেলেনি। আবার শুরু করুন।"
                    pin = ""; firstPin = ""
                    mode = if (mode == AppLockMode.CONFIRM_PIN) AppLockMode.SET_PIN
                    else AppLockMode.CHANGE_PIN
                    return
                }
                val wasEnabled = store.enabled
                if (store.setPin(pin)) {
                    showMessage(
                        if (wasEnabled) "PIN বদলানো হয়েছে।"
                        else "অ্যাপ লক চালু হয়েছে। এখন থেকে অ্যাপ খুললে PIN লাগবে।"
                    )
                } else {
                    showMessage("PIN বসানো যায়নি। আবার চেষ্টা করুন।")
                }
                resetToIdle()
            }
            AppLockMode.VERIFY -> {
                when (store.verifyPin(pin)) {
                    PinVerifyResult.SUCCESS -> runPending()
                    PinVerifyResult.WRONG -> {
                        message = "PIN মেলেনি। আবার চেষ্টা করুন।"
                        pin = ""
                    }
                    PinVerifyResult.LOCKED_OUT -> {
                        val seconds =
                            ((store.lockoutRemainingMillis() + 999) / 1000).toInt()
                        message = "অনেকবার ভুল হয়েছে। ${bnNum(seconds)} সেকেন্ড " +
                            "পর আবার চেষ্টা করুন।"
                        pin = ""
                    }
                }
            }
            AppLockMode.IDLE -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹",
                    color = palette.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (mode == AppLockMode.IDLE) onClose() else resetToIdle()
                        }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
                Text(
                    "অ্যাপ লক (ঐচ্ছিক)",
                    color = palette.ink, fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (mode != AppLockMode.IDLE) {
                // PIN বসানো / যাচাইয়ের ধাপ
                Spacer(Modifier.height(18.dp))
                Text("🔒", fontSize = 38.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    when (mode) {
                        AppLockMode.SET_PIN ->
                            "${bnNum(PinHasher.MIN_PIN_LENGTH)}–" +
                                "${bnNum(PinHasher.MAX_PIN_LENGTH)} অঙ্কের নতুন PIN বসান"
                        AppLockMode.CONFIRM_PIN, AppLockMode.CONFIRM_CHANGE ->
                            "একই PIN আবার দিন"
                        AppLockMode.CHANGE_PIN -> "নতুন PIN বসান"
                        AppLockMode.VERIFY -> "আগে যাচাই করুন — বর্তমান PIN দিন"
                        AppLockMode.IDLE -> ""
                    },
                    color = palette.ink, fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                if (mode == AppLockMode.SET_PIN) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "এই PIN মনে রাখুন। ভুলে গেলে তথ্য বের করার পথ নেই — " +
                            "সব মুছে নতুন শুরু করতে হবে।",
                        color = palette.mut, fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 28.dp)
                    )
                }
                Spacer(Modifier.height(20.dp))
                PinDots(pin.length)
                Spacer(Modifier.height(12.dp))
                if (message.isNotBlank()) {
                    Text(
                        message, color = Color(0xFFB91C1C), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
                PinPad(pin = pin, enabled = true, onPinChange = { pin = it })
                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    when (mode) {
                        AppLockMode.VERIFY -> "যাচাই করুন"
                        AppLockMode.CONFIRM_PIN, AppLockMode.CONFIRM_CHANGE -> "নিশ্চিত করুন"
                        else -> "পরের ধাপ"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) { submitPin() }
                if (mode == AppLockMode.VERIFY && store.biometricEnabled) {
                    Spacer(Modifier.height(10.dp))
                    OutlineButton(
                        "👆 ফিঙ্গারপ্রিন্ট / মুখ দিয়ে যাচাই করুন",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    ) { tryBiometricVerify() }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "বাতিল",
                    color = palette.mut, fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { resetToIdle() }
                        .padding(8.dp)
                )
                return@Column
            }

            // মূল সেটিংস তালিকা
            ShellCard(title = "অ্যাপ লক") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (store.enabled) "লক চালু আছে" else "লক বন্ধ আছে",
                            color = palette.ink, fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "এটি সম্পূর্ণ ঐচ্ছিক। বন্ধ থাকলে অ্যাপ আগের মতোই " +
                                "সরাসরি খুলবে। চালু করলে PIN ছাড়া অ্যাপের " +
                                "ভিতরে ঢোকা যাবে না। নামাজের অ্যালার্ম ও " +
                                "নোটিফিকেশন লক থাকলেও আসবে।",
                            color = palette.mut, fontSize = 13.sp, lineHeight = 19.sp
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Switch(
                        checked = store.enabled,
                        onCheckedChange = { on ->
                            if (on) {
                                pin = ""; firstPin = ""; message = ""
                                mode = AppLockMode.SET_PIN
                            } else {
                                askVerify(PendingAction.DISABLE)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = palette.em2
                        )
                    )
                }
            }

            if (store.enabled) {
                ShellCard(title = "PIN") {
                    Text(
                        "PIN বদলাতে আগে বর্তমান PIN বা ফিঙ্গারপ্রিন্ট দিয়ে " +
                            "যাচাই করতে হবে।",
                        color = palette.mut, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlineButton("PIN বদলান", modifier = Modifier.fillMaxWidth()) {
                        askVerify(PendingAction.CHANGE_PIN)
                    }
                }

                ShellCard(title = "ফিঙ্গারপ্রিন্ট / মুখ শনাক্তকরণ (ঐচ্ছিক)") {
                    if (biometricReason != null) {
                        Text(
                            biometricReason,
                            color = palette.mut, fontSize = 13.5.sp, lineHeight = 20.sp
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (store.biometricEnabled) "চালু আছে" else "বন্ধ আছে",
                                    color = palette.ink, fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "চালু থাকলে PIN-এর বদলে ফিঙ্গারপ্রিন্ট/মুখ " +
                                        "দিয়েও খোলা যাবে। PIN সবসময় বিকল্প হিসেবে থাকবে।",
                                    color = palette.mut, fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                            }
                            Spacer(Modifier.size(10.dp))
                            Switch(
                                checked = store.biometricEnabled,
                                onCheckedChange = { on ->
                                    askVerify(
                                        if (on) PendingAction.BIOMETRIC_ON
                                        else PendingAction.BIOMETRIC_OFF
                                    )
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = palette.em2
                                )
                            )
                        }
                    }
                }

                ShellCard(title = "লক কখন আসবে") {
                    LockTiming.values().forEachIndexed { index, option ->
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(palette.line)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (option != store.timing) {
                                        askVerify(PendingAction.TIMING, option)
                                    }
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                option.labelBn,
                                color = palette.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (option == store.timing) {
                                Text(
                                    "✓", color = palette.active, fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "অ্যাপ পুরোপুরি বন্ধ করে আবার খুললে সবসময় PIN লাগবে।",
                        color = palette.mut, fontSize = 12.5.sp
                    )
                }

                ShellCard(title = "PIN ভুলে গেলে") {
                    Text(
                        "বায়োমেট্রিক চালু থাকলে তা দিয়ে খুলে এখান থেকে নতুন " +
                            "PIN বসানো যাবে। নইলে তথ্য বের করার কোনো পথ নেই — " +
                            "লক পর্দা থেকে সতর্কতাসহ সব তথ্য মুছে নতুন শুরু " +
                            "করতে হবে। তাই ব্যাকআপ রাখা ভালো।",
                        color = palette.mut, fontSize = 13.sp, lineHeight = 19.sp
                    )
                }
            }
        }
    }
}
