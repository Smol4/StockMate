package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.stockmate.BuildConfig

@Composable
internal fun SettingsScreen(account: AccountViewModel) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AccountScreen(account)
        HorizontalDivider()
        ListItem(headlineContent = { Text("Motyw") }, supportingContent = { Text("Zgodny z ustawieniami systemu") })
        ListItem(headlineContent = { Text("Dane magazynu") }, supportingContent = { Text("Baza lokalna Room") })
        ListItem(headlineContent = { Text("Wersja StockMate") }, supportingContent = { Text(BuildConfig.VERSION_NAME) })
    }
}
