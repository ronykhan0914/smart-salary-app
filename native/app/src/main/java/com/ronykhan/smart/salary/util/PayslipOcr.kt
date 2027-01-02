package com.ronykhan.smart.salary.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import com.ronykhan.smart.salary.salary.OcrPayslipLayout
import java.io.File

/**
 * পে-স্লিপ ছবি থেকে লেখা পড়া — দুই অফলাইন ইঞ্জিন একসঙ্গে:
 *  1) ML Kit Text Recognition v2 (bundled Latin model): ইংরেজি লেবেল/সংখ্যা।
 *  2) Tesseract 5 (Tesseract4Android) + বাংলা মডেল ben.traineddata
 *     (tessdata_fast 4.1.0, APK-র assets/tessdata-তে বান্ডল, প্রথম ব্যবহারে
 *     filesDir-এ কপি): বাংলা লেবেল — মূল Tesseract.js (ben+eng)-এর সমতুল্য।
 * দুই ফল মিলিয়ে (dedup) লাইন ফেরত আসে; কোনো ইঞ্জিন ব্যর্থ হলে অন্যটির
 * ফলই আসে, ভুল মান বসানো হয় না। ইন্টারনেট লাগে না।
 *
 * সৎ সীমা: বাংলা মডেল fast (integer) সংস্করণ — ঝাপসা/ছোট লেখায় ভুল হতে
 * পারে; যা মিলবে না তা ফাঁকা থাকবে, হাতে বসানো যাবে।
 */
object PayslipOcr {

    fun recognize(context: Context, uri: Uri,
                  onResult: (lines: List<String>, error: String?) -> Unit) {
        val bitmap = try {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }
        } catch (e: Exception) { null }
        if (bitmap == null) {
            onResult(emptyList(), "ছবি খোলা যায়নি")
            return
        }
        run(context.applicationContext, bitmap, onResult)
    }

    fun recognize(context: Context, bitmap: Bitmap,
                  onResult: (lines: List<String>, error: String?) -> Unit) {
        run(context.applicationContext, bitmap, onResult)
    }

    // পুরোনো signature (context ছাড়া) — শুধু ML Kit পথ
    fun recognize(bitmap: Bitmap,
                  onResult: (lines: List<String>, error: String?) -> Unit) {
        runMlKit(InputImage.fromBitmap(bitmap, 0)) { lines, err ->
            onResult(lines, err)
        }
    }

    private fun run(context: Context, bitmap: Bitmap,
                    onResult: (List<String>, String?) -> Unit) {
        var mlLines: List<String>? = null
        var mlError: String? = null
        var benLines: List<String>? = null
        fun finish() {
            val ml = mlLines; val ben = benLines
            if (ml == null || ben == null) return
            val merged = OcrPayslipLayout.cleanLines(ml + ben)
            Handler(Looper.getMainLooper()).post {
                if (merged.isEmpty() && mlError != null)
                    onResult(emptyList(), mlError)
                else onResult(merged, null)
            }
        }
        runMlKit(InputImage.fromBitmap(bitmap, 0)) { lines, err ->
            mlLines = lines; mlError = err; finish()
        }
        Thread {
            benLines = try { recognizeBengali(context, bitmap) }
                       catch (e: Exception) { emptyList() }
            finish()
        }.start()
    }

    private fun runMlKit(image: InputImage,
                         onResult: (List<String>, String?) -> Unit) {
        val recognizer = TextRecognition.getClient(
            TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { text ->
                val raw = text.textBlocks.flatMap { block ->
                    block.lines.map { it.text }
                }
                onResult(OcrPayslipLayout.cleanLines(raw), null)
            }
            .addOnFailureListener { e ->
                onResult(emptyList(), "OCR বিশ্লেষণ হয়নি: ${e.message}")
            }
            .addOnCompleteListener { recognizer.close() }
    }

    /** বাংলা OCR: assets/tessdata/ben.traineddata → filesDir/tesseract/tessdata */
    private fun recognizeBengali(context: Context, bitmap: Bitmap): List<String> {
        val base = File(context.filesDir, "tesseract")
        val tessdata = File(base, "tessdata").apply { mkdirs() }
        val model = File(tessdata, "ben.traineddata")
        if (!model.exists() || model.length() == 0L) {
            context.assets.open("tessdata/ben.traineddata").use { input ->
                model.outputStream().use { input.copyTo(it) }
            }
        }
        val tess = TessBaseAPI()
        try {
            if (!tess.init(base.absolutePath, "ben")) return emptyList()
            tess.setImage(bitmap)
            val text = tess.getUTF8Text() ?: return emptyList()
            return OcrPayslipLayout.cleanLines(text.lines())
        } finally {
            runCatching { tess.recycle() }
        }
    }
}
