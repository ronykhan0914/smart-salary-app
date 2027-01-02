package com.ronykhan.smart.salary.net

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * বিদ্যমান Render backend-এর হালকা client — HttpURLConnection + org.json
 * (Android-এ built-in), OkHttp/Retrofit dependency লাগে না।
 * সব endpoint ও request/response আকার server.js থেকে যাচাই করা (ধাপ ৪)।
 * অফলাইনে ব্যর্থ হলে ApiException; অ্যাপের স্থানীয় কাজ বন্ধ হয় না।
 */
class ApiException(val code: Int, message: String) : Exception(message)

object ApiClient {
    // api-config.js-এর API_BASE হুবহু
    const val BASE = "https://smart-salary-app.onrender.com"

    /**
     * 401 (access JWT মেয়াদ শেষ) হলে refresh token দিয়ে নবায়ন করে
     * নতুন access token ফেরত দেওয়ার handler — ProfileStore বসায়।
     * null/ব্যর্থ হলে মূল 401-ই উপরে যায় (আবার লগইন লাগবে)।
     */
    @Volatile var unauthorizedHandler: ((String) -> String?)? = null

    private fun request(method: String, path: String, token: String? = null,
                        body: JSONObject? = null, retried: Boolean = false): JSONObject {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 20000; conn.readTimeout = 30000
            conn.setRequestProperty("Content-Type", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: "{}"
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code == 401 && token != null && !retried &&
                !path.startsWith("/api/auth/")) {
                // Access token মেয়াদ শেষ: refresh দিয়ে নবায়ন করে
                // একই অনুরোধ একবার আবার (sync/profile/push সব পথে)।
                val fresh = try { unauthorizedHandler?.invoke(token) }
                    catch (e: Exception) { null }
                if (!fresh.isNullOrBlank() && fresh != token)
                    return request(method, path, fresh, body, retried = true)
            }
            if (code !in 200..299)
                throw ApiException(code, json.optString("error", "সার্ভার ত্রুটি ($code)"))
            return json
        } finally { conn.disconnect() }
    }

    /** GET /api/health → {ok, service, database, notifications} */
    fun health(): JSONObject = request("GET", "/api/health")

    /** POST /api/auth/login {username,password} — username ক্ষেত্রে ইমেইল
     *  অথবা পুরোনো ইউজারনেম দুটোই চলে → {token, user:{id,username,employeeCode,email,profile}} */
    fun login(username: String, password: String,
              remember: Boolean = true): JSONObject =
        request("POST", "/api/auth/login",
            body = JSONObject().put("username", username)
                .put("password", password).put("remember", remember))

    /** POST /api/auth/refresh {refreshToken} → {token, refreshToken, user}
     *  (rotation: পুরোনো refresh token বাতিল হয়ে নতুন আসে) */
    fun refresh(refreshToken: String): JSONObject =
        request("POST", "/api/auth/refresh",
            body = JSONObject().put("refreshToken", refreshToken))

    /** POST /api/auth/logout {refreshToken} → {ok} (সার্ভারে বাতিল) */
    fun logout(refreshToken: String): JSONObject =
        request("POST", "/api/auth/logout",
            body = JSONObject().put("refreshToken", refreshToken))

    /** POST /api/auth/register — নতুন হিসাব ইমেইল + পাসওয়ার্ডে; আলাদা
     *  ইউজারনেম লাগে না, কর্মী নম্বর প্রোফাইলের তথ্য মাত্র।
     *  → 201 {token, user, recoveryCode} */
    fun register(employeeCode: String, password: String,
                 email: String, profile: JSONObject,
                 recoveryQuestion: String, recoveryAnswer: String): JSONObject =
        request("POST", "/api/auth/register", body = JSONObject()
            .put("employeeCode", employeeCode)
            .put("password", password).put("email", email)
            .put("profile", profile).put("termsAccepted", true)
            .put("recoveryQuestion", recoveryQuestion)
            .put("recoveryAnswer", recoveryAnswer))

    /** POST /api/auth/recovery-question {username} → {question|null} */
    fun recoveryQuestion(identifier: String): JSONObject =
        request("POST", "/api/auth/recovery-question",
            body = JSONObject().put("username", identifier))

    /** POST /api/auth/recover {username,answerOrCode,newPassword}
     *  → {token, user, recoveryCode} */
    fun recover(identifier: String, answerOrCode: String,
                newPassword: String): JSONObject =
        request("POST", "/api/auth/recover", body = JSONObject()
            .put("username", identifier).put("answerOrCode", answerOrCode)
            .put("newPassword", newPassword))

    /** GET /api/me (Bearer) → {id, username, employee_code, profile, email, created_at} */
    fun me(token: String): JSONObject = request("GET", "/api/me", token)

    /** PATCH /api/profile (Bearer) {profile:{email,name,ename,desig,employeeCode}} → {ok:true}
     *  সার্ভার শুধু এই ৫টি key অনুমোদন করে, email বাধ্যতামূলক ও সঠিক হতে হবে। */
    fun updateProfile(token: String, profile: JSONObject): JSONObject =
        request("PATCH", "/api/profile", token, JSONObject().put("profile", profile))

    /** POST /api/auth/change-password (Bearer) {currentPassword,newPassword} → {ok,message} */
    fun changePassword(token: String, current: String, new: String): JSONObject =
        request("POST", "/api/auth/change-password", token,
            JSONObject().put("currentPassword", current).put("newPassword", new))

    /** PUT /api/sync (Bearer) {payload:{...}} → {ok, updatedAt} — পূর্ণ ব্যাকআপ (সর্বোচ্চ ১.৫MB) */
    fun syncPut(token: String, payload: JSONObject): JSONObject =
        request("PUT", "/api/sync", token, JSONObject().put("payload", payload))

    /** GET /api/restore (Bearer) → {payload, updated_at} */
    fun restore(token: String): JSONObject = request("GET", "/api/restore", token)

    /** POST /api/sync/operations (Bearer) {operations:[{operationId(UUID),entity,payload}]}
     *  entity: rec/day/leave/fund/calendarHolidays/namaz/profile/idCard/photo (সর্বোচ্চ ১২টি)
     *  → {ok, state:[{storage_key,payload,revision,updated_at}], revision, updatedAt} */
    fun syncOperations(token: String, operations: org.json.JSONArray): JSONObject =
        request("POST", "/api/sync/operations", token, JSONObject().put("operations", operations))

    /** GET /api/sync/operations (Bearer) → {ok, state, revision, updatedAt} */
    fun syncState(token: String): JSONObject = request("GET", "/api/sync/operations", token)

    // ===== অ্যাডমিন (আলাদা admin token, মেয়াদ ৩০ মিনিট; server.js হুবহু) =====
    /** POST /api/admin/login {username,password} → {token, expiresIn, admin:{id,username,isSuperadmin}} */
    fun adminLogin(username: String, password: String): JSONObject =
        request("POST", "/api/admin/login",
            body = JSONObject().put("username", username).put("password", password))

    /** GET /api/admin/me (admin Bearer) → {admin:{id,username,isSuperadmin,isActive}} */
    fun adminMe(token: String): JSONObject = request("GET", "/api/admin/me", token)

    /** GET /api/admin/stats → {counts:{total,active,disabled,this_month}, recentUsers:[...]} */
    fun adminStats(token: String): JSONObject = request("GET", "/api/admin/stats", token)

    /** GET /api/admin/users?page&limit&q&status → {users,total,page,limit,totalPages} */
    fun adminUsers(token: String, page: Int = 1, limit: Int = 20,
                   q: String = "", status: String = "all"): JSONObject {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        return request("GET",
            "/api/admin/users?page=$page&limit=$limit&q=$enc&status=$status", token)
    }

    /** GET|PUT /api/notifications/preferences (Bearer) {quran_enabled, hadith_enabled} */
    fun notifPrefs(token: String): JSONObject = request("GET", "/api/notifications/preferences", token)
    fun setNotifPrefs(token: String, quran: Boolean, hadith: Boolean): JSONObject =
        request("PUT", "/api/notifications/preferences", token,
            JSONObject().put("quran_enabled", quran).put("hadith_enabled", hadith))

    // ===== নোটিফিকেশন কেন্দ্র / দৈনিক পাঠ (মূল notifications/quran/hadith) =====
    /** GET /api/notifications/inbox (Bearer) → {ok, release, items:[{kind,content_date,title,arabic,translation,reference,source_name}]} */
    fun notificationsInbox(token: String): JSONObject =
        request("GET", "/api/notifications/inbox", token)

    /** GET /api/daily/:kind/:date → {kind,content_date,title,arabic,transliteration,translation,footnotes,reference,source_name} */
    fun dailyReading(kind: String, date: String): JSONObject =
        request("GET", "/api/daily/$kind/$date")

    /** GET /api/daily/quran/archive/:days → {ok,days,items:[...]} */
    fun quranArchive(days: Int = 45): JSONObject =
        request("GET", "/api/daily/quran/archive/$days")

    // ===== অ্যাডমিন বাড়তি (মূল admin.html users/recovery) =====
    /** POST /api/admin/recover {username,recoveryCode,newPassword} */
    fun adminRecover(username: String, recoveryCode: String, newPassword: String): JSONObject =
        request("POST", "/api/admin/recover", body = JSONObject()
            .put("username", username).put("recoveryCode", recoveryCode)
            .put("newPassword", newPassword))

    /** PATCH /api/admin/users/:id/status {active} */
    fun adminUserStatus(token: String, id: String, active: Boolean): JSONObject =
        request("PATCH", "/api/admin/users/$id/status", token,
            JSONObject().put("active", active))

    /** POST /api/admin/users/:id/password {newPassword} */
    fun adminUserPasswordReset(token: String, id: String, newPassword: String): JSONObject =
        request("POST", "/api/admin/users/$id/password", token,
            JSONObject().put("newPassword", newPassword))

    // ===== FCM native push (server.js native-subscribe হুবহু) =====
    /** GET /api/push/native-status → {native:true, configured} */
    fun nativePushStatus(): JSONObject = request("GET", "/api/push/native-status")

    /** POST /api/push/native-subscribe (Bearer) {token} → 201 {ok,configured};
     *  একই token আবার পাঠালে সার্ভার user_id হালনাগাদ করে (re-register)। */
    fun nativePushSubscribe(token: String, fcmToken: String): JSONObject =
        request("POST", "/api/push/native-subscribe", token,
            JSONObject().put("token", fcmToken))

    /** DELETE /api/push/native-subscribe (Bearer) {token} → {ok} */
    fun nativePushUnsubscribe(token: String, fcmToken: String): JSONObject =
        request("DELETE", "/api/push/native-subscribe", token,
            JSONObject().put("token", fcmToken))

    /** GET /api/public/signup-salary-allowances → {config:{medical,transport,food}} */
    fun signupAllowances(): JSONObject =
        request("GET", "/api/public/signup-salary-allowances")

    // ===== অ্যাডমিন বাকি পেজ (মূল admin.html হুবহু endpoint) =====
    /** POST /api/admin/change-password {currentPassword,newPassword} */
    fun adminChangePassword(token: String, current: String,
                            new: String): JSONObject =
        request("POST", "/api/admin/change-password", token,
            JSONObject().put("currentPassword", current)
                .put("newPassword", new))

    /** GET /api/admin/admins (Super Admin) → {admins:[{id,username,is_superadmin,is_active}]} */
    fun adminAdmins(token: String): JSONObject =
        request("GET", "/api/admin/admins", token)

    /** POST /api/admin/admins {username,password} (Super Admin) */
    fun adminCreateAdmin(token: String, username: String,
                         password: String): JSONObject =
        request("POST", "/api/admin/admins", token,
            JSONObject().put("username", username).put("password", password))

    /** PATCH /api/admin/admins/:id/status {active} (Super Admin) */
    fun adminAdminStatus(token: String, id: String,
                         active: Boolean): JSONObject =
        request("PATCH", "/api/admin/admins/$id/status", token,
            JSONObject().put("active", active))

    /** POST /api/admin/admins/:id/password {newPassword} (Super Admin) */
    fun adminAdminPasswordReset(token: String, id: String,
                                newPassword: String): JSONObject =
        request("POST", "/api/admin/admins/$id/password", token,
            JSONObject().put("newPassword", newPassword))

    /** GET /api/admin/activity?limit=100 → {events:[{changed_at,admin_username,setting_value:{action,targetType,targetId,details}}]} */
    fun adminActivity(token: String, limit: Int = 100): JSONObject =
        request("GET", "/api/admin/activity?limit=$limit", token)

    /** GET /api/admin/salary-calculator → {config:{effectiveDate,status,grades,allowances,houseRentRate,otMultiplier,otDivisor,note},history} */
    fun adminSalaryCalculator(token: String): JSONObject =
        request("GET", "/api/admin/salary-calculator", token)

    /** PUT /api/admin/salary-calculator {config} */
    fun adminSaveSalaryCalculator(token: String,
                                  config: JSONObject): JSONObject =
        request("PUT", "/api/admin/salary-calculator", token,
            JSONObject().put("config", config))

    /** GET /api/admin/signup-salary-allowances → {config:{medical,transport,food},updatedAt} */
    fun adminSignupAllowances(token: String): JSONObject =
        request("GET", "/api/admin/signup-salary-allowances", token)

    /** PUT /api/admin/signup-salary-allowances {config:{medical,transport,food}} */
    fun adminSaveSignupAllowances(token: String, medical: Double,
                                  transport: Double, food: Double): JSONObject =
        request("PUT", "/api/admin/signup-salary-allowances", token,
            JSONObject().put("config", JSONObject()
                .put("medical", medical).put("transport", transport)
                .put("food", food)))

    /** POST /api/admin/push/test {} → {subscribers,sent,failed,expired} */
    fun adminPushTest(token: String): JSONObject =
        request("POST", "/api/admin/push/test", token, JSONObject())

    /** POST /api/admin/push/send {title,body,url} → {subscribers,sent,failed,expired} */
    fun adminPushSend(token: String, title: String, body: String,
                      url: String): JSONObject =
        request("POST", "/api/admin/push/send", token,
            JSONObject().put("title", title).put("body", body)
                .put("url", url))

    /** GET /api/admin/drive/status → {connected,email,lastBackup:{createdAt,rowCount,fileName}} */
    fun adminDriveStatus(token: String): JSONObject =
        request("GET", "/api/admin/drive/status", token)

    /** GET /api/admin/drive/connect → {authUrl} (Super Admin Google অনুমতি) */
    fun adminDriveConnect(token: String): JSONObject =
        request("GET", "/api/admin/drive/connect", token)
}
