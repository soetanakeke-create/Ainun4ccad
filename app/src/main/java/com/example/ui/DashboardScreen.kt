package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.CustomerServiceStatus
import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.MikrotikRouter
import com.example.model.OperatorProfile
import com.example.model.PaymentRecord
import com.example.model.RouterLiveTelemetry
import com.example.ui.components.CircularGauge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiCard
import com.example.ui.components.MonoTag
import com.example.ui.components.MonthlyRevenueChartCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun DashboardScreen(
    profileState: UiState<OperatorProfile?>,
    routersState: UiState<List<MikrotikRouter>>,
    customersState: UiState<List<Customer>>,
    invoicesState: UiState<List<Invoice>>,
    paymentsState: UiState<List<PaymentRecord>>,
    selectedRouterId: String?,
    telemetry: RouterLiveTelemetry?,
    isPollingRouter: Boolean,
    onSelectAndPollRouter: (MikrotikRouter) -> Unit,
    onNavigateToMonitoring: () -> Unit,
    onNavigateToCustomers: () -> Unit,
    onNavigateToBilling: () -> Unit,
    onOpenArchitectureGuide: () -> Unit,
    onPayInvoice: (Invoice) -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val routers = (routersState as? UiState.Success)?.data.orEmpty()
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val invoices = (invoicesState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

    val paidInvoices = invoices.filter { it.resolvedStatus() == InvoiceStatus.PAID }
    val pendingInvoices = invoices.filter { it.resolvedStatus() != InvoiceStatus.PAID }
    val totalPaidRevenue = paidInvoices.sumOf { it.amount }
    val totalPendingAmount = pendingInvoices.sumOf { it.amount }
    val activeCustomers = customers.count { it.resolvedStatus() == CustomerServiceStatus.ACTIVE }
    val isolatedCustomers = customers.count { it.resolvedStatus() == CustomerServiceStatus.ISOLATED }

    val activeRouter = routers.firstOrNull { it.id == selectedRouterId } ?: routers.firstOrNull()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Business Header Card
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile?.businessName?.ifBlank { "MikroBill Net" } ?: "MikroBill Net",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Periode ${currentMonthDisplay()} • Monitoring & Billing",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (telemetry?.isReachable == true) "NOC Online" else "${routers.size} Router",
                                containerColor = if (telemetry?.isReachable == true) {
                                    EmeraldSignal.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (telemetry?.isReachable == true) {
                                    EmeraldSignal
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onNavigateToBilling,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("quick_billing_button")
                            ) {
                                Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Tagihan")
                            }
                            OutlinedButton(
                                onClick = onOpenArchitectureGuide,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("architecture_guide_button")
                            ) {
                                Icon(Icons.Outlined.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Arsitektur")
                            }
                        }
                    }
                }
            }

            // KPI Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiCard(
                            title = "Pemasukan Lunas",
                            value = formatRupiah(totalPaidRevenue),
                            subtitle = "${paidInvoices.size} invoice terbayar",
                            icon = Icons.Outlined.AccountBalanceWallet,
                            accentColor = EmeraldSignal,
                            useMonospaceValue = true,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = "Belum Terbayar",
                            value = formatRupiah(totalPendingAmount),
                            subtitle = "${pendingInvoices.size} invoice aktif",
                            icon = Icons.Outlined.WarningAmber,
                            accentColor = if (pendingInvoices.isNotEmpty()) AmberWarning else EmeraldSignal,
                            useMonospaceValue = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiCard(
                            title = "Pelanggan",
                            value = "${customers.size}",
                            subtitle = "$activeCustomers aktif • $isolatedCustomers isolir",
                            icon = Icons.Outlined.Groups,
                            accentColor = CyanElectric,
                            useMonospaceValue = true,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = "Router MikroTik",
                            value = "${routers.size}",
                            subtitle = if (telemetry?.isReachable == true) {
                                "${telemetry.pppActive.size} PPPoE aktif"
                            } else {
                                "Tap Router untuk cek"
                            },
                            icon = Icons.Outlined.Router,
                            accentColor = if (telemetry?.isReachable == true) EmeraldSignal else CyanElectric,
                            useMonospaceValue = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Monthly Revenue & Trend Chart
            item {
                MonthlyRevenueChartCard(
                    invoices = invoices,
                    payments = payments
                )
            }

            // Collection Progress Canvas Bar
            if (invoices.isNotEmpty()) {
                item {
                    val paidRatio = paidInvoices.size.toFloat() / invoices.size.toFloat()
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Rasio Pelunasan Tagihan",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(paidRatio * 100).toInt()}% (${paidInvoices.size}/${invoices.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSignal
                                )
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                            ) {
                                drawRoundRect(
                                    color = trackColor,
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                                drawRoundRect(
                                    color = EmeraldSignal,
                                    size = Size(size.width * paidRatio.coerceIn(0f, 1f), size.height),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }

            // Live Router Telemetry Section
            item {
                SectionHeader(
                    title = "Status Router Live",
                    trailing = {
                        TextButton(onClick = onNavigateToMonitoring) {
                            Text("Detail Router")
                        }
                    }
                )
            }

            item {
                if (routers.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Router,
                        title = "Belum Ada Router MikroTik",
                        description = "Tambahkan router RouterOS v7+ Anda untuk memantau CPU, RAM, trafik interface, dan mengisolir PPPoE langsung.",
                        action = {
                            Button(
                                onClick = onNavigateToMonitoring,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Tambah Router MikroTik")
                            }
                        }
                    )
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(routers, key = { it.id }) { router ->
                                    FilterChip(
                                        selected = activeRouter?.id == router.id,
                                        onClick = { onSelectAndPollRouter(router) },
                                        label = { Text(router.name) }
                                    )
                                }
                            }

                            if (activeRouter != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeRouter.name,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        MonoTag(text = "${activeRouter.host}:${activeRouter.port}")
                                    }
                                    FilledTonalButton(
                                        onClick = { onSelectAndPollRouter(activeRouter) },
                                        enabled = !isPollingRouter,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        if (isPollingRouter) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.size(6.dp))
                                        Text("Cek Live")
                                    }
                                }
                            }

                            if (telemetry != null && telemetry.routerId == activeRouter?.id) {
                                if (telemetry.isReachable && telemetry.resource != null) {
                                    val res = telemetry.resource
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        CircularGauge(
                                            percent = res.cpuLoadPercent,
                                            label = "CPU Load",
                                            accentColor = if (res.cpuLoadPercent > 80) CoralAlert else CyanElectric
                                        )
                                        CircularGauge(
                                            percent = res.usedMemoryPercent,
                                            label = "Memori",
                                            accentColor = if (res.usedMemoryPercent > 85) AmberWarning else EmeraldSignal
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${res.boardName} • ROS ${res.version}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Uptime ${res.uptime} (${telemetry.latencyMs} ms)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldSignal
                                        )
                                    }
                                } else {
                                    Text(
                                        text = telemetry.errorMessage ?: "Router tidak dapat dijangkau.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pending Invoices Quick List
            item {
                SectionHeader(
                    title = "Tagihan Perlu Diproses",
                    trailing = {
                        TextButton(onClick = onNavigateToBilling) {
                            Text("Semua Tagihan")
                        }
                    }
                )
            }

            if (pendingInvoices.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.ReceiptLong,
                        title = if (customers.isEmpty()) "Mulai Tambah Pelanggan" else "Semua Tagihan Lunas",
                        description = if (customers.isEmpty()) {
                            "Tambahkan paket internet dan pelanggan PPPoE/Hotspot terlebih dahulu untuk membuat tagihan bulanan."
                        } else {
                            "Tidak ada tagihan yang menunggu pembayaran saat ini."
                        },
                        action = if (customers.isEmpty()) {
                            {
                                Button(
                                    onClick = onNavigateToCustomers,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Kelola Pelanggan")
                                }
                            }
                        } else null
                    )
                }
            } else {
                items(pendingInvoices.take(4), key = { it.id }) { invoice ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = invoice.customerName,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${invoice.planName} • Tempo ${invoice.dueDateLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiah(invoice.amount),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = { onPayInvoice(invoice) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Bayar")
                            }
                        }
                    }
                }
            }
        }
    }
}
