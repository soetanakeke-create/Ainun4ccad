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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.MikrotikRouter
import com.example.model.RouterLiveTelemetry
import com.example.ui.components.CircularGauge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MonoTag
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.EmeraldSignal

@Composable
fun MonitoringScreen(
    routersState: UiState<List<MikrotikRouter>>,
    selectedRouterId: String?,
    telemetry: RouterLiveTelemetry?,
    isPollingRouter: Boolean,
    diagnosticReport: String?,
    onSelectAndPollRouter: (MikrotikRouter) -> Unit,
    onRefreshTelemetry: (MikrotikRouter) -> Unit,
    onDiagnoseRouter: (MikrotikRouter) -> Unit,
    onSaveRouter: (MikrotikRouter) -> Unit,
    onDeleteRouter: (String) -> Unit,
    onTogglePppSecret: (MikrotikRouter, String, Boolean) -> Unit
) {
    val routers = (routersState as? UiState.Success)?.data.orEmpty()
    val activeRouter = routers.firstOrNull { it.id == selectedRouterId } ?: routers.firstOrNull()

    var editingRouter by remember { mutableStateOf<MikrotikRouter?>(null) }
    var showRouterDialog by remember { mutableStateOf(false) }
    var detailTabIndex by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Monitoring MikroTik",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "RouterOS API (8728) & REST v7+",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            editingRouter = null
                            showRouterDialog = true
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_router_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Router")
                    }
                }
            }

            if (routersState is UiState.Loading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (routers.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Router,
                        title = "Belum Ada Router Terdaftar",
                        description = "Masukkan IP/Host DDNS, port REST API (80 untuk HTTP atau 443 untuk HTTPS), serta kredensial user MikroTik Anda.",
                        action = {
                            Button(
                                onClick = {
                                    editingRouter = null
                                    showRouterDialog = true
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Tambah Router Pertama")
                            }
                        }
                    )
                }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(routers, key = { it.id }) { router ->
                            FilterChip(
                                selected = activeRouter?.id == router.id,
                                onClick = { onSelectAndPollRouter(router) },
                                label = { Text(router.name) }
                            )
                        }
                    }
                }

                if (activeRouter != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeRouter.name,
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        MonoTag(text = activeRouter.connectionSummary())
                                    }
                                    Row {
                                        IconButton(
                                            onClick = {
                                                editingRouter = activeRouter
                                                showRouterDialog = true
                                            }
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit router")
                                        }
                                        IconButton(
                                            onClick = { onDeleteRouter(activeRouter.id) }
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Hapus router",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onRefreshTelemetry(activeRouter) },
                                        enabled = !isPollingRouter,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("refresh_telemetry_button")
                                    ) {
                                        if (isPollingRouter) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.size(8.dp))
                                            Text("Memuat...")
                                        } else {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("Hubungkan")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onDiagnoseRouter(activeRouter) },
                                        enabled = !isPollingRouter,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("diagnose_router_button")
                                    ) {
                                        Text("Cek Port")
                                    }
                                }
                            }
                        }
                    }

                    if (!diagnosticReport.isNullOrBlank()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Hasil Diagnosa Koneksi",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = diagnosticReport,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    val activeTelemetry = telemetry?.takeIf { it.routerId == activeRouter.id }
                    if (activeTelemetry != null) {
                        if (!activeTelemetry.isReachable) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                    ),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Router Tidak Terjangkau",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = activeTelemetry.errorMessage ?: "Koneksi gagal.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = "Cek VPN / IP Publik: 1) Jika port forward VPN mengarah ke port API MikroTik (8728), pilih 'RouterOS API (8728)' dan isi Port dengan port publik VPN Anda. 2) Di Winbox /ip service api, kosongkan 'Available From' (atau izinkan 0.0.0.0/0). 3) Pastikan Firewall Filter tidak memblokir input port 8728 dari interface VPN.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        } else if (activeTelemetry.resource != null) {
                            val res = activeTelemetry.resource
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${res.boardName} (${res.architecture})",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            StatusPill(
                                                text = "${activeTelemetry.latencyMs} ms",
                                                containerColor = EmeraldSignal.copy(alpha = 0.16f),
                                                contentColor = EmeraldSignal
                                            )
                                        }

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
                                                label = "RAM Terpakai",
                                                accentColor = if (res.usedMemoryPercent > 85) AmberWarning else EmeraldSignal
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            MonoTag(text = "ROS v${res.version}")
                                            MonoTag(text = "Uptime: ${res.uptime}")
                                        }
                                    }
                                }
                            }

                            item {
                                val tabs = listOf(
                                    "Interface (${activeTelemetry.interfaces.size})",
                                    "PPPoE (${activeTelemetry.pppActive.size})",
                                    "Hotspot (${activeTelemetry.hotspotActive.size})",
                                    "Secret (${activeTelemetry.pppSecrets.size})"
                                )
                                TabRow(selectedTabIndex = detailTabIndex) {
                                    tabs.forEachIndexed { idx, title ->
                                        Tab(
                                            selected = detailTabIndex == idx,
                                            onClick = { detailTabIndex = idx },
                                            text = {
                                                Text(
                                                    text = title,
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            when (detailTabIndex) {
                                0 -> {
                                    val maxTraffic = activeTelemetry.interfaces.maxOfOrNull { it.rxBytes + it.txBytes }?.coerceAtLeast(1L) ?: 1L
                                    items(activeTelemetry.interfaces, key = { it.id.ifBlank { it.name } }) { iface ->
                                        val ratio = ((iface.rxBytes + iface.txBytes).toDouble() / maxTraffic.toDouble()).toFloat().coerceIn(0.02f, 1f)
                                        val track = MaterialTheme.colorScheme.surfaceVariant
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(iface.name, style = MaterialTheme.typography.titleSmall)
                                                        Text(iface.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    StatusPill(
                                                        text = if (iface.disabled) "Disabled" else if (iface.running) "Running" else "Idle",
                                                        containerColor = if (iface.running && !iface.disabled) EmeraldSignal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                                        contentColor = if (iface.running && !iface.disabled) EmeraldSignal else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                                                    drawRoundRect(track, cornerRadius = CornerRadius(3.dp.toPx()))
                                                    drawRoundRect(CyanElectric, size = Size(size.width * ratio, size.height), cornerRadius = CornerRadius(3.dp.toPx()))
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    MonoTag(text = "RX: ${formatBytes(iface.rxBytes)}")
                                                    MonoTag(text = "TX: ${formatBytes(iface.txBytes)}")
                                                }
                                            }
                                        }
                                    }
                                }
                                1 -> {
                                    if (activeTelemetry.pppActive.isEmpty()) {
                                        item {
                                            EmptyStatePanel(
                                                icon = Icons.Outlined.WifiTethering,
                                                title = "Tidak Ada Sesi PPPoE Aktif",
                                                description = "Belum ada klien PPPoE yang tersambung saat ini."
                                            )
                                        }
                                    } else {
                                        items(activeTelemetry.pppActive, key = { it.id.ifBlank { it.name } }) { session ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(session.name, style = MaterialTheme.typography.titleSmall)
                                                        MonoTag(text = "${session.address} • ${session.callerId}")
                                                    }
                                                    MonoTag(text = session.uptime)
                                                }
                                            }
                                        }
                                    }
                                }
                                2 -> {
                                    if (activeTelemetry.hotspotActive.isEmpty()) {
                                        item {
                                            EmptyStatePanel(
                                                icon = Icons.Outlined.WifiTethering,
                                                title = "Tidak Ada Sesi Hotspot Aktif",
                                                description = "Belum ada user Hotspot yang login saat ini."
                                            )
                                        }
                                    } else {
                                        items(activeTelemetry.hotspotActive, key = { it.id.ifBlank { it.user } }) { session ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(session.user, style = MaterialTheme.typography.titleSmall)
                                                        MonoTag(text = session.uptime)
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        MonoTag(text = "${session.address} (${session.macAddress})")
                                                        MonoTag(text = "↓${formatBytes(session.bytesIn)} ↑${formatBytes(session.bytesOut)}")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    items(activeTelemetry.pppSecrets, key = { it.id.ifBlank { it.name } }) { secret ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                                    Text(secret.name, style = MaterialTheme.typography.titleSmall)
                                                    MonoTag(text = "Profile: ${secret.profile}")
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        onTogglePppSecret(activeRouter, secret.name, !secret.disabled)
                                                    },
                                                    modifier = Modifier.height(48.dp),
                                                    colors = ButtonDefaults.filledTonalButtonColors(
                                                        containerColor = if (secret.disabled) {
                                                            EmeraldSignal.copy(alpha = 0.16f)
                                                        } else {
                                                            CoralAlert.copy(alpha = 0.14f)
                                                        }
                                                    )
                                                ) {
                                                    Text(
                                                        text = if (secret.disabled) "Aktifkan" else "Isolir",
                                                        color = if (secret.disabled) EmeraldSignal else CoralAlert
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
        }
    }

    if (showRouterDialog) {
        RouterEditorDialog(
            initial = editingRouter,
            onDismiss = { showRouterDialog = false },
            onConfirm = { router ->
                onSaveRouter(router)
                showRouterDialog = false
            }
        )
    }
}

@Composable
private fun RouterEditorDialog(
    initial: MikrotikRouter?,
    onDismiss: () -> Unit,
    onConfirm: (MikrotikRouter) -> Unit
) {
    val initialProtocol = initial?.resolvedProtocol() ?: com.example.model.RouterProtocol.API
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var protocol by remember { mutableStateOf(initialProtocol) }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var portStr by remember { mutableStateOf((initial?.port ?: initialProtocol.defaultPort).toString()) }
    var username by remember { mutableStateOf(initial?.username ?: "admin") }
    var password by remember { mutableStateOf(initial?.password ?: "") }
    var useHttps by remember { mutableStateOf(initial?.useHttps ?: false) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Tambah Router MikroTik" else "Edit Router MikroTik")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Router") },
                    placeholder = { Text("CCR-Utama / RB750Gr3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Protokol Koneksi", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.example.model.RouterProtocol.entries.forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = {
                                protocol = proto
                                portStr = if (useHttps) proto.defaultTlsPort.toString() else proto.defaultPort.toString()
                            },
                            label = { Text(proto.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("IP Publik / Host VPN") },
                        placeholder = { Text("server1.remotegratis.my.id") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { portStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username API") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (protocol == com.example.model.RouterProtocol.API) "Gunakan API-SSL (8729)" else "Gunakan HTTPS (www-ssl)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (protocol == com.example.model.RouterProtocol.API) {
                                "Aktifkan jika memakai api-ssl dengan sertifikat valid"
                            } else {
                                "Aktifkan jika router memakai SSL port 443"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = useHttps,
                        onCheckedChange = {
                            useHttps = it
                            portStr = if (it) protocol.defaultTlsPort.toString() else protocol.defaultPort.toString()
                        }
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan Lokasi (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sanitized = host.trim()
                        .removePrefix("http://")
                        .removePrefix("https://")
                        .substringBefore("/")
                        .trim()
                    val colonIdx = sanitized.lastIndexOf(':')
                    val (finalHost, extractedPort) = if (colonIdx > 0 && sanitized.substring(colonIdx + 1).all { it.isDigit() } && sanitized.substring(colonIdx + 1).isNotEmpty()) {
                        sanitized.substring(0, colonIdx) to sanitized.substring(colonIdx + 1).toLongOrNull()
                    } else {
                        sanitized to null
                    }
                    val port = extractedPort ?: portStr.toLongOrNull()
                    when {
                        name.isBlank() -> errorText = "Nama router wajib diisi."
                        finalHost.isBlank() -> errorText = "Host/IP router wajib diisi."
                        port == null || port !in 1L..65535L -> errorText = "Port harus 1..65535."
                        username.isBlank() -> errorText = "Username wajib diisi."
                        else -> onConfirm(
                            (initial ?: MikrotikRouter()).copy(
                                name = name.trim(),
                                host = finalHost,
                                port = port,
                                protocol = protocol.name,
                                username = username.trim(),
                                password = password,
                                useHttps = useHttps,
                                notes = notes.trim()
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
