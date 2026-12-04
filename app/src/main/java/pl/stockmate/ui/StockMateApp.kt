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
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import pl.stockmate.R

private enum class Tab(val route: String, val title: String, val icon: Int) {
    Dashboard("dashboard", "Pulpit", R.drawable.ic_dashboard),
    Products("products", "Produkty", R.drawable.ic_products),
    History("history?productId={productId}", "Historia", R.drawable.ic_history),
    Settings("settings", "Ustawienia", R.drawable.ic_settings)
}

@Composable
fun StockMateApp(model: InventoryViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Tab.entries.firstOrNull { it.route == entry?.destination?.route } ?: Tab.Dashboard
    val inventory by model.inventory.collectAsStateWithLifecycle()
    val products = (inventory as? InventoryState.Ready)?.products
    val snackbar = remember { SnackbarHostState() }
    val mutation by model.saveState.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            NavigationBar {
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
            Text(current.title, Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.headlineLarge)
            SnackbarHost(snackbar)
            NavHost(nav, startDestination = Tab.Dashboard.route) {
                composable(Tab.Dashboard.route) { InventoryContent(inventory, model::retry) { DashboardScreen(products) } }
                composable(Tab.Products.route) {
                    ProductsScreen(
                        inventory, mutation, snackbar, model::save, model::delete, model::clearSaveState,
                        model::retry, model::move, { nav.navigate("history?productId=$it") }
                    )
                }
                composable(
                    Tab.History.route,
                    arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L })
                ) { historyEntry ->
                    HistoryScreen(model, historyEntry.arguments?.getLong("productId")?.takeIf { it > 0 })
                }
                composable(Tab.Settings.route) { SettingsScreen() }
            }
        }
    }
}

@Composable
private fun InventoryContent(state: InventoryState, onRetry: () -> Unit, content: @Composable () -> Unit) {
    if (state == InventoryState.Failed) {
        Text("Nie udało się odczytać magazynu.", color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry) { Text("Spróbuj ponownie") }
    } else {
        content()
    }
}
