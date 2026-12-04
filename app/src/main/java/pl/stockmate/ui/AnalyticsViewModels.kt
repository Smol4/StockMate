package pl.stockmate.ui

import android.content.Context
import android.database.SQLException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.stockmate.data.ProductRepository
import pl.stockmate.data.StockMovement
import pl.stockmate.domain.*
import java.io.IOException
import java.util.TimeZone

internal sealed interface AnalyticsState<out T> {
    data object Loading : AnalyticsState<Nothing>
    data object Failed : AnalyticsState<Nothing>
    data object FilterRequired : AnalyticsState<Nothing>
    data class Ready<T>(val data: T) : AnalyticsState<T>
}

internal data class DashboardData(val stock: StockSummary, val counts: MovementCounts, val recent: List<StockMovement>)
internal data class ReportsData(val stock: StockSummary, val movements: MovementSummary, val monthly: Boolean)

internal class DashboardViewModel(repository: ProductRepository) : ViewModel() {
    private val reload = MutableStateFlow(0)
    private val range = MutableStateFlow(defaultRange())
    @OptIn(ExperimentalCoroutinesApi::class)
    val state = combine(range, reload) { range, _ -> range }.flatMapLatest { period ->
        combine(repository.products, repository.movementCounts(period), repository.history(null, null, true, 5)) { products, counts, recent ->
            DashboardData(summarizeStock(products), counts, recent)
        }.asAnalyticsState()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsState.Loading)

    fun filter(value: ReportRange) { range.value = value }
    fun retry() { reload.value++ }
}

internal enum class ExportKind(val filename: String) {
    Products("stockmate-produkty.csv"), History("stockmate-historia.csv")
}

internal sealed interface ExportState {
    data object Idle : ExportState
    data object Writing : ExportState
    data object Cancelled : ExportState
    data class Failed(val partialMayRemain: Boolean) : ExportState
    data class Saved(val uri: Uri) : ExportState
}

internal class ReportsViewModel(
    private val repository: ProductRepository,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val reload = MutableStateFlow(0)
    private val range = MutableStateFlow<ReportRange?>(defaultRange())
    @OptIn(ExperimentalCoroutinesApi::class)
    val state = combine(range, reload) { range, _ -> range }.flatMapLatest { period ->
        if (period == null) return@flatMapLatest flowOf(AnalyticsState.FilterRequired)
        combine(repository.products, repository.movementsInRange(period)) { products, rows ->
            ReportsData(summarizeStock(products), summarizeMovements(rows, period.groupByMonth), period.groupByMonth)
        }.asAnalyticsState()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsState.Loading)

    private val mutableExport = MutableStateFlow<ExportState>(ExportState.Idle)
    val export = mutableExport.asStateFlow()

    fun filter(value: ReportRange?) { range.value = value }
    fun retry() { reload.value++ }

    fun prepareExport(kind: ExportKind, period: ReportRange) {
        saved["exportKind"] = kind.name
        saved["exportStart"] = period.start
        saved["exportEnd"] = period.endExclusive
    }

    fun completeExport(context: Context, uri: Uri?) {
        val kind = saved.remove<String>("exportKind")?.let(ExportKind::valueOf) ?: return
        val start = saved.remove<Long>("exportStart") ?: return
        val end = saved.remove<Long>("exportEnd") ?: return
        if (uri == null) {
            mutableExport.value = ExportState.Cancelled
            return
        }
        if (mutableExport.value == ExportState.Writing) return
        mutableExport.value = ExportState.Writing
        viewModelScope.launch {
            mutableExport.value = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                try {
                    writeStagedCsv(context.cacheDir, {
                        resolver.openOutputStream(uri, "wt") ?: throw IOException("Nie można otworzyć dokumentu")
                    }) { csv ->
                        when (kind) {
                            ExportKind.Products -> csv.products(repository.exportProducts())
                            ExportKind.History -> csv.history(repository.exportMovements(ReportRange(start, end)))
                        }
                    }
                    ExportState.Saved(uri)
                } catch (error: Exception) {
                    if (error !is IOException && error !is SQLException && error !is SecurityException &&
                        error !is IllegalArgumentException && error !is IllegalStateException) throw error
                    val removed = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
                    ExportState.Failed(!removed)
                }
            }
        }
    }
}

private fun defaultRange() = requireNotNull(reportRange(ReportPeriod.Week, zone = TimeZone.getDefault()))

private fun <T> Flow<T>.asAnalyticsState(): Flow<AnalyticsState<T>> =
    map<T, AnalyticsState<T>> { AnalyticsState.Ready(it) }
        .onStart { emit(AnalyticsState.Loading) }
        .catch { error ->
            if (error !is SQLException) throw error
            emit(AnalyticsState.Failed)
        }.flowOn(Dispatchers.Default)
