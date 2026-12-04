package pl.stockmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.stockmate.ui.InventoryViewModel
import pl.stockmate.ui.StockMateApp
import pl.stockmate.ui.StockMateTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as StockMateApplication).repository
        setContent {
            StockMateTheme {
                val model = viewModel { InventoryViewModel(repository) }
                StockMateApp(model)
            }
        }
    }
}
