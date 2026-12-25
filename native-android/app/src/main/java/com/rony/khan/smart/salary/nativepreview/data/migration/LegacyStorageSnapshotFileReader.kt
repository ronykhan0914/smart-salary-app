package com.rony.khan.smart.salary.nativepreview.data.migration

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Reads the encrypted snapshot written by the previous Capacitor release.
 * The WebView and Native releases must keep the same applicationId and Keystore alias.
 */
class LegacyStorageSnapshotFileReader(
    context: Context,
    private val cipher: LegacyStorageCipher
) {
    private val snapshotFile = File(context.applicationContext.filesDir, FILE_NAME)

    fun readSnapshot(): List<LegacyStorageValue> {
        check(snapshotFile.isFile) { "No legacy WebView snapshot is available." }
        val packed = snapshotFile.readText(Charsets.UTF_8)
        val separator = packed.indexOf('.')
        require(separator in 1 until packed.lastIndex) { "Legacy snapshot envelope is damaged." }

        val ivBase64 = packed.substring(0, separator)
        val ciphertextBase64 = packed.substring(separator + 1)
        val plaintext = cipher.decrypt(ciphertextBase64, ivBase64)
        val root = JSONObject(plaintext)
        require(root.optInt("schemaVersion", 0) == 1) { "Unsupported legacy snapshot schema." }
        val origin = root.optString("origin", "")
        require(origin == "https://localhost" || origin == "http://localhost") {
            "Legacy snapshot origin does not match the bundled Capacitor WebView."
        }

        val array = root.optJSONArray("entries")
            ?: throw IllegalArgumentException("Legacy snapshot has no storage entries.")
        val entries = ArrayList<LegacyStorageValue>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw IllegalArgumentException("Legacy snapshot contains a malformed entry.")
            require(item.has("key") && item.has("value")) {
                "Legacy snapshot entry is missing a key or value."
            }
            entries += LegacyStorageValue(item.getString("key"), item.getString("value"))
        }
        return LegacyStorageSnapshotPolicy.prepare(entries).entries
    }

    fun exists(): Boolean = snapshotFile.isFile && snapshotFile.length() > 0L

    companion object {
        const val FILE_NAME = "smart_salary_legacy_storage_v1.enc"
    }
}
