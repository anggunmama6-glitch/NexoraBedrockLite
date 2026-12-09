package com.nexora.bedrocklite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexora.bedrocklite.MainViewModel
import com.nexora.bedrocklite.UiState
import com.nexora.bedrocklite.activeProfile
import com.nexora.bedrocklite.compat.CompatWarning
import com.nexora.bedrocklite.compat.InstallerHint
import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VersionAvailability
import com.nexora.bedrocklite.device.Confidence
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import com.nexora.bedrocklite.device.Measured
import com.nexora.bedrocklite.device.Signal
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.compat.allowsEnableRecommendation
import androidx.compose.material3.Switch
import com.nexora.bedrocklite.launch.LaunchResult
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.Background
import com.nexora.bedrocklite.ui.theme.CardSurface
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber

enum class Page(val label: String, val icon: ImageVector?) {
    Home("Beranda", Icons.Filled.Home),
    Device("Perangkat", Icons.Filled.Build),
    Profiles("Profil", Icons.Filled.Settings),
    Perf("Performa", Icons.Filled.Notifications),
    More("Lainnya", Icons.Filled.Menu),
    Vibrant("Analisis Vibrant Visuals", null),
    Compat("Kompatibilitas Minecraft", null),
    Resources("Sumber Daya & Penyimpanan", null),
    Diagnostics("Diagnostik", null),
    Prefs("Pengaturan", null),
    About("Tentang Nexora", null),
}

@Composable
fun NexoraRoot(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    val bottomPages = remember { Page.entries.filter { it.icon != null } }
    BackHandler(enabled = page.icon == null) { page = Page.More }

    val profileActions = remember(vm) {
        ProfileActions(
            onSelect = vm::selectProfile,
            onDuplicate = vm::duplicateProfile,
            onSave = vm::saveProfile,
            onReset = vm::resetProfile,
            onDelete = vm::deleteProfile,
            onResetAll = vm::resetAllProfiles,
            onExport = vm::exportProfileTo,
            onImport = vm::importProfileFrom,
            onDismissEvent = vm::dismissProfileEvent,
        )
    }
    val benchmarkActions = remember(vm) {
        BenchmarkActions(
            onStart = vm::startBenchmarkSession,
            onCancel = vm::cancelBenchmarkSession,
            onStop = vm::stopBenchmarkSession,
            onManual = vm::manualBenchmarkDraft,
            onSave = vm::saveBenchmark,
            onDelete = { vm.deleteBenchmark(it) },
            onClear = { vm.clearBenchmarks() },
            onDismissFeedback = vm::dismissBenchmarkFeedback,
        )
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = CardSurface) {
                bottomPages.forEach { p ->
                    NavigationBarItem(
                        selected = page == p || (p == Page.More && page.icon == null),
                        onClick = { page = p },
                        icon = { Icon(p.icon!!, contentDescription = p.label) },
                        label = { Text(p.label, fontSize = 10.sp, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading && state.device == null) {
                CircularProgressIndicator(color = NeonCyan)
            } else when (page) {
                Page.Home -> HomeScreen(state, vm::launchMinecraft, vm::refresh, vm::dismissLaunchResult)
                Page.Device -> DeviceScreen(state, vm::refresh)
                Page.Profiles -> ProfilesScreen(state, profileActions)
                Page.Perf -> PerformanceScreen(state, vm::sampleMemory, vm::selectProfile, benchmarkActions)
                Page.More -> MoreScreen { page = it }
                Page.Vibrant -> VibrantAnalysisScreen(state, vm::refresh, vm::setVibrantConfirmed)
                Page.Compat -> CompatScreen(state, vm::refresh, vm::setVibrantConfirmed)
                Page.Resources -> ResourcesScreen(state.activeProfile(), state.profileContext?.tier)
                Page.Diagnostics -> DiagnosticsScreen()
                Page.Prefs -> SettingsScreen()
                Page.About -> AboutScreen()
            }
        }
    }
}

@Composable
fun MoreScreen(onNavigate: (Page) -> Unit) {
    Title("Lainnya")
    listOf(
        Page.Vibrant to "Kompatibilitas, kelayakan performa, termal, dan rekomendasi untuk Vibrant Visuals",
        Page.Compat to "Versi game, bukti dukungan Vibrant Visuals, dan database kompatibilitas",
        Page.Resources to "Resource pack dari folder pilihanmu, dan penyimpanan milik Nexora",
        Page.Diagnostics to "Riwayat peristiwa aplikasi, filter, dan ekspor log",
        Page.Prefs to "Notifikasi termal dan tingkat log",
        Page.About to "Versi, kemampuan, dan batasan Nexora",
    ).forEach { (page, desc) ->
        NeonCard(page.label) {
            Text(desc, color = TextDim, fontSize = 12.sp)
            OutlinedButton(onClick = { onNavigate(page) }) { Text("Buka") }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
private fun RefreshButton(loading: Boolean, onRefresh: () -> Unit) {
    OutlinedButton(onClick = onRefresh, enabled = !loading) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(if (loading) "  Mengukur..." else "  Ukur ulang")
    }
}

@Composable
fun HomeScreen(state: UiState, onLaunch: () -> Unit, onRefresh: () -> Unit, onDismissLaunch: () -> Unit) {
    val device = state.device ?: return
    val compat = state.compat
    Title("NEXORA BEDROCK LITE")

    NeonCard("Minecraft Bedrock") {
        val install = state.install
        if (install == null) {
            InfoRow("Status", "Tidak terpasang")
        } else {
            InfoRow("Status", "Terpasang")
            InfoRow("Versi", install.versionName ?: "Tidak terbaca")
            InfoRow("Sumber pasang", installerText(install.installerHint))
        }
    }

    NeonCard("Perangkat") {
        InfoRow("Kelas", tierLabel(device.classification.tier))
        MeasuredRow("RAM total", device.totalRamMb) { "$it MB" }
        MeasuredRow("RAM tersedia", device.availableRamMb) { "$it MB" }
        if (device.classification.confidence == Confidence.LIMITED) {
            Text("Sebagian data tidak terukur, kelas perangkat kurang pasti.", color = WarnAmber, fontSize = 12.sp)
        }
    }

    state.activeProfile()?.let { p ->
        NeonCard("Profil grafis aktif") {
            InfoRow("Profil", p.name)
            InfoRow("Render distance", "${p.settings.renderDistanceChunks} chunk")
            InfoRow("Resolusi tekstur maks.", "${p.settings.maxTextureResolution}px")
            Text("Atur manual di Minecraft; lihat tab Profil.", color = TextDim, fontSize = 11.sp)
        }
    }

    if (compat != null) {
        NeonCard("Vibrant Visuals") {
            InfoRow("Bukti dukungan", evidenceLabel(compat.vibrantEvidence))
            InfoRow("Prakiraan performa", outlookLabel(compat.vibrantOutlook))
            if (!compat.vibrantEvidence.allowsEnableRecommendation) {
                Text("Nexora tidak menyarankan mengaktifkan Vibrant Visuals tanpa bukti dukungan.", color = WarnAmber, fontSize = 12.sp)
            }
            compat.warnings.take(2).forEach { Text("• " + warningText(it), color = WarnAmber, fontSize = 12.sp) }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onLaunch,
            enabled = state.install != null,
            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Buka Minecraft")
        }
        RefreshButton(state.loading, onRefresh)
    }

    state.launchResult?.let { r ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(launchMessage(r), color = if (r is LaunchResult.Success) TextDim else BadRed, fontSize = 12.sp,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onDismissLaunch) { Text("Tutup") }
        }
    }
}

@Composable
fun DeviceScreen(state: UiState, onRefresh: () -> Unit) {
    val d = state.device ?: return
    Title("Device Analyzer")
    NeonCard("Perangkat") {
        InfoRow("Model", "${d.manufacturer} ${d.model}")
        InfoRow("Android SDK", d.androidSdk.toString())
        InfoRow("ABI", d.abis.joinToString())
        MeasuredRow("SoC", d.socModel)
        MeasuredRow("Core CPU terlihat", d.cpuCores)
    }
    NeonCard("Memori & penyimpanan") {
        MeasuredRow("RAM total", d.totalRamMb) { "$it MB" }
        MeasuredRow("RAM tersedia", d.availableRamMb) { "$it MB" }
        MeasuredRow("Sistem low-memory", d.systemLowMemory) { if (it) "Ya" else "Tidak" }
        MeasuredRow("Penyimpanan kosong", d.storageFreeMb) { "$it MB" }
    }
    NeonCard("Grafis & layar") {
        when (val g = d.gpu) {
            is Measured.Value -> {
                InfoRow("GPU (renderer)", g.value.renderer)
                InfoRow("Vendor", g.value.vendor ?: "Tidak dilaporkan")
                InfoRow("Versi GL driver", g.value.glVersion ?: "Tidak dilaporkan")
                Text("Dibaca langsung dari driver grafis lewat konteks OpenGL ES, bukan ditebak.", color = TextDim, fontSize = 11.sp)
                if (g.value.isSoftwareRenderer) {
                    Text("Renderer perangkat lunak terdeteksi: tidak ada akselerasi GPU.", color = BadRed, fontSize = 12.sp)
                }
            }
            is Measured.Unavailable -> InfoRow("GPU (renderer)", "Tidak tersedia", g.reason)
        }
        MeasuredRow("OpenGL ES", d.glEsVersion)
        MeasuredRow("Vulkan", d.vulkanLevel) { if (it < 0) "Tidak dilaporkan" else "Hardware level $it" }
        InfoRow("Dukungan grafis", graphicsLabel(d.graphicsSupport))
        MeasuredRow("Resolusi", d.displayResolution)
        MeasuredRow("Refresh rate", d.refreshRateHz) { "%.0f Hz".format(it) }
    }
    NeonCard("Termal") {
        MeasuredRow("Status", d.thermalStatus) { thermalLabel(it) }
    }
    NeonCard("Klasifikasi Nexora") {
        val c = d.classification
        InfoRow("Kelas", tierLabel(c.tier))
        InfoRow("Skor", "${c.score} / 9")
        InfoRow("Kelas RAM", c.ramClassGb?.let { "~$it GB" } ?: "Tidak terukur")
        InfoRow("Keyakinan", if (c.confidence == Confidence.FULL) "Penuh" else "Terbatas")
        if (c.tierCappedByRam) Text("Kelas dibatasi oleh ukuran RAM.", color = WarnAmber, fontSize = 12.sp)
        if (c.softwareRenderer) Text("Kelas dipaksa Entry karena renderer GPU berbasis perangkat lunak.", color = WarnAmber, fontSize = 12.sp)
        if (c.missingSignals.isNotEmpty()) {
            Text("Data belum terbaca: " + c.missingSignals.joinToString { signalLabel(it) }, color = WarnAmber, fontSize = 12.sp)
        }
        Text("Heuristik internal Nexora berbasis RAM, CPU, dan API grafis; bukan standar resmi.",
            color = TextDim, fontSize = 11.sp)
    }
    RefreshButton(state.loading, onRefresh)
}

@Composable
fun CompatScreen(state: UiState, onRefresh: () -> Unit, onConfirmVibrant: (Boolean) -> Unit) {
    val c = state.compat ?: return
    val device = state.device
    Title("Kompatibilitas Minecraft")
    NeonCard("Paket Minecraft") {
        val install = c.install
        if (install == null) {
            InfoRow("Status", "Paket tidak terdeteksi")
        } else {
            InfoRow("Status", "Paket terdeteksi")
            InfoRow("Versi (metadata paket)", install.versionName ?: "Tidak terbaca")
            InfoRow("Sumber pasang", installerText(install.installerHint))
            Text("Nexora hanya melihat nama paket dan metadata instalasi. Keaslian aplikasi tidak diverifikasi.", color = TextDim, fontSize = 11.sp)
        }
    }
    NeonCard("Dukungan Vibrant Visuals") {
        InfoRow("Bukti", evidenceLabel(c.vibrantEvidence))
        InfoRow("Di database kompatibilitas", availabilityLabel(c.versionAvailability))
        Text(evidenceExplanation(c.vibrantEvidence, device?.classification?.missingSignals ?: emptySet()), fontSize = 13.sp)
        c.matchedEntry?.note?.let { Text(it, color = TextDim, fontSize = 12.sp) }
        c.matchedEntry?.source?.let { Text("Sumber: $it (diverifikasi ${c.matchedEntry?.verifiedOn})", color = TextDim, fontSize = 11.sp) }

        val canToggle = c.install != null &&
            (c.vibrantEvidence == VibrantEvidence.UNVERIFIED || c.vibrantEvidence == VibrantEvidence.SUPPORTED_USER_CONFIRMED)
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text("Saya sudah menguji Vibrant Visuals di versi ini dan berfungsi", modifier = Modifier.weight(1f), fontSize = 13.sp)
            Switch(
                checked = c.vibrantEvidence == VibrantEvidence.SUPPORTED_USER_CONFIRMED,
                onCheckedChange = onConfirmVibrant,
                enabled = canToggle,
            )
        }
        Text("Ini catatan pribadimu untuk versi terpasang, bukan verifikasi Nexora. Hilang otomatis bila versi game berubah.",
            color = TextDim, fontSize = 11.sp)
    }
    NeonCard("Prakiraan performa di perangkat ini") {
        InfoRow("Prakiraan", outlookLabel(c.vibrantOutlook))
        Text("Ini perkiraan heuristik Nexora, bukan persyaratan resmi Mojang. Hasil nyata bisa berbeda.",
            color = TextDim, fontSize = 11.sp)
    }
    if (c.warnings.isNotEmpty()) {
        NeonCard("Peringatan") {
            c.warnings.forEach { Text("• " + warningText(it), color = WarnAmber, fontSize = 13.sp) }
        }
    }
    NeonCard("Database kompatibilitas") {
        InfoRow("Skema", state.database.schemaVersion.toString())
        InfoRow("Diperbarui", state.database.updatedOn ?: "Belum pernah")
        InfoRow("Entri bersumber", state.database.entries.size.toString())
        if (state.database.entries.isEmpty()) {
            Text("Database sengaja kosong: tidak ada data rilis Minecraft yang bisa diverifikasi, jadi semua versi berstatus belum terverifikasi.",
                color = TextDim, fontSize = 11.sp)
        }
        if (state.compatDbDropped > 0) {
            Text("${state.compatDbDropped} klaim tanpa sumber dari skema lama dibuang.", color = WarnAmber, fontSize = 12.sp)
        }
        state.databaseError?.let { Text("Database ditolak: $it", color = BadRed, fontSize = 12.sp) }
    }
    RefreshButton(state.loading, onRefresh)
}

@Composable
fun AboutScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }
    }
    Title("Tentang Nexora")
    NeonCard("Versi $version") {
        Text("Nexora Bedrock Lite adalah aplikasi pendamping terpisah. Minecraft tetap aplikasi resmi yang tidak diubah.")
        Text("Versi dibaca dari paket terpasang (sumber tunggal: gradle.properties).", color = TextDim, fontSize = 11.sp)
    }
    NeonCard("Yang dilakukan") {
        Text("• Membaca kemampuan perangkat dan renderer GPU lewat API Android resmi\n• Mendeteksi dan membuka Minecraft resmi\n• Menilai dukungan Vibrant Visuals berdasarkan bukti, bukan asumsi\n• Mengelola profil grafis (rekomendasi manual), resource pack dari folder pilihanmu, dan penyimpanan milik Nexora\n• Mencatat observasi performa yang kamu masukkan sendiri")
    }
    NeonCard("Yang tidak dilakukan") {
        Text("• Tidak memodifikasi, membongkar, atau mendistribusikan Minecraft\n• Tidak mengontrol renderer, memori, atau pengaturan internal Minecraft\n• Tidak mengukur FPS Minecraft (tidak ada sumber ukur resmi)\n• Tidak menghentikan aplikasi lain atau mengubah frekuensi CPU/GPU\n• Tidak menjanjikan FPS tertentu")
    }
}

// ---------- label helpers ----------
internal fun tierLabel(t: DeviceTier) = when (t) {
    DeviceTier.ENTRY -> "Entry (sangat terbatas)"
    DeviceTier.LOW -> "Low"
    DeviceTier.MID -> "Mid"
    DeviceTier.HIGH -> "High"
}

internal fun graphicsLabel(g: GraphicsSupport) = when (g) {
    GraphicsSupport.VULKAN -> "Vulkan tersedia"
    GraphicsSupport.GLES3_ONLY -> "OpenGL ES 3.x (tanpa Vulkan)"
    GraphicsSupport.GLES2_OR_LOWER -> "OpenGL ES 2.x atau lebih rendah"
    GraphicsSupport.UNKNOWN -> "Tidak diketahui"
}

internal fun availabilityLabel(a: VersionAvailability) = when (a) {
    VersionAvailability.NOT_INSTALLED -> "Minecraft belum terpasang"
    VersionAvailability.AVAILABLE -> "Tersedia"
    VersionAvailability.NOT_AVAILABLE -> "Tidak tersedia"
    VersionAvailability.UNKNOWN -> "Belum terverifikasi"
}

internal fun outlookLabel(o: PerformanceOutlook) = when (o) {
    PerformanceOutlook.LIKELY_SMOOTH -> "Kemungkinan lancar"
    PerformanceOutlook.UNCERTAIN -> "Belum pasti"
    PerformanceOutlook.UNLIKELY -> "Kemungkinan besar berat"
    PerformanceOutlook.NOT_ASSESSED -> "Tidak dinilai"
}

internal fun installerText(h: InstallerHint) = when (h) {
    InstallerHint.GOOGLE_PLAY -> "Google Play"
    InstallerHint.OTHER_INSTALLER -> "Selain Google Play"
    InstallerHint.UNKNOWN -> "Tidak diketahui"
}

internal fun thermalLabel(status: Int) = when (status) {
    0 -> "Normal"
    1 -> "Ringan"
    2 -> "Sedang"
    3 -> "Berat"
    4 -> "Kritis"
    5 -> "Darurat"
    6 -> "Mati"
    else -> "Kode $status"
}

internal fun warningText(w: CompatWarning) = when (w) {
    CompatWarning.NOT_INSTALLED -> "Minecraft Bedrock resmi tidak ditemukan di perangkat ini."
    CompatWarning.VERSION_UNREADABLE -> "Versi Minecraft tidak bisa dibaca."
    CompatWarning.VERSION_NOT_IN_DATABASE -> "Versi ini belum ada di database, jadi dukungan Vibrant Visuals belum terverifikasi."
    CompatWarning.DATABASE_EMPTY -> "Database kompatibilitas masih kosong; dukungan per versi belum terverifikasi."
    CompatWarning.NON_STORE_INSTALL -> "Minecraft dipasang bukan lewat Google Play. Nexora tidak bisa memverifikasi keasliannya."
    CompatWarning.ENTRY_TIER_DEVICE -> "Perangkat berkelas entry; Vibrant Visuals kemungkinan besar tidak lancar."
    CompatWarning.NO_MODERN_GRAPHICS_API -> "Perangkat hanya melaporkan OpenGL ES 2.x atau lebih rendah, tanpa Vulkan."
    CompatWarning.LIMITED_DEVICE_DATA -> "Sebagian data perangkat tidak terukur, jadi penilaian kurang pasti."
}

private fun launchMessage(r: LaunchResult) = when (r) {
    LaunchResult.Success -> "Membuka Minecraft..."
    LaunchResult.NotInstalled -> "Minecraft tidak terpasang."
    LaunchResult.NoLaunchIntent -> "Minecraft tidak punya activity peluncur yang bisa dibuka."
    is LaunchResult.Failed -> "Gagal membuka Minecraft: ${r.reason}"
}

internal fun evidenceLabel(e: VibrantEvidence) = when (e) {
    VibrantEvidence.SUPPORTED_VERIFIED -> "Didukung (database bersumber)"
    VibrantEvidence.SUPPORTED_USER_CONFIRMED -> "Didukung (konfirmasi manualmu)"
    VibrantEvidence.NOT_SUPPORTED -> "Tidak tersedia di versi ini"
    VibrantEvidence.UNVERIFIED -> "Belum terverifikasi"
    VibrantEvidence.INSUFFICIENT_DATA -> "Data perangkat belum cukup"
    VibrantEvidence.NOT_INSTALLED -> "Minecraft belum terpasang"
}

internal fun signalLabel(s: Signal) = when (s) {
    Signal.RAM -> "total RAM"
    Signal.CPU -> "jumlah core CPU"
    Signal.GRAPHICS_API -> "versi OpenGL ES/Vulkan"
    Signal.GPU_RENDERER -> "renderer GPU"
}

internal fun evidenceExplanation(e: VibrantEvidence, missing: Set<Signal>) = when (e) {
    VibrantEvidence.SUPPORTED_VERIFIED ->
        "Database kompatibilitas bersumber menyatakan Vibrant Visuals tersedia di versi ini, dan data perangkat cukup. Kelayakan performa dinilai terpisah."
    VibrantEvidence.SUPPORTED_USER_CONFIRMED ->
        "Kamu menandai sendiri bahwa Vibrant Visuals berfungsi di versi ini. Nexora tidak bisa memverifikasinya."
    VibrantEvidence.NOT_SUPPORTED ->
        "Database bersumber menyatakan Vibrant Visuals tidak tersedia di versi ini. Nexora tidak akan menyarankan mengaktifkannya."
    VibrantEvidence.UNVERIFIED ->
        "Tidak ada bukti ya atau tidak untuk versi ini. Nexora tidak menganggapnya didukung dan tidak menyarankan mengaktifkannya. " +
            "Jika opsinya muncul di Minecraft-mu, kamu bisa mengujinya sendiri lalu menandainya di bawah."
    VibrantEvidence.INSUFFICIENT_DATA ->
        "Informasi perangkat yang belum terbaca: " + (if (missing.isEmpty()) "(tidak dirinci)" else missing.joinToString { signalLabel(it) }) +
            ". Tanpa itu Nexora tidak bisa menilai."
    VibrantEvidence.NOT_INSTALLED ->
        "Pasang Minecraft Bedrock resmi agar Nexora bisa memeriksa versinya."
}
