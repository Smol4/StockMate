package pl.stockmate.ui

import android.database.SQLException
import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.stockmate.data.MovementResult
import pl.stockmate.data.MovementType
import pl.stockmate.data.StockMovement
import pl.stockmate.data.Product
import pl.stockmate.data.ProductRepository
import pl.stockmate.domain.ProductInput

sealed interface InventoryState {
    data object Loading : InventoryState
    data class Ready(val products: List<Product>) : InventoryState
    data object Failed : InventoryState
}

enum class SaveState { Idle, Saving, Saved, Deleted, Received, Issued, DuplicateCode, Missing, Failed, InvalidQuantity, InsufficientStock, Overflow }

sealed interface HistoryState {
    data object Loading : HistoryState
    data object Failed : HistoryState
    data class Ready(val movements: List<StockMovement>) : HistoryState
}

class InventoryViewModel(private val repository: ProductRepository) : ViewModel() {
    private val reload = MutableStateFlow(0)
    @OptIn(ExperimentalCoroutinesApi::class)
    val inventory = reload.flatMapLatest {
        repository.products.map<List<Product>, InventoryState> { InventoryState.Ready(it) }
            .onStart { emit(InventoryState.Loading) }
            .catch { error ->
                if (error !is SQLException) throw error
                emit(InventoryState.Failed)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InventoryState.Loading)

    private val mutableSaveState = MutableStateFlow(SaveState.Idle)
    val saveState = mutableSaveState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyProducts = reload.flatMapLatest {
        repository.historyProducts.catch { error ->
            if (error !is SQLException) throw error
            emit(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun history(productId: Long?, type: MovementType?, newest: Boolean, limit: Long): Flow<HistoryState> =
        repository.history(productId, type, newest, limit)
            .map<List<StockMovement>, HistoryState> { HistoryState.Ready(it) }
            .catch { error ->
                if (error !is SQLException) throw error
                emit(HistoryState.Failed)
            }

    fun move(productId: Long, type: MovementType, quantity: Int, note: String) = change {
        when (repository.move(productId, type, quantity, note)) {
            MovementResult.Saved -> if (type == MovementType.PZ) SaveState.Received else SaveState.Issued
            MovementResult.Missing -> SaveState.Missing
            MovementResult.InvalidQuantity -> SaveState.InvalidQuantity
            MovementResult.InsufficientStock -> SaveState.InsufficientStock
            MovementResult.Overflow -> SaveState.Overflow
        }
    }

    internal fun dashboard() = DashboardViewModel(repository)

    internal fun reports(saved: androidx.lifecycle.SavedStateHandle) = ReportsViewModel(repository, saved)

    internal fun scanner(assign: Boolean, editingId: Long?) = ScannerViewModel(repository, assign, editingId)

    fun retry() {
        reload.value++
    }

    fun save(input: ProductInput, existing: Product?) = change {
        if (repository.save(input, existing)) SaveState.Saved else SaveState.Missing
    }

    fun delete(id: Long) = change { if (repository.delete(id)) SaveState.Deleted else SaveState.Missing }

    fun clearSaveState() {
        if (mutableSaveState.value != SaveState.Saving) mutableSaveState.value = SaveState.Idle
    }

    private fun change(action: suspend () -> SaveState) {
        if (mutableSaveState.value == SaveState.Saving) return
        mutableSaveState.value = SaveState.Saving
        viewModelScope.launch {
            mutableSaveState.value = try {
                action()
            } catch (_: SQLiteConstraintException) {
                SaveState.DuplicateCode
            } catch (_: SQLException) {
                SaveState.Failed
            }
        }
    }
}
