package pl.stockmate.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import pl.stockmate.BuildConfig

@Composable
fun SettingsScreen() {
    Column {
        ListItem(headlineContent = { Text("Motyw") }, supportingContent = { Text("Zgodny z ustawieniami systemu") })
        ListItem(headlineContent = { Text("Dane magazynu") }, supportingContent = { Text("Na tym urządzeniu") })
        ListItem(headlineContent = { Text("Wersja StockMate") }, supportingContent = { Text(BuildConfig.VERSION_NAME) })
    }
}
