package com.nexora.bedrocklite

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.CompatDatabaseParser
import com.nexora.bedrocklite.compat.CompatibilityEngine
import com.nexora.bedrocklite.compat.CompatibilityReport
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.device.DeviceCapabilityReport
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
)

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

    init {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) { manager.load() }
            _state.update { it.copy(profiles = manager.state(), profileLoad = report) }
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
            )
        }
    }

    fun launchMinecraft() {
        val result = nexora.launchManager.launch()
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
        val compat = engine.assess(install, device.classification, device.graphicsSupport)
        val ctx = DeviceContext(
            tier = device.classification.tier,
            graphics = device.graphicsSupport,
            outlook = engine.deviceOutlook(device.classification, device.graphicsSupport),
            versionAvailability = compat.versionAvailability,
        )
        return UiState(
            loading = false,
            device = device,
            install = install,
            compat = compat,
            database = db,
            databaseError = parsed.exceptionOrNull()?.message,
            profileContext = ctx,
        )
    }
}
