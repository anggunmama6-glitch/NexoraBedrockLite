package com.nexora.bedrocklite.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexora.bedrocklite.ResourceFeedback
import com.nexora.bedrocklite.ResourcesViewModel
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.Measured
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.resources.DiscoveredPack
import com.nexora.bedrocklite.resources.DuplicateStatus
import com.nexora.bedrocklite.resources.PackAnalysis
import com.nexora.bedrocklite.resources.PackKind
import com.nexora.bedrocklite.resources.PackSort
import com.nexora.bedrocklite.resources.SafPackScanner
import com.nexora.bedrocklite.resources.Suitability
import com.nexora.bedrocklite.storage.StorageArea
import com.nexora.bedrocklite.storage.StorageWarning
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ResourcesScreen(activeProfile: GraphicsProfile?, tier: DeviceTier?, vm: ResourcesViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmImport by remember { mutableStateOf<DiscoveredPack?>(null) }
    var confirmDelete by remember { mutableStateOf<DiscoveredPack?>(null) }
    var confirmClean by remember { mutableStateOf<StorageArea?>(null) }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) vm.chooseFolder(uri)
    }

    Text("Sumber Daya & Penyimpanan", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    state.feedback?.let { FeedbackBanner(resourceFeedbackText(it), it.isError(), vm::dismissFeedback) }

    // ---------------- Resource pack ----------------
    NeonCard("Folder resource pack") {
        Text(
            "Nexora hanya membaca folder yang kamu pilih lewat Storage Access Framework. Di Android 11 ke atas folder data Minecraft " +
                "(Android/data) tidak bisa dipilih; simpan berkas .mcpack di folder lain, mis. Download.",
            fontSize = 13.sp,
        )
        val tree = state.treeUri
        if (tree == null) {
            InfoRow("Folder", "Belum dipilih")
        } else {
            InfoRow("Folder", Uri.parse(tree).lastPathSegment ?: "Dipilih")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { folderLauncher.launch(null) }) { Text(if (tree == null) "Pilih folder" else "Ganti folder") }
            if (tree != null) {
                OutlinedButton(onClick = vm::rescan, enabled = !state.scanning) { Text("Pindai ulang") }
                OutlinedButton(onClick = vm::forgetFolder) { Text("Lupakan folder") }
            }
        }
    }

    if (state.scanning) CircularProgressIndicator(color = NeonCyan)
    state.scanError?.let { Text(it, color = BadRed, fontSize = 13.sp) }

    if (state.treeUri != null && !state.scanning && state.scanError == null) {
        if (state.packs.isEmpty()) {
            NeonCard("Pack ditemukan") {
                Text("Tidak ada pack yang dikenali di folder ini (butuh berkas .mcpack/.zip atau folder dengan manifest.json). " +
                    "${state.ignoredItems} item lain diabaikan.", color = TextDim, fontSize = 13.sp)
            }
        } else {
            val duplicates = remember(state.packs) { PackAnalysis.duplicates(state.packs) }
            val sorted = remember(state.packs, state.sort) { PackAnalysis.sort(state.packs, state.sort) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PackSort.entries.forEach { s ->
                    FilterChip(selected = state.sort == s, onClick = { vm.setSort(s) }, label = { Text(sortLabel(s), fontSize = 11.sp) })
                }
            }
            sorted.forEach { p ->
                PackCard(p, duplicates[p.documentUri] ?: DuplicateStatus.UNIQUE, activeProfile, tier,
                    onImport = { confirmImport = p }, onDelete = { confirmDelete = p })
            }
            if (state.ignoredItems > 0) Text("${state.ignoredItems} item lain di folder diabaikan.", color = TextDim, fontSize = 11.sp)
        }
    }

    // ---------------- Penyimpanan ----------------
    val storage = state.storage
    NeonCard("Penyimpanan Nexora") {
        if (storage == null) {
            CircularProgressIndicator(color = NeonCyan)
        } else {
            storage.entries.forEach { e ->
                InfoRow(areaLabel(e.area), "${formatBytes(e.bytes)} (${e.fileCount} berkas)")
            }
            InfoRow("Total milik Nexora", formatBytes(storage.nexoraTotalBytes))
            InfoRow("Resource pack di folder pilihan", formatBytes(state.packs.sumOf { it.sizeBytes ?: 0L }), "Berkas milikmu, tidak dikelola Nexora")
            InfoRow("Ruang kosong perangkat", storage.deviceFreeBytes?.let { formatBytes(it) } ?: "Tidak tersedia")
            when (storage.warning) {
                StorageWarning.CRITICAL -> Text("Ruang penyimpanan hampir habis. Kosongkan ruang agar Minecraft dan Nexora tetap berjalan.", color = BadRed, fontSize = 12.sp)
                StorageWarning.LOW -> Text("Ruang penyimpanan menipis.", color = WarnAmber, fontSize = 12.sp)
                StorageWarning.OK, StorageWarning.UNKNOWN -> Unit
            }
            Text("Nexora hanya mengelola berkasnya sendiri. Dunia, data pemain, dan pembelian Minecraft tidak pernah dipindai atau dihapus.",
                color = TextDim, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(StorageArea.CACHE, StorageArea.LOGS, StorageArea.BACKUPS).forEach { area ->
                    val bytes = storage.entries.first { it.area == area }.bytes
                    OutlinedButton(onClick = { confirmClean = area }, enabled = bytes > 0) { Text(cleanButtonLabel(area), fontSize = 12.sp) }
                }
            }
        }
        OutlinedButton(onClick = vm::refreshStorage) { Text("Segarkan") }
    }

    // ---------------- Dialog konfirmasi ----------------
    confirmImport?.let { p ->
        val dup = remember(state.packs) { PackAnalysis.duplicates(state.packs)[p.documentUri] ?: DuplicateStatus.UNIQUE }
        ConfirmDialog(
            title = "Impor ke Minecraft?",
            text = "Minecraft akan membuka \"${p.fileName}\" dan menanganinya sendiri. Nexora tidak menyalin atau mengubah apa pun." +
                (if (dup != DuplicateStatus.UNIQUE) "\n\nCatatan: ada salinan pack yang sama di folder ini." else "") +
                "\nBila Minecraft tidak menerimanya, buka berkas .mcpack dari aplikasi pengelola berkas.",
            confirmLabel = "Impor", destructive = false,
            onConfirm = {
                confirmImport = null
                val started = try {
                    context.startActivity(SafPackScanner.importIntent(Uri.parse(p.documentUri))); true
                } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
                vm.reportImport(started)
            },
            onDismiss = { confirmImport = null },
        )
    }
    confirmDelete?.let { p ->
        ConfirmDialog(
            title = "Hapus pack ini?",
            text = "\"${p.fileName}\" akan dihapus PERMANEN dari folder yang kamu pilih dan tidak bisa dikembalikan. Data dunia Minecraft tidak tersentuh.",
            confirmLabel = "Hapus permanen",
            onConfirm = { confirmDelete = null; vm.deletePack(p) },
            onDismiss = { confirmDelete = null },
        )
    }
    confirmClean?.let { area ->
        ConfirmDialog(
            title = "Bersihkan ${areaLabel(area).lowercase()}?",
            text = cleanDescription(area),
            confirmLabel = "Bersihkan",
            onConfirm = { confirmClean = null; vm.clean(setOf(area)) },
            onDismiss = { confirmClean = null },
        )
    }
}

@Composable
private fun PackCard(
    p: DiscoveredPack,
    duplicate: DuplicateStatus,
    profile: GraphicsProfile?,
    tier: DeviceTier?,
    onImport: () -> Unit,
    onDelete: () -> Unit,
) {
    NeonCard(p.displayName) {
        when (val m = p.manifest) {
            is Measured.Value -> {
                InfoRow("Jenis", kindLabel(m.value.kind))
                InfoRow("Versi pack", m.value.versionText)
                m.value.minEngineVersion?.let { InfoRow("Min. engine", it.joinToString(".")) }
                m.value.description?.let { Text(it, color = TextDim, fontSize = 12.sp) }
            }
            is Measured.Unavailable -> Text("Metadata tidak tersedia: ${m.reason}", color = WarnAmber, fontSize = 12.sp)
        }
        InfoRow("Berkas", p.fileName)
        InfoRow("Ukuran", p.sizeBytes?.let { formatBytes(it) } ?: "Tidak tersedia")
        p.lastModifiedMillis?.let { InfoRow("Diubah", SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(it))) }
        when (val r = p.textureResolution) {
            is Measured.Value -> InfoRow("Resolusi tekstur (perkiraan)", "${r.value}px", "Median sampel tekstur blok, bukan jaminan")
            is Measured.Unavailable -> InfoRow("Resolusi tekstur", "Tidak terdeteksi", r.reason)
        }
        run {
            val a = com.nexora.bedrocklite.resources.PackImpactAnalyzer.assess(p)
            val label = when (a.estimatedImpact) {
                com.nexora.bedrocklite.resources.PackImpact.LOW -> "Rendah"
                com.nexora.bedrocklite.resources.PackImpact.MODERATE -> "Sedang"
                com.nexora.bedrocklite.resources.PackImpact.HIGH -> "Tinggi"
                com.nexora.bedrocklite.resources.PackImpact.UNKNOWN -> "Tidak diketahui"
            }
            InfoRow("Perkiraan dampak (heuristik Nexora)", label, a.reason)
            InfoRow("Dampak terukur saat bermain", "Tidak diukur", "Nexora tidak bisa mengukurnya; gunakan benchmark manual")
        }
        if (profile != null && tier != null) {
            when (PackAnalysis.suitability(p.resolutionOrNull, profile.settings.maxTextureResolution, tier)) {
                Suitability.FITS -> Text("Sesuai profil \"${profile.name}\" dan kelas perangkat.", color = NeonCyan, fontSize = 12.sp)
                Suitability.ABOVE_PROFILE_LIMIT -> Text("Di atas batas profil \"${profile.name}\" (${profile.settings.maxTextureResolution}px).", color = WarnAmber, fontSize = 12.sp)
                Suitability.ABOVE_DEVICE_RECOMMENDATION -> Text("Di atas batas yang disarankan untuk kelas perangkat ini; berisiko memakan banyak RAM.", color = WarnAmber, fontSize = 12.sp)
                Suitability.UNKNOWN_RESOLUTION -> Text("Kecocokan tidak bisa dinilai karena resolusi tidak terdeteksi.", color = TextDim, fontSize = 12.sp)
            }
        }
        when (duplicate) {
            DuplicateStatus.SAME_VERSION_DUPLICATE -> Text("Ada salinan dengan UUID dan versi yang sama di folder ini.", color = WarnAmber, fontSize = 12.sp)
            DuplicateStatus.OTHER_VERSION_PRESENT -> Text("Ada versi lain dari pack yang sama di folder ini.", color = WarnAmber, fontSize = 12.sp)
            DuplicateStatus.UNIQUE -> Unit
        }
        p.scanNote?.let { Text(it, color = WarnAmber, fontSize = 11.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val importable = !p.isDirectory && p.fileName.endsWith(".mcpack", ignoreCase = true)
            Button(onClick = onImport, enabled = importable) { Text("Impor ke Minecraft") }
            OutlinedButton(onClick = onDelete) { Text("Hapus", color = BadRed) }
        }
        if (p.isDirectory || !p.fileName.endsWith(".mcpack", ignoreCase = true)) {
            Text("Impor hanya untuk berkas .mcpack (Minecraft yang membukanya).", color = TextDim, fontSize = 11.sp)
        }
    }
}

private fun ResourceFeedback.isError() = this == ResourceFeedback.DELETE_FAILED || this == ResourceFeedback.IMPORT_FAILED || this == ResourceFeedback.CLEAN_PARTIAL

private fun resourceFeedbackText(f: ResourceFeedback) = when (f) {
    ResourceFeedback.FOLDER_SAVED -> "Folder disimpan. Nexora hanya membaca folder ini."
    ResourceFeedback.FOLDER_FORGOTTEN -> "Folder dilupakan dan izin akses dilepas."
    ResourceFeedback.PACK_DELETED -> "Pack dihapus."
    ResourceFeedback.DELETE_FAILED -> "Gagal menghapus. Folder mungkin hanya memberi izin baca."
    ResourceFeedback.CLEANED -> "Pembersihan selesai."
    ResourceFeedback.CLEAN_PARTIAL -> "Sebagian berkas tidak bisa dihapus."
    ResourceFeedback.IMPORT_STARTED -> "Minecraft dibuka untuk menangani pack."
    ResourceFeedback.IMPORT_FAILED -> "Minecraft tidak bisa membuka berkas ini. Coba buka dari aplikasi pengelola berkas."
}

private fun kindLabel(k: PackKind) = when (k) {
    PackKind.RESOURCE -> "Resource pack"
    PackKind.BEHAVIOR -> "Behavior pack"
    PackKind.SKIN -> "Skin pack"
    PackKind.UNKNOWN -> "Tidak diketahui"
}

private fun sortLabel(s: PackSort) = when (s) {
    PackSort.NAME -> "Nama"
    PackSort.SIZE -> "Ukuran"
    PackSort.RESOLUTION -> "Resolusi"
}

private fun areaLabel(a: StorageArea) = when (a) {
    StorageArea.CONFIG -> "Konfigurasi (profil, catatan)"
    StorageArea.LOGS -> "Log diagnostik"
    StorageArea.CACHE -> "Cache"
    StorageArea.BACKUPS -> "Cadangan berkas rusak"
}

private fun cleanButtonLabel(a: StorageArea) = when (a) {
    StorageArea.CACHE -> "Bersihkan cache"
    StorageArea.LOGS -> "Hapus log"
    StorageArea.BACKUPS -> "Hapus cadangan"
    StorageArea.CONFIG -> ""
}

private fun cleanDescription(a: StorageArea) = when (a) {
    StorageArea.CACHE -> "Semua berkas cache Nexora akan dihapus. Aman: cache dibuat ulang saat dibutuhkan."
    StorageArea.LOGS -> "Riwayat diagnostik di penyimpanan akan dihapus permanen."
    StorageArea.BACKUPS -> "Cadangan berkas profil/catatan yang rusak dan berkas sementara akan dihapus. Profil dan catatan aktifmu tidak tersentuh."
    StorageArea.CONFIG -> "Konfigurasi tidak pernah dihapus dari sini."
}
