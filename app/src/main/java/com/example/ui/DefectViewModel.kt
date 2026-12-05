package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.DefectDepartment
import com.example.data.DefectPriority
import com.example.data.DefectRepository
import com.example.data.DefectStatus
import com.example.data.ExcelExportResult
import com.example.data.ExcelImportPreview
import com.example.data.ExcelXlsxManager
import com.example.data.HotelDefectEntity
import com.example.data.HotelPreferences
import com.example.data.HotelSettings
import com.example.data.PhotoStorageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class DefectSummaryStats(
    val total: Int = 0,
    val openCount: Int = 0,
    val inProgressCount: Int = 0,
    val resolvedCount: Int = 0,
    val urgentCount: Int = 0,
    val totalPhotos: Int = 0
)

data class DefectFilterState(
    val query: String = "",
    val statusFilter: DefectStatus? = null,
    val departmentFilter: DefectDepartment? = null,
    val priorityFilter: DefectPriority? = null
)

sealed interface ExcelOperationState {
    data object Idle : ExcelOperationState
    data class Busy(val message: String) : ExcelOperationState
    data class ExportSuccess(val result: ExcelExportResult) : ExcelOperationState
    data class ImportReady(val preview: ExcelImportPreview) : ExcelOperationState
    data class ImportCompleted(val count: Int, val photos: Int) : ExcelOperationState
    data class Error(val message: String) : ExcelOperationState
}

class DefectViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    val photoManager = PhotoStorageManager(application)
    private val repository = DefectRepository(database.defectDao(), photoManager)
    private val preferences = HotelPreferences(application)
    private val excelManager = ExcelXlsxManager(application, photoManager)

    val allDefects: StateFlow<List<HotelDefectEntity>> = repository.allDefects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hotelSettings: StateFlow<HotelSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HotelSettings())

    private val _filterState = MutableStateFlow(DefectFilterState())
    val filterState: StateFlow<DefectFilterState> = _filterState.asStateFlow()

    val filteredDefects: StateFlow<List<HotelDefectEntity>> = combine(
        allDefects,
        _filterState
    ) { list, filter ->
        list.filter { item ->
            val q = filter.query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.roomOrArea.lowercase().contains(q) ||
                item.defectCode.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.category.lowercase().contains(q) ||
                item.assignedPic.lowercase().contains(q) ||
                item.floorOrZone.lowercase().contains(q)

            val matchesStatus = filter.statusFilter == null ||
                DefectStatus.fromString(item.status) == filter.statusFilter

            val matchesDept = filter.departmentFilter == null ||
                DefectDepartment.fromString(item.department) == filter.departmentFilter

            val matchesPriority = filter.priorityFilter == null ||
                DefectPriority.fromString(item.priority) == filter.priorityFilter

            matchesQuery && matchesStatus && matchesDept && matchesPriority
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summaryStats: StateFlow<DefectSummaryStats> = allDefects
        .combine(MutableStateFlow(Unit)) { list, _ ->
            DefectSummaryStats(
                total = list.size,
                openCount = list.count { DefectStatus.fromString(it.status) == DefectStatus.OPEN },
                inProgressCount = list.count { DefectStatus.fromString(it.status) == DefectStatus.IN_PROGRESS },
                resolvedCount = list.count {
                    val s = DefectStatus.fromString(it.status)
                    s == DefectStatus.RESOLVED || s == DefectStatus.VERIFIED
                },
                urgentCount = list.count {
                    DefectPriority.fromString(it.priority) == DefectPriority.URGENT &&
                        DefectStatus.fromString(it.status) != DefectStatus.VERIFIED
                },
                totalPhotos = list.sumOf {
                    (if (!it.beforePhotoPath.isNullOrBlank()) 1 else 0) +
                        (if (!it.afterPhotoPath.isNullOrBlank()) 1 else 0)
                }
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefectSummaryStats())

    private val _excelState = MutableStateFlow<ExcelOperationState>(ExcelOperationState.Idle)
    val excelState: StateFlow<ExcelOperationState> = _excelState.asStateFlow()

    fun observeDefect(id: Long) = repository.observeDefect(id)

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun updateStatusFilter(status: DefectStatus?) {
        _filterState.value = _filterState.value.copy(statusFilter = status)
    }

    fun updateDepartmentFilter(department: DefectDepartment?) {
        _filterState.value = _filterState.value.copy(departmentFilter = department)
    }

    fun updatePriorityFilter(priority: DefectPriority?) {
        _filterState.value = _filterState.value.copy(priorityFilter = priority)
    }

    fun clearFilters() {
        _filterState.value = DefectFilterState()
    }

    suspend fun getDefectOnce(id: Long): HotelDefectEntity? = repository.getDefectOnce(id)

    suspend fun nextDefectCode(): String = repository.nextDefectCode()

    fun saveDefect(defect: HotelDefectEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val savedId = repository.saveDefect(defect)
            onSaved(savedId)
        }
    }

    fun updateStatusQuick(defect: HotelDefectEntity, newStatus: DefectStatus) {
        viewModelScope.launch {
            repository.updateStatusQuick(defect, newStatus)
        }
    }

    fun deleteDefect(defect: HotelDefectEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteDefect(defect)
            onDeleted()
        }
    }

    suspend fun importPhotoFromUri(uri: Uri, prefix: String): String? {
        return photoManager.savePhotoFromUri(uri, prefix)
    }

    suspend fun saveCameraPhotoFile(file: File, prefix: String): String? {
        return photoManager.savePhotoFromFile(file, prefix)
    }

    fun createCameraOutputUri(): Pair<Uri, File> = photoManager.createCameraOutputUri()

    fun exportToUri(uri: Uri, onlyFiltered: Boolean) {
        viewModelScope.launch {
            val list = if (onlyFiltered) filteredDefects.value else allDefects.value
            if (list.isEmpty()) {
                _excelState.value = ExcelOperationState.Error("Tidak ada data defect untuk diekspor.")
                return@launch
            }
            _excelState.value = ExcelOperationState.Busy("Menyusun file Excel (.xlsx) & menyematkan foto...")
            runCatching {
                excelManager.exportToUri(uri, list, hotelSettings.value.hotelName)
            }.onSuccess { result ->
                _excelState.value = ExcelOperationState.ExportSuccess(result)
            }.onFailure { err ->
                _excelState.value = ExcelOperationState.Error(
                    err.localizedMessage ?: "Gagal mengekspor file Excel."
                )
            }
        }
    }

    fun exportTemplateToUri(uri: Uri) {
        viewModelScope.launch {
            _excelState.value = ExcelOperationState.Busy("Membuat template MS Excel (.xlsx)...")
            runCatching {
                val sample = listOf(
                    HotelDefectEntity(
                        defectCode = "BDH-001",
                        roomOrArea = "Kamar 204",
                        floorOrZone = "Lantai 2",
                        department = DefectDepartment.ENGINEERING.label,
                        category = "AC / HVAC",
                        description = "AC menetes di dekat tirai jendela (Contoh Template)",
                        priority = DefectPriority.HIGH.label,
                        status = DefectStatus.OPEN.label,
                        reportedBy = hotelSettings.value.defaultReporter,
                        assignedPic = "Teknisi",
                        actionTaken = "Perlu pembersihan drainase AC"
                    )
                )
                excelManager.exportToUri(uri, sample, hotelSettings.value.hotelName)
            }.onSuccess { result ->
                _excelState.value = ExcelOperationState.ExportSuccess(result)
            }.onFailure { err ->
                _excelState.value = ExcelOperationState.Error(
                    err.localizedMessage ?: "Gagal membuat template Excel."
                )
            }
        }
    }

    fun prepareShareExcel(onlyFiltered: Boolean, onReady: (Uri, String) -> Unit) {
        viewModelScope.launch {
            val list = if (onlyFiltered) filteredDefects.value else allDefects.value
            if (list.isEmpty()) {
                _excelState.value = ExcelOperationState.Error("Tidak ada data defect untuk dibagikan.")
                return@launch
            }
            _excelState.value = ExcelOperationState.Busy("Menyiapkan file Excel (.xlsx) untuk dibagikan...")
            runCatching {
                excelManager.exportToCacheFile(list, hotelSettings.value.hotelName)
            }.onSuccess { (file, result) ->
                val app = getApplication<Application>()
                val shareUri = FileProvider.getUriForFile(
                    app,
                    "${app.packageName}.fileprovider",
                    file
                )
                _excelState.value = ExcelOperationState.ExportSuccess(result)
                onReady(shareUri, result.fileName)
            }.onFailure { err ->
                _excelState.value = ExcelOperationState.Error(
                    err.localizedMessage ?: "Gagal menyiapkan file Excel."
                )
            }
        }
    }

    fun parseExcelForImport(uri: Uri, fileName: String) {
        viewModelScope.launch {
            _excelState.value = ExcelOperationState.Busy("Membaca tabel & foto tertanam dari Excel...")
            runCatching {
                excelManager.parseImportFromUri(uri, fileName)
            }.onSuccess { preview ->
                if (preview.drafts.isEmpty()) {
                    _excelState.value = ExcelOperationState.Error(
                        "Tidak ada baris defect yang terbaca di file '$fileName'."
                    )
                } else {
                    _excelState.value = ExcelOperationState.ImportReady(preview)
                }
            }.onFailure { err ->
                _excelState.value = ExcelOperationState.Error(
                    err.localizedMessage ?: "Gagal membaca file Excel (.xlsx)."
                )
            }
        }
    }

    fun confirmExcelImport(preview: ExcelImportPreview, replaceExisting: Boolean) {
        viewModelScope.launch {
            _excelState.value = ExcelOperationState.Busy("Menyimpan ${preview.drafts.size} data & ${preview.photoCount} foto ke perangkat...")
            runCatching {
                val entities = excelManager.materializeDrafts(preview.drafts)
                repository.importDefects(entities, replaceExisting)
                entities.size
            }.onSuccess { count ->
                _excelState.value = ExcelOperationState.ImportCompleted(count, preview.photoCount)
            }.onFailure { err ->
                _excelState.value = ExcelOperationState.Error(
                    err.localizedMessage ?: "Gagal menyimpan hasil impor Excel."
                )
            }
        }
    }

    fun resetExcelState() {
        _excelState.value = ExcelOperationState.Idle
    }

    fun updateSettings(hotelName: String, defaultReporter: String, defaultDepartment: String) {
        viewModelScope.launch {
            preferences.updateSettings(hotelName, defaultReporter, defaultDepartment)
        }
    }

    fun clearAllDefects() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }
}
