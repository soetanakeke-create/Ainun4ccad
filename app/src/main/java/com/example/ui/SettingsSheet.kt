package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.OperatorProfile
import com.example.ui.components.MonoTag

@Composable
fun SettingsDialog(
    userEmail: String?,
    profile: OperatorProfile?,
    onDismiss: () -> Unit,
    onSaveProfile: (businessName: String, bankInfo: String, qrisNote: String, waTemplate: String, exists: Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    var businessName by remember(profile) { mutableStateOf(profile?.businessName ?: "MikroBill Net") }
    var bankInfo by remember(profile) { mutableStateOf(profile?.paymentBankInfo ?: "") }
    var qrisNote by remember(profile) { mutableStateOf(profile?.qrisNote ?: "") }
    var waTemplate by remember(profile) { mutableStateOf(profile?.whatsappTemplate ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Bisnis & Akun") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!userEmail.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Akun Google Terhubung", style = MaterialTheme.typography.labelMedium)
                            MonoTag(text = userEmail)
                        }
                    }
                }

                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it },
                    label = { Text("Nama Usaha ISP / RT-RW Net") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankInfo,
                    onValueChange = { bankInfo = it },
                    label = { Text("Info Rekening / E-Wallet") },
                    placeholder = { Text("BCA 1234567890 a.n. MikroBill Net") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = qrisNote,
                    onValueChange = { qrisNote = it },
                    label = { Text("Catatan QRIS / Merchant") },
                    placeholder = { Text("Scan QRIS di loket / konfirmasi WA") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = waTemplate,
                    onValueChange = { waTemplate = it },
                    label = { Text("Salam Pembuka Tagihan WA") },
                    placeholder = { Text("Halo Bapak/Ibu, berikut tagihan internet:") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button"),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Keluar dari Akun Google")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (businessName.isBlank()) {
                        errorText = "Nama usaha wajib diisi."
                    } else {
                        onSaveProfile(
                            businessName.trim(),
                            bankInfo.trim(),
                            qrisNote.trim(),
                            waTemplate.trim(),
                            profile != null
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun ArchitectureGuideDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arsitektur MikroTik + Billing") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GuideBlock(
                    step = "1. RouterOS Binary API (Port 8728) & REST API v7+ (Port 80/443)",
                    body = "Untuk RouterOS v6 maupun v7, pilih protokol 'RouterOS API (8728)' dan pastikan service 'api' aktif di Winbox (/ip service). Untuk RouterOS v7.1+, Anda juga dapat memilih 'REST API v7+' dengan mengaktifkan service 'www' (80) atau 'www-ssl' (443)."
                )
                GuideBlock(
                    step = "2. Akses Jaringan (LAN vs Emulator Cloud)",
                    body = "IP lokal (192.168.88.1) hanya bisa diakses jika APK diinstall di HP Android pada WiFi/VPN yang sama dengan MikroTik. Jika mengetes dari Emulator Cloud di browser, gunakan IP Publik / DDNS MikroTik (/ip cloud) + Port Forwarding atau VPN tunnel ke router."
                )
                GuideBlock(
                    step = "3. Manajemen Pelanggan & Paket",
                    body = "Petakan setiap pelanggan ke Username PPPoE/Hotspot dan Profile MikroTik. Saat menunggak, tekan 'Isolir' untuk menonaktifkan secret PPPoE sekaligus memutus sesi aktif (/rest/ppp/active/remove)."
                )
                GuideBlock(
                    step = "4. Billing, Pembayaran & Auto-Buka Isolir",
                    body = "Buat tagihan bulanan massal di tab Billing. Untuk pembayaran otomatis online (QRIS Dinamis/VA Midtrans/Xendit/Tripay), hubungkan webhook server/Cloud Function ke status invoice Firestore dan aktifkan secret PPPoE kembali saat lunas."
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Mengerti")
            }
        }
    )
}

@Composable
private fun GuideBlock(step: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.small
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(step, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
