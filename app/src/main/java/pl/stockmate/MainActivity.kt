package pl.stockmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.stockmate.ui.AccountViewModel
import pl.stockmate.ui.InventoryViewModel
import pl.stockmate.ui.StockMateApp
import pl.stockmate.ui.StockMateTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val stockMate = application as StockMateApplication
        setContent {
            StockMateTheme {
                val account = viewModel { AccountViewModel(stockMate) }
                val user by account.user.collectAsStateWithLifecycle()
                val uid = user?.uid
                val repository = remember(uid) { stockMate.warehouse(uid) }
                key(uid) {
                    val model = viewModel(key = "inventory:${uid ?: "local"}") { InventoryViewModel(repository) }
                    StockMateApp(model, account)
                }
            }
        }
    }
}
