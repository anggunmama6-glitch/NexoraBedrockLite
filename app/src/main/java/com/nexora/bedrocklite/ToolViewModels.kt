package com.nexora.bedrocklite

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexora.bedrocklite.advisor.ThermalNotice
import com.nexora.bedrocklite.diagnostics.LogCategory
import com.nexora.bedrocklite.diagnostics.LogEntry
import com.nexora.bedrocklite.diagnostics.LogFilter
import com.nexora.bedrocklite.diagnostics.LogLevel
import com.nexora.bedrocklite.resources.DiscoveredPack
import com.nexora.bedrocklite.resources.PackSort
import com.nexora.bedrocklite.resources.SafPackScanner
import com.nexora.bedrocklite.settings.AppSettings
import com.nexora.bedrocklite.storage.CleanResult
import com.nexora.bedrocklite.storage.StorageArea
import com.nexora.bedrocklite.storage.StorageReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// ======================= Resource Manager + Storage =======================

enum class ResourceFeedback {
    FOLDER_SAVED, FOLDER_FORGOTTEN, PACK_DELETED, DELETE_FAILED, CLEANED, CLEAN_PARTIAL, IMPORT_STARTED, IMPORT_FAILED,
}

data class ResourcesUiState(
    val treeUri: String? = null,
    val scanning: Boolean = false,
    val packs: List<DiscoveredPack> = emptyList(),
    val ignoredItems: Int = 0,
    val scanError: String? = null,
    val sort: PackSort = PackSort.NAME,
    val storage: StorageReport? = null,
    val feedback: ResourceFeedback? = null,
)

class ResourcesViewModel(app: Application) : AndroidViewModel(app) {
    private val nexora = app as NexoraApp
    private val resolver get() = nexora.contentResolver
    private val diag get() = nexora.diagnostics
    private val _state = MutableStateFlow(ResourcesUiState())
    val state: StateFlow<ResourcesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { nexora.settingsRepository.load().resourceTreeUri }
            _state.update { it.copy(treeUri = uri) }
            refreshStorage()
            if (uri != null) rescan()
        }
    }

    fun chooseFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val persisted = try {
            resolver.takePersistableUriPermission(uri, flags); true
        } catch (e: SecurityException) {
            try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); true } catch (e2: SecurityException) { false }
        }
        diag.log(if (persisted) LogLevel.INFO else LogLevel.WARN, LogCategory.STORAGE, "Folder resource pack dipilih, izin persisten=$persisted")
        viewModelScope.launch {
            withContext(Dispatchers.IO) { nexora.settingsRepository.update { it.copy(resourceTreeUri = uri.toString()) } }
            _state.update { it.copy(treeUri = uri.toString(), feedback = ResourceFeedback.FOLDER_SAVED) }
            rescan()
        }
    }

    fun rescan() {
        val tree = _state.value.treeUri ?: return
        viewModelScope.launch {
            _state.update { it.copy(scanning = true, scanError = null) }
            val result = withContext(Dispatchers.IO) { SafPackScanner(resolver).scan(Uri.parse(tree)) }
            diag.log(if (result.error == null) LogLevel.INFO else LogLevel.WARN, LogCategory.RESOURCE,
                "Pemindaian pack: ${result.packs.size} pack, ${result.ignoredItems} item diabaikan${result.error?.let { ", galat: $it" } ?: ""}")
            _state.update { it.copy(scanning = false, packs = result.packs, ignoredItems = result.ignoredItems, scanError = result.error) }
        }
    }

    fun forgetFolder() {
        val tree = _state.value.treeUri ?: return
        runCatching {
            resolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { nexora.settingsRepository.update { it.copy(resourceTreeUri = null) } }
            _state.update { it.copy(treeUri = null, packs = emptyList(), ignoredItems = 0, scanError = null, feedback = ResourceFeedback.FOLDER_FORGOTTEN) }
        }
    }

    fun setSort(sort: PackSort) = _state.update { it.copy(sort = sort) }

    /** Pemanggil WAJIB sudah menampilkan dialog konfirmasi eksplisit. Hanya menghapus pack yang dipilih pengguna. */
    fun deletePack(pack: DiscoveredPack) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { SafPackScanner(resolver).delete(Uri.parse(pack.documentUri)) }
            diag.log(if (ok) LogLevel.INFO else LogLevel.WARN, LogCategory.RESOURCE, "Hapus pack oleh pengguna: ${if (ok) "berhasil" else "gagal"}")
            _state.update { it.copy(feedback = if (ok) ResourceFeedback.PACK_DELETED else ResourceFeedback.DELETE_FAILED) }
            if (ok) rescan()
        }
    }

    fun reportImport(started: Boolean) {
        diag.log(if (started) LogLevel.INFO else LogLevel.WARN, LogCategory.RESOURCE, "Impor pack ke Minecraft: ${if (started) "intent dikirim" else "gagal membuka Minecraft"}")
        _state.update { it.copy(feedback = if (started) ResourceFeedback.IMPORT_STARTED else ResourceFeedback.IMPORT_FAILED) }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                val (free, total) = try {
                    val st = StatFs(Environment.getDataDirectory().path)
                    st.availableBytes to st.totalBytes
                } catch (e: IllegalArgumentException) {
                    null to null
                }
                nexora.storageManager.analyze(free, total)
            }
            if (report.warning == com.nexora.bedrocklite.storage.StorageWarning.LOW || report.warning == com.nexora.bedrocklite.storage.StorageWarning.CRITICAL) {
                diag.w(LogCategory.STORAGE, "Penyimpanan perangkat menipis: ${report.warning}")
            }
            _state.update { it.copy(storage = report) }
        }
    }

    /** Pemanggil WAJIB sudah menampilkan konfirmasi. Hanya area milik Nexora (cache, log, cadangan). */
    fun clean(areas: Set<StorageArea>) {
        viewModelScope.launch {
            val r: CleanResult = withContext(Dispatchers.IO) { nexora.storageManager.clean(areas) }
            diag.i(LogCategory.STORAGE, "Pembersihan: ${r.deletedFiles} berkas, ${r.freedBytes} byte, gagal ${r.failedFiles}")
            _state.update { it.copy(feedback = if (r.failedFiles == 0) ResourceFeedback.CLEANED else ResourceFeedback.CLEAN_PARTIAL) }
            refreshStorage()
        }
    }

    fun dismissFeedback() = _state.update { it.copy(feedback = null) }
}

// ======================= Diagnostik =======================

enum class DiagFeedback { EXPORTED, EXPORT_FAILED, CLEARED }

data class DiagnosticsUiState(
    val filter: LogFilter = LogFilter(minLevel = LogLevel.INFO),
    val entries: List<LogEntry> = emptyList(),
    val sinkFailures: Int = 0,
    val feedback: DiagFeedback? = null,
)

class DiagnosticsViewModel(app: Application) : AndroidViewModel(app) {
    private val diag = (app as NexoraApp).diagnostics
    private val _state = MutableStateFlow(DiagnosticsUiState())
    val state: StateFlow<DiagnosticsUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() = _state.update { it.copy(entries = diag.entries(it.filter).asReversed(), sinkFailures = diag.sinkFailures) }

    fun setMinLevel(level: LogLevel) { _state.update { it.copy(filter = it.filter.copy(minLevel = level)) }; refresh() }

    fun toggleCategory(c: LogCategory) {
        _state.update {
            val cats = if (c in it.filter.categories) it.filter.categories - c else it.filter.categories + c
            it.copy(filter = it.filter.copy(categories = cats))
        }
        refresh()
    }

    fun setText(text: String) { _state.update { it.copy(filter = it.filter.copy(textContains = text.take(60))) }; refresh() }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val text = diag.exportText(_state.value.filter)
            val ok = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
                } catch (e: IOException) { false } catch (e: SecurityException) { false }
            }
            diag.log(if (ok) LogLevel.INFO else LogLevel.WARN, LogCategory.STORAGE, "Ekspor log: ${if (ok) "berhasil" else "gagal"}")
            _state.update { it.copy(feedback = if (ok) DiagFeedback.EXPORTED else DiagFeedback.EXPORT_FAILED) }
            refresh()
        }
    }

    /** Pemanggil WAJIB sudah menampilkan konfirmasi. */
    fun clear() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { diag.clear() }
            _state.update { it.copy(feedback = DiagFeedback.CLEARED) }
            refresh()
        }
    }

    fun dismissFeedback() = _state.update { it.copy(feedback = null) }
}

// ======================= Pengaturan =======================

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val nexora = app as NexoraApp
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.value = withContext(Dispatchers.IO) { nexora.settingsRepository.load() } }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { _state.value = withContext(Dispatchers.IO) { nexora.settingsRepository.update(transform) } }
    }

    /** Izin notifikasi (Android 13+) harus sudah dimintakan UI sebelum memanggil ini dengan true. */
    fun setThermalNotifications(enabled: Boolean) {
        nexora.diagnostics.i(LogCategory.THERMAL, "Notifikasi termal ${if (enabled) "diaktifkan" else "dimatikan"}")
        update { it.copy(thermalNotifications = enabled) }
    }

    fun setRecoveryNotifications(enabled: Boolean) = update { it.copy(thermalRecoveryNotifications = enabled) }

    fun setLogLevel(level: LogLevel) {
        nexora.diagnostics.minLevel = level
        update { it.copy(minLogLevel = level) }
    }

    fun hasNotificationPermission(): Boolean = nexora.thermalNotifier.hasPermission()

    /** True bila notifikasi benar-benar diposting. */
    fun sendTestNotification(): Boolean {
        val posted = nexora.thermalNotifier.notify(ThermalNotice.TEST)
        nexora.diagnostics.log(if (posted) LogLevel.INFO else LogLevel.WARN, LogCategory.THERMAL, "Notifikasi uji ${if (posted) "diposting" else "tidak diposting"}")
        return posted
    }
}
