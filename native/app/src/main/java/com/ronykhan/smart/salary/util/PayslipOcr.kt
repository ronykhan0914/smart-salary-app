package com.ronykhan.smart.salary.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ronykhan.smart.salary.salary.OcrPayslipLayout

/**
 * পে-স্লিপ ছবি থেকে লেখা পড়া — ML Kit Text Recognition v2 (bundled
 * model, সম্পূর্ণ ফোনে/অফলাইনে; মূল অ্যাপের Tesseract.js-এর Native রূপ)।
 *
 * সীমা (সৎভাবে): ML Kit-এর script model Latin/Chinese/Devanagari/
 * Japanese/Korean — বাংলা নেই। তাই ইংরেজি লেবেল (Basic, House Rent…)
 * ও সব সংখ্যা পড়া যাবে; শুধু বাংলা লেবেলের পে-স্লিপে ক্ষেত্র নাও
 * মিলতে পারে। যা মিলবে না তা ফাঁকা থাকবে, ভুল মান বসানো হবে না।
 *
 * ফল callback-এ আসে (main thread): সফল হলে পরিষ্কার লাইনগুলো
 * (OcrPayslipLayout.cleanLines), ব্যর্থ হলে খালি তালিকা + কারণ।
 */
object PayslipOcr {

    fun recognize(context: Context, uri: Uri,
                  onResult: (lines: List<String>, error: String?) -> Unit) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: Exception) {
            onResult(emptyList(), "ছবি খোলা যায়নি: ${e.message}")
            return
        }
        run(image, onResult)
    }

    fun recognize(bitmap: Bitmap,
                  onResult: (lines: List<String>, error: String?) -> Unit) {
        run(InputImage.fromBitmap(bitmap, 0), onResult)
    }

    private fun run(image: InputImage,
                    onResult: (lines: List<String>, error: String?) -> Unit) {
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
}
