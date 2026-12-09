package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BillingRepository
import com.example.data.MikroTikApiClient
import com.example.model.Customer
import com.example.model.CustomerServiceStatus
import com.example.model.InternetPlan
import com.example.model.Invoice
import com.example.model.MikrotikRouter
import com.example.model.OperatorProfile
import com.example.model.PaymentMethod
import com.example.model.PaymentRecord
import com.example.model.RouterLiveTelemetry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MikroBillViewModel(
    private val repository: BillingRepository,
    private val mikroTikApiClient: MikroTikApiClient,
    private val currentUserId: String
) : ViewModel() {

    val operatorProfile: StateFlow<UiState<OperatorProfile?>> =
        repository.observeOperatorProfile(currentUserId)
            .asUiState(TAG, "Gagal memuat profil operator")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val routers: StateFlow<UiState<List<MikrotikRouter>>> =
        repository.observeRouters(currentUserId)
            .asUiState(TAG, "Gagal memuat daftar router")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val plans: StateFlow<UiState<List<InternetPlan>>> =
        repository.observePlans(currentUserId)
            .asUiState(TAG, "Gagal memuat paket internet")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val customers: StateFlow<UiState<List<Customer>>> =
        repository.observeCustomers(currentUserId)
            .asUiState(TAG, "Gagal memuat daftar pelanggan")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val invoices: StateFlow<UiState<List<Invoice>>> =
        repository.observeInvoices(currentUserId)
            .asUiState(TAG, "Gagal memuat daftar tagihan")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val payments: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observePayments(currentUserId)
            .asUiState(TAG, "Gagal memuat riwayat pembayaran")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _selectedRouterId = MutableStateFlow<String?>(null)
    val selectedRouterId: StateFlow<String?> = _selectedRouterId.asStateFlow()

    private val _telemetry = MutableStateFlow<RouterLiveTelemetry?>(null)
    val telemetry: StateFlow<RouterLiveTelemetry?> = _telemetry.asStateFlow()

    private val _isPollingRouter = MutableStateFlow(false)
    val isPollingRouter: StateFlow<Boolean> = _isPollingRouter.asStateFlow()

    private val _diagnosticReport = MutableStateFlow<String?>(null)
    val diagnosticReport: StateFlow<String?> = _diagnosticReport.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun selectAndPollRouter(router: MikrotikRouter) {
        _selectedRouterId.value = router.id
        _diagnosticReport.value = null
        refreshTelemetry(router)
    }

    fun refreshTelemetry(router: MikrotikRouter) {
        viewModelScope.launch {
            _isPollingRouter.value = true
            _diagnosticReport.value = null
            val result = mikroTikApiClient.fetchTelemetry(router)
            _telemetry.value = result
            _isPollingRouter.value = false
        }
    }

    fun diagnoseRouter(router: MikrotikRouter) {
        viewModelScope.launch {
            _isPollingRouter.value = true
            _diagnosticReport.value = mikroTikApiClient.diagnoseConnection(router)
            _isPollingRouter.value = false
        }
    }

    fun toggleRouterPppSecret(router: MikrotikRouter, pppoeUsername: String, disable: Boolean) {
        viewModelScope.launch {
            _isPollingRouter.value = true
            mikroTikApiClient.setPppSecretDisabled(router, pppoeUsername, disable)
                .onSuccess { msg ->
                    _events.tryEmit(msg)
                    _telemetry.value = mikroTikApiClient.fetchTelemetry(router)
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Gagal mengubah status PPPoE di MikroTik")
                }
            _isPollingRouter.value = false
        }
    }

    fun saveOperatorProfile(
        businessName: String,
        paymentBankInfo: String,
        qrisNote: String,
        whatsappTemplate: String,
        exists: Boolean
    ) {
        launchMutation("Profil bisnis berhasil disimpan") {
            repository.saveOperatorProfile(businessName, paymentBankInfo, qrisNote, whatsappTemplate, exists)
        }
    }

    fun saveRouter(router: MikrotikRouter) {
        launchMutation("Konfigurasi router tersimpan") {
            repository.saveRouter(router)
        }
    }

    fun deleteRouter(routerId: String) {
        launchMutation("Router dihapus") {
            repository.deleteRouter(routerId)
        }
    }

    fun savePlan(plan: InternetPlan) {
        launchMutation("Paket internet tersimpan") {
            repository.savePlan(plan)
        }
    }

    fun deletePlan(planId: String) {
        launchMutation("Paket internet dihapus") {
            repository.deletePlan(planId)
        }
    }

    fun saveCustomer(customer: Customer) {
        launchMutation("Data pelanggan tersimpan") {
            repository.saveCustomer(customer)
        }
    }

    fun deleteCustomer(customerId: String) {
        launchMutation("Pelanggan dihapus") {
            repository.deleteCustomer(customerId)
        }
    }

    fun toggleCustomerIsolation(customer: Customer, linkedRouter: MikrotikRouter?) {
        val targetStatus = if (customer.resolvedStatus() == CustomerServiceStatus.ISOLATED) {
            CustomerServiceStatus.ACTIVE
        } else {
            CustomerServiceStatus.ISOLATED
        }
        val shouldDisableInMikrotik = targetStatus == CustomerServiceStatus.ISOLATED

        viewModelScope.launch {
            _isBusy.value = true
            val dbRes = repository.updateCustomerStatus(customer.id, targetStatus)
            if (dbRes.isFailure) {
                _events.tryEmit(dbRes.exceptionOrNull()?.localizedMessage ?: "Gagal mengubah status pelanggan")
                _isBusy.value = false
                return@launch
            }

            if (linkedRouter != null && customer.pppoeUsername.isNotBlank()) {
                val routerRes = mikroTikApiClient.setPppSecretDisabled(
                    router = linkedRouter,
                    pppoeUsername = customer.pppoeUsername,
                    disabled = shouldDisableInMikrotik
                )
                routerRes.onSuccess { msg ->
                    _events.tryEmit("Status ${customer.name} -> ${targetStatus.label}. $msg")
                    if (_selectedRouterId.value == linkedRouter.id) {
                        _telemetry.value = mikroTikApiClient.fetchTelemetry(linkedRouter)
                    }
                }.onFailure { err ->
                    _events.tryEmit(
                        "Status billing diubah ke ${targetStatus.label}, namun MikroTik tidak terjangkau: ${err.localizedMessage}"
                    )
                }
            } else {
                _events.tryEmit("Status layanan ${customer.name} diubah ke ${targetStatus.label}")
            }
            _isBusy.value = false
        }
    }

    fun createSingleInvoice(
        customer: Customer,
        periodLabel: String,
        dueDateLabel: String,
        amount: Long,
        existingCount: Int
    ) {
        val seq = (existingCount + 1).toString().padStart(3, '0')
        val invNum = "INV-${periodLabel.replace("-", "")}-$seq"
        launchMutation("Tagihan $invNum berhasil dibuat") {
            repository.createInvoice(customer, invNum, periodLabel, dueDateLabel, amount)
        }
    }

    fun generateMonthlyInvoices(
        customers: List<Customer>,
        existingInvoices: List<Invoice>,
        periodLabel: String,
        monthDisplayName: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.generateMonthlyInvoices(customers, existingInvoices, periodLabel, monthDisplayName)
                .onSuccess { count ->
                    if (count == 0) {
                        _events.tryEmit("Semua pelanggan aktif sudah memiliki tagihan untuk periode $periodLabel")
                    } else {
                        _events.tryEmit("$count tagihan baru periode $periodLabel berhasil dibuat")
                    }
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Gagal membuat tagihan massal")
                }
            _isBusy.value = false
        }
    }

    fun markInvoiceOverdue(invoiceId: String) {
        launchMutation("Status tagihan ditandai Jatuh Tempo") {
            repository.markInvoiceOverdue(invoiceId)
        }
    }

    fun deleteInvoice(invoiceId: String) {
        launchMutation("Tagihan dihapus") {
            repository.deleteInvoice(invoiceId)
        }
    }

    fun recordPayment(
        invoice: Invoice,
        method: PaymentMethod,
        reference: String,
        note: String,
        customer: Customer?,
        linkedRouter: MikrotikRouter?
    ) {
        val wasIsolated = customer?.resolvedStatus() == CustomerServiceStatus.ISOLATED
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordPayment(
                invoice = invoice,
                method = method,
                reference = reference,
                note = note,
                restoreCustomerIfIsolated = wasIsolated
            )
            res.onSuccess {
                if (wasIsolated && linkedRouter != null && customer != null) {
                    mikroTikApiClient.setPppSecretDisabled(
                        router = linkedRouter,
                        pppoeUsername = customer.pppoeUsername,
                        disabled = false
                    ).onSuccess {
                        _events.tryEmit("Pembayaran lunas & akun ${customer.pppoeUsername} diaktifkan di MikroTik")
                    }.onFailure {
                        _events.tryEmit("Pembayaran lunas! Catatan: router ${linkedRouter.name} tidak terjangkau untuk buka isolir otomatis.")
                    }
                } else {
                    _events.tryEmit("Pembayaran ${invoice.invoiceNumber} sebesar ${formatRupiah(invoice.amount)} tercatat Lunas")
                }
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Gagal mencatat pembayaran")
            }
            _isBusy.value = false
        }
    }

    private fun launchMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            block()
                .onSuccess { _events.tryEmit(successMessage) }
                .onFailure { err -> _events.tryEmit(err.localizedMessage ?: "Operasi gagal") }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "MikroBillVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
