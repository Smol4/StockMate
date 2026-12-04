package pl.stockmate.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import pl.stockmate.R

private const val scannerRoute = "scanner?editingId={editingId}"

private enum class Tab(val route: String, val title: String, val icon: Int) {
    Dashboard("dashboard", "Pulpit", R.drawable.ic_dashboard),
    Products("products", "Produkty", R.drawable.ic_products),
    History("history?productId={productId}", "Historia", R.drawable.ic_history),
    Reports("reports", "Raporty", R.drawable.ic_reports),
    Settings("settings", "Ustawienia", R.drawable.ic_settings)
}

@Composable
internal fun StockMateApp(model: InventoryViewModel, account: AccountViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val scanning = entry?.destination?.route == scannerRoute
    val current = Tab.entries.firstOrNull { it.route == entry?.destination?.route } ?: Tab.Dashboard
    fun openScanner(editingId: Long?) {
        nav.navigate(if (editingId == null) "scanner" else "scanner?editingId=$editingId") {
            launchSingleTop = true
        }
    }
    fun returnToProducts(key: String, id: Long? = null, code: String? = null) {
        if (nav.currentDestination?.route == scannerRoute) nav.popBackStack()
        if (nav.currentDestination?.route != Tab.Products.route) {
            nav.navigate(Tab.Products.route) { launchSingleTop = true }
        }
        nav.currentBackStackEntry?.savedStateHandle?.let {
            if (id != null) it[key] = id
            if (code != null) it[key] = code
        }
    }
    val inventory by model.inventory.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val mutation by model.saveState.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            if (!scanning) NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == current,
                        enabled = mutation != SaveState.Saving,
                        onClick = click@{
                            if (tab == current) return@click
                            nav.navigate(if (tab == Tab.History) "history" else tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(tab.title, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).padding(horizontal = 20.dp)) {
            Text(if (scanning) "Skaner kodów" else current.title, Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.headlineLarge)
            SnackbarHost(snackbar)
            NavHost(nav, startDestination = Tab.Dashboard.route) {
                composable(Tab.Dashboard.route) {
                    val dashboard = viewModel { model.dashboard() }
                    DashboardScreen(dashboard, { openScanner(null) }, { returnToProducts("scannedProduct", id = it) },
                        { nav.navigate("history") { launchSingleTop = true } })
                }
                composable(Tab.Reports.route) {
                    val reports = viewModel { model.reports(createSavedStateHandle()) }
                    ReportsScreen(reports)
                }
                composable(Tab.Products.route) { productEntry ->
                    val results = productEntry.savedStateHandle
                    val productId by results.getStateFlow<Long?>("scannedProduct", null).collectAsStateWithLifecycle()
                    val newCode by results.getStateFlow<String?>("newProductCode", null).collectAsStateWithLifecycle()
                    val formCode by results.getStateFlow<String?>("formCode", null).collectAsStateWithLifecycle()
                    ProductsScreen(
                        inventory, mutation, snackbar, model::save, model::delete, model::clearSaveState,
                        model::retry, model::move, { nav.navigate("history?productId=$it") },
                        ::openScanner, productId, newCode, formCode,
                        { results["scannedProduct"] = null },
                        { results["newProductCode"] = null },
                        { results["formCode"] = null }
                    )
                }
                composable(
                    Tab.History.route,
                    arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L })
                ) { historyEntry ->
                    HistoryScreen(model, historyEntry.arguments?.getLong("productId")?.takeIf { it > 0 })
                }
                composable(
                    scannerRoute, arguments = listOf(navArgument("editingId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    })
                ) { scannerEntry ->
                    val id = scannerEntry.arguments?.getLong("editingId") ?: -1L
                    val scanner = viewModel(viewModelStoreOwner = scannerEntry) {
                        model.scanner(assign = id >= 0, editingId = id.takeIf { it > 0 })
                    }
                    ScannerScreen(
                        scanner,
                        onBack = { nav.popBackStack() },
                        onProduct = { returnToProducts("scannedProduct", id = it) },
                        onNewProduct = { returnToProducts("newProductCode", code = it) },
                        onAssign = { returnToProducts("formCode", code = it) }
                    )
                }
                composable(Tab.Settings.route) { SettingsScreen(account) }
            }
        }
    }
}
