package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ServiceType(val label: String) {
    PPPOE("PPPoE"),
    HOTSPOT("Hotspot");

    companion object {
        fun fromRaw(raw: String?): ServiceType =
            entries.firstOrNull { it.name == raw } ?: PPPOE
    }
}

enum class CustomerServiceStatus(val label: String) {
    ACTIVE("Aktif"),
    ISOLATED("Terisolir"),
    SUSPENDED("Nonaktif");

    companion object {
        fun fromRaw(raw: String?): CustomerServiceStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class InvoiceStatus(val label: String) {
    UNPAID("Belum Bayar"),
    PAID("Lunas"),
    OVERDUE("Jatuh Tempo");

    companion object {
        fun fromRaw(raw: String?): InvoiceStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class PaymentMethod(val label: String) {
    QRIS("QRIS"),
    TRANSFER("Transfer Bank"),
    CASH("Tunai");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod? =
            entries.firstOrNull { it.name == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class OperatorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "MikroBill Net",
    val paymentBankInfo: String = "",
    val qrisNote: String = "",
    val whatsappTemplate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class RouterProtocol(val label: String, val defaultPort: Long, val defaultTlsPort: Long) {
    API("RouterOS API (8728)", 8728L, 8729L),
    REST("REST API v7+ (HTTP)", 80L, 443L);

    companion object {
        fun fromRaw(raw: String?): RouterProtocol? =
            entries.firstOrNull { it.name == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class MikrotikRouter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val host: String = "",
    val port: Long = 8728L,
    val protocol: String = "",
    val username: String = "admin",
    val password: String = "",
    val useHttps: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedProtocol(): RouterProtocol =
        RouterProtocol.fromRaw(protocol)
            ?: if (port == 80L || port == 443L) RouterProtocol.REST else RouterProtocol.API

    fun cleanHost(): String {
        val noScheme = host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .trim()
        // Strip :port if user accidentally pasted host:port into the host field
        val colonIdx = noScheme.lastIndexOf(':')
        return if (colonIdx > 0 && noScheme.substring(colonIdx + 1).all { it.isDigit() }) {
            noScheme.substring(0, colonIdx)
        } else {
            noScheme
        }
    }

    fun baseUrl(): String {
        val scheme = if (useHttps) "https" else "http"
        return "$scheme://${cleanHost()}:$port/rest"
    }

    fun connectionSummary(): String {
        val proto = resolvedProtocol()
        return if (proto == RouterProtocol.API) {
            val tlsTag = if (useHttps) "API-SSL" else "API"
            "$tlsTag://${cleanHost()}:$port"
        } else {
            baseUrl()
        }
    }
}

@Keep
@IgnoreExtraProperties
data class InternetPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val speedLabel: String = "",
    val mikrotikProfile: String = "",
    val monthlyPrice: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val pppoeUsername: String = "",
    val serviceType: String = ServiceType.PPPOE.name,
    val routerId: String = "",
    val routerName: String = "",
    val planId: String = "",
    val planName: String = "",
    val monthlyPrice: Long = 0L,
    val dueDay: Long = 10L,
    val serviceStatus: String = CustomerServiceStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedServiceType(): ServiceType = ServiceType.fromRaw(serviceType)
    fun resolvedStatus(): CustomerServiceStatus = CustomerServiceStatus.fromRaw(serviceStatus)
}

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val pppoeUsername: String = "",
    val planName: String = "",
    val periodLabel: String = "",
    val amount: Long = 0L,
    val dueDateLabel: String = "",
    val status: String = InvoiceStatus.UNPAID.name,
    val paymentMethod: String = "",
    val paymentReference: String = "",
    @ServerTimestamp val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): InvoiceStatus = InvoiceStatus.fromRaw(status)
    fun resolvedMethod(): PaymentMethod? = PaymentMethod.fromRaw(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val amount: Long = 0L,
    val method: String = PaymentMethod.CASH.name,
    val reference: String = "",
    val note: String = "",
    @ServerTimestamp val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedMethod(): PaymentMethod = PaymentMethod.fromRaw(method) ?: PaymentMethod.CASH
}

// --- Live MikroTik RouterOS REST Telemetry Models (In-Memory / Real HTTP) ---

data class RouterSystemResource(
    val boardName: String = "-",
    val version: String = "-",
    val cpuLoadPercent: Int = 0,
    val freeMemoryBytes: Long = 0L,
    val totalMemoryBytes: Long = 0L,
    val uptime: String = "-",
    val architecture: String = "-"
) {
    val usedMemoryPercent: Int
        get() = if (totalMemoryBytes > 0L) {
            (((totalMemoryBytes - freeMemoryBytes).toDouble() / totalMemoryBytes.toDouble()) * 100.0)
                .toInt().coerceIn(0, 100)
        } else 0
}

data class RouterInterfaceStats(
    val id: String,
    val name: String,
    val type: String,
    val rxBytes: Long,
    val txBytes: Long,
    val running: Boolean,
    val disabled: Boolean
)

data class PppActiveSession(
    val id: String,
    val name: String,
    val service: String,
    val callerId: String,
    val address: String,
    val uptime: String
)

data class HotspotActiveSession(
    val id: String,
    val user: String,
    val address: String,
    val macAddress: String,
    val uptime: String,
    val bytesIn: Long,
    val bytesOut: Long
)

data class PppSecretItem(
    val id: String,
    val name: String,
    val profile: String,
    val service: String,
    val disabled: Boolean,
    val comment: String
)

data class RouterLiveTelemetry(
    val routerId: String,
    val routerName: String,
    val isReachable: Boolean,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
    val resource: RouterSystemResource? = null,
    val interfaces: List<RouterInterfaceStats> = emptyList(),
    val pppActive: List<PppActiveSession> = emptyList(),
    val hotspotActive: List<HotspotActiveSession> = emptyList(),
    val pppSecrets: List<PppSecretItem> = emptyList(),
    val fetchedAtMillis: Long = System.currentTimeMillis()
)
