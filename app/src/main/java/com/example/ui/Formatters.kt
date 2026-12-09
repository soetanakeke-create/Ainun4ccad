package com.example.ui

import android.content.Context
import android.content.Intent
import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.OperatorProfile
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val indonesianLocale = Locale("id", "ID")
private val rupiahFormatter = NumberFormat.getCurrencyInstance(indonesianLocale).apply {
    maximumFractionDigits = 0
}
private val dateFormatter = SimpleDateFormat("dd MMM yyyy, HH:mm", indonesianLocale)
private val monthYearFormatter = SimpleDateFormat("MMM yyyy", indonesianLocale)
private val periodKeyFormatter = SimpleDateFormat("yyyy-MM", Locale.US)

fun formatRupiah(amount: Long): String =
    rupiahFormatter.format(amount).replace("Rp", "Rp ")

fun formatCompactRupiah(amount: Long): String {
    val abs = kotlin.math.abs(amount)
    val prefix = if (amount < 0L) "-Rp " else "Rp "
    return when {
        abs >= 1_000_000_000L -> {
            val v = abs / 1_000_000_000.0
            prefix + if (v % 1.0 == 0.0) "${v.toInt()}M" else String.format(indonesianLocale, "%.1fM", v)
        }
        abs >= 1_000_000L -> {
            val v = abs / 1_000_000.0
            prefix + if (v % 1.0 == 0.0) "${v.toInt()}jt" else String.format(indonesianLocale, "%.1fjt", v)
        }
        abs >= 1_000L -> {
            val v = abs / 1_000L
            "${prefix}${v}rb"
        }
        else -> "${prefix}$abs"
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    val tb = gb * 1024.0
    return when {
        bytes >= tb -> String.format(Locale.US, "%.2f TB", bytes / tb)
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

fun formatTimestamp(ts: Timestamp?): String {
    val date = (ts ?: Timestamp.now()).toDate()
    return dateFormatter.format(date)
}

fun currentPeriodKey(): String = periodKeyFormatter.format(Calendar.getInstance().time)

fun currentMonthDisplay(): String = monthYearFormatter.format(Calendar.getInstance().time)

fun shareInvoiceOrReceipt(
    context: Context,
    invoice: Invoice,
    profile: OperatorProfile?
) {
    val business = profile?.businessName?.ifBlank { "MikroBill Net" } ?: "MikroBill Net"
    val bankInfo = profile?.paymentBankInfo?.takeIf { it.isNotBlank() }
        ?: "Hubungi admin untuk info rekening / QRIS."
    val qrisInfo = profile?.qrisNote?.takeIf { it.isNotBlank() }?.let { "\nQRIS: $it" } ?: ""
    val prefix = profile?.whatsappTemplate?.takeIf { it.isNotBlank() }
        ?: "Halo Bapak/Ibu ${invoice.customerName},"

    val text = if (invoice.resolvedStatus() == InvoiceStatus.PAID) {
        """
        |$business - STRUK PEMBAYARAN LUNAS
        |================================
        |No. Tagihan : ${invoice.invoiceNumber}
        |Pelanggan   : ${invoice.customerName} (${invoice.pppoeUsername})
        |Paket       : ${invoice.planName}
        |Periode     : ${invoice.periodLabel}
        |Nominal     : ${formatRupiah(invoice.amount)}
        |Metode      : ${invoice.resolvedMethod()?.label ?: invoice.paymentMethod}
        |Referensi   : ${invoice.paymentReference.ifBlank { "-" }}
        |Tgl Bayar   : ${formatTimestamp(invoice.paidAt ?: invoice.updatedAt)}
        |Status      : LUNAS
        |
        |Terima kasih atas pembayaran Anda. Layanan internet Anda aktif.
        """.trimMargin()
    } else {
        """
        |$prefix
        |
        |Berikut rincian tagihan internet Anda dari *$business*:
        |No. Tagihan : ${invoice.invoiceNumber}
        |Akun PPPoE  : ${invoice.pppoeUsername}
        |Paket       : ${invoice.planName}
        |Periode     : ${invoice.periodLabel}
        |Jatuh Tempo : ${invoice.dueDateLabel}
        |Total       : ${formatRupiah(invoice.amount)}
        |Status      : ${invoice.resolvedStatus().label.uppercase()}
        |
        |Pembayaran dapat dilakukan melalui:
        |$bankInfo$qrisInfo
        |
        |Mohon kirimkan bukti transfer setelah melakukan pembayaran. Terima kasih!
        """.trimMargin()
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Tagihan ${invoice.invoiceNumber} - $business")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan Tagihan / Struk"))
}
