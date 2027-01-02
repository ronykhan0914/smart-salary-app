package com.ronykhan.taqwa.feature.backup

import com.ronykhan.taqwa.feature.TaqwaStore
import com.ronykhan.taqwa.feature.data.PrayerRecord
import com.ronykhan.taqwa.feature.data.QadaRecord
import com.ronykhan.taqwa.feature.data.TaqwaDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * তাকওয়ার ফোনে JSON backup / restore।
 *
 * যা থাকে: TaqwaStore-এর সব prefs (অবস্থান, নামাজ-সময় ও অ্যালার্ম সেটিংস,
 * লক্ষ্য, রমজান পরিকল্পনা, মসজিদ, তালিম ইতিহাস, কুরআন cache) +
 * Room-এর নামাজ রেকর্ড ও কাজা রেকর্ড।
 *
 * ফরম্যাট: { app: "taqwa", version: 1, exportedAt, prefs, prayerRecords,
 * qadaRecords }। prefs-এর প্রতিটি মান type-tagসহ থাকে যাতে Int/Long/
 * Float/Boolean/String/Set হুবহু ফিরে আসে।
 *
 * “আমি” পেজ থেকে ডাকার interface: [TaqwaBackup.exportJson] /
 * [TaqwaBackup.restoreJson], আর তৈরি UI অংশ
 * `com.ronykhan.taqwa.feature.ui.TaqwaBackupSection(store, db)`।
 */
object TaqwaBackup {
    const val FORMAT_APP = "taqwa"
    const val FORMAT_VERSION = 1

    data class RestoreResult(
        val prayerRecords: Int,
        val qadaRecords: Int,
        val prefsKeys: Int
    )

    fun suggestedFileName(date: LocalDate = LocalDate.now()): String =
        "taqwa-backup-$date.json"

    suspend fun exportJson(store: TaqwaStore, db: TaqwaDatabase): String {
        val dao = db.prayerDao()
        val root = JSONObject()
        root.put("app", FORMAT_APP)
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val prefs = JSONObject()
        for ((key, value) in store.exportPrefs()) {
            val entry = JSONObject()
            when (value) {
                is String -> { entry.put("t", "s"); entry.put("v", value) }
                is Int -> { entry.put("t", "i"); entry.put("v", value) }
                is Long -> { entry.put("t", "l"); entry.put("v", value) }
                is Float -> { entry.put("t", "f"); entry.put("v", value.toDouble()) }
                is Boolean -> { entry.put("t", "b"); entry.put("v", value) }
                is Set<*> -> {
                    entry.put("t", "set")
                    entry.put("v", JSONArray(value.filterIsInstance<String>()))
                }
                else -> continue
            }
            prefs.put(key, entry)
        }
        root.put("prefs", prefs)

        val prayers = JSONArray()
        for (r in dao.allSync()) {
            prayers.put(JSONObject()
                .put("date", r.date)
                .put("prayerId", r.prayerId)
                .put("sunnah", r.sunnah)
                .put("fard", r.fard)
                .put("nafl", r.nafl)
                .put("location", r.location)
                .put("method", r.method))
        }
        root.put("prayerRecords", prayers)

        val qada = JSONArray()
        for (r in dao.qadaAllSync()) {
            qada.put(JSONObject()
                .put("id", r.id)
                .put("prayerId", r.prayerId)
                .put("prayerName", r.prayerName)
                .put("originalDate", r.originalDate)
                .put("status", r.status)
                .put("completed", r.completed ?: JSONObject.NULL))
        }
        root.put("qadaRecords", qada)

        return root.toString(2)
    }

    /**
     * Backup ফেরত বসায়। prefs পুরোপুরি backup-এর অবস্থায় যায়;
     * নামাজ/কাজা রেকর্ড primary key অনুযায়ী upsert হয় (বিদ্যমান
     * অতিরিক্ত রেকর্ড মোছা হয় না)।
     * ভুল ফরম্যাট হলে IllegalArgumentException — কিছুই বদলায় না
     * (যাচাই সব লেখার আগে হয়)।
     */
    suspend fun restoreJson(
        json: String,
        store: TaqwaStore,
        db: TaqwaDatabase
    ): RestoreResult {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw IllegalArgumentException("Backup ফাইলটি সঠিক JSON নয়।", e)
        }
        require(root.optString("app") == FORMAT_APP) {
            "এটি তাকওয়ার backup ফাইল নয়।"
        }
        require(root.optInt("version", 0) in 1..FORMAT_VERSION) {
            "Backup ফাইলের সংস্করণ এই অ্যাপে সমর্থিত নয়।"
        }

        // আগে পুরো ফাইল পড়ে যাচাই, তারপর লেখা।
        val prefsValues = mutableMapOf<String, Any?>()
        val prefs = root.optJSONObject("prefs") ?: JSONObject()
        val keys = prefs.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = prefs.optJSONObject(key) ?: continue
            prefsValues[key] = when (entry.optString("t")) {
                "s" -> entry.optString("v")
                "i" -> entry.optInt("v")
                "l" -> entry.optLong("v")
                "f" -> entry.optDouble("v").toFloat()
                "b" -> entry.optBoolean("v")
                "set" -> {
                    val arr = entry.optJSONArray("v") ?: JSONArray()
                    (0 until arr.length()).map { arr.optString(it) }.toSet()
                }
                else -> continue
            }
        }

        val prayerArr = root.optJSONArray("prayerRecords") ?: JSONArray()
        val prayerRecords = (0 until prayerArr.length()).map { i ->
            val o = prayerArr.getJSONObject(i)
            PrayerRecord(
                date = o.getString("date"),
                prayerId = o.getString("prayerId"),
                sunnah = o.optBoolean("sunnah"),
                fard = o.optBoolean("fard"),
                nafl = o.optBoolean("nafl"),
                location = o.optString("location"),
                method = o.optString("method"),
                accountKey = ""
            )
        }

        val qadaArr = root.optJSONArray("qadaRecords") ?: JSONArray()
        val qadaRecords = (0 until qadaArr.length()).map { i ->
            val o = qadaArr.getJSONObject(i)
            QadaRecord(
                id = o.optLong("id"),
                prayerId = o.getString("prayerId"),
                prayerName = o.optString("prayerName"),
                originalDate = o.optString("originalDate"),
                status = o.optString("status", "pending"),
                completed = if (o.isNull("completed")) null
                    else o.optString("completed").ifEmpty { null },
                accountKey = ""
            )
        }

        store.importPrefs(prefsValues)
        val dao = db.prayerDao()
        for (record in prayerRecords) dao.upsert(record)
        for (record in qadaRecords) dao.upsertQada(record)

        return RestoreResult(
            prayerRecords = prayerRecords.size,
            qadaRecords = qadaRecords.size,
            prefsKeys = prefsValues.size
        )
    }
}
