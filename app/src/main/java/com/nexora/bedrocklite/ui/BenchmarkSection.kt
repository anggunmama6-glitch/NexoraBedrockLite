package com.nexora.bedrocklite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.bedrocklite.BenchFeedback
import com.nexora.bedrocklite.BenchmarkDraft
import com.nexora.bedrocklite.UiState
import com.nexora.bedrocklite.benchmark.BenchmarkAnalysis
import com.nexora.bedrocklite.benchmark.BenchmarkEntry
import com.nexora.bedrocklite.benchmark.BenchmarkForm
import com.nexora.bedrocklite.benchmark.ComparisonVerdict
import com.nexora.bedrocklite.benchmark.Confounder
import com.nexora.bedrocklite.benchmark.LoadingBehavior
import com.nexora.bedrocklite.benchmark.SessionAnalysis
import com.nexora.bedrocklite.benchmark.Smoothness
import com.nexora.bedrocklite.benchmark.TriState
import com.nexora.bedrocklite.benchmark.BenchmarkIssue
import com.nexora.bedrocklite.benchmark.BenchmarkValidator
import com.nexora.bedrocklite.benchmark.StutterLevel
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BenchmarkActions(
    val onStart: () -> Unit,
    val onCancel: () -> Unit,
    val onStop: () -> BenchmarkDraft?,
    val onManual: () -> BenchmarkDraft?,
    val onSave: (BenchmarkDraft, BenchmarkForm) -> Unit,
    val onDelete: (String) -> Unit,
    val onClear: () -> Unit,
    val onDismissFeedback: () -> Unit,
)

@Composable
fun BenchmarkSection(state: UiState, actions: BenchmarkActions) {
    var draft by remember { mutableStateOf<BenchmarkDraft?>(null) }
    var confirmDelete by remember { mutableStateOf<BenchmarkEntry?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val start = state.benchmarkSessionStartMillis
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) {
        while (start != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    NeonCard("FPS Minecraft") {
        InfoRow("Nilai terukur", "Tidak tersedia", "Tidak ada sumber ukur resmi dari luar Minecraft")
        Text(
            "Nexora tidak bisa mengukur FPS Minecraft. FPS antarmuka Nexora sendiri bukan FPS Minecraft, jadi tidak ditampilkan. " +
                "Gunakan uji manual di bawah: angka FPS yang tercatat adalah yang kamu masukkan sendiri.",
            color = TextDim, fontSize = 12.sp,
        )
    }

    state.benchmarkFeedback?.let { f ->
        FeedbackBanner(benchmarkFeedbackText(f), f != BenchFeedback.SAVED && f != BenchFeedback.DELETED && f != BenchFeedback.CLEARED, actions.onDismissFeedback)
    }

    NeonCard("Uji performa manual") {
        Text(
            "1. Mulai sesi.  2. Main Minecraft beberapa menit dengan profil aktif.  3. Kembali ke Nexora, hentikan sesi, " +
                "lalu isi angka yang kamu amati (mis. dari penghitung FPS bawaan perangkat). Sesi hilang bila Nexora ditutup sistem.",
            fontSize = 13.sp,
        )
        if (start != null) {
            val sec = ((now - start) / 1000).coerceAtLeast(0)
            InfoRow("Durasi sesi (diukur Nexora)", "%d:%02d".format(sec / 60, sec % 60))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { draft = actions.onStop() }) { Text("Hentikan & catat") }
                OutlinedButton(onClick = actions.onCancel) { Text("Batal") }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = actions.onStart) { Text("Mulai sesi") }
                OutlinedButton(onClick = { draft = actions.onManual() }) { Text("Catat tanpa sesi") }
            }
        }
    }

    val entries = state.benchmarkEntries
    NeonCard("Ringkasan per profil (angka dimasukkan manual)") {
        if (entries.isEmpty()) {
            Text("Belum ada catatan. Hasil uji manualmu akan muncul di sini dan dipakai untuk rekomendasi.", color = TextDim, fontSize = 13.sp)
        } else {
            BenchmarkAnalysis.summarize(entries).forEach { s ->
                InfoRow(s.profileName, "${s.sessions} sesi")
                Text(
                    "Rata-rata dari input: " + (s.averageOfManualAvgFps?.let { "%.0f FPS".format(it) } ?: "-") +
                        ", terendah: " + (s.lowestManualMinFps?.let { "$it FPS" } ?: "-") +
                        ", patah-patah berat: ${s.manyStutterCount}x",
                    color = TextDim, fontSize = 12.sp,
                )
            }
        }
    }

    if (entries.size >= 2) {
        val cmp = remember(entries) { SessionAnalysis.compare(entries.last(), entries[entries.size - 2]) }
        NeonCard("Bandingkan 2 sesi terakhir (isian pengguna)") {
            Text(comparisonText(cmp.verdict), fontSize = 13.sp)
            cmp.differences.forEach { Text("• ${it.field}: ${it.a} vs ${it.b}", color = TextDim, fontSize = 12.sp) }
            if (cmp.confounders.isNotEmpty()) {
                Text("Hati-hati: perbedaan ini bisa dipengaruhi faktor lain: " + cmp.confounders.joinToString { confounderText(it) } + ".", color = WarnAmber, fontSize = 12.sp)
            }
            Text("Semua angka berasal dari isianmu, bukan pengukuran Nexora.", color = TextDim, fontSize = 11.sp)
        }
    }

    if (entries.isNotEmpty()) {
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        NeonCard("Catatan terbaru") {
            entries.takeLast(10).reversed().forEach { e ->
                InfoRow("${fmt.format(Date(e.timeMillis))}  ${e.profileName}", stutterLabel(e.stutter))
                Text(
                    "Input manual: rata-rata ${e.manualAvgFps ?: "-"}, terendah ${e.manualMinFps ?: "-"}" +
                        (e.sessionSeconds?.let { ", sesi ${it / 60}m${it % 60}d" } ?: "") +
                        "\nTerukur Nexora: status termal ${e.measuredThermalStatus ?: "-"}, RAM tersedia ${e.measuredAvailableRamPercent?.let { "$it%" } ?: "-"}" +
                        (if (e.notes.isNotBlank()) "\nCatatan: ${e.notes}" else ""),
                    color = TextDim, fontSize = 12.sp,
                )
                TextButton(onClick = { confirmDelete = e }) { Text("Hapus catatan ini", color = BadRed) }
            }
            OutlinedButton(onClick = { confirmClear = true }) { Text("Hapus semua catatan", color = BadRed) }
        }
    }

    draft?.let { d ->
        BenchmarkDialog(d, onDismiss = { draft = null }, onSave = { form -> draft = null; actions.onSave(d, form) })
    }
    confirmDelete?.let { e ->
        ConfirmDialog("Hapus catatan?", "Catatan benchmark ${e.profileName} ini akan dihapus permanen dari Nexora.", "Hapus",
            onConfirm = { confirmDelete = null; actions.onDelete(e.id) }, onDismiss = { confirmDelete = null })
    }
    if (confirmClear) {
        ConfirmDialog("Hapus semua catatan?", "Semua catatan benchmark manual akan dihapus permanen dari Nexora.", "Hapus semua",
            onConfirm = { confirmClear = false; actions.onClear() }, onDismiss = { confirmClear = false })
    }
}

@Composable
private fun BenchmarkDialog(
    d: BenchmarkDraft,
    onDismiss: () -> Unit,
    onSave: (BenchmarkForm) -> Unit,
) {
    var avg by remember { mutableStateOf("") }
    var min by remember { mutableStateOf("") }
    var stutter by remember { mutableStateOf(StutterLevel.NOT_RECORDED) }
    var notes by remember { mutableStateOf("") }
    var maxFps by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(d.minecraftVersion.orEmpty()) }
    var vibrant by remember { mutableStateOf(TriState.UNKNOWN) }
    var renderDistance by remember { mutableStateOf(d.profileRenderDistance?.toString().orEmpty()) }
    var packs by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(LoadingBehavior.NOT_RECORDED) }
    var smoothness by remember { mutableStateOf(Smoothness.NOT_RECORDED) }
    val packList = packs.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    val avgInt = avg.toIntOrNull()
    val minInt = min.toIntOrNull()
    val probe = BenchmarkEntry(
        "probe", 0, d.profileId, d.profileName, d.seconds, avgInt, minInt, stutter, notes.trim(), d.thermalStatus, d.availableRamPercent,
        minecraftVersion = version.trim().ifEmpty { null }, vibrantEnabled = vibrant, renderDistance = renderDistance.toIntOrNull(),
        resourcePacks = packList, manualMaxFps = maxFps.toIntOrNull(), loading = loading, smoothness = smoothness,
    )
    val issues = BenchmarkValidator.validate(probe)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat hasil: ${d.profileName}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Terukur Nexora: sesi ${d.seconds?.let { "${it / 60}m${it % 60}d" } ?: "tanpa sesi"}, " +
                        "status termal ${d.thermalStatus ?: "-"}, RAM tersedia ${d.availableRamPercent?.let { "$it%" } ?: "-"}.",
                    color = TextDim, fontSize = 11.sp,
                )
                Text("Angka di bawah dimasukkan manual dari pengamatanmu; Nexora tidak mengukurnya.", color = WarnAmber, fontSize = 12.sp)
                OutlinedTextField(
                    value = avg, onValueChange = { avg = it.filter(Char::isDigit).take(4) },
                    label = { Text("FPS rata-rata (opsional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = min, onValueChange = { min = it.filter(Char::isDigit).take(4) },
                    label = { Text("FPS terendah (opsional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Text("Patah-patah (stutter)", color = TextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StutterLevel.entries.forEach { lvl ->
                        FilterChip(selected = stutter == lvl, onClick = { stutter = lvl }, label = { Text(stutterLabel(lvl), fontSize = 10.sp) })
                    }
                }
                OutlinedTextField(
                    value = maxFps, onValueChange = { maxFps = it.filter(Char::isDigit).take(4) },
                    label = { Text("FPS tertinggi (opsional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Text("Kemulusan menurutmu", color = TextDim, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Smoothness.entries.forEach { v -> FilterChip(selected = smoothness == v, onClick = { smoothness = v }, label = { Text(smoothnessLabel(v), fontSize = 10.sp) }) }
                }
                Text("Waktu loading dunia", color = TextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LoadingBehavior.entries.forEach { v -> FilterChip(selected = loading == v, onClick = { loading = v }, label = { Text(loadingLabel(v), fontSize = 10.sp) }) }
                }
                Text("Vibrant Visuals saat sesi ini (menurutmu; Nexora tidak bisa membacanya dari Minecraft)", color = TextDim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TriState.entries.forEach { v -> FilterChip(selected = vibrant == v, onClick = { vibrant = v }, label = { Text(triLabel(v), fontSize = 10.sp) }) }
                }
                OutlinedTextField(
                    value = version, onValueChange = { version = it.filter { c -> c.isDigit() || c == '.' }.take(24) },
                    label = { Text("Versi Minecraft") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = renderDistance, onValueChange = { renderDistance = it.filter(Char::isDigit).take(2) },
                    label = { Text("Render distance di Minecraft (chunk)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = packs, onValueChange = { packs = it.take(300) },
                    label = { Text("Resource pack aktif (pisahkan dengan koma)") }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it.take(BenchmarkValidator.MAX_NOTES + 20) },
                    label = { Text("Catatan (opsional)") }, modifier = Modifier.fillMaxWidth(),
                )
                issues.forEach { Text("• " + benchmarkIssueText(it), color = BadRed, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(BenchmarkForm(avgInt, minInt, maxFps.toIntOrNull(), stutter, notes.trim(), version.trim().ifEmpty { null }, vibrant,
                    renderDistance.toIntOrNull(), packList, loading, smoothness))
            }, enabled = issues.isEmpty()) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

private fun stutterLabel(s: StutterLevel) = when (s) {
    StutterLevel.NOT_RECORDED -> "Tidak dicatat"
    StutterLevel.NONE -> "Tidak ada"
    StutterLevel.SOME -> "Sedikit"
    StutterLevel.MANY -> "Banyak"
}

private fun benchmarkIssueText(i: BenchmarkIssue) = when (i) {
    BenchmarkIssue.FPS_OUT_OF_RANGE -> "FPS harus antara 1 dan 1000."
    BenchmarkIssue.MIN_ABOVE_AVG -> "FPS terendah tidak boleh lebih besar dari rata-rata."
    BenchmarkIssue.SESSION_OUT_OF_RANGE -> "Durasi sesi di luar rentang."
    BenchmarkIssue.NOTES_INVALID -> "Catatan maksimal 200 karakter tanpa karakter kontrol."
    BenchmarkIssue.NOTHING_RECORDED -> "Isi minimal satu: FPS, tingkat patah-patah, atau catatan."
    BenchmarkIssue.PROFILE_INVALID, BenchmarkIssue.ID_INVALID -> "Data profil tidak valid."
    BenchmarkIssue.MAX_BELOW_AVG -> "FPS tertinggi tidak boleh lebih kecil dari rata-rata atau terendah."
    BenchmarkIssue.RENDER_DISTANCE_OUT_OF_RANGE -> "Render distance harus antara 2 dan 96 chunk."
    BenchmarkIssue.VERSION_INVALID -> "Versi Minecraft harus berupa angka bertitik, mis. 1.21.50."
    BenchmarkIssue.PACKS_INVALID -> "Nama resource pack: maksimal 10, tanpa nama kosong atau ganda."
}

private fun smoothnessLabel(v: Smoothness) = when (v) {
    Smoothness.NOT_RECORDED -> "Tidak dicatat"; Smoothness.UNPLAYABLE -> "Tak bisa dimainkan"; Smoothness.CHOPPY -> "Patah-patah"
    Smoothness.ACCEPTABLE -> "Cukup"; Smoothness.SMOOTH -> "Mulus"; Smoothness.VERY_SMOOTH -> "Sangat mulus"
}
private fun loadingLabel(v: LoadingBehavior) = when (v) {
    LoadingBehavior.NOT_RECORDED -> "Tidak dicatat"; LoadingBehavior.FAST -> "Cepat"; LoadingBehavior.NORMAL -> "Normal"; LoadingBehavior.SLOW -> "Lambat"
}
private fun triLabel(v: TriState) = when (v) { TriState.UNKNOWN -> "Tidak tahu"; TriState.ON -> "Aktif"; TriState.OFF -> "Mati" }

private fun comparisonText(v: ComparisonVerdict) = when (v) {
    ComparisonVerdict.NOT_COMPARABLE -> "Tidak bisa dibandingkan (versi Minecraft berbeda)"
    ComparisonVerdict.INSUFFICIENT_DATA -> "Data belum cukup (kemulusan belum dicatat di kedua sesi)"
    ComparisonVerdict.A_SMOOTHER -> "Sesi terbaru dinilai lebih mulus"
    ComparisonVerdict.B_SMOOTHER -> "Sesi sebelumnya dinilai lebih mulus"
    ComparisonVerdict.NO_CLEAR_DIFFERENCE -> "Tidak ada beda jelas menurut penilaianmu"
}
private fun confounderText(c: Confounder) = when (c) {
    Confounder.DIFFERENT_MINECRAFT_VERSION -> "versi Minecraft berbeda"
    Confounder.VERSION_UNKNOWN -> "versi Minecraft tidak dicatat"
    Confounder.DIFFERENT_RESOURCE_PACKS -> "resource pack berbeda"
    Confounder.DIFFERENT_THERMAL -> "kondisi termal berbeda"
    Confounder.DIFFERENT_SESSION_LENGTH -> "lama sesi sangat berbeda"
    Confounder.VIBRANT_UNKNOWN -> "status Vibrant tidak dicatat"
}

private fun benchmarkFeedbackText(f: BenchFeedback) = when (f) {
    BenchFeedback.SAVED -> "Catatan disimpan."
    BenchFeedback.DELETED -> "Catatan dihapus."
    BenchFeedback.CLEARED -> "Semua catatan dihapus."
    BenchFeedback.INVALID -> "Catatan tidak valid dan tidak disimpan."
    BenchFeedback.STORAGE_FAILED -> "Gagal menulis berkas catatan."
    BenchFeedback.NOT_FOUND -> "Catatan tidak ditemukan."
}
