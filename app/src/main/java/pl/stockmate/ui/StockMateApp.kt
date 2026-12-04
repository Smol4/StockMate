package pl.stockmate.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import pl.stockmate.R

private enum class Tab(val route: String, val title: String, val icon: Int) {
    Dashboard("dashboard", "Pulpit", R.drawable.ic_dashboard),
    Products("products", "Produkty", R.drawable.ic_products),
    History("history", "Historia", R.drawable.ic_history),
    Settings("settings", "Ustawienia", R.drawable.ic_settings)
}

@Composable
fun StockMateApp(model: InventoryViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = Tab.entries.firstOrNull { it.route == entry?.destination?.route } ?: Tab.Dashboard
    val products by model.products.collectAsStateWithLifecycle()
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == current,
                        onClick = {
                            nav.navigate(tab.route) {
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
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Text(current.title, Modifier.padding(vertical = 20.dp), style = MaterialTheme.typography.headlineLarge)
            NavHost(nav, startDestination = Tab.Dashboard.route) {
                composable(Tab.Dashboard.route) { DashboardScreen(products) }
                composable(Tab.Products.route) {
                    val state by model.saveState.collectAsStateWithLifecycle()
                    ProductsScreen(products, state, model::add, model::clearSaveState)
                }
                composable(Tab.History.route) { HistoryScreen(products) }
                composable(Tab.Settings.route) { SettingsScreen() }
            }
        }
    }
}
