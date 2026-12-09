package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Customer
import com.example.model.CustomerServiceStatus
import com.example.model.InternetPlan
import com.example.model.Invoice
import com.example.model.InvoiceStatus
import com.example.model.MikrotikRouter
import com.example.model.OperatorProfile
import com.example.model.PaymentMethod
import com.example.model.PaymentRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BillingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google sebelum mengakses Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeCollection(
        userId: String,
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/$subcollection"
        emitAll(
            userDoc(userId).collection(subcollection)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOperatorProfile(userId: String): Flow<OperatorProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val docRef = userDoc(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            OperatorProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeRouters(userId: String): Flow<List<MikrotikRouter>> =
        observeCollection(userId, "routers", MikrotikRouter::class.java)

    fun observePlans(userId: String): Flow<List<InternetPlan>> =
        observeCollection(userId, "plans", InternetPlan::class.java)

    fun observeCustomers(userId: String): Flow<List<Customer>> =
        observeCollection(userId, "customers", Customer::class.java)

    fun observeInvoices(userId: String): Flow<List<Invoice>> =
        observeCollection(userId, "invoices", Invoice::class.java)

    fun observePayments(userId: String): Flow<List<PaymentRecord>> =
        observeCollection(userId, "payments", PaymentRecord::class.java)

    suspend fun saveOperatorProfile(
        businessName: String,
        paymentBankInfo: String,
        qrisNote: String,
        whatsappTemplate: String,
        exists: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = businessName.trim().take(80)
            require(cleanName.isNotBlank()) { "Nama usaha wajib diisi." }
            val docRef = userDoc(uid)
            docPath = docRef.path
            val cleanBank = paymentBankInfo.trim().take(200)
            val cleanQris = qrisNote.trim().take(200)
            val cleanWa = whatsappTemplate.trim().take(400)
            if (exists) {
                docRef.update(
                    mapOf(
                        "businessName" to cleanName,
                        "paymentBankInfo" to cleanBank,
                        "qrisNote" to cleanQris,
                        "whatsappTemplate" to cleanWa,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "businessName" to cleanName,
                        "paymentBankInfo" to cleanBank,
                        "qrisNote" to cleanQris,
                        "whatsappTemplate" to cleanWa,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (exists) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRouter(router: MikrotikRouter): Result<Unit> {
        val isUpdate = router.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/routers"
        return try {
            val uid = requireUserId()
            val cleanName = router.name.trim().take(60)
            val cleanHost = router.host.trim().take(120)
            val cleanUser = router.username.trim().take(60)
            val cleanPass = router.password.take(100)
            val cleanNotes = router.notes.trim().take(200)
            require(cleanName.isNotBlank()) { "Nama router wajib diisi." }
            require(cleanHost.isNotBlank()) { "Host / IP router wajib diisi." }
            require(router.port in 1L..65535L) { "Port harus di antara 1 sampai 65535." }
            require(cleanUser.isNotBlank()) { "Username router wajib diisi." }

            val colRef = userDoc(uid).collection("routers")
            val docRef = if (isUpdate) colRef.document(router.id) else colRef.document()
            docPath = docRef.path

            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "host" to cleanHost,
                        "port" to router.port,
                        "protocol" to router.resolvedProtocol().name,
                        "username" to cleanUser,
                        "password" to cleanPass,
                        "useHttps" to router.useHttps,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "host" to cleanHost,
                        "port" to router.port,
                        "protocol" to router.resolvedProtocol().name,
                        "username" to cleanUser,
                        "password" to cleanPass,
                        "useHttps" to router.useHttps,
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRouter(routerId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/routers/$routerId"
        return try {
            val uid = requireUserId()
            require(routerId.isNotBlank())
            val docRef = userDoc(uid).collection("routers").document(routerId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePlan(plan: InternetPlan): Result<Unit> {
        val isUpdate = plan.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/plans"
        return try {
            val uid = requireUserId()
            val cleanName = plan.name.trim().take(60)
            val cleanSpeed = plan.speedLabel.trim().take(40)
            val cleanProfile = plan.mikrotikProfile.trim().take(60)
            require(cleanName.isNotBlank()) { "Nama paket wajib diisi." }
            require(cleanSpeed.isNotBlank()) { "Kecepatan paket wajib diisi." }
            require(cleanProfile.isNotBlank()) { "Profil MikroTik wajib diisi." }
            require(plan.monthlyPrice in 0L..100_000_000L) { "Harga bulanan tidak valid." }

            val colRef = userDoc(uid).collection("plans")
            val docRef = if (isUpdate) colRef.document(plan.id) else colRef.document()
            docPath = docRef.path

            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "speedLabel" to cleanSpeed,
                        "mikrotikProfile" to cleanProfile,
                        "monthlyPrice" to plan.monthlyPrice,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "speedLabel" to cleanSpeed,
                        "mikrotikProfile" to cleanProfile,
                        "monthlyPrice" to plan.monthlyPrice,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlan(planId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/plans/$planId"
        return try {
            val uid = requireUserId()
            require(planId.isNotBlank())
            val docRef = userDoc(uid).collection("plans").document(planId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCustomer(customer: Customer): Result<Unit> {
        val isUpdate = customer.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers"
        return try {
            val uid = requireUserId()
            val cleanName = customer.name.trim().take(80)
            val cleanPhone = customer.phone.trim().take(30)
            val cleanAddress = customer.address.trim().take(160)
            val cleanPppoe = customer.pppoeUsername.trim().take(60)
            val cleanRouterName = customer.routerName.trim().take(60)
            val cleanPlanName = customer.planName.trim().take(60)
            require(cleanName.isNotBlank()) { "Nama pelanggan wajib diisi." }
            require(cleanPppoe.isNotBlank()) { "Username PPPoE/Hotspot wajib diisi." }
            require(cleanPlanName.isNotBlank()) { "Nama paket wajib diisi." }
            require(customer.monthlyPrice in 0L..100_000_000L) { "Tagihan bulanan tidak valid." }
            require(customer.dueDay in 1L..28L) { "Tanggal jatuh tempo harus antara 1 - 28." }

            val colRef = userDoc(uid).collection("customers")
            val docRef = if (isUpdate) colRef.document(customer.id) else colRef.document()
            docPath = docRef.path

            val baseFields = mutableMapOf<String, Any>(
                "name" to cleanName,
                "phone" to cleanPhone,
                "address" to cleanAddress,
                "pppoeUsername" to cleanPppoe,
                "serviceType" to customer.resolvedServiceType().name,
                "routerId" to customer.routerId.take(128),
                "routerName" to cleanRouterName,
                "planId" to customer.planId.take(128),
                "planName" to cleanPlanName,
                "monthlyPrice" to customer.monthlyPrice,
                "dueDay" to customer.dueDay,
                "serviceStatus" to customer.resolvedStatus().name,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isUpdate) {
                docRef.update(baseFields).await()
            } else {
                baseFields["userId"] to uid
                baseFields["userId"] = uid
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isUpdate) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerStatus(
        customerId: String,
        newStatus: CustomerServiceStatus
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank())
            val docRef = userDoc(uid).collection("customers").document(customerId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "serviceStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank())
            val docRef = userDoc(uid).collection("customers").document(customerId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createInvoice(
        customer: Customer,
        invoiceNumber: String,
        periodLabel: String,
        dueDateLabel: String,
        amount: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices"
        return try {
            val uid = requireUserId()
            require(customer.id.isNotBlank()) { "Pelanggan harus tersimpan terlebih dahulu." }
            require(invoiceNumber.isNotBlank()) { "Nomor tagihan wajib diisi." }
            require(periodLabel.isNotBlank()) { "Periode tagihan wajib diisi." }
            require(amount in 0L..100_000_000L) { "Nominal tagihan tidak valid." }

            val docRef = userDoc(uid).collection("invoices").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "invoiceNumber" to invoiceNumber.trim().take(40),
                "customerId" to customer.id.take(128),
                "customerName" to customer.name.trim().take(80),
                "customerPhone" to customer.phone.trim().take(30),
                "pppoeUsername" to customer.pppoeUsername.trim().take(60),
                "planName" to customer.planName.trim().take(60),
                "periodLabel" to periodLabel.trim().take(30),
                "amount" to amount,
                "dueDateLabel" to dueDateLabel.trim().take(30),
                "status" to InvoiceStatus.UNPAID.name,
                "paymentMethod" to "",
                "paymentReference" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun generateMonthlyInvoices(
        customers: List<Customer>,
        existingInvoices: List<Invoice>,
        periodLabel: String,
        monthDisplayName: String
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices"
        return try {
            val uid = requireUserId()
            val alreadyBilledCustomerIds = existingInvoices
                .filter { it.periodLabel == periodLabel }
                .map { it.customerId }
                .toSet()

            val targets = customers.filter {
                it.id.isNotBlank() &&
                    it.resolvedStatus() != CustomerServiceStatus.SUSPENDED &&
                    it.id !in alreadyBilledCustomerIds
            }

            if (targets.isEmpty()) return Result.success(0)

            val colRef = userDoc(uid).collection("invoices")
            docPath = colRef.path
            val batch = db.batch()
            val periodCode = periodLabel.replace("-", "")
            targets.forEachIndexed { idx, customer ->
                val docRef = colRef.document()
                val seq = (existingInvoices.size + idx + 1).toString().padStart(3, '0')
                val invNumber = "INV-$periodCode-$seq"
                val dueLabel = "${customer.dueDay} $monthDisplayName"
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "invoiceNumber" to invNumber.take(40),
                        "customerId" to customer.id.take(128),
                        "customerName" to customer.name.trim().take(80),
                        "customerPhone" to customer.phone.trim().take(30),
                        "pppoeUsername" to customer.pppoeUsername.trim().take(60),
                        "planName" to customer.planName.trim().take(60),
                        "periodLabel" to periodLabel.take(30),
                        "amount" to customer.monthlyPrice.coerceIn(0L, 100_000_000L),
                        "dueDateLabel" to dueLabel.take(30),
                        "status" to InvoiceStatus.UNPAID.name,
                        "paymentMethod" to "",
                        "paymentReference" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markInvoiceOverdue(invoiceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices/$invoiceId"
        return try {
            val uid = requireUserId()
            require(invoiceId.isNotBlank())
            val docRef = userDoc(uid).collection("invoices").document(invoiceId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to InvoiceStatus.OVERDUE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInvoice(invoiceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices/$invoiceId"
        return try {
            val uid = requireUserId()
            require(invoiceId.isNotBlank())
            val docRef = userDoc(uid).collection("invoices").document(invoiceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        invoice: Invoice,
        method: PaymentMethod,
        reference: String,
        note: String,
        restoreCustomerIfIsolated: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/invoices/${invoice.id}"
        return try {
            val uid = requireUserId()
            require(invoice.id.isNotBlank())
            require(invoice.amount > 0L) { "Nominal pembayaran harus lebih dari Rp 0." }
            require(invoice.resolvedStatus() != InvoiceStatus.PAID) { "Tagihan ini sudah lunas." }

            val batch = db.batch()
            val invRef = userDoc(uid).collection("invoices").document(invoice.id)
            docPath = invRef.path

            val cleanRef = reference.trim().take(80)
            val cleanNote = note.trim().take(160)

            batch.update(
                invRef,
                mapOf(
                    "status" to InvoiceStatus.PAID.name,
                    "paymentMethod" to method.name,
                    "paymentReference" to cleanRef,
                    "paidAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val payRef = userDoc(uid).collection("payments").document()
            batch.set(
                payRef,
                mapOf(
                    "userId" to uid,
                    "invoiceId" to invoice.id.take(128),
                    "invoiceNumber" to invoice.invoiceNumber.take(40),
                    "customerId" to invoice.customerId.take(128),
                    "customerName" to invoice.customerName.take(80),
                    "amount" to invoice.amount,
                    "method" to method.name,
                    "reference" to cleanRef,
                    "note" to cleanNote,
                    "paidAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            if (restoreCustomerIfIsolated && invoice.customerId.isNotBlank()) {
                val custRef = userDoc(uid).collection("customers").document(invoice.customerId)
                batch.update(
                    custRef,
                    mapOf(
                        "serviceStatus" to CustomerServiceStatus.ACTIVE.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
