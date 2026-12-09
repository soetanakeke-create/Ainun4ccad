package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Invoice
import com.example.model.PaymentRecord
import com.example.ui.MonthlyRevenuePoint
import com.example.ui.buildMonthlyRevenueSeries
import com.example.ui.computeMoMChangePercent
import com.example.ui.formatCompactRupiah
import com.example.ui.formatRupiah
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

enum class RevenueChartType {
    BAR,
    LINE
}

@Composable
fun MonthlyRevenueChartCard(
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    modifier: Modifier = Modifier,
    title: String = "Pendapatan Per Bulan"
) {
    var monthsRange by remember { mutableIntStateOf(6) }
    var chartType by remember { mutableStateOf(RevenueChartType.BAR) }

    val points = remember(invoices, payments, monthsRange) {
        buildMonthlyRevenueSeries(
            invoices = invoices,
            payments = payments,
            monthsCount = monthsRange
        )
    }

    var selectedIndex by remember { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }
    LaunchedEffect(points.size) {
        selectedIndex = (points.size - 1).coerceAtLeast(0)
    }
    val safeSelectedIndex = selectedIndex.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val selectedPoint = points.getOrNull(safeSelectedIndex)
    val momPercent = computeMoMChangePercent(points, safeSelectedIndex)

    val totalPaidInRange = remember(points) { points.sumOf { it.paidAmount } }
    val hasAnyActivity = remember(points) {
        points.any { it.paidAmount > 0L || it.pendingAmount > 0L }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("monthly_revenue_chart_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header & Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$monthsRange bulan terakhir • Tap bulan untuk detail",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = monthsRange == 6,
                        onClick = { monthsRange = 6 },
                        label = { Text("6 Bln") },
                        modifier = Modifier.testTag("range_6m_chip")
                    )
                    FilterChip(
                        selected = monthsRange == 12,
                        onClick = { monthsRange = 12 },
                        label = { Text("12 Bln") },
                        modifier = Modifier.testTag("range_12m_chip")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = chartType == RevenueChartType.BAR,
                        onClick = { chartType = RevenueChartType.BAR },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.BarChart,
                                contentDescription = "Grafik batang",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Batang") },
                        modifier = Modifier.testTag("chart_bar_chip")
                    )
                    FilterChip(
                        selected = chartType == RevenueChartType.LINE,
                        onClick = { chartType = RevenueChartType.LINE },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.ShowChart,
                                contentDescription = "Grafik tren",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Tren") },
                        modifier = Modifier.testTag("chart_line_chip")
                    )
                }
            }

            // Selected Month Highlight Summary
            if (selectedPoint != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedPoint.fullLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (momPercent != null) {
                                val positive = momPercent >= 0
                                val badgeColor = if (positive) EmeraldSignal else CoralAlert
                                Surface(
                                    color = badgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (positive) Icons.Outlined.TrendingUp else Icons.Outlined.TrendingDown,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${if (positive) "+" else ""}$momPercent% bln lalu",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = formatRupiah(selectedPoint.paidAmount),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = EmeraldSignal,
                                    modifier = Modifier.testTag("selected_month_revenue")
                                )
                                Text(
                                    text = "${selectedPoint.paidCount} transaksi lunas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedPoint.pendingAmount > 0L) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatRupiah(selectedPoint.pendingAmount),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = AmberWarning
                                    )
                                    Text(
                                        text = "${selectedPoint.pendingCount} belum bayar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (selectedPoint.paidAmount > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selectedPoint.qrisAmount > 0L) {
                                    MonoTag(text = "QRIS ${formatCompactRupiah(selectedPoint.qrisAmount)}")
                                }
                                if (selectedPoint.transferAmount > 0L) {
                                    MonoTag(text = "TF ${formatCompactRupiah(selectedPoint.transferAmount)}")
                                }
                                if (selectedPoint.cashAmount > 0L) {
                                    MonoTag(text = "Tunai ${formatCompactRupiah(selectedPoint.cashAmount)}")
                                }
                            }
                        }
                    }
                }
            }

            // Chart Canvas
            if (points.isNotEmpty()) {
                RevenueCanvasChart(
                    points = points,
                    selectedIndex = safeSelectedIndex,
                    chartType = chartType,
                    onSelectIndex = { selectedIndex = it }
                )

                // Month Selector Strip (accessible >= 48dp touch target)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    itemsIndexed(points, key = { _, p -> p.periodKey }) { idx, point ->
                        val isSelected = idx == safeSelectedIndex
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { selectedIndex = idx }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("revenue_month_tab_${point.periodKey}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = point.shortLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            if (!hasAnyActivity) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Grafik otomatis terisi saat tagihan dibuat dan pembayaran ditandai lunas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Legend & Range Total
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = EmeraldSignal, label = "Lunas")
                    LegendDot(color = AmberWarning, label = "Belum Bayar")
                }
                Text(
                    text = "Total: ${formatRupiah(totalPaidInRange)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RevenueCanvasChart(
    points: List<MonthlyRevenuePoint>,
    selectedIndex: Int,
    chartType: RevenueChartType,
    onSelectIndex: (Int) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = JetBrainsMonoFamily,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val highlightBgColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)

    val rawMax = remember(points) {
        points.maxOfOrNull { maxOf(it.paidAmount, it.pendingAmount) } ?: 0L
    }
    val niceMax = remember(rawMax) { computeNiceChartMax(rawMax) }

    var animateKey by remember { mutableStateOf(false) }
    LaunchedEffect(points, chartType) {
        animateKey = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (animateKey) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "chartReveal"
    )

    val leftPadDp = 58.dp

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .testTag("monthly_revenue_chart_canvas")
            .pointerInput(points.size) {
                detectTapGestures { offset ->
                    val leftPx = leftPadDp.toPx()
                    val plotWidth = (size.width - leftPx).coerceAtLeast(1f)
                    if (offset.x >= leftPx && points.isNotEmpty()) {
                        val relX = ((offset.x - leftPx) / plotWidth).coerceIn(0f, 0.9999f)
                        val tappedIdx = (relX * points.size).toInt().coerceIn(0, points.lastIndex)
                        onSelectIndex(tappedIdx)
                    }
                }
            }
    ) {
        val leftPadPx = leftPadDp.toPx()
        val topPadPx = 12.dp.toPx()
        val bottomPadPx = 10.dp.toPx()
        val rightPadPx = 6.dp.toPx()

        val plotLeft = leftPadPx
        val plotRight = (size.width - rightPadPx).coerceAtLeast(plotLeft + 1f)
        val plotWidth = plotRight - plotLeft
        val plotTop = topPadPx
        val plotBottom = (size.height - bottomPadPx).coerceAtLeast(plotTop + 1f)
        val plotHeight = plotBottom - plotTop

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        val ticks = listOf(1f, 0.5f, 0f)
        ticks.forEach { ratio ->
            val y = plotBottom - plotHeight * ratio
            drawLine(
                color = gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (ratio == 0f) 1.5.dp.toPx() else 1.dp.toPx(),
                pathEffect = if (ratio == 0f) null else dashEffect
            )
            val tickValue = (niceMax * ratio).toLong()
            val labelText = formatCompactRupiah(tickValue)
            val measured = textMeasurer.measure(text = labelText, style = axisLabelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    x = (plotLeft - measured.size.width - 8.dp.toPx()).coerceAtLeast(0f),
                    y = (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height)
                )
            )
        }

        val count = points.size.coerceAtLeast(1)
        val slotWidth = plotWidth / count

        // Selected column subtle highlight
        val selX = plotLeft + selectedIndex * slotWidth
        drawRoundRect(
            color = highlightBgColor,
            topLeft = Offset(selX + 2.dp.toPx(), plotTop),
            size = Size((slotWidth - 4.dp.toPx()).coerceAtLeast(1f), plotHeight),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        )

        if (chartType == RevenueChartType.BAR) {
            val paidBrush = Brush.verticalGradient(
                colors = listOf(EmeraldSignal, CyanElectric),
                startY = plotTop,
                endY = plotBottom
            )
            points.forEachIndexed { idx, point ->
                val centerX = plotLeft + (idx + 0.5f) * slotWidth
                val hasPending = point.pendingAmount > 0L
                val maxBarW = if (count > 8) 10.dp.toPx() else 18.dp.toPx()
                val barW = minOf(maxBarW, slotWidth * if (hasPending) 0.34f else 0.54f)
                val gap = if (hasPending) 3.dp.toPx() else 0f

                val paidH = ((point.paidAmount.toFloat() / niceMax.toFloat()) * plotHeight * animProgress)
                    .coerceIn(0f, plotHeight)
                val paidLeft = if (hasPending) centerX - barW - gap / 2f else centerX - barW / 2f

                if (paidH > 0f) {
                    val alpha = if (idx == selectedIndex) 1f else 0.78f
                    drawRoundRect(
                        brush = paidBrush,
                        topLeft = Offset(paidLeft, plotBottom - paidH),
                        size = Size(barW, paidH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        alpha = alpha
                    )
                }

                if (hasPending) {
                    val pendingH = ((point.pendingAmount.toFloat() / niceMax.toFloat()) * plotHeight * animProgress)
                        .coerceIn(0f, plotHeight)
                    if (pendingH > 0f) {
                        val pendingLeft = centerX + gap / 2f
                        drawRoundRect(
                            color = AmberWarning.copy(alpha = if (idx == selectedIndex) 0.9f else 0.6f),
                            topLeft = Offset(pendingLeft, plotBottom - pendingH),
                            size = Size(barW, pendingH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }
        } else {
            // Line + Area chart for paid revenue
            val paidOffsets = points.mapIndexed { idx, point ->
                val x = plotLeft + (idx + 0.5f) * slotWidth
                val yRatio = (point.paidAmount.toFloat() / niceMax.toFloat()) * animProgress
                val y = plotBottom - (yRatio * plotHeight).coerceIn(0f, plotHeight)
                Offset(x, y)
            }

            if (paidOffsets.size >= 2) {
                val linePath = Path().apply {
                    moveTo(paidOffsets.first().x, paidOffsets.first().y)
                    for (i in 1 until paidOffsets.size) {
                        val prev = paidOffsets[i - 1]
                        val curr = paidOffsets[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(paidOffsets.last().x, plotBottom)
                    lineTo(paidOffsets.first().x, plotBottom)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(EmeraldSignal.copy(alpha = 0.28f), Color.Transparent),
                        startY = plotTop,
                        endY = plotBottom
                    )
                )
                drawPath(
                    path = linePath,
                    color = EmeraldSignal,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Pending line if any month has unpaid bills
            if (points.any { it.pendingAmount > 0L } && points.size >= 2) {
                val pendingOffsets = points.mapIndexed { idx, point ->
                    val x = plotLeft + (idx + 0.5f) * slotWidth
                    val yRatio = (point.pendingAmount.toFloat() / niceMax.toFloat()) * animProgress
                    val y = plotBottom - (yRatio * plotHeight).coerceIn(0f, plotHeight)
                    Offset(x, y)
                }
                val pendingPath = Path().apply {
                    moveTo(pendingOffsets.first().x, pendingOffsets.first().y)
                    for (i in 1 until pendingOffsets.size) {
                        lineTo(pendingOffsets[i].x, pendingOffsets[i].y)
                    }
                }
                drawPath(
                    path = pendingPath,
                    color = AmberWarning.copy(alpha = 0.8f),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                        cap = StrokeCap.Round
                    )
                )
            }

            // Data point circles
            paidOffsets.forEachIndexed { idx, pt ->
                val isSel = idx == selectedIndex
                if (isSel) {
                    drawCircle(
                        color = EmeraldSignal.copy(alpha = 0.25f),
                        radius = 9.dp.toPx(),
                        center = pt
                    )
                }
                drawCircle(
                    color = surfaceColor,
                    radius = if (isSel) 5.5.dp.toPx() else 4.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = EmeraldSignal,
                    radius = if (isSel) 5.5.dp.toPx() else 4.dp.toPx(),
                    center = pt,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun MonthlyBreakdownCard(
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    modifier: Modifier = Modifier
) {
    val points = remember(invoices, payments) {
        buildMonthlyRevenueSeries(invoices = invoices, payments = payments, monthsCount = 6).reversed()
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Rekap Pendapatan 6 Bulan",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            points.forEachIndexed { idx, point ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = point.fullLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${point.paidCount} lunas" +
                                if (point.pendingCount > 0) " • ${point.pendingCount} belum bayar" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatRupiah(point.paidAmount),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (point.paidAmount > 0L) EmeraldSignal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (point.pendingAmount > 0L) {
                            Text(
                                text = "Tunggakan ${formatCompactRupiah(point.pendingAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning
                            )
                        }
                    }
                }
                if (idx < points.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal fun computeNiceChartMax(rawMax: Long): Long {
    if (rawMax <= 0L) return 1_000_000L
    val exponent = log10(rawMax.toDouble()).toInt()
    val magnitude = 10.0.pow(exponent.toDouble())
    val fraction = rawMax / magnitude
    val niceFraction = when {
        fraction <= 1.0 -> 1.0
        fraction <= 1.5 -> 1.5
        fraction <= 2.0 -> 2.0
        fraction <= 3.0 -> 3.0
        fraction <= 5.0 -> 5.0
        fraction <= 7.5 -> 7.5
        else -> 10.0
    }
    return ceil(niceFraction * magnitude).toLong().coerceAtLeast(100_000L)
}
