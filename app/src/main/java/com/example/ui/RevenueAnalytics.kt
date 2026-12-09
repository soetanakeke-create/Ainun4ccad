package com.example.ui

import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.PaymentMethod
import com.example.model.PaymentRecord
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class MonthlyRevenuePoint(
    val periodKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val paidAmount: Long,
    val pendingAmount: Long,
    val paidCount: Int,
    val pendingCount: Int,
    val qrisAmount: Long,
    val transferAmount: Long,
    val cashAmount: Long
) {
    val totalBilledAmount: Long get() = paidAmount + pendingAmount
}

private val PERIOD_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")

private val SHORT_MONTH_NAMES = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

private val FULL_MONTH_NAMES = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember"
)

private fun timestampToPeriodKey(ts: Timestamp?): String? {
    val date = ts?.toDate() ?: return null
    return SimpleDateFormat("yyyy-MM", Locale.US).format(date)
}

private fun parseYearMonth(periodKey: String): Pair<Int, Int>? {
    val clean = periodKey.trim()
    if (!PERIOD_REGEX.matches(clean)) return null
    val parts = clean.split("-")
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    if (month !in 1..12 || year !in 2000..2100) return null
    return year to month
}

private fun formatShortLabel(year: Int, month: Int): String =
    SHORT_MONTH_NAMES[(month - 1).coerceIn(0, 11)]

private fun formatFullLabel(year: Int, month: Int): String =
    "${FULL_MONTH_NAMES[(month - 1).coerceIn(0, 11)]} $year"

private data class MutableMonthBucket(
    var paidAmount: Long = 0L,
    var pendingAmount: Long = 0L,
    var paidCount: Int = 0,
    var pendingCount: Int = 0,
    var qrisAmount: Long = 0L,
    var transferAmount: Long = 0L,
    var cashAmount: Long = 0L
)

fun buildMonthlyRevenueSeries(
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    monthsCount: Int = 6,
    anchorPeriodKey: String = currentPeriodKey()
): List<MonthlyRevenuePoint> {
    val safeMonthsCount = monthsCount.coerceIn(1, 24)
    val buckets = mutableMapOf<String, MutableMonthBucket>()
    val invoiceIds = HashSet<String>(invoices.size)

    var latestPeriod = anchorPeriodKey.takeIf { parseYearMonth(it) != null } ?: "2026-12"

    fun considerPeriod(key: String) {
        if (parseYearMonth(key) != null && key > latestPeriod) {
            latestPeriod = key
        }
    }

    for (invoice in invoices) {
        if (invoice.id.isNotBlank()) invoiceIds.add(invoice.id)
        val key = invoice.periodLabel.trim().takeIf { parseYearMonth(it) != null }
            ?: timestampToPeriodKey(invoice.paidAt ?: invoice.createdAt)
            ?: latestPeriod
        considerPeriod(key)
        val bucket = buckets.getOrPut(key) { MutableMonthBucket() }
        if (invoice.resolvedStatus() == InvoiceStatus.PAID) {
            bucket.paidAmount += invoice.amount
            bucket.paidCount += 1
            when (invoice.resolvedMethod()) {
                PaymentMethod.QRIS -> bucket.qrisAmount += invoice.amount
                PaymentMethod.TRANSFER -> bucket.transferAmount += invoice.amount
                PaymentMethod.CASH, null -> bucket.cashAmount += invoice.amount
            }
        } else {
            bucket.pendingAmount += invoice.amount
            bucket.pendingCount += 1
        }
    }

    // Include standalone payments whose parent invoice was removed so historical ledger stays accurate
    for (payment in payments) {
        if (payment.invoiceId.isNotBlank() && payment.invoiceId in invoiceIds) continue
        val key = timestampToPeriodKey(payment.paidAt ?: payment.createdAt) ?: latestPeriod
        considerPeriod(key)
        val bucket = buckets.getOrPut(key) { MutableMonthBucket() }
        bucket.paidAmount += payment.amount
        bucket.paidCount += 1
        when (payment.resolvedMethod()) {
            PaymentMethod.QRIS -> bucket.qrisAmount += payment.amount
            PaymentMethod.TRANSFER -> bucket.transferAmount += payment.amount
            PaymentMethod.CASH -> bucket.cashAmount += payment.amount
        }
    }

    val (endYear, endMonth) = parseYearMonth(latestPeriod) ?: run {
        val cal = Calendar.getInstance()
        cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, endYear)
        set(Calendar.MONTH, endMonth - 1)
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, -(safeMonthsCount - 1))
    }

    val formatter = SimpleDateFormat("yyyy-MM", Locale.US)
    val result = ArrayList<MonthlyRevenuePoint>(safeMonthsCount)
    repeat(safeMonthsCount) {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val key = formatter.format(cal.time)
        val b = buckets[key]
        result.add(
            MonthlyRevenuePoint(
                periodKey = key,
                shortLabel = formatShortLabel(y, m),
                fullLabel = formatFullLabel(y, m),
                paidAmount = b?.paidAmount ?: 0L,
                pendingAmount = b?.pendingAmount ?: 0L,
                paidCount = b?.paidCount ?: 0,
                pendingCount = b?.pendingCount ?: 0,
                qrisAmount = b?.qrisAmount ?: 0L,
                transferAmount = b?.transferAmount ?: 0L,
                cashAmount = b?.cashAmount ?: 0L
            )
        )
        cal.add(Calendar.MONTH, 1)
    }
    return result
}

fun computeMoMChangePercent(points: List<MonthlyRevenuePoint>, index: Int): Int? {
    if (index <= 0 || index !in points.indices) return null
    val prev = points[index - 1].paidAmount
    if (prev <= 0L) return null
    val curr = points[index].paidAmount
    return (((curr - prev).toDouble() / prev.toDouble()) * 100.0).toInt()
}
