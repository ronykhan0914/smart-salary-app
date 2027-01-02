package com.ronykhan.smart.salary.payslip

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.ronykhan.smart.salary.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * সাধারণ লেখা-ভিত্তিক PDF (Calculator/Report): Android PdfDocument দিয়ে
 * সত্যিকারের A4 PDF ফাইল তৈরি হয়, তারপর share (application/pdf) বা
 * PrintManager দিয়ে প্রিন্ট/PDF-সংরক্ষণ। text/plain share নয়।
 * লম্বা লেখা একাধিক পৃষ্ঠায় ভাগ হয়।
 */
object TextPdf {
    private const val PAGE_W = 595 // A4 @72dpi
    private const val PAGE_H = 842
    private const val MARGIN = 48f
    private const val LINE_H = 22f

    /** লেখাকে পৃষ্ঠা অনুযায়ী লাইনে ভাগ (unit test-যোগ্য বিশুদ্ধ হিসাব) */
    fun paginate(lines: List<String>, linesPerPage: Int): List<List<String>> =
        com.ronykhan.smart.salary.ui.paginateLines(lines, linesPerPage)

    fun linesPerPage(): Int = ((PAGE_H - MARGIN * 2) / LINE_H).toInt()

    fun create(context: Context, fileName: String, title: String,
               body: String): File {
        val doc = PdfDocument()
        try {
            val typeface = try {
                ResourcesCompat.getFont(context, R.font.noto_sans_bengali_regular)
            } catch (e: Exception) { null }
            val titlePaint = Paint().apply {
                textSize = 18f; isFakeBoldText = true; this.typeface = typeface }
            val paint = Paint().apply { textSize = 13f; this.typeface = typeface }
            // লম্বা লাইন কেটে না ফেলে পৃষ্ঠার প্রস্থে মোড়ানো (wrap)
            val wrapped = mutableListOf<String>()
            (listOf(title, "") + body.lines()).forEach { line ->
                var rest = line
                if (rest.isEmpty()) wrapped.add("")
                while (rest.isNotEmpty()) {
                    val n = paint.breakText(rest, true,
                        PAGE_W - MARGIN * 2, null)
                    if (n <= 0) break
                    wrapped.add(rest.substring(0, n))
                    rest = rest.substring(n)
                }
            }
            val pages = paginate(wrapped, linesPerPage())
            pages.forEachIndexed { index, pageLines ->
                val page = doc.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create())
                var y = MARGIN + 18f
                pageLines.forEachIndexed { i, line ->
                    val p = if (index == 0 && i == 0) titlePaint else paint
                    page.canvas.drawText(line, MARGIN, y, p)
                    y += LINE_H
                }
                doc.finishPage(page)
            }
            val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { doc.writeTo(it) }
            return file
        } finally {
            doc.close()
        }
    }

    fun share(context: Context, fileName: String, title: String,
              body: String): String = try {
        val file = create(context, fileName, title, body)
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "PDF শেয়ার করুন"))
        "PDF তৈরি হয়েছে, শেয়ার করার অপশন খুলেছে"
    } catch (e: Exception) {
        "PDF তৈরি হয়নি: ${e.message}"
    }

    fun print(context: Context, fileName: String, title: String,
              body: String): String = try {
        val file = create(context, fileName, title, body)
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(title, object : PrintDocumentAdapter() {
            override fun onLayout(oldAttributes: PrintAttributes?,
                                  newAttributes: PrintAttributes,
                                  cancellationSignal: CancellationSignal?,
                                  callback: LayoutResultCallback,
                                  extras: Bundle?) {
                callback.onLayoutFinished(
                    PrintDocumentInfo.Builder(file.name)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build(), true)
            }
            override fun onWrite(pages: Array<out PageRange>,
                                 destination: ParcelFileDescriptor,
                                 cancellationSignal: CancellationSignal?,
                                 callback: WriteResultCallback) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }, null)
        "প্রিন্ট ডায়ালগ খুলেছে"
    } catch (e: Exception) {
        "প্রিন্ট শুরু হয়নি: ${e.message}"
    }
}
