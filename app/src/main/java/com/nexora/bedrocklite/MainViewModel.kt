package com.nexora.bedrocklite

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexora.bedrocklite.advisor.AdaptiveRecommender
import com.nexora.bedrocklite.advisor.MemoryAdvisor
import com.nexora.bedrocklite.advisor.MemoryAssessment
import com.nexora.bedrocklite.advisor.MemorySample
import com.nexora.bedrocklite.advisor.Recommendation
import com.nexora.bedrocklite.advisor.SampleHistory
import com.nexora.bedrocklite.advisor.ThermalAdvisor
import com.nexora.bedrocklite.advisor.ThermalEvent
import com.nexora.bedrocklite.advisor.ThermalLevel
import com.nexora.bedrocklite.advisor.ThermalMonitor
import com.nexora.bedrocklite.advisor.ThermalTracker
import com.nexora.bedrocklite.analysis.VibrantAnalysis
import com.nexora.bedrocklite.analysis.VibrantAnalysisAssembler
import com.nexora.bedrocklite.analysis.VibrantCore
import com.nexora.bedrocklite.benchmark.BenchResult
import com.nexora.bedrocklite.benchmark.BenchmarkAnalysis
import com.nexora.bedrocklite.benchmark.BenchmarkEntry
import com.nexora.bedrocklite.benchmark.BenchmarkValidator
import com.nexora.bedrocklite.benchmark.StutterLevel
import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.CompatDatabaseParser
import com.nexora.bedrocklite.compat.CompatibilityEngine
import com.nexora.bedrocklite.compat.CompatibilityReport
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.device.DeviceCapabilityReport
import com.nexora.bedrocklite.device.Measured
import com.nexora.bedrocklite.device.valueOrNull
import com.nexora.bedrocklite.diagnostics.LogCategory
import com.nexora.bedrocklite.diagnostics.LogLevel
import com.nexora.bedrocklite.launch.LaunchResult
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.DeviceContext
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.profiles.LoadReport
import com.nexora.bedrocklite.profiles.OpResult
import com.nexora.bedrocklite.profiles.ProfileError
import com.nexora.bedrocklite.profiles.ProfileIo
import com.nexora.bedrocklite.profiles.ProfileJson
import com.nexora.bedrocklite.profiles.ProfilesState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class ProfileAction { SELECTED, CREATED, UPDATED, DUPLICATED, RESET, DELETED, RESET_ALL, EXPORTED, IMPORTED }

sealed interface ProfileEvent {
    data class Done(val action: ProfileAction) : ProfileEvent
    data class Failed(val error: ProfileError, val detail: String? = null) : ProfileEvent
}

data class UiState(
    val loading: Boolean = true,
    val device: DeviceCapabilityReport? = null,
    val install: MinecraftInstall? = null,
    val compat: CompatibilityReport? = null,
    val database: CompatDatabase = CompatDatabase.EMPTY,
    val databaseError: String? = null,
    val launchResult: LaunchResult? = null,
    val profileContext: DeviceContext? = null,
    val profiles: ProfilesState = ProfilesState(BuiltInProfiles.BALANCED_ID, emptyList()),
    val profileLoad: LoadReport? = null,
    val profileEvent: ProfileEvent? = null,
    val memoryHistory: List<MemorySample> = emptyList(),
    val thermalStatus: Int? = null,
    val thermalEvents: List<ThermalEvent> = emptyList(),
    val benchmarkEntries: List<BenchmarkEntry> = emptyList(),
    val benchmarkSessionStartMillis: Long? = null,
    val benchmarkFeedback: BenchFeedback? = null,
    val compatDbDropped: Int = 0,
    /** Hasil analisis kompatibilitas + kelayakan Vibrant (sumber tunggal untuk ctx profil dan layar Analisis Vibrant). */
    val vibrantCore: VibrantCore? = null,
    val vibrantConfirmedVersion: String? = null,
)

/** Menghitung ulang analisis Vibrant dari data yang sudah ada (murni, ringan). Dipanggil setiap input analisis berubah. */
internal fun UiState.withVibrantCore(nowMillis: Long = System.currentTimeMillis(), today: java.time.LocalDate = java.time.LocalDate.now()): UiState {
    val d = device ?: return this
    val core = VibrantAnalysisAssembler.core(d, install, database, today, vibrantConfirmedVersion, thermalStatus, thermalEvents, benchmarkEntries, nowMillis)
    return copy(
        vibrantCore = core,
        profileContext = profileContext?.copy(vibrantEvidence = core.legacyEvidence, suitability = core.suitability.freshSession.category),
        compat = compat?.copy(vibrantEvidence = core.legacyEvidence),
    )
}

/** Rekomendasi modular untuk profil aktif. Dipanggil dari UI dengan remember(...) agar tidak dihitung ulang setiap recomposition. */
fun UiState.vibrantAnalysis(packFacts: com.nexora.bedrocklite.recommend.ResourcePackFacts?): VibrantAnalysis? {
    val core = vibrantCore ?: return null
    val d = device ?: return null
    val profile = activeProfile() ?: return null
    return VibrantAnalysisAssembler.recommend(core, d, profile, packFacts)
}

enum class BenchFeedback { SAVED, DELETED, CLEARED, INVALID, STORAGE_FAILED, NOT_FOUND }

/** Konteks pengukuran Nexora saat sesi dihentikan; angka FPS tidak ada di sini karena hanya bisa dimasukkan manual. */
data class BenchmarkDraft(
    val seconds: Int?,
    val thermalStatus: Int?,
    val availableRamPercent: Int?,
    val profileId: String,
    val profileName: String,
    /** Nilai awal formulir dari data yang sudah diketahui; pengguna boleh mengubahnya. */
    val minecraftVersion: String? = null,
    val profileRenderDistance: Int? = null,
)

fun UiState.memoryAssessment(): MemoryAssessment {
    val last = memoryHistory.lastOrNull()
    val tier = profileContext?.tier ?: com.nexora.bedrocklite.device.DeviceTier.ENTRY
    return MemoryAdvisor.assess(last?.totalMb, last?.availableMb, last?.systemLowMemory, tier)
}

fun UiState.adaptiveSummary(): com.nexora.bedrocklite.advisor.AdaptiveSummary? {
    val ctx = profileContext ?: return null
    val active = activeProfile() ?: return null
    val insight = BenchmarkAnalysis.insight(benchmarkEntries, active.id)
    return com.nexora.bedrocklite.advisor.AdaptiveSummarizer.summarize(ctx, memoryAssessment(), ThermalAdvisor.level(thermalStatus), active, insight)
}

fun UiState.recommendations(): List<Recommendation> {
    val ctx = profileContext ?: return emptyList()
    val active = activeProfile() ?: return emptyList()
    val insight = BenchmarkAnalysis.insight(benchmarkEntries, active.id)
    return AdaptiveRecommender.recommend(ctx, memoryAssessment(), ThermalAdvisor.level(thermalStatus), active, insight)
}

fun UiState.allProfiles(): List<GraphicsProfile> =
    profileContext?.let { BuiltInProfiles.all(it) + profiles.custom } ?: emptyList()

fun UiState.activeProfile(): GraphicsProfile? {
    val all = allProfiles()
    return all.firstOrNull { it.id == profiles.selectedId } ?: all.firstOrNull()
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val nexora = app as NexoraApp
    private val manager get() = nexora.profileManager
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val memoryHistory = SampleHistory<MemorySample>(60)
    private val thermalTracker = ThermalTracker()
    private val diag get() = nexora.diagnostics
    private var firstRefreshDone = false

    private val thermalMonitor = ThermalMonitor(app) { status, time ->
        val changed = thermalTracker.onStatus(status, time)
        _state.update { it.copy(thermalStatus = thermalTracker.currentStatus, thermalEvents = thermalTracker.events()).withVibrantCore() }
        if (changed) {
            val level = ThermalAdvisor.level(status)
            diag.log(if (level == ThermalLevel.HOT || level == ThermalLevel.CRITICAL) LogLevel.WARN else LogLevel.INFO, LogCategory.THERMAL, "Status termal berubah: $status ($level)")
            // Pembacaan pengaturan (SharedPreferences) dan notifikasi dilakukan di luar main thread.
            viewModelScope.launch(Dispatchers.IO) {
                val settings = nexora.settingsRepository.load()
                val notice = nexora.thermalPolicy.decide(level, time, settings.thermalNotifications, settings.thermalRecoveryNotifications)
                if (notice != null) {
                    val posted = nexora.thermalNotifier.notify(notice)
                    diag.log(if (posted) LogLevel.INFO else LogLevel.WARN, LogCategory.THERMAL, "Notifikasi $notice ${if (posted) "diposting" else "tidak diposting (izin/pengaturan notifikasi)"}")
                }
            }
        }
    }

    init {
        thermalMonitor.start()
        viewModelScope.launch {
            val (report, benchDropped) = withContext(Dispatchers.IO) {
                diag.minLevel = nexora.settingsRepository.load().minLogLevel
                diag.loadPersisted()
                diag.i(LogCategory.STARTUP, "Nexora mulai (SDK ${android.os.Build.VERSION.SDK_INT})")
                val r = manager.load()
                val dropped = nexora.benchmarkRepository.load()
                r to dropped
            }
            diag.log(if (report.recoveredFromCorruption) LogLevel.WARN else LogLevel.INFO, LogCategory.PROFILE,
                "Profil dimuat: dipulihkan=${report.recoveredFromCorruption}, dibuang=${report.droppedProfiles}")
            if (benchDropped > 0) diag.w(LogCategory.BENCHMARK, "$benchDropped catatan benchmark tidak valid dibuang")
            _state.update { it.copy(profiles = manager.state(), profileLoad = report, benchmarkEntries = nexora.benchmarkRepository.entries()).withVibrantCore() }
            doRefresh()
        }
    }

    fun refresh() {
        viewModelScope.launch { doRefresh() }
    }

    private suspend fun doRefresh() {
        _state.update { it.copy(loading = true) }
        val fresh = withContext(Dispatchers.Default) { collect() }
        _state.update {
            fresh.copy(
                launchResult = it.launchResult,
                profiles = manager.state(),
                profileLoad = it.profileLoad,
                profileEvent = it.profileEvent,
                memoryHistory = it.memoryHistory,
                thermalStatus = it.thermalStatus,
                thermalEvents = it.thermalEvents,
                benchmarkEntries = it.benchmarkEntries,
                benchmarkSessionStartMillis = it.benchmarkSessionStartMillis,
                benchmarkFeedback = it.benchmarkFeedback,
            ).withVibrantCore()
        }
        logRefresh()
        firstRefreshDone = true
    }

    private fun logRefresh() {
        val s = _state.value
        val level = if (firstRefreshDone) LogLevel.DEBUG else LogLevel.INFO
        val gpu = s.device?.gpu
        when (gpu) {
            is Measured.Value -> diag.log(level, LogCategory.GRAPHICS, "GPU terdeteksi: ${gpu.value.renderer}${if (gpu.value.isSoftwareRenderer) " (perangkat lunak)" else ""}")
            is Measured.Unavailable -> diag.log(LogLevel.WARN, LogCategory.GRAPHICS, "GPU tidak terdeteksi: ${gpu.reason}")
            null -> Unit
        }
        diag.log(level, LogCategory.MINECRAFT, s.install?.let { "Paket Minecraft terdeteksi, versi ${it.versionName ?: "tidak terbaca"}" } ?: "Paket Minecraft tidak ditemukan")
        s.compat?.let { diag.log(level, LogCategory.COMPATIBILITY, "Bukti Vibrant: ${it.vibrantEvidence}, prakiraan: ${it.vibrantOutlook}") }
        s.databaseError?.let { diag.log(LogLevel.ERROR, LogCategory.COMPATIBILITY, "Database kompatibilitas ditolak: $it") }
        if (s.compatDbDropped > 0) diag.w(LogCategory.COMPATIBILITY, "${s.compatDbDropped} klaim tanpa sumber dibuang dari database lama")
    }

    /** Pengguna menandai (atau mencabut) bahwa Vibrant Visuals sudah ia uji sendiri di versi Minecraft terpasang. */
    fun setVibrantConfirmed(confirmed: Boolean) {
        val version = _state.value.install?.versionName ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                nexora.settingsRepository.update { it.copy(vibrantConfirmedVersion = if (confirmed) version else null) }
            }
            diag.i(LogCategory.COMPATIBILITY, "Konfirmasi manual Vibrant ${if (confirmed) "diset" else "dicabut"} untuk versi $version")
            doRefresh()
        }
    }

    // ---------- benchmark manual ----------

    fun startBenchmarkSession() = _state.update { it.copy(benchmarkSessionStartMillis = System.currentTimeMillis(), benchmarkFeedback = null) }

    fun cancelBenchmarkSession() = _state.update { it.copy(benchmarkSessionStartMillis = null) }

    /** Menghentikan sesi dan mengembalikan konteks ukur untuk formulir input manual. */
    fun stopBenchmarkSession(): BenchmarkDraft? {
        val s = _state.value
        val start = s.benchmarkSessionStartMillis ?: return null
        _state.update { it.copy(benchmarkSessionStartMillis = null) }
        return draft(BenchmarkValidator.sessionSeconds(start, System.currentTimeMillis()))
    }

    fun manualBenchmarkDraft(): BenchmarkDraft? = draft(null)

    private fun draft(seconds: Int?): BenchmarkDraft? {
        val s = _state.value
        val profile = s.activeProfile() ?: return null
        return BenchmarkDraft(seconds, s.thermalStatus, s.memoryAssessment().availablePercent, profile.id, profile.name, s.install?.versionName, profile.settings.renderDistanceChunks)
    }

    fun saveBenchmark(d: BenchmarkDraft, f: com.nexora.bedrocklite.benchmark.BenchmarkForm) {
        viewModelScope.launch {
            val entry = BenchmarkEntry(
                id = nexora.benchmarkRepository.nextId(), timeMillis = System.currentTimeMillis(),
                profileId = d.profileId, profileName = d.profileName, sessionSeconds = d.seconds,
                manualAvgFps = f.avgFps, manualMinFps = f.minFps, stutter = f.stutter, notes = f.notes.trim(),
                measuredThermalStatus = d.thermalStatus, measuredAvailableRamPercent = d.availableRamPercent,
                minecraftVersion = f.minecraftVersion, vibrantEnabled = f.vibrant, renderDistance = f.renderDistance,
                resourcePacks = f.resourcePacks, manualMaxFps = f.maxFps, loading = f.loading, smoothness = f.smoothness,
            )
            val result = withContext(Dispatchers.IO) { nexora.benchmarkRepository.add(entry) }
            benchmarkResult(result, BenchFeedback.SAVED)
        }
    }

    fun deleteBenchmark(id: String) = viewModelScope.launch {
        benchmarkResult(withContext(Dispatchers.IO) { nexora.benchmarkRepository.delete(id) }, BenchFeedback.DELETED)
    }

    fun clearBenchmarks() = viewModelScope.launch {
        benchmarkResult(withContext(Dispatchers.IO) { nexora.benchmarkRepository.clear() }, BenchFeedback.CLEARED)
    }

    fun dismissBenchmarkFeedback() = _state.update { it.copy(benchmarkFeedback = null) }

    private fun benchmarkResult(r: BenchResult, ok: BenchFeedback) {
        val feedback = when (r) {
            BenchResult.Ok -> ok
            is BenchResult.Invalid -> BenchFeedback.INVALID
            is BenchResult.StorageFailed -> BenchFeedback.STORAGE_FAILED
            BenchResult.NotFound -> BenchFeedback.NOT_FOUND
        }
        diag.log(if (feedback == ok) LogLevel.INFO else LogLevel.WARN, LogCategory.BENCHMARK, "Benchmark manual: $feedback")
        _state.update { it.copy(benchmarkEntries = nexora.benchmarkRepository.entries(), benchmarkFeedback = feedback).withVibrantCore() }
    }

    /** Dipanggil berkala hanya saat halaman Performa terlihat, agar Nexora tetap ringan. */
    fun sampleMemory() {
        viewModelScope.launch {
            val sample = withContext(Dispatchers.Default) { nexora.deviceAnalyzer.sampleMemory() } ?: return@launch
            memoryHistory.add(sample)
            _state.update { it.copy(memoryHistory = memoryHistory.snapshot()) }
        }
    }

    override fun onCleared() {
        thermalMonitor.stop()
        super.onCleared()
    }

    fun launchMinecraft() {
        val result = nexora.launchManager.launch()
        diag.log(if (result is LaunchResult.Success) LogLevel.INFO else LogLevel.WARN, LogCategory.LAUNCH, "Peluncuran Minecraft: ${result::class.simpleName}")
        _state.update { it.copy(launchResult = result) }
    }

    fun dismissLaunchResult() = _state.update { it.copy(launchResult = null) }

    // ---------- profil ----------

    fun selectProfile(id: String) = profileOp(ProfileAction.SELECTED) { manager.select(id) }

    fun duplicateProfile(id: String) {
        val ctx = _state.value.profileContext ?: return
        profileOp(ProfileAction.DUPLICATED) { manager.duplicate(id, ctx) }
    }

    fun saveProfile(profile: GraphicsProfile, isNew: Boolean) {
        if (isNew) {
            profileOp(ProfileAction.CREATED) { manager.createCustom(profile.name, profile.settings, profile.description) }
        } else {
            profileOp(ProfileAction.UPDATED) { manager.update(profile) }
        }
    }

    fun resetProfile(id: String) {
        val ctx = _state.value.profileContext ?: return
        profileOp(ProfileAction.RESET) { manager.resetCustom(id, ctx) }
    }

    fun deleteProfile(id: String) = profileOp(ProfileAction.DELETED) { manager.delete(id) }

    fun resetAllProfiles() = profileOp(ProfileAction.RESET_ALL) { manager.resetAll() }

    fun dismissProfileEvent() = _state.update { it.copy(profileEvent = null) }

    fun exportProfileTo(uri: Uri, id: String) {
        val ctx = _state.value.profileContext ?: return
        viewModelScope.launch {
            val event: ProfileEvent = withContext(Dispatchers.IO) {
                when (val r = manager.exportProfile(id, ctx)) {
                    is OpResult.Fail -> ProfileEvent.Failed(r.error, r.detail)
                    is OpResult.Ok -> try {
                        val out = nexora.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException("Tidak bisa membuka tujuan")
                        out.use { it.write(r.value.toByteArray(Charsets.UTF_8)) }
                        ProfileEvent.Done(ProfileAction.EXPORTED)
                    } catch (e: IOException) {
                        ProfileEvent.Failed(ProfileError.STORAGE_FAILED, e.message)
                    } catch (e: SecurityException) {
                        ProfileEvent.Failed(ProfileError.STORAGE_FAILED, e.message)
                    }
                }
            }
            _state.update { it.copy(profileEvent = event) }
        }
    }

    fun importProfileFrom(uri: Uri) {
        viewModelScope.launch {
            val event: ProfileEvent = withContext(Dispatchers.IO) {
                try {
                    val input = nexora.contentResolver.openInputStream(uri) ?: throw IOException("Tidak bisa membuka berkas")
                    val text = input.use { ProfileIo.readLimited(it, ProfileJson.MAX_DOCUMENT_BYTES) }
                    when (val r = manager.importProfile(text)) {
                        is OpResult.Ok -> ProfileEvent.Done(ProfileAction.IMPORTED)
                        is OpResult.Fail -> ProfileEvent.Failed(r.error, r.detail)
                    }
                } catch (e: IOException) {
                    ProfileEvent.Failed(ProfileError.IMPORT_INVALID, e.message)
                } catch (e: SecurityException) {
                    ProfileEvent.Failed(ProfileError.IMPORT_INVALID, e.message)
                }
            }
            _state.update { it.copy(profiles = manager.state(), profileEvent = event) }
        }
    }

    private fun <T> profileOp(action: ProfileAction, block: () -> OpResult<T>) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { block() }
            val event: ProfileEvent = when (result) {
                is OpResult.Ok -> ProfileEvent.Done(action)
                is OpResult.Fail -> ProfileEvent.Failed(result.error, result.detail)
            }
            _state.update { it.copy(profiles = manager.state(), profileEvent = event) }
        }
    }

    private fun collect(): UiState {
        val parsed = runCatching {
            nexora.assets.open("compat_db.json").bufferedReader().use { it.readText() }
        }.mapCatching { CompatDatabaseParser.parse(it).getOrThrow() }
        val db = parsed.getOrDefault(CompatDatabase.EMPTY)

        val device = nexora.deviceAnalyzer.analyze()
        val install = nexora.launchManager.detect()
        val engine = CompatibilityEngine(db)
        val confirmed = nexora.settingsRepository.load().vibrantConfirmedVersion
        val compat = engine.assess(install, device.classification, device.graphicsSupport, confirmed)
        val ctx = DeviceContext(
            tier = device.classification.tier,
            graphics = device.graphicsSupport,
            outlook = engine.deviceOutlook(device.classification, device.graphicsSupport),
            vibrantEvidence = compat.vibrantEvidence,
        )
        return UiState(
            loading = false,
            device = device,
            install = install,
            compat = compat,
            database = db,
            databaseError = parsed.exceptionOrNull()?.message,
            compatDbDropped = db.droppedUnsourcedClaims,
            profileContext = ctx,
            vibrantConfirmedVersion = confirmed,
        )
    }
}
