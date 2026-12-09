package com.example

import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.PaymentMethod
import com.example.model.PaymentRecord
import com.example.ui.buildMonthlyRevenueSeries
import com.example.ui.components.computeNiceChartMax
import com.example.ui.computeMoMChangePercent
import com.example.ui.formatCompactRupiah
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.Date

class RevenueAnalyticsTest {

    @Test
    fun `buildMonthlyRevenueSeries aggregates paid, pending, methods, and fallback payments accurately`() {
        val decCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 5, 10, 0, 0)
        }
        val invoices = listOf(
            Invoice(
                id = "inv1",
                periodLabel = "2026-10",
                amount = 150_000L,
                status = InvoiceStatus.PAID.name,
                paymentMethod = PaymentMethod.QRIS.name
            ),
            Invoice(
                id = "inv2",
                periodLabel = "2026-11",
                amount = 200_000L,
                status = InvoiceStatus.PAID.name,
                paymentMethod = PaymentMethod.TRANSFER.name
            ),
            Invoice(
                id = "inv3",
                periodLabel = "2026-11",
                amount = 100_000L,
                status = InvoiceStatus.UNPAID.name
            ),
            Invoice(
                id = "inv4",
                periodLabel = "2026-12",
                amount = 300_000L,
                status = InvoiceStatus.PAID.name,
                paymentMethod = PaymentMethod.CASH.name
            )
        )

        val payments = listOf(
            // Duplicate of inv4 -> must NOT double-count
            PaymentRecord(
                id = "pay_dup",
                invoiceId = "inv4",
                amount = 300_000L,
                method = PaymentMethod.CASH.name,
                paidAt = Timestamp(Date(decCal.timeInMillis))
            ),
            // Standalone / deleted-invoice payment -> MUST be included
            PaymentRecord(
                id = "pay_orphan",
                invoiceId = "deleted_inv_99",
                amount = 150_000L,
                method = PaymentMethod.QRIS.name,
                paidAt = Timestamp(Date(decCal.timeInMillis))
            )
        )

        val series = buildMonthlyRevenueSeries(
            invoices = invoices,
            payments = payments,
            monthsCount = 6,
            anchorPeriodKey = "2026-12"
        )

        assertEquals(6, series.size)
        assertEquals("2026-07", series.first().periodKey)
        assertEquals("2026-12", series.last().periodKey)

        val oct = series[3]
        assertEquals("Okt", oct.shortLabel)
        assertEquals(150_000L, oct.paidAmount)
        assertEquals(150_000L, oct.qrisAmount)

        val nov = series[4]
        assertEquals("Nov", nov.shortLabel)
        assertEquals(200_000L, nov.paidAmount)
        assertEquals(100_000L, nov.pendingAmount)
        assertEquals(200_000L, nov.transferAmount)

        val dec = series[5]
        assertEquals("Des", dec.shortLabel)
        assertEquals("Desember 2026", dec.fullLabel)
        assertEquals(450_000L, dec.paidAmount)
        assertEquals(2, dec.paidCount)
        assertEquals(300_000L, dec.cashAmount)
        assertEquals(150_000L, dec.qrisAmount)

        // MoM Dec vs Nov: (450k - 200k) / 200k = +125%
        assertEquals(125, computeMoMChangePercent(series, 5))
        // MoM Aug vs Jul (prev is 0): null
        assertNull(computeMoMChangePercent(series, 1))
    }

    @Test
    fun `formatCompactRupiah and computeNiceChartMax produce clean chart labels`() {
        assertEquals("Rp 0", formatCompactRupiah(0L))
        assertEquals("Rp 500rb", formatCompactRupiah(500_000L))
        assertEquals("Rp 2jt", formatCompactRupiah(2_000_000L))
        assertEquals(1_000_000L, computeNiceChartMax(0L))
        assertEquals(500_000L, computeNiceChartMax(420_000L))
        assertEquals(1_500_000L, computeNiceChartMax(1_250_000L))
    }
}
