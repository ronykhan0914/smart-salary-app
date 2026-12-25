package com.ronykhan.smart.salary.payslip

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.ronykhan.smart.salary.salary.PayslipDetail
import java.io.File
import java.io.FileOutputStream

/**
 * পে-স্লিপ PDF তৈরি (Android PdfDocument, কোনো বাড়তি লাইব্রেরি নয়) ও share intent।
 * দ্রষ্টব্য: PDF-এ বাংলা হরফ ফোনের ফন্টের ওপর নির্ভর করে; চূড়ান্ত যাচাই বাস্তব
 * ডিভাইসে করতে হবে (ধাপ ৬)। সংখ্যা ইংরেজি অঙ্কে ছাপা হয় যাতে হিসাব স্পষ্ট থাকে।
 */
object PayslipPdf {
    fun share(context: Context, employeeName: String, monthLabel: String,
              d: PayslipDetail.Detail): String {
        return try {
            val file = create(context, employeeName, monthLabel, d)
            val uri = FileProvider.getUriForFile(
                context, context.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "পে-স্লিপ — $monthLabel")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "পে-স্লিপ শেয়ার করুন"))
            "PDF তৈরি হয়েছে, শেয়ার করার অপশন খুলেছে"
        } catch (e: Exception) {
            "PDF তৈরি হয়নি: ${e.message}"
        }
    }

    private fun create(context: Context, name: String, monthLabel: String,
                       d: PayslipDetail.Detail): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create()) // A4
        val canvas = page.canvas
        val title = Paint().apply { textSize = 22f; isFakeBoldText = true }
        val normal = Paint().apply { textSize = 14f }
        val bold = Paint().apply { textSize = 14f; isFakeBoldText = true }
        var y = 60f
        fun line(text: String, paint: Paint = normal, gap: Float = 24f) {
            canvas.drawText(text, 48f, y, paint); y += gap
        }
        fun row(label: String, value: Double, paint: Paint = normal) {
            canvas.drawText(label, 48f, y, paint)
            canvas.drawText("%.2f".format(value), 430f, y, paint); y += 24f
        }
        line("Smart Salary — Payslip", title, 34f)
        line("Month: $monthLabel")
        if (name.isNotBlank()) line("Employee: $name")
        y += 10f
        row("Basic", d.structure.basic); row("House rent", d.structure.house)
        row("Medical", d.structure.medical); row("Travel", d.structure.travel)
        row("Food", d.structure.food); row("Salary total", d.salaryTotal, bold)
        row("Tiffin bill", d.tiffin); row("Night bill", d.night)
        row("Attendance bonus", d.inputs.bonus); row("Festival bonus", d.inputs.festival)
        row("Overtime (${d.otHours}h)", d.ot)
        row("Gross payable", d.gross, bold); y += 10f
        row("Bus fare deduction", d.inputs.bus)
        row("Relative deduction", d.inputs.relativeDed)
        row("Advance loan", d.inputs.loan); row("QS deduction", d.inputs.qsDed)
        row("Maternity adjustment", d.inputs.maternityAdjustment)
        row("Advance", d.inputs.advance)
        row("Absence deduction", d.inputs.absenceDed)
        row("Provident fund", d.inputs.fund); row("Income tax", d.inputs.tax)
        row("Revenue stamp", d.inputs.stamp)
        row("Unpaid leave deduction", d.inputs.unpaidDed)
        row("Total deduction", d.deductions, bold)
        row("Net payable", d.net, bold); y += 16f
        line("© Abdur Rahim Khan", normal)
        doc.finishPage(page)
        val dir = File(context.cacheDir, "payslips").apply { mkdirs() }
        val file = File(dir, "payslip-${monthLabel.replace(" ", "-")}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }
}
