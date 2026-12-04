package pl.stockmate.ui

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.stockmate.data.ProductRepository
import pl.stockmate.domain.ProductInput

enum class SaveState { Idle, Saving, Saved, Failed }

class InventoryViewModel(private val repository: ProductRepository) : ViewModel() {
    val products = repository.products.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val mutableSaveState = MutableStateFlow(SaveState.Idle)
    val saveState = mutableSaveState.asStateFlow()

    fun add(input: ProductInput) {
        if (mutableSaveState.value == SaveState.Saving) return
        mutableSaveState.value = SaveState.Saving
        viewModelScope.launch {
            try {
                repository.add(input)
                mutableSaveState.value = SaveState.Saved
            } catch (_: SQLException) {
                mutableSaveState.value = SaveState.Failed
            }
        }
    }

    fun clearSaveState() {
        mutableSaveState.value = SaveState.Idle
    }
}
