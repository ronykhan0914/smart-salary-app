package com.rony.khan.smart.salary.nativepreview.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.rony.khan.smart.salary.nativepreview.data.remote.ApiCallException
import com.rony.khan.smart.salary.nativepreview.data.remote.AuthRepository
import com.rony.khan.smart.salary.nativepreview.data.remote.RegisterRequest
import kotlinx.coroutines.launch

private val Forest = Color(0xFF0B2117)
private val Panel = Color(0xFF153626)
private val Gold = Color(0xFFE5C15B)

@Composable
fun SmartSalaryAuthScreen(repository: AuthRepository) {
    var registrationMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var employeeCode by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var designation by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var termsAccepted by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var authenticatedUser by remember { mutableStateOf<String?>(null) }
    var sessionRestoring by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository) {
        try {
            val user = repository.restoreSession()
            authenticatedUser = user?.let { "${it.username} • ID ${it.id}" }
        } catch (failure: Throwable) {
            error = "আগের সেশন যাচাই হয়নি। নেটওয়ার্ক সংযোগ পরীক্ষা করে লগইন করুন।"
        } finally {
            sessionRestoring = false
        }
    }

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Gold,
            background = Forest,
            surface = Panel,
            onPrimary = Color(0xFF102015),
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Forest) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("SMART SALARY", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (authenticatedUser == null) "স্মার্ট স্যালারি" else "অ্যাকাউন্ট সংযুক্ত",
                    color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    if (authenticatedUser == null) "আপনার অ্যাকাউন্টে প্রবেশ করুন" else "সার্ভারের সঙ্গে নিরাপদ সেশন সক্রিয়",
                    color = Color(0xFFC7D3C9), modifier = Modifier.padding(top = 5.dp, bottom = 22.dp)
                )

                if (sessionRestoring) {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
                            Text("নিরাপদ সেশন যাচাই হচ্ছে…", color = Color.White, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                } else if (authenticatedUser != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text("লগইন সফল", color = Gold, fontWeight = FontWeight.Bold)
                            Text(authenticatedUser!!, color = Color.White, modifier = Modifier.padding(top = 8.dp))
                            Text(
                                "এই ধাপে Native authentication যুক্ত হয়েছে। Dashboard ও বাকি স্ক্রিন এখনো migration-এর বাকি অংশ।",
                                color = Color(0xFFD7E1D9), modifier = Modifier.padding(top = 12.dp)
                            )
                            Button(
                                onClick = {
                                    loading = true
                                    scope.launch {
                                        runCatching { repository.logout() }
                                            .onSuccess { authenticatedUser = null }
                                            .onFailure { error = it.message ?: "লগআউট সম্পন্ন হয়নি।" }
                                        loading = false
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                            ) { Text("লগআউট") }
                        }
                    }
                } else {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { registrationMode = false; error = null }, enabled = !loading) {
                                    Text("লগইন", color = if (!registrationMode) Gold else Color.LightGray)
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = { registrationMode = true; error = null }, enabled = !loading) {
                                    Text("নতুন হিসাব", color = if (registrationMode) Gold else Color.LightGray)
                                }
                            }
                            if (registrationMode) {
                                AuthField(fullName, { fullName = it }, "পূর্ণ নাম", enabled = !loading)
                                AuthField(employeeCode, { employeeCode = it }, "কর্মী আইডি", enabled = !loading)
                                AuthField(designation, { designation = it }, "পদবি", enabled = !loading)
                                AuthField(email, { email = it }, "ইমেইল (ঐচ্ছিক)", enabled = !loading)
                            }
                            AuthField(username, { username = it }, "ইউজারনেম", enabled = !loading)
                            AuthField(password, { password = it }, "পাসওয়ার্ড", secret = true, enabled = !loading)
                            if (registrationMode) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = termsAccepted, onCheckedChange = { termsAccepted = it }, enabled = !loading)
                                    Text("শর্তাবলি গ্রহণ করছি", color = Color.White)
                                }
                            }
                            if (error != null) {
                                Text(error!!, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp))
                            }
                            Button(
                                onClick = {
                                    error = null
                                    loading = true
                                    scope.launch {
                                        try {
                                            if (username.isBlank() || password.isBlank()) {
                                                error = "ইউজারনেম ও পাসওয়ার্ড দিন।"
                                            } else if (registrationMode) {
                                                if (fullName.isBlank() || employeeCode.isBlank()) {
                                                    error = "পূর্ণ নাম ও কর্মী আইডি দিন।"
                                                } else if (password.toByteArray(Charsets.UTF_8).size !in 8..72) {
                                                    error = "পাসওয়ার্ড ৮–৭২ UTF-8 বাইটের মধ্যে হতে হবে।"
                                                } else if (!termsAccepted) {
                                                    error = "নিবন্ধনের আগে শর্তাবলি গ্রহণ করুন।"
                                                } else {
                                                    val profile = JsonObject().apply {
                                                        addProperty("name", fullName.trim())
                                                        addProperty("ename", fullName.trim())
                                                        addProperty("desig", designation.trim())
                                                        addProperty("employeeCode", employeeCode.trim())
                                                    }
                                                    val result = repository.register(
                                                        RegisterRequest(
                                                            username = username,
                                                            employeeCode = employeeCode.trim(),
                                                            password = password,
                                                            email = email.trim().ifBlank { null },
                                                            profile = profile,
                                                            termsAccepted = true
                                                        )
                                                    )
                                                    authenticatedUser = "${result.user.username} • ID ${result.user.id}"
                                                }
                                            } else {
                                                val result = repository.login(username, password)
                                                authenticatedUser = "${result.user.username} • ID ${result.user.id}"
                                            }
                                        } catch (failure: Throwable) {
                                            error = when (failure) {
                                                is ApiCallException -> failure.message
                                                else -> failure.message ?: "সার্ভারের সঙ্গে সংযোগ হয়নি। নেটওয়ার্ক পরীক্ষা করুন।"
                                            }
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                            ) {
                                if (loading) CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                                else Text(if (registrationMode) "নিবন্ধন" else "লগইন")
                            }
                        }
                    }
                }
                Text(
                    "Kotlin • Jetpack Compose • Secure API session",
                    color = Color(0xFF9FB5A5), fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 22.dp)
                )
            }
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    secret: Boolean = false,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    )
}
