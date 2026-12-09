package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesomeMotion
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.OperatorProfile
import com.example.model.PaymentMethod
import com.example.model.PaymentRecord
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MonoTag
import com.example.ui.components.MonthlyBreakdownCard
import com.example.ui.components.MonthlyRevenueChartCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun BillingScreen(
    profileState: UiState<OperatorProfile?>,
    customersState: UiState<List<Customer>>,
    invoicesState: UiState<List<Invoice>>,
    paymentsState: UiState<List<PaymentRecord>>,
    onGenerateMonthlyInvoices: (List<Customer>, List<Invoice>, String, String) -> Unit,
    onCreateSingleInvoice: (Customer, String, String, Long, Int) -> Unit,
    onMarkOverdue: (String) -> Unit,
    onDeleteInvoice: (String) -> Unit,
    onOpenPaySheet: (Invoice) -> Unit
) {
    val context = LocalContext.current
    val profile = (profileState as? UiState.Success)?.data
    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val invoices = (invoicesState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf<InvoiceStatus?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Tagihan (${invoices.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Riwayat Bayar (${payments.size})") }
                )
            }

            if (selectedTab == 0) {
                val filteredInvoices = invoices
                    .filter { statusFilter == null || it.resolvedStatus() == statusFilter }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onGenerateMonthlyInvoices(
                                        customers,
                                        invoices,
                                        currentPeriodKey(),
                                        currentMonthDisplay()
                                    )
                                },
                                enabled = customers.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("generate_invoices_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesomeMotion, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Generate Bulan Ini")
                            }
                            OutlinedButton(
                                onClick = { showCreateDialog = true },
                                enabled = customers.isNotEmpty(),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Manual")
                            }
                        }
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = statusFilter == null,
                                    onClick = { statusFilter = null },
                                    label = { Text("Semua") }
                                )
                            }
                            items(InvoiceStatus.entries) { status ->
                                FilterChip(
                                    selected = statusFilter == status,
                                    onClick = {
                                        statusFilter = if (statusFilter == status) null else status
                                    },
                                    label = { Text(status.label) }
                                )
                            }
                        }
                    }

                    if (filteredInvoices.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.ReceiptLong,
                                title = if (customers.isEmpty()) "Tambahkan Pelanggan Terlebih Dahulu" else "Belum Ada Tagihan",
                                description = if (customers.isEmpty()) {
                                    "Setelah pelanggan ditambahkan, Anda dapat membuat tagihan bulanan otomatis dalam satu ketukan."
                                } else {
                                    "Tekan 'Generate Bulan Ini' untuk membuat tagihan seluruh pelanggan aktif secara otomatis."
                                }
                            )
                        }
                    } else {
                        items(filteredInvoices, key = { it.id }) { invoice ->
                            val status = invoice.resolvedStatus()
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            MonoTag(text = invoice.invoiceNumber)
                                            Text(
                                                text = invoice.customerName,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "${invoice.planName} • ${invoice.pppoeUsername} • Tempo ${invoice.dueDateLabel}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(
                                            text = status.label,
                                            containerColor = when (status) {
                                                InvoiceStatus.PAID -> EmeraldSignal.copy(alpha = 0.16f)
                                                InvoiceStatus.UNPAID -> AmberWarning.copy(alpha = 0.16f)
                                                InvoiceStatus.OVERDUE -> CoralAlert.copy(alpha = 0.16f)
                                            },
                                            contentColor = when (status) {
                                                InvoiceStatus.PAID -> EmeraldSignal
                                                InvoiceStatus.UNPAID -> AmberWarning
                                                InvoiceStatus.OVERDUE -> CoralAlert
                                            }
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = formatRupiah(invoice.amount),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (status == InvoiceStatus.PAID) EmeraldSignal else MaterialTheme.colorScheme.primary
                                            )
                                            if (status == InvoiceStatus.PAID) {
                                                Text(
                                                    text = "Via ${invoice.resolvedMethod()?.label ?: invoice.paymentMethod}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(
                                                onClick = { shareInvoiceOrReceipt(context, invoice, profile) }
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Share,
                                                    contentDescription = "Bagikan tagihan atau struk"
                                                )
                                            }
                                            if (status != InvoiceStatus.PAID) {
                                                if (status == InvoiceStatus.UNPAID) {
                                                    IconButton(onClick = { onMarkOverdue(invoice.id) }) {
                                                        Icon(
                                                            Icons.Outlined.WarningAmber,
                                                            contentDescription = "Tandai jatuh tempo",
                                                            tint = AmberWarning
                                                        )
                                                    }
                                                }
                                                Button(
                                                    onClick = { onOpenPaySheet(invoice) },
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("pay_invoice_button")
                                                ) {
                                                    Text("Bayar")
                                                }
                                            } else {
                                                FilledTonalButton(
                                                    onClick = { shareInvoiceOrReceipt(context, invoice, profile) },
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Text("Struk")
                                                }
                                            }
                                            IconButton(onClick = { onDeleteInvoice(invoice.id) }) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Hapus tagihan",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val sortedPayments = payments.sortedByDescending { it.paidAt?.seconds ?: 0L }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        MonthlyRevenueChartCard(
                            invoices = invoices,
                            payments = payments,
                            title = "Grafik Pendapatan Bulanan"
                        )
                    }
                    item {
                        MonthlyBreakdownCard(
                            invoices = invoices,
                            payments = payments
                        )
                    }
                    item {
                        SectionHeader(title = "Riwayat Transaksi")
                    }
                    if (sortedPayments.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Payments,
                                title = "Belum Ada Riwayat Pembayaran",
                                description = "Pembayaran tagihan yang sudah lunas (QRIS, Transfer Bank, atau Tunai) akan tercatat di buku kas ini."
                            )
                        }
                    } else {
                        items(sortedPayments, key = { it.id }) { pay ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(pay.customerName, style = MaterialTheme.typography.titleSmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            MonoTag(text = pay.invoiceNumber)
                                            MonoTag(text = pay.resolvedMethod().label)
                                        }
                                        Text(
                                            text = formatTimestamp(pay.paidAt ?: pay.createdAt) +
                                                if (pay.reference.isNotBlank()) " • Ref: ${pay.reference}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = formatRupiah(pay.amount),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = EmeraldSignal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && customers.isNotEmpty()) {
        CreateSingleInvoiceDialog(
            customers = customers,
            onDismiss = { showCreateDialog = false },
            onConfirm = { customer, period, dueLabel, amount ->
                onCreateSingleInvoice(customer, period, dueLabel, amount, invoices.size)
                showCreateDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateSingleInvoiceDialog(
    customers: List<Customer>,
    onDismiss: () -> Unit,
    onConfirm: (Customer, String, String, Long) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(customers.first()) }
    var customerExpanded by remember { mutableStateOf(false) }
    var periodLabel by remember { mutableStateOf(currentPeriodKey()) }
    var dueLabel by remember { mutableStateOf("${selectedCustomer.dueDay} ${currentMonthDisplay()}") }
    var amountStr by remember { mutableStateOf(selectedCustomer.monthlyPrice.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Tagihan Manual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(
                    expanded = customerExpanded,
                    onExpandedChange = { customerExpanded = !customerExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCustomer.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Pelanggan") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = customerExpanded,
                        onDismissRequest = { customerExpanded = false }
                    ) {
                        customers.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.name} (${c.pppoeUsername})") },
                                onClick = {
                                    selectedCustomer = c
                                    dueLabel = "${c.dueDay} ${currentMonthDisplay()}"
                                    amountStr = c.monthlyPrice.toString()
                                    customerExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = periodLabel,
                    onValueChange = { periodLabel = it },
                    label = { Text("Periode (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueLabel,
                    onValueChange = { dueLabel = it },
                    label = { Text("Jatuh Tempo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toLongOrNull()
                    when {
                        periodLabel.isBlank() -> errorText = "Periode wajib diisi."
                        dueLabel.isBlank() -> errorText = "Tanggal jatuh tempo wajib diisi."
                        amt == null || amt < 0L -> errorText = "Nominal tidak valid."
                        else -> onConfirm(selectedCustomer, periodLabel.trim(), dueLabel.trim(), amt)
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Buat Tagihan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun PaymentSettlementDialog(
    invoice: Invoice,
    customer: Customer?,
    profile: OperatorProfile?,
    onDismiss: () -> Unit,
    onConfirmPayment: (PaymentMethod, String, String) -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.QRIS) }
    var reference by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Konfirmasi Pembayaran") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.small
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(invoice.customerName, style = MaterialTheme.typography.titleSmall)
                        MonoTag(text = "${invoice.invoiceNumber} • ${invoice.periodLabel}")
                        Text(
                            text = formatRupiah(invoice.amount),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = EmeraldSignal
                        )
                    }
                }

                Text("Metode Pembayaran", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.label) }
                        )
                    }
                }

                if (selectedMethod != PaymentMethod.CASH && !profile?.paymentBankInfo.isNullOrBlank()) {
                    Text(
                        text = "Info Rekening/QRIS: ${profile?.paymentBankInfo}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("No. Referensi / Bukti (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (customer != null && customer.resolvedStatus().name == "ISOLATED") {
                    Text(
                        text = "Status pelanggan saat ini TERISOLIR. Konfirmasi lunas akan otomatis membuka isolir PPPoE.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSignal
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPayment(selectedMethod, reference.trim(), note.trim()) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_payment_button")
            ) {
                Text("Konfirmasi Lunas")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Batal")
            }
        }
    )
}
