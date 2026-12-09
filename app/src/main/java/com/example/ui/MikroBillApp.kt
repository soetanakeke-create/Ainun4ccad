package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOut
import com.example.data.BillingRepository
import com.example.data.MikroTikApiClient
import com.example.model.Invoice
import com.google.firebase.firestore.FirebaseFirestore

object MikroBillRoutes {
    const val DASHBOARD = "dashboard"
    const val MONITORING = "monitoring"
    const val CUSTOMERS = "customers"
    const val BILLING = "billing"
}

private data class NavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavItem(
        route = MikroBillRoutes.DASHBOARD,
        label = "Beranda",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_dashboard"
    ),
    NavItem(
        route = MikroBillRoutes.MONITORING,
        label = "Router",
        selectedIcon = Icons.Filled.Router,
        unselectedIcon = Icons.Outlined.Router,
        testTag = "nav_monitoring"
    ),
    NavItem(
        route = MikroBillRoutes.CUSTOMERS,
        label = "Pelanggan",
        selectedIcon = Icons.Filled.Groups,
        unselectedIcon = Icons.Outlined.Groups,
        testTag = "nav_customers"
    ),
    NavItem(
        route = MikroBillRoutes.BILLING,
        label = "Billing",
        selectedIcon = Icons.Filled.ReceiptLong,
        unselectedIcon = Icons.Outlined.ReceiptLong,
        testTag = "nav_billing"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MikroBillApp(
    currentUserId: String,
    userEmail: String?,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MikroBillViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MikroBillViewModel(
                    repository = BillingRepository(db),
                    mikroTikApiClient = MikroTikApiClient(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.operatorProfile.collectAsStateWithLifecycle()
    val routersState by viewModel.routers.collectAsStateWithLifecycle()
    val plansState by viewModel.plans.collectAsStateWithLifecycle()
    val customersState by viewModel.customers.collectAsStateWithLifecycle()
    val invoicesState by viewModel.invoices.collectAsStateWithLifecycle()
    val paymentsState by viewModel.payments.collectAsStateWithLifecycle()
    val selectedRouterId by viewModel.selectedRouterId.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isPollingRouter by viewModel.isPollingRouter.collectAsStateWithLifecycle()
    val diagnosticReport by viewModel.diagnosticReport.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var showSettings by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var invoiceToPay by remember { mutableStateOf<Invoice?>(null) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MikroBillRoutes.DASHBOARD

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "MikroBill",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        IconButton(
                            onClick = { showGuide = true },
                            modifier = Modifier.testTag("top_guide_button")
                        ) {
                            Icon(Icons.Outlined.Architecture, contentDescription = "Panduan arsitektur")
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.testTag("settings_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan akun")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = MikroBillRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(MikroBillRoutes.DASHBOARD) {
                        DashboardScreen(
                            profileState = profileState,
                            routersState = routersState,
                            customersState = customersState,
                            invoicesState = invoicesState,
                            paymentsState = paymentsState,
                            selectedRouterId = selectedRouterId,
                            telemetry = telemetry,
                            isPollingRouter = isPollingRouter,
                            onSelectAndPollRouter = viewModel::selectAndPollRouter,
                            onNavigateToMonitoring = { navigateTo(MikroBillRoutes.MONITORING) },
                            onNavigateToCustomers = { navigateTo(MikroBillRoutes.CUSTOMERS) },
                            onNavigateToBilling = { navigateTo(MikroBillRoutes.BILLING) },
                            onOpenArchitectureGuide = { showGuide = true },
                            onPayInvoice = { invoiceToPay = it }
                        )
                    }
                    composable(MikroBillRoutes.MONITORING) {
                        MonitoringScreen(
                            routersState = routersState,
                            selectedRouterId = selectedRouterId,
                            telemetry = telemetry,
                            isPollingRouter = isPollingRouter,
                            diagnosticReport = diagnosticReport,
                            onSelectAndPollRouter = viewModel::selectAndPollRouter,
                            onRefreshTelemetry = viewModel::refreshTelemetry,
                            onDiagnoseRouter = viewModel::diagnoseRouter,
                            onSaveRouter = viewModel::saveRouter,
                            onDeleteRouter = viewModel::deleteRouter,
                            onTogglePppSecret = viewModel::toggleRouterPppSecret
                        )
                    }
                    composable(MikroBillRoutes.CUSTOMERS) {
                        CustomersScreen(
                            routersState = routersState,
                            plansState = plansState,
                            customersState = customersState,
                            onSavePlan = viewModel::savePlan,
                            onDeletePlan = viewModel::deletePlan,
                            onSaveCustomer = viewModel::saveCustomer,
                            onDeleteCustomer = viewModel::deleteCustomer,
                            onToggleIsolation = viewModel::toggleCustomerIsolation
                        )
                    }
                    composable(MikroBillRoutes.BILLING) {
                        BillingScreen(
                            profileState = profileState,
                            customersState = customersState,
                            invoicesState = invoicesState,
                            paymentsState = paymentsState,
                            onGenerateMonthlyInvoices = viewModel::generateMonthlyInvoices,
                            onCreateSingleInvoice = viewModel::createSingleInvoice,
                            onMarkOverdue = viewModel::markInvoiceOverdue,
                            onDeleteInvoice = viewModel::deleteInvoice,
                            onOpenPaySheet = { invoiceToPay = it }
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            userEmail = userEmail,
            profile = (profileState as? UiState.Success)?.data,
            onDismiss = { showSettings = false },
            onSaveProfile = viewModel::saveOperatorProfile,
            onSignOut = {
                showSettings = false
                signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
            }
        )
    }

    if (showGuide) {
        ArchitectureGuideDialog(onDismiss = { showGuide = false })
    }

    val pendingPay = invoiceToPay
    if (pendingPay != null) {
        val customers = (customersState as? UiState.Success)?.data.orEmpty()
        val routers = (routersState as? UiState.Success)?.data.orEmpty()
        val customer = customers.firstOrNull { it.id == pendingPay.customerId }
        val linkedRouter = customer?.let { cust -> routers.firstOrNull { it.id == cust.routerId } }
        PaymentSettlementDialog(
            invoice = pendingPay,
            customer = customer,
            profile = (profileState as? UiState.Success)?.data,
            onDismiss = { invoiceToPay = null },
            onConfirmPayment = { method, ref, note ->
                viewModel.recordPayment(
                    invoice = pendingPay,
                    method = method,
                    reference = ref,
                    note = note,
                    customer = customer,
                    linkedRouter = linkedRouter
                )
                invoiceToPay = null
            }
        )
    }
}
