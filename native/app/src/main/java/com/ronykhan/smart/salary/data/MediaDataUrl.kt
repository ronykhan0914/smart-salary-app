package com.ronykhan.smart.salary.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * Picker-এর content URI → data URL (মূল অ্যাপের FileReader data-URL হুবহু)।
 * content URI অন্য ডিভাইসে অর্থহীন, তাই sync/backup-এ ছবি যেতে হলে
 * data URL-ই লাগে। ছবি ছোট করে (সর্বোচ্চ মাত্রা) JPEG বানানো হয় যাতে
 * sync payload ও SharedPreferences ভারী না হয়।
 */
object MediaDataUrl {
    fun fromUri(context: Context, uriText: String, maxDim: Int): String? {
        if (uriText.startsWith("data:")) return uriText
        return try {
            val uri = Uri.parse(uriText)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            } ?: return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 ||
                bounds.outHeight / sample > maxDim * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            val scale = minOf(1f, maxDim.toFloat() /
                maxOf(decoded.width, decoded.height).coerceAtLeast(1))
            val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1), true)
            else decoded
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            "data:image/jpeg;base64," +
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) { null }
    }
}
