package com.nexora.bedrocklite

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.CompatDatabaseParser
import com.nexora.bedrocklite.compat.CompatibilityEngine
import com.nexora.bedrocklite.compat.CompatibilityReport
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.device.DeviceCapabilityReport
import com.nexora.bedrocklite.launch.LaunchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val loading: Boolean = true,
    val device: DeviceCapabilityReport? = null,
    val install: MinecraftInstall? = null,
    val compat: CompatibilityReport? = null,
    val database: CompatDatabase = CompatDatabase.EMPTY,
    val databaseError: String? = null,
    val launchResult: LaunchResult? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val nexora = app as NexoraApp
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val fresh = withContext(Dispatchers.Default) { collect() }
            _state.update { fresh.copy(launchResult = it.launchResult) }
        }
    }

    fun launchMinecraft() {
        val result = nexora.launchManager.launch()
        _state.update { it.copy(launchResult = result) }
    }

    fun dismissLaunchResult() = _state.update { it.copy(launchResult = null) }

    private fun collect(): UiState {
        val parsed = runCatching {
            nexora.assets.open("compat_db.json").bufferedReader().use { it.readText() }
        }.mapCatching { CompatDatabaseParser.parse(it).getOrThrow() }
        val db = parsed.getOrDefault(CompatDatabase.EMPTY)

        val device = nexora.deviceAnalyzer.analyze()
        val install = nexora.launchManager.detect()
        val compat = CompatibilityEngine(db).assess(install, device.classification, device.graphicsSupport)
        return UiState(
            loading = false,
            device = device,
            install = install,
            compat = compat,
            database = db,
            databaseError = parsed.exceptionOrNull()?.message,
        )
    }
}
