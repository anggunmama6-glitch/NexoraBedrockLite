package com.nexora.bedrocklite.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.bedrocklite.ProfileAction
import com.nexora.bedrocklite.ProfileEvent
import com.nexora.bedrocklite.UiState
import com.nexora.bedrocklite.activeProfile
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import com.nexora.bedrocklite.allProfiles
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.profiles.GraphicsSettings
import com.nexora.bedrocklite.profiles.IssueCode
import com.nexora.bedrocklite.profiles.ProfileError
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.profiles.ProfileValidator
import com.nexora.bedrocklite.profiles.Severity
import com.nexora.bedrocklite.profiles.VibrantPreference
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import kotlin.math.roundToInt

class ProfileActions(
    val onSelect: (String) -> Unit,
    val onDuplicate: (String) -> Unit,
    val onSave: (GraphicsProfile, Boolean) -> Unit,
    val onReset: (String) -> Unit,
    val onDelete: (String) -> Unit,
    val onResetAll: () -> Unit,
    val onExport: (Uri, String) -> Unit,
    val onImport: (Uri) -> Unit,
    val onDismissEvent: () -> Unit,
)

@Composable
fun ProfilesScreen(state: UiState, actions: ProfileActions) {
    val ctx = state.profileContext ?: return
    val all = state.allProfiles()
    val active = state.activeProfile()

    var editing by remember { mutableStateOf<GraphicsProfile?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<GraphicsProfile?>(null) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var pendingExportId by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = pendingExportId
        pendingExportId = null
        if (uri != null && id != null) actions.onExport(uri, id)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.onImport(uri)
    }

    Text("Graphics Profiles", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)

    NeonCard("Cara kerja") {
        Text(
            "Nexora tidak punya API resmi untuk mengubah pengaturan grafis Minecraft. Semua nilai di bawah adalah " +
                "rekomendasi yang kamu atur sendiri di Minecraft. Nilai awal profil bawaan disesuaikan dengan perangkat ini.",
            fontSize = 13.sp,
        )
    }

    state.profileLoad?.let { load ->
        if (load.recoveredFromCorruption) {
            Text("Berkas profil rusak. Salinannya dicadangkan dan profil dikembalikan ke bawaan.", color = WarnAmber, fontSize = 12.sp)
        }
        if (load.droppedProfiles > 0) {
            Text("${load.droppedProfiles} profil tidak valid dilewati saat memuat.", color = WarnAmber, fontSize = 12.sp)
        }
        load.error?.takeIf { !load.recoveredFromCorruption }?.let { Text(it, color = BadRed, fontSize = 12.sp) }
    }

    state.profileEvent?.let { ev ->
        val failed = ev is ProfileEvent.Failed
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(eventText(ev), color = if (failed) BadRed else NeonCyan, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = actions.onDismissEvent) { Text("Tutup") }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val base = BuiltInProfiles.create(ProfileKind.BALANCED, ctx)
            editing = GraphicsProfile("", "", ProfileKind.CUSTOM, "", base.settings)
            editingIsNew = true
        }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Profil baru") }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Impor") }
        OutlinedButton(
            onClick = { confirmResetAll = true },
            enabled = state.profiles.custom.isNotEmpty() || state.profiles.selectedId != BuiltInProfiles.BALANCED_ID,
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { Text("Reset semua") }
    }

    all.forEach { p ->
        val selected = p.id == state.profiles.selectedId
        NeonCard(p.name + if (selected) "  (aktif)" else "") {
            Text(kindLabel(p.kind), color = TextDim, fontSize = 12.sp)
            if (p.description.isNotBlank()) Text(p.description, fontSize = 13.sp)
            SettingsRows(p.settings)
            if (p.isBuiltIn && p.settings.vibrant == VibrantPreference.OFF && !ctx.vibrantEvidence.allowsEnableRecommendation) {
                Text("Vibrant Visuals tidak disarankan: ${evidenceLabel(ctx.vibrantEvidence)}.", color = WarnAmber, fontSize = 12.sp)
            }
            ProfileValidator.validate(p, ctx).filter { it.severity == Severity.WARNING }.forEach {
                Text("• " + issueText(it.code), color = WarnAmber, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { actions.onSelect(p.id) }, enabled = !selected, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Pilih") }
                OutlinedButton(onClick = { actions.onDuplicate(p.id) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Salin") }
                OutlinedButton(onClick = {
                    pendingExportId = p.id
                    exportLauncher.launch("nexora-profile-${p.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "profil" }}.json")
                }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Ekspor") }
            }
            if (!p.isBuiltIn) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editing = p; editingIsNew = false }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Edit") }
                    OutlinedButton(onClick = { actions.onReset(p.id) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Reset") }
                    OutlinedButton(onClick = { confirmDelete = p }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Hapus", color = BadRed) }
                }
            }
        }
    }

    if (active != null) {
        NeonCard("Terapkan profil \"${active.name}\" di Minecraft") {
            val s = active.settings
            Text("Buka Minecraft, lalu Pengaturan > Video (nama opsi bisa berbeda antar versi; lewati yang tidak ada):", fontSize = 13.sp)
            Text("1. Vibrant Visuals: ${vibrantLabel(s.vibrant)}", fontSize = 13.sp)
            Text("2. Render distance: ${s.renderDistanceChunks} chunk", fontSize = 13.sp)
            Text("3. Fancy leaves: ${onOff(s.fancyLeaves)}, Beautiful skies: ${onOff(s.beautifulSkies)}, Smooth lighting: ${onOff(s.smoothLighting)}", fontSize = 13.sp)
            Text("4. Resource pack: pilih yang resolusinya maksimal ${s.maxTextureResolution}px", fontSize = 13.sp)
            Text("Hasil nyata tergantung perangkat. Turunkan render distance dulu bila terasa berat.", color = TextDim, fontSize = 11.sp)
        }
    }

    editing?.let { initial ->
        ProfileEditor(
            initial = initial,
            isNew = editingIsNew,
            onDismiss = { editing = null },
            onSave = { draft -> editing = null; actions.onSave(draft, editingIsNew) },
        )
    }

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Hapus profil?") },
            text = { Text("Profil \"${p.name}\" akan dihapus permanen dari Nexora. Data Minecraft tidak tersentuh.") },
            confirmButton = { TextButton(onClick = { confirmDelete = null; actions.onDelete(p.id) }) { Text("Hapus", color = BadRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Batal") } },
        )
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Reset semua profil?") },
            text = { Text("Semua profil kustom dihapus dan profil aktif kembali ke Balanced. Data Minecraft tidak tersentuh.") },
            confirmButton = { TextButton(onClick = { confirmResetAll = false; actions.onResetAll() }) { Text("Reset", color = BadRed) } },
            dismissButton = { TextButton(onClick = { confirmResetAll = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun SettingsRows(s: GraphicsSettings) {
    InfoRow("Vibrant Visuals", vibrantLabel(s.vibrant))
    InfoRow("Render distance", "${s.renderDistanceChunks} chunk")
    InfoRow("Fancy leaves", onOff(s.fancyLeaves))
    InfoRow("Beautiful skies", onOff(s.beautifulSkies))
    InfoRow("Smooth lighting", onOff(s.smoothLighting))
    InfoRow("Resolusi tekstur maks.", "${s.maxTextureResolution}px")
}

@Composable
private fun ProfileEditor(initial: GraphicsProfile, isNew: Boolean, onDismiss: () -> Unit, onSave: (GraphicsProfile) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var vibrant by remember { mutableStateOf(initial.settings.vibrant) }
    var renderDistance by remember { mutableStateOf(initial.settings.renderDistanceChunks.toFloat()) }
    var leaves by remember { mutableStateOf(initial.settings.fancyLeaves) }
    var skies by remember { mutableStateOf(initial.settings.beautifulSkies) }
    var lighting by remember { mutableStateOf(initial.settings.smoothLighting) }
    var texture by remember { mutableStateOf(initial.settings.maxTextureResolution) }

    val draft = initial.copy(
        name = name,
        settings = GraphicsSettings(vibrant, renderDistance.roundToInt(), leaves, skies, lighting, texture),
    )
    val issues = ProfileValidator.validate(draft.copy(id = draft.id.ifBlank { "draft" }))
    val nameInvalid = issues.any { it.code == IssueCode.NAME_INVALID }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Profil baru" else "Edit profil") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(ProfileValidator.MAX_NAME_LENGTH + 10) },
                    label = { Text("Nama") },
                    singleLine = true,
                    isError = nameInvalid,
                    supportingText = { if (nameInvalid) Text(issueText(IssueCode.NAME_INVALID)) },
                )
                Text("Vibrant Visuals", color = TextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VibrantPreference.entries.forEach { v ->
                        FilterChip(selected = vibrant == v, onClick = { vibrant = v }, label = { Text(vibrantShort(v), fontSize = 11.sp) })
                    }
                }
                Text("Render distance: ${renderDistance.roundToInt()} chunk", color = TextDim, fontSize = 12.sp)
                Slider(
                    value = renderDistance,
                    onValueChange = { renderDistance = it },
                    valueRange = GraphicsSettings.RENDER_DISTANCE_RANGE.first.toFloat()..GraphicsSettings.RENDER_DISTANCE_RANGE.last.toFloat(),
                )
                SwitchRow("Fancy leaves", leaves) { leaves = it }
                SwitchRow("Beautiful skies", skies) { skies = it }
                SwitchRow("Smooth lighting", lighting) { lighting = it }
                Text("Resolusi tekstur maksimum", color = TextDim, fontSize = 12.sp)
                GraphicsSettings.TEXTURE_RESOLUTIONS.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { r ->
                            FilterChip(selected = texture == r, onClick = { texture = r }, label = { Text("${r}px", fontSize = 11.sp) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(draft) }, enabled = !ProfileValidator.hasErrors(issues)) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ---------- label helpers ----------
private fun onOff(b: Boolean) = if (b) "Aktif" else "Mati"

private fun kindLabel(k: ProfileKind) = when (k) {
    ProfileKind.BALANCED -> "Profil bawaan"
    ProfileKind.PERFORMANCE -> "Profil bawaan"
    ProfileKind.VISUAL_PRIORITY -> "Profil bawaan"
    ProfileKind.CUSTOM -> "Profil kustom"
}

private fun vibrantLabel(v: VibrantPreference) = when (v) {
    VibrantPreference.OFF -> "Mati"
    VibrantPreference.FAVOR_PERFORMANCE -> "Aktif, utamakan performa"
    VibrantPreference.FAVOR_VISUALS -> "Aktif, utamakan visual"
}

private fun vibrantShort(v: VibrantPreference) = when (v) {
    VibrantPreference.OFF -> "Mati"
    VibrantPreference.FAVOR_PERFORMANCE -> "Performa"
    VibrantPreference.FAVOR_VISUALS -> "Visual"
}

private fun issueText(c: IssueCode) = when (c) {
    IssueCode.ID_INVALID -> "ID profil tidak valid."
    IssueCode.ID_RESERVED -> "ID profil kustom tidak boleh memakai awalan bawaan."
    IssueCode.NAME_INVALID -> "Nama harus 1-40 karakter tanpa karakter kontrol."
    IssueCode.RENDER_DISTANCE_OUT_OF_RANGE -> "Render distance di luar rentang 2-96."
    IssueCode.TEXTURE_RESOLUTION_INVALID -> "Resolusi tekstur tidak valid."
    IssueCode.VIBRANT_UNSUPPORTED_ON_DEVICE -> "Vibrant Visuals kemungkinan besar terlalu berat atau tidak didukung perangkat ini."
    IssueCode.VIBRANT_NOT_IN_VERSION -> "Vibrant Visuals tidak tersedia di versi Minecraft terpasang."
    IssueCode.VIBRANT_UNVERIFIED -> "Dukungan Vibrant Visuals belum terverifikasi untuk versi ini; Nexora tidak bisa memastikan opsinya ada."
    IssueCode.VIBRANT_INSUFFICIENT_DATA -> "Data perangkat belum cukup untuk menilai Vibrant Visuals."
    IssueCode.VIBRANT_NOT_RECOMMENDED_BY_SUITABILITY -> "Analisis kelayakan menilai perangkat ini kurang cocok untuk Vibrant Visuals. Lihat halaman Analisis Vibrant."
    IssueCode.RENDER_DISTANCE_HIGH_FOR_DEVICE -> "Render distance tinggi untuk kelas perangkat ini; bisa menurunkan FPS."
    IssueCode.TEXTURE_HIGH_FOR_DEVICE -> "Resolusi tekstur tinggi untuk kelas perangkat ini; bisa memakan banyak RAM."
}

private fun eventText(ev: ProfileEvent): String = when (ev) {
    is ProfileEvent.Done -> when (ev.action) {
        ProfileAction.SELECTED -> "Profil aktif diganti."
        ProfileAction.CREATED -> "Profil baru disimpan."
        ProfileAction.UPDATED -> "Perubahan profil disimpan."
        ProfileAction.DUPLICATED -> "Profil disalin."
        ProfileAction.RESET -> "Profil dikembalikan ke nilai Balanced."
        ProfileAction.DELETED -> "Profil dihapus."
        ProfileAction.RESET_ALL -> "Semua profil kustom dihapus; Balanced aktif."
        ProfileAction.EXPORTED -> "Profil diekspor."
        ProfileAction.IMPORTED -> "Profil diimpor sebagai profil kustom baru."
    }
    is ProfileEvent.Failed -> {
        val base = when (ev.error) {
            ProfileError.NOT_FOUND -> "Profil tidak ditemukan."
            ProfileError.BUILTIN_READ_ONLY -> "Profil bawaan tidak bisa diubah atau dihapus."
            ProfileError.NAME_DUPLICATE -> "Nama profil sudah dipakai."
            ProfileError.LIMIT_REACHED -> "Batas 20 profil kustom tercapai."
            ProfileError.INVALID -> "Profil tidak valid."
            ProfileError.STORAGE_FAILED -> "Gagal menyimpan atau menulis berkas."
            ProfileError.IMPORT_INVALID -> "Berkas impor tidak valid."
        }
        if (ev.detail.isNullOrBlank()) base else "$base ${ev.detail}"
    }
}
