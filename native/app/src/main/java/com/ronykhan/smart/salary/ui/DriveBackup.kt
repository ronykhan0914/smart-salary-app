package com.ronykhan.smart.salary.ui

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Google Drive backup/restore — মূল অ্যাপের GIS পথের Native রূপ:
 * একই scope (drive.appdata), একই ফাইলের নাম (smart-salary-<আইডি>.json),
 * একই identity যাচাই (Google ইমেইল = প্রোফাইল ইমেইল)।
 *
 * Native-এ AuthorizationClient দিয়ে access token আসে। এর জন্য একই
 * Google Cloud project-এ Android OAuth client (package
 * com.ronykhan.smart.salary + release signing SHA-1) নিবন্ধিত থাকতে
 * হবে; না থাকলে Google DEVELOPER_ERROR দেয় এবং সেটাই সৎভাবে
 * জানানো হয় — ভুয়া সাফল্য নয়।
 */
object DriveBackup {
    private val SCOPES = listOf(
        Scope("openid"), Scope("email"),
        Scope("https://www.googleapis.com/auth/drive.appdata"))

    sealed class AuthOutcome {
        data class Token(val accessToken: String) : AuthOutcome()
        data class Resolution(val pendingIntent: PendingIntent) : AuthOutcome()
        data class Failed(val message: String) : AuthOutcome()
    }

    fun authorize(context: Context, onOutcome: (AuthOutcome) -> Unit) {
        val activity = context as? Activity
        if (activity == null) {
            onOutcome(AuthOutcome.Failed("Google অনুমতি পেজ খোলা যায়নি।"))
            return
        }
        try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(SCOPES)
                .build()
            Identity.getAuthorizationClient(activity)
                .authorize(request)
                .addOnSuccessListener { result ->
                    onOutcome(outcomeOf(result))
                }
                .addOnFailureListener { e ->
                    onOutcome(AuthOutcome.Failed(friendlyError(e)))
                }
        } catch (e: Exception) {
            onOutcome(AuthOutcome.Failed(friendlyError(e)))
        }
    }

    fun outcomeOf(result: AuthorizationResult): AuthOutcome {
        val token = result.accessToken
        return when {
            !token.isNullOrBlank() -> AuthOutcome.Token(token)
            result.hasResolution() && result.pendingIntent != null ->
                AuthOutcome.Resolution(result.pendingIntent!!)
            else -> AuthOutcome.Failed(
                "Google অনুমতি সম্পন্ন হয়নি। আবার চেষ্টা করুন।")
        }
    }

    fun friendlyError(e: Exception): String {
        val code = (e as? ApiException)?.statusCode
        return if (code == 10) // DEVELOPER_ERROR
            "Google Drive OAuth এই build-এর জন্য কনফিগার করা নেই: " +
                "একই Google Cloud project-এ Android OAuth client " +
                "(package com.ronykhan.smart.salary + release SHA-1) " +
                "নিবন্ধন লাগবে। ততক্ষণ ফোনে JSON ব্যাকআপ ব্যবহার করুন।"
        else "Google Drive অনুমতি হয়নি: ${e.message ?: "অজানা ত্রুটি"}"
    }

    private fun http(method: String, url: String, token: String,
                     body: ByteArray? = null,
                     contentType: String = "application/json"): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20000; conn.readTimeout = 45000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream
                else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            } ?: ""
            if (code !in 200..299)
                throw IllegalStateException("Google Drive ত্রুটি: $code")
            return text
        } finally { conn.disconnect() }
    }

    /** মূল verifyDriveIdentity: যাচাইকৃত Google ইমেইলই ফেরত */
    fun verifiedEmail(token: String): String {
        val json = JSONObject(http("GET",
            "https://www.googleapis.com/oauth2/v3/userinfo", token))
        val email = json.optString("email").lowercase()
        if (email.isBlank() || !json.optBoolean("email_verified"))
            throw IllegalStateException("Google ইমেইল যাচাই করা যায়নি")
        return email
    }

    private fun findFileId(token: String, fileName: String): String? {
        val q = URLEncoder.encode(
            "name='$fileName' and trashed=false", "UTF-8")
        val json = JSONObject(http("GET",
            "https://www.googleapis.com/drive/v3/files" +
                "?spaces=appDataFolder&q=$q&fields=files(id,modifiedTime)",
            token))
        return json.optJSONArray("files")?.optJSONObject(0)
            ?.optString("id")?.takeIf { it.isNotBlank() }
    }

    /** appDataFolder-এ ব্যাকআপ লেখা (থাকলে PATCH, না থাকলে multipart) */
    fun upload(token: String, fileName: String, jsonText: String) {
        val existing = findFileId(token, fileName)
        if (existing != null) {
            http("PATCH",
                "https://www.googleapis.com/upload/drive/v3/files/" +
                    "$existing?uploadType=media",
                token, jsonText.toByteArray(Charsets.UTF_8))
        } else {
            val boundary = "salarybk" + System.currentTimeMillis()
            val meta = JSONObject().put("name", fileName)
                .put("parents", org.json.JSONArray().put("appDataFolder"))
                .toString()
            val body = ("--$boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                meta + "\r\n--$boundary\r\n" +
                "Content-Type: application/json\r\n\r\n" +
                jsonText + "\r\n--$boundary--")
                .toByteArray(Charsets.UTF_8)
            http("POST",
                "https://www.googleapis.com/upload/drive/v3/files" +
                    "?uploadType=multipart",
                token, body, "multipart/related; boundary=$boundary")
        }
    }

    /** appDataFolder থেকে ব্যাকআপ পড়া; না থাকলে null */
    fun download(token: String, fileName: String): String? {
        val id = findFileId(token, fileName) ?: return null
        return http("GET",
            "https://www.googleapis.com/drive/v3/files/$id?alt=media", token)
    }
}
