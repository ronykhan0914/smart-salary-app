package com.rony.khan.smart.salary.nativepreview.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.rony.khan.smart.salary.nativepreview.data.remote.ApiCallException
import com.rony.khan.smart.salary.nativepreview.data.remote.AuthRepository
import com.rony.khan.smart.salary.nativepreview.data.remote.MeResponse
import com.rony.khan.smart.salary.nativepreview.data.local.DailyAttendanceRepository
import kotlinx.coroutines.launch

private val HomeForest = Color(0xFF0B2117)
private val HomePanel = Color(0xFF153626)
private val HomeGold = Color(0xFFE5C15B)

@Composable
fun NativeAccountHomeScreen(
    initialUser: MeResponse,
    repository: AuthRepository,
    attendanceRepository: DailyAttendanceRepository,
    onLogout: () -> Unit
) {
    var user by remember { mutableStateOf(initialUser) }
    var editingProfile by remember { mutableStateOf(false) }
    var changingPassword by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(initialUser.profile?.get("name")?.asString.orEmpty()) }
    var ename by remember { mutableStateOf(initialUser.profile?.get("ename")?.asString.orEmpty()) }
    var designation by remember { mutableStateOf(initialUser.profile?.get("desig")?.asString.orEmpty()) }
    var employeeCode by remember { mutableStateOf(initialUser.employeeCode) }
    var email by remember { mutableStateOf(initialUser.email ?: initialUser.profile?.get("email")?.asString.orEmpty()) }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = HomeGold,
            background = HomeForest,
            surface = HomePanel,
            onPrimary = Color(0xFF102015),
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = HomeForest) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("SMART SALARY", color = HomeGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("অ্যাকাউন্ট ড্যাশবোর্ড", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Card(colors = CardDefaults.cardColors(containerColor = HomePanel)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text(user.profile?.get("name")?.asString?.ifBlank { user.username } ?: user.username,
                            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("ইউজারনেম: ${user.username}", color = Color(0xFFD7E1D9), modifier = Modifier.padding(top = 8.dp))
                        Text("কর্মী আইডি: ${user.employeeCode}", color = Color(0xFFD7E1D9))
                        Text("অ্যাকাউন্ট ID: ${user.id}", color = Color(0xFFD7E1D9))
                        Text("ইমেইল: ${user.email ?: "সংযুক্ত নেই"}", color = Color(0xFFD7E1D9))
                    }
                }
                NativeDailySalaryCalculatorScreen()
                NativeAttendanceScreen(accountKey = user.id.toString(), repository = attendanceRepository)

                Card(colors = CardDefaults.cardColors(containerColor = HomePanel)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("অ্যাকাউন্ট ব্যবস্থাপনা", color = HomeGold, fontWeight = FontWeight.Bold)
                        Row {
                            TextButton(onClick = {
                                editingProfile = !editingProfile
                                changingPassword = false
                                message = null
                                failure = null
                            }) { Text(if (editingProfile) "প্রোফাইল বন্ধ" else "প্রোফাইল সম্পাদনা", color = HomeGold) }
                            TextButton(onClick = {
                                changingPassword = !changingPassword
                                editingProfile = false
                                message = null
                                failure = null
                            }) { Text(if (changingPassword) "পাসওয়ার্ড বন্ধ" else "পাসওয়ার্ড পরিবর্তন", color = HomeGold) }
                        }
                        if (editingProfile) {
                            AccountField(name, { name = it }, "নাম", busy)
                            AccountField(ename, { ename = it }, "ইংরেজি নাম", busy)
                            AccountField(designation, { designation = it }, "পদবি", busy)
                            AccountField(employeeCode, { employeeCode = it }, "কর্মী আইডি", busy)
                            AccountField(email, { email = it }, "ইমেইল", busy)
                            Button(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                onClick = {
                                    failure = null
                                    message = null
                                    if (name.isBlank() || ename.isBlank() || email.isBlank() || employeeCode.isBlank()) {
                                        failure = "নাম, ইংরেজি নাম, কর্মী আইডি ও ইমেইল পূরণ করুন।"
                                    } else {
                                        busy = true
                                        scope.launch {
                                            try {
                                                val patch = JsonObject().apply {
                                                    addProperty("email", email.trim())
                                                    addProperty("name", name.trim())
                                                    addProperty("ename", ename.trim())
                                                    addProperty("desig", designation.trim())
                                                    addProperty("employeeCode", employeeCode.trim())
                                                }
                                                repository.updateProfile(patch)
                                                user = repository.currentUser()
                                                message = "প্রোফাইল সার্ভারে সংরক্ষিত হয়েছে।"
                                                editingProfile = false
                                            } catch (errorValue: Throwable) {
                                                failure = errorValue.message ?: "প্রোফাইল সংরক্ষণ হয়নি।"
                                            } finally { busy = false }
                                        }
                                    }
                                }
                            ) { Text("প্রোফাইল সংরক্ষণ") }
                        }
                        if (changingPassword) {
                            AccountField(currentPassword, { currentPassword = it }, "বর্তমান পাসওয়ার্ড", busy, true)
                            AccountField(newPassword, { newPassword = it }, "নতুন পাসওয়ার্ড", busy, true)
                            AccountField(confirmPassword, { confirmPassword = it }, "নতুন পাসওয়ার্ড পুনরায়", busy, true)
                            Button(
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                onClick = {
                                    failure = null
                                    message = null
                                    if (newPassword != confirmPassword) {
                                        failure = "নতুন পাসওয়ার্ড দুটি মেলেনি।"
                                    } else {
                                        busy = true
                                        scope.launch {
                                            try {
                                                repository.changePassword(currentPassword, newPassword)
                                                currentPassword = ""
                                                newPassword = ""
                                                confirmPassword = ""
                                                message = "পাসওয়ার্ড পরিবর্তন সম্পন্ন হয়েছে।"
                                                changingPassword = false
                                            } catch (errorValue: Throwable) {
                                                failure = when (errorValue) {
                                                    is ApiCallException -> errorValue.message
                                                    else -> errorValue.message ?: "পাসওয়ার্ড পরিবর্তন হয়নি।"
                                                }
                                            } finally { busy = false }
                                        }
                                    }
                                }
                            ) { Text("পাসওয়ার্ড পরিবর্তন নিশ্চিত") }
                        }
                        if (message != null) Text(message!!, color = Color(0xFF9FE3A8), modifier = Modifier.padding(top = 8.dp))
                        if (failure != null) Text(failure!!, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp))
                    }
                }
                Card(colors = CardDefaults.cardColors(containerColor = HomePanel)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("মূল অ্যাপের ফিচার স্থানান্তর", color = HomeGold, fontWeight = FontWeight.Bold)
                        Text(
                            "বেতন, হাজিরা, পে-স্লিপ, ব্যাকআপ, নামাজ ও অন্যান্য মডিউল এই Native dashboard-এ এখনো যুক্ত হয়নি। পুরোনো অ্যাপের ডেটা বা সার্ভার রেকর্ড এখানে পরিবর্তন করা হয়নি।",
                            color = Color(0xFFD7E1D9), modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                Button(onClick = onLogout, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("লগআউট")
                }
                Text("Native Kotlin • Jetpack Compose", color = Color(0xFF9FB5A5), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun AccountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    secret: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { androidx.compose.material3.Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(top = 7.dp)
    )
}
