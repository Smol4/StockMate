package pl.stockmate.ui

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.stockmate.data.ProductRepository
import pl.stockmate.domain.normalizeProductCode

internal enum class ScanError { Invalid, Duplicate, Lookup }

internal sealed interface ScanState {
    data object Ready : ScanState
    data object LookingUp : ScanState
    data object Delivered : ScanState
    data class Error(val error: ScanError) : ScanState
    data class Unknown(val code: String) : ScanState
    data class Existing(val productId: Long) : ScanState
    data class Assignment(val code: String) : ScanState
}

internal class ScannerViewModel(
    private val findProductId: suspend (String) -> Long?,
    private val assign: Boolean,
    private val editingId: Long?
) : ViewModel() {
    constructor(repository: ProductRepository, assign: Boolean, editingId: Long?) :
        this(repository::findProductIdByCode, assign, editingId)

    private val mutableState = MutableStateFlow<ScanState>(ScanState.Ready)
    val state = mutableState.asStateFlow()

    fun submit(raw: String) {
        val previous = mutableState.value
        if (previous != ScanState.Ready && previous !is ScanState.Error) return
        val code = normalizeProductCode(raw)
        if (code == null) {
            mutableState.value = ScanState.Error(ScanError.Invalid)
            return
        }
        if (!mutableState.compareAndSet(previous, ScanState.LookingUp)) return
        viewModelScope.launch {
            mutableState.value = try {
                val existing = findProductId(code)
                when {
                    assign && existing != null && existing != editingId -> ScanState.Error(ScanError.Duplicate)
                    assign -> ScanState.Assignment(code)
                    existing != null -> ScanState.Existing(existing)
                    else -> ScanState.Unknown(code)
                }
            } catch (_: SQLException) {
                ScanState.Error(ScanError.Lookup)
            }
        }
    }

    fun retry() {
        when (mutableState.value) {
            is ScanState.Error, is ScanState.Unknown -> mutableState.value = ScanState.Ready
            else -> Unit
        }
    }

    fun deliver(result: ScanState): Boolean =
        mutableState.compareAndSet(result, ScanState.Delivered)
}
