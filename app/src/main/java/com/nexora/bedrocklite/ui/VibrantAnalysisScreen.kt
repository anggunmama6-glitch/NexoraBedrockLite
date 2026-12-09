package com.nexora.bedrocklite.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexora.bedrocklite.ResourcesViewModel
import com.nexora.bedrocklite.UiState
import com.nexora.bedrocklite.activeProfile
import com.nexora.bedrocklite.analysis.AnalysisText
import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.resources.PackImpactAnalyzer
import com.nexora.bedrocklite.suitability.SuitabilityCategory
import com.nexora.bedrocklite.suitability.SuitabilityText
import com.nexora.bedrocklite.suitability.UsageCondition
import com.nexora.bedrocklite.vibrantAnalysis
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import com.nexora.bedrocklite.recommend.ExecutionMode

/**
 * Layar Analisis Vibrant Visuals. Aturan tampilan: tidak ada indikator hijau (hijau akan terbaca "aman" padahal semua
 * hasil di sini adalah perkiraan); data yang tidak diketahui tampil netral/abu-abu, bukan sebagai kabar baik.
 * (Tidak dikompilasi di lingkungan pengembangan ini: IMPLEMENTED / NOT_VERIFIED.)
 */
@Composable
fun VibrantAnalysisScreen(state: UiState, onRefresh: () -> Unit, onConfirmVibrant: (Boolean) -> Unit) {
    val core = state.vibrantCore
    if (core == null) {
        NeonCard("Analisis Vibrant Visuals") { Text("Data perangkat belum tersedia. Coba ukur ulang.", color = TextDim) }
        OutlinedButton(onClick = onRefresh) { Text("Ukur ulang") }
        return
    }
    val resources: ResourcesViewModel = viewModel()
    val res by resources.state.collectAsStateWithLifecycle()
    val packFacts = remember(res.packs) { if (res.packs.isEmpty()) null else PackImpactAnalyzer.facts(res.packs) }
    // Dihitung ulang hanya bila masukan analisis berubah, bukan pada setiap recomposition.
    val analysis = remember(core, state.profiles.selectedId, state.profileContext, packFacts) { state.vibrantAnalysis(packFacts) }
    val suit = core.suitability
    val fresh = suit.freshSession

    Text("Analisis Vibrant Visuals", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text("Semua hasil di halaman ini adalah perkiraan dari bukti yang terbaca, bukan jaminan FPS.", color = TextDim, fontSize = 12.sp)

    NeonCard("1. Status kompatibilitas game") {
        InfoRow("Versi Minecraft", core.verdict.installedVersion ?: "Tidak terbaca")
        InfoRow("Status", AnalysisText.compatState(core.verdict.state))
        Text(AnalysisText.compatMeaning(core.verdict.state), color = TextDim, fontSize = 12.sp)
        InfoRow("Sumber bukti", AnalysisText.origin(core.verdict.origin))
        core.verdict.freshness?.let { InfoRow("Kesegaran bukti", AnalysisText.freshness(it), core.verdict.evidenceAgeDays?.let { d -> "Umur bukti: $d hari" }) }
        core.verdict.entry?.let { e ->
            e.source?.let { InfoRow("Sumber", it) }
            e.verifiedOn?.let { InfoRow("Diverifikasi pada", it) }
            e.evidence?.let { Text("Bukti: $it", color = TextDim, fontSize = 12.sp) }
        }
        core.verdict.notes.forEach { Text("• " + AnalysisText.note(it), color = if (core.verdict.needsRecheck) WarnAmber else TextDim, fontSize = 12.sp) }
        val installedVersion = core.verdict.installedVersion
        if (installedVersion != null && core.verdict.state != VibrantCompatState.NOT_SUPPORTED) {
            val confirmed = state.vibrantConfirmedVersion == installedVersion
            OutlinedButton(onClick = { onConfirmVibrant(!confirmed) }) {
                Text(if (confirmed) "Cabut konfirmasi bahwa Vibrant jalan di versi ini" else "Saya sudah menguji: Vibrant jalan di versi ini")
            }
        }
    }

    NeonCard("2. Kelayakan performa (terpisah dari kompatibilitas)") {
        InfoRow("Hasil (awal sesi)", SuitabilityText.category(fresh.category))
        Text(SuitabilityText.categoryMeaning(fresh.category), color = if (fresh.category == SuitabilityCategory.NOT_RECOMMENDED) BadRed else TextDim, fontSize = 12.sp)
        InfoRow("Keyakinan", SuitabilityText.confidence(fresh.confidence))
        InfoRow("Saran", SuitabilityText.stance(suit.stance))
        InfoRow("Pertahankan Vibrant?", if (suit.preserveVibrant) "Ya, selama kondisi sesuai" else "Tidak disarankan sekarang")
        listOf(UsageCondition.CURRENT, UsageCondition.SUSTAINED).forEach { c ->
            val r = suit.result(c)
            InfoRow(SuitabilityText.condition(c), SuitabilityText.category(r.category))
        }
        if (fresh.risks.isNotEmpty()) {
            Text("Risiko", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            fresh.risks.forEach { Text("• " + SuitabilityText.risk(it), fontSize = 12.sp) }
        }
        if (fresh.adjustments.isNotEmpty()) {
            Text("Penyesuaian yang disarankan (urut dari yang paling ringan)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            fresh.adjustments.forEach { Text("• " + SuitabilityText.adjustment(it), fontSize = 12.sp) }
        }
        if (fresh.missing.isNotEmpty()) {
            Text("Informasi yang belum ada", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            fresh.missing.forEach { Text("• " + SuitabilityText.missing(it), color = WarnAmber, fontSize = 12.sp) }
        }
    }

    NeonCard("3. GPU dan memori") {
        val d = state.device
        if (d != null) {
            MeasuredRow("GPU (string driver)", d.gpu) { it.renderer }
            MeasuredRow("OpenGL ES", d.glEsVersion)
            MeasuredRow("Level Vulkan", d.vulkanLevel)
            MeasuredRow("RAM total (MB)", d.totalRamMb)
            MeasuredRow("RAM tersedia saat ini (MB)", d.availableRamMb)
            Text("Nama GPU tidak dipakai untuk menyimpulkan performa. OpenGL ES tidak berarti Vulkan tersedia.", color = TextDim, fontSize = 11.sp)
        }
    }

    NeonCard("4. Termal") {
        val t = core.thermal
        InfoRow("Status", AnalysisText.thermalCondition(t.condition), t.rawStatus?.let { "Nilai mentah Android: $it" })
        InfoRow("Tindakan", AnalysisText.thermalAction(t.action))
        if (t.sustainedElevated) Text("Status naik sudah bertahan cukup lama (perkiraan dari riwayat perubahan).", color = WarnAmber, fontSize = 12.sp)
        Text(AnalysisText.THERMAL_DISCLAIMER, color = TextDim, fontSize = 11.sp)
    }

    NeonCard("5. Profil yang direkomendasikan") {
        val p = state.activeProfile()
        InfoRow("Profil aktif di Nexora", p?.name ?: "-")
        p?.let { Text("Render distance ${it.settings.renderDistanceChunks} chunk, tekstur maks ${it.settings.maxTextureResolution}px.", color = TextDim, fontSize = 12.sp) }
        Text("Profil hanya disimpan di Nexora; pengaturan Minecraft tetap kamu ubah sendiri.", color = TextDim, fontSize = 11.sp)
    }

    NeonCard("6. Rekomendasi") {
        val items = analysis?.recommendations?.items.orEmpty()
        if (items.isEmpty()) Text("Tidak ada saran khusus saat ini. Ini bukan jaminan performa baik.", color = TextDim, fontSize = 12.sp)
        items.forEach { r ->
            Column {
                Text(r.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(r.explanation, fontSize = 12.sp)
                Text("Alasan: ${r.reason}", color = TextDim, fontSize = 12.sp)
                Text("Manfaat yang diharapkan: ${r.expectedBenefit}", color = TextDim, fontSize = 12.sp)
                Text("Kemungkinan kerugian: ${r.potentialDownside}", color = TextDim, fontSize = 12.sp)
                Text("Keyakinan: ${SuitabilityText.confidence(r.confidence)} • " + if (r.mode == ExecutionMode.MANUAL) "Dilakukan manual olehmu" else "Otomatis di dalam Nexora", color = TextDim, fontSize = 11.sp)
                Text("Yang perlu kamu lakukan: ${r.userAction}", color = NeonCyan, fontSize = 12.sp)
            }
        }
    }

    NeonCard("7. Bukti dan keyakinan") {
        core.evidence.forEach { e ->
            InfoRow(e.label, e.value ?: "Tidak tersedia", "${AnalysisText.reliability(e.reliability)}${e.caveat?.let { " — $it" } ?: ""}")
        }
        val o = core.observations
        Text("Catatan benchmark manualmu untuk versi ini (Vibrant aktif): ${o.sessions} sesi, ${o.goodSessions} mulus, ${o.poorSessions} bermasalah.", color = TextDim, fontSize = 12.sp)
    }

    NeonCard("8. Cara mengubah pengaturan (manual)") {
        AnalysisText.MANUAL_STEPS.forEach { Text("• $it", fontSize = 12.sp) }
    }
    OutlinedButton(onClick = onRefresh) { Text("Ukur ulang") }
}
