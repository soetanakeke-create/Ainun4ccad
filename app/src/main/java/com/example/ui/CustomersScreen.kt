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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.CustomerServiceStatus
import com.example.model.InternetPlan
import com.example.model.MikrotikRouter
import com.example.model.ServiceType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MonoTag
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun CustomersScreen(
    routersState: UiState<List<MikrotikRouter>>,
    plansState: UiState<List<InternetPlan>>,
    customersState: UiState<List<Customer>>,
    onSavePlan: (InternetPlan) -> Unit,
    onDeletePlan: (String) -> Unit,
    onSaveCustomer: (Customer) -> Unit,
    onDeleteCustomer: (String) -> Unit,
    onToggleIsolation: (Customer, MikrotikRouter?) -> Unit
) {
    val routers = (routersState as? UiState.Success)?.data.orEmpty()
    val plans = (plansState as? UiState.Success)?.data.orEmpty()
    val customers = (customersState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<CustomerServiceStatus?>(null) }

    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showCustomerDialog by remember { mutableStateOf(false) }

    var editingPlan by remember { mutableStateOf<InternetPlan?>(null) }
    var showPlanDialog by remember { mutableStateOf(false) }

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
                    text = { Text("Pelanggan (${customers.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Paket Internet (${plans.size})") }
                )
            }

            if (selectedTab == 0) {
                val filteredCustomers = customers.filter { cust ->
                    val matchesQuery = searchQuery.isBlank() ||
                        cust.name.contains(searchQuery, ignoreCase = true) ||
                        cust.pppoeUsername.contains(searchQuery, ignoreCase = true)
                    val matchesStatus = statusFilter == null || cust.resolvedStatus() == statusFilter
                    matchesQuery && matchesStatus
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari nama atau PPPoE...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    editingCustomer = null
                                    showCustomerDialog = true
                                },
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("add_customer_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Tambah")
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
                            items(CustomerServiceStatus.entries) { status ->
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

                    if (filteredCustomers.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Groups,
                                title = "Belum Ada Pelanggan",
                                description = "Tambahkan pelanggan PPPoE atau Hotspot beserta paket internet dan tanggal jatuh tempo bulanannya.",
                                action = {
                                    Button(
                                        onClick = {
                                            editingCustomer = null
                                            showCustomerDialog = true
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Tambah Pelanggan")
                                    }
                                }
                            )
                        }
                    } else {
                        items(filteredCustomers, key = { it.id }) { customer ->
                            val status = customer.resolvedStatus()
                            val linkedRouter = routers.firstOrNull { it.id == customer.routerId }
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
                                            Text(
                                                text = customer.name,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                MonoTag(text = "${customer.resolvedServiceType().label}: ${customer.pppoeUsername}")
                                                MonoTag(text = "Tempo tgl ${customer.dueDay}")
                                            }
                                        }
                                        StatusPill(
                                            text = status.label,
                                            containerColor = when (status) {
                                                CustomerServiceStatus.ACTIVE -> EmeraldSignal.copy(alpha = 0.16f)
                                                CustomerServiceStatus.ISOLATED -> CoralAlert.copy(alpha = 0.16f)
                                                CustomerServiceStatus.SUSPENDED -> AmberWarning.copy(alpha = 0.16f)
                                            },
                                            contentColor = when (status) {
                                                CustomerServiceStatus.ACTIVE -> EmeraldSignal
                                                CustomerServiceStatus.ISOLATED -> CoralAlert
                                                CustomerServiceStatus.SUSPENDED -> AmberWarning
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
                                                text = "${customer.planName} • ${customer.routerName.ifBlank { "Tanpa router" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${formatRupiah(customer.monthlyPrice)} / bln",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            FilledTonalButton(
                                                onClick = { onToggleIsolation(customer, linkedRouter) },
                                                modifier = Modifier.height(48.dp),
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = if (status == CustomerServiceStatus.ISOLATED) {
                                                        EmeraldSignal.copy(alpha = 0.16f)
                                                    } else {
                                                        CoralAlert.copy(alpha = 0.14f)
                                                    }
                                                )
                                            ) {
                                                Text(
                                                    text = if (status == CustomerServiceStatus.ISOLATED) "Buka Isolir" else "Isolir",
                                                    color = if (status == CustomerServiceStatus.ISOLATED) EmeraldSignal else CoralAlert
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    editingCustomer = customer
                                                    showCustomerDialog = true
                                                }
                                            ) {
                                                Icon(Icons.Outlined.Edit, contentDescription = "Edit pelanggan")
                                            }
                                            IconButton(onClick = { onDeleteCustomer(customer.id) }) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Hapus pelanggan",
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
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Daftar Paket Bandwidth",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Button(
                                onClick = {
                                    editingPlan = null
                                    showPlanDialog = true
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_plan_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Paket Baru")
                            }
                        }
                    }

                    if (plans.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Speed,
                                title = "Belum Ada Paket Internet",
                                description = "Buat paket internet (misal Home 10 Mbps - Rp 150.000) yang dipetakan ke profil PPPoE MikroTik.",
                                action = {
                                    Button(
                                        onClick = {
                                            editingPlan = null
                                            showPlanDialog = true
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Buat Paket Internet")
                                    }
                                }
                            )
                        }
                    } else {
                        items(plans, key = { it.id }) { plan ->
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
                                        Text(plan.name, style = MaterialTheme.typography.titleMedium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            MonoTag(text = plan.speedLabel)
                                            MonoTag(text = "Profile: ${plan.mikrotikProfile}")
                                        }
                                        Text(
                                            text = "${formatRupiah(plan.monthlyPrice)} / bulan",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = EmeraldSignal
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = {
                                                editingPlan = plan
                                                showPlanDialog = true
                                            }
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit paket")
                                        }
                                        IconButton(onClick = { onDeletePlan(plan.id) }) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Hapus paket",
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
        }
    }

    if (showPlanDialog) {
        PlanEditorDialog(
            initial = editingPlan,
            onDismiss = { showPlanDialog = false },
            onConfirm = { plan ->
                onSavePlan(plan)
                showPlanDialog = false
            }
        )
    }

    if (showCustomerDialog) {
        CustomerEditorDialog(
            initial = editingCustomer,
            routers = routers,
            plans = plans,
            onDismiss = { showCustomerDialog = false },
            onConfirm = { cust ->
                onSaveCustomer(cust)
                showCustomerDialog = false
            }
        )
    }
}

@Composable
private fun PlanEditorDialog(
    initial: InternetPlan?,
    onDismiss: () -> Unit,
    onConfirm: (InternetPlan) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var speedLabel by remember { mutableStateOf(initial?.speedLabel ?: "10 Mbps") }
    var profile by remember { mutableStateOf(initial?.mikrotikProfile ?: "paket-10m") }
    var priceStr by remember { mutableStateOf((initial?.monthlyPrice ?: 150000L).toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Paket Internet" else "Edit Paket Internet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Paket") },
                    placeholder = { Text("Home 10 Mbps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = speedLabel,
                    onValueChange = { speedLabel = it },
                    label = { Text("Kecepatan") },
                    placeholder = { Text("10M / 5M") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = profile,
                    onValueChange = { profile = it },
                    label = { Text("Nama Profile di MikroTik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Harga Bulanan (Rp)") },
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
                    val price = priceStr.toLongOrNull()
                    when {
                        name.isBlank() -> errorText = "Nama paket wajib diisi."
                        speedLabel.isBlank() -> errorText = "Kecepatan wajib diisi."
                        profile.isBlank() -> errorText = "Profile MikroTik wajib diisi."
                        price == null || price < 0L -> errorText = "Harga bulanan tidak valid."
                        else -> onConfirm(
                            (initial ?: InternetPlan()).copy(
                                name = name.trim(),
                                speedLabel = speedLabel.trim(),
                                mikrotikProfile = profile.trim(),
                                monthlyPrice = price
                            )
                        )
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Batal")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerEditorDialog(
    initial: Customer?,
    routers: List<MikrotikRouter>,
    plans: List<InternetPlan>,
    onDismiss: () -> Unit,
    onConfirm: (Customer) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var pppoeUsername by remember { mutableStateOf(initial?.pppoeUsername ?: "") }
    var serviceType by remember { mutableStateOf(initial?.resolvedServiceType() ?: ServiceType.PPPOE) }
    var selectedRouterId by remember { mutableStateOf(initial?.routerId ?: routers.firstOrNull()?.id.orEmpty()) }
    var selectedRouterName by remember { mutableStateOf(initial?.routerName ?: routers.firstOrNull()?.name.orEmpty()) }
    var selectedPlanId by remember { mutableStateOf(initial?.planId ?: plans.firstOrNull()?.id.orEmpty()) }
    var planName by remember { mutableStateOf(initial?.planName ?: plans.firstOrNull()?.name ?: "Reguler") }
    var priceStr by remember {
        mutableStateOf((initial?.monthlyPrice ?: plans.firstOrNull()?.monthlyPrice ?: 150000L).toString())
    }
    var dueDayStr by remember { mutableStateOf((initial?.dueDay ?: 10L).toString()) }
    var routerExpanded by remember { mutableStateOf(false) }
    var planExpanded by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Pelanggan" else "Edit Pelanggan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Pelanggan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pppoeUsername,
                    onValueChange = { pppoeUsername = it },
                    label = { Text("Username PPPoE / Hotspot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceType.entries.forEach { type ->
                        FilterChip(
                            selected = serviceType == type,
                            onClick = { serviceType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                if (routers.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = routerExpanded,
                        onExpandedChange = { routerExpanded = !routerExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedRouterName.ifBlank { "Pilih Router" },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Router MikroTik") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = routerExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = routerExpanded,
                            onDismissRequest = { routerExpanded = false }
                        ) {
                            routers.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text(r.name) },
                                    onClick = {
                                        selectedRouterId = r.id
                                        selectedRouterName = r.name
                                        routerExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (plans.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = planExpanded,
                        onExpandedChange = { planExpanded = !planExpanded }
                    ) {
                        OutlinedTextField(
                            value = planName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Paket Internet") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = planExpanded,
                            onDismissRequest = { planExpanded = false }
                        ) {
                            plans.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (${formatRupiah(p.monthlyPrice)})") },
                                    onClick = {
                                        selectedPlanId = p.id
                                        planName = p.name
                                        priceStr = p.monthlyPrice.toString()
                                        planExpanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = planName,
                        onValueChange = { planName = it },
                        label = { Text("Nama Paket") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tarif / Bln (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = dueDayStr,
                        onValueChange = { dueDayStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Tgl Tempo") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("No. WhatsApp / HP") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat") },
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
                    val price = priceStr.toLongOrNull()
                    val dueDay = dueDayStr.toLongOrNull()
                    when {
                        name.isBlank() -> errorText = "Nama pelanggan wajib diisi."
                        pppoeUsername.isBlank() -> errorText = "Username PPPoE/Hotspot wajib diisi."
                        planName.isBlank() -> errorText = "Nama paket wajib diisi."
                        price == null || price < 0L -> errorText = "Nominal tarif tidak valid."
                        dueDay == null || dueDay !in 1L..28L -> errorText = "Tanggal jatuh tempo 1 - 28."
                        else -> onConfirm(
                            (initial ?: Customer()).copy(
                                name = name.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                pppoeUsername = pppoeUsername.trim(),
                                serviceType = serviceType.name,
                                routerId = selectedRouterId,
                                routerName = selectedRouterName,
                                planId = selectedPlanId,
                                planName = planName.trim(),
                                monthlyPrice = price,
                                dueDay = dueDay
                            )
                        )
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Batal")
            }
        }
    )
}
