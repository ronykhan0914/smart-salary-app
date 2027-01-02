package com.ronykhan.smart.salary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate
import java.time.YearMonth

/*
 * মূল ওয়েব অ্যাপের ক্যালেন্ডার পদ্ধতি হুবহু (রনির সংশোধন, 2027-01-02):
 * ডায়নামিক (মাস/বছর বদলানো যায়), আকারে ছোট, তারিখ নির্বাচন করলেই
 * নিজে থেকে বন্ধ হয়ে যায় — আলাদা "ঠিক আছে" চাপতে হয় না।
 * Smart Salary-র date picker (যোগদানের তারিখ) এটাই ব্যবহার করে;
 * বড় Material DatePickerDialog আর নেই। (তাকওয়া আলাদা অ্যাপ।)
 */

private val COMPACT_BN_MONTHS = listOf(
    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")
private val COMPACT_BN_WEEKDAYS = listOf("রবি", "সোম", "মঙ্গল", "বুধ", "বৃহঃ", "শুক্র", "শনি")

/** মাসের গ্রিড: প্রথম সারির ফাঁকা ঘরসহ তারিখের তালিকা (null = ফাঁকা)। */
internal fun compactCalendarCells(ym: YearMonth): List<LocalDate?> {
    val first = ym.atDay(1)
    // রবিবার থেকে সপ্তাহ শুরু (মূল ক্যালেন্ডারের মতো)
    val lead = first.dayOfWeek.value % 7
    val cells = ArrayList<LocalDate?>(lead + ym.lengthOfMonth())
    repeat(lead) { cells.add(null) }
    for (d in 1..ym.lengthOfMonth()) cells.add(ym.atDay(d))
    while (cells.size % 7 != 0) cells.add(null)
    return cells
}

@Composable
internal fun CompactDatePickerDialog(
    initial: LocalDate,
    maxDate: LocalDate? = null,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    var ym by remember(initial) { mutableStateOf(YearMonth.from(initial)) }
    val today = LocalDate.now()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Card,
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                // মাস/বছর নেভিগেশন: ‹ › মাস, « » বছর (ডায়নামিক)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        NavArrow("«") { ym = ym.minusYears(1) }
                        NavArrow("‹") { ym = ym.minusMonths(1) }
                    }
                    Text(
                        "${COMPACT_BN_MONTHS[ym.monthValue - 1]} ${bnYear(ym.year)}",
                        color = TextMain, fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row {
                        NavArrow("›") { ym = ym.plusMonths(1) }
                        NavArrow("»") { ym = ym.plusYears(1) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    COMPACT_BN_WEEKDAYS.forEach { w ->
                        Text(
                            w, color = TextMuted, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                compactCalendarCells(ym).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            Box(
                                Modifier.weight(1f).height(38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (date != null) {
                                    val disabled = maxDate != null && date.isAfter(maxDate)
                                    val selected = date == initial
                                    Box(
                                        Modifier.size(34.dp).clip(CircleShape)
                                            .background(
                                                if (selected) Mint else Color.Transparent)
                                            .then(
                                                if (date == today && !selected)
                                                    Modifier.border(1.dp, Mint, CircleShape)
                                                else Modifier)
                                            .alpha(if (disabled) 0.3f else 1f)
                                            .clickable(enabled = !disabled) {
                                                // তারিখ নির্বাচন করলেই বন্ধ
                                                onPick(date)
                                                onDismiss()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            bn(date.dayOfMonth),
                                            color = if (selected) Bg else TextMain,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected)
                                                FontWeight.ExtraBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        val pick = if (maxDate != null && today.isAfter(maxDate))
                            maxDate else today
                        onPick(pick)
                        onDismiss()
                    }) { Text("আজ", color = Mint, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = onDismiss) {
                        Text("বাতিল", color = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavArrow(label: String, onClick: () -> Unit) {
    Text(
        label, color = Mint, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onClick() }
            .padding(top = 3.dp)
    )
}
