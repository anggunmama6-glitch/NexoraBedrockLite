package com.nexora.bedrocklite.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.bedrocklite.UiState
import com.nexora.bedrocklite.advisor.MemoryPressure
import com.nexora.bedrocklite.advisor.MemoryTip
import com.nexora.bedrocklite.advisor.RecommendationCode
import com.nexora.bedrocklite.advisor.ThermalAdvisor
import com.nexora.bedrocklite.advisor.ThermalLevel
import com.nexora.bedrocklite.advisor.Urgency
import com.nexora.bedrocklite.adaptiveSummary
import com.nexora.bedrocklite.advisor.SummaryBasis
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.memoryAssessment
import com.nexora.bedrocklite.profiles.BuiltInProfiles
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.recommendations
import com.nexora.bedrocklite.ui.theme.BadRed
import com.nexora.bedrocklite.ui.theme.NeonCyan
import com.nexora.bedrocklite.ui.theme.TextDim
import com.nexora.bedrocklite.ui.theme.WarnAmber
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PerformanceScreen(state: UiState, onSampleMemory: () -> Unit, onSelectProfile: (String) -> Unit, benchmark: BenchmarkActions) {
    // Pengambilan sampel hanya berjalan selama halaman ini terlihat.
    LaunchedEffect(Unit) {
        while (true) {
            onSampleMemory()
            delay(3_000)
        }
    }

    Text("Performa", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)

    state.adaptiveSummary()?.let { sum ->
        NeonCard("Saran Nexora saat ini") {
            InfoRow("Profil disarankan", if (sum.recommendedKind == ProfileKind.CUSTOM) "Profil kustom aktif" else BuiltInProfiles.NAMES.getValue(sum.recommendedKind))
            InfoRow("Render distance", "${sum.settings.renderDistanceChunks} chunk")
            InfoRow("Resolusi tekstur maks.", "${sum.settings.maxTextureResolution}px")
            InfoRow("Vibrant Visuals", if (sum.settings.vibrant == com.nexora.bedrocklite.profiles.VibrantPreference.OFF) "Tidak disarankan" else "Boleh dicoba")
            Text(summaryBasisText(sum.basis, sum.vibrantEvidence), color = TextDim, fontSize = 12.sp)
            if (sum.changesActiveChoice && sum.recommendedKind != ProfileKind.CUSTOM) {
                Button(onClick = { onSelectProfile(BuiltInProfiles.idFor(sum.recommendedKind)) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("Pilih profil ${BuiltInProfiles.NAMES.getValue(sum.recommendedKind)}")
                }
            }
            Text("Semua nilai adalah saran; kamu menerapkannya sendiri di Minecraft.", color = TextDim, fontSize = 11.sp)
        }
    }

    val last = state.memoryHistory.lastOrNull()
    val assessment = state.memoryAssessment()
    NeonCard("Memori") {
        if (last == null) {
            InfoRow("Status", "Tidak tersedia", "Android belum melaporkan data memori")
        } else {
            InfoRow("RAM total", "${last.totalMb} MB")
            InfoRow("RAM tersedia", "${last.availableMb} MB" + (assessment.availablePercent?.let { " ($it%)" } ?: ""))
            InfoRow("Tekanan memori", pressureLabel(assessment.pressure))
            InfoRow("Heap Nexora", "${last.nexoraHeapMb} MB")
            val percents = state.memoryHistory.map { m -> (m.availableMb * 100f) / m.totalMb }
            if (percents.size >= 2) {
                Text("RAM tersedia (${percents.size} sampel terakhir)", color = TextDim, fontSize = 11.sp)
                Sparkline(percents)
            }
            assessment.tips.forEach { Text("• " + tipText(it), color = WarnAmber, fontSize = 12.sp) }
        }
        Text("Nexora hanya membaca memori sistem. Nexora tidak menghentikan aplikasi lain dan tidak mengatur heap Minecraft.",
            color = TextDim, fontSize = 11.sp)
    }

    NeonCard("Termal") {
        val status = state.thermalStatus
        if (status == null) {
            InfoRow("Status", "Tidak tersedia", "Perlu Android 10 ke atas atau belum ada data")
        } else {
            InfoRow("Status", thermalStatusLabel(status))
            InfoRow("Tingkat", thermalLevelLabel(ThermalAdvisor.level(status)))
        }
        InfoRow("Suhu (derajat)", "Tidak tersedia", "Nexora hanya memakai status termal resmi Android, bukan sensor suhu")
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        if (state.thermalEvents.isNotEmpty()) {
            Text("Riwayat perubahan", color = TextDim, fontSize = 11.sp)
            state.thermalEvents.takeLast(8).reversed().forEach {
                Text("${fmt.format(Date(it.timeMillis))}  ${thermalStatusLabel(it.status)}", fontSize = 12.sp)
            }
        }
    }

    NeonCard("Rekomendasi") {
        state.recommendations().forEach { r ->
            val color = when (r.urgency) {
                Urgency.WARNING -> BadRed
                Urgency.ADVICE -> WarnAmber
                Urgency.INFO -> Color.Unspecified
            }
            Text(recommendationText(r.code), color = color, fontSize = 13.sp)
            r.suggestedProfile?.let { kind ->
                Button(
                    onClick = { onSelectProfile(BuiltInProfiles.idFor(kind)) },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) { Text("Pilih profil ${BuiltInProfiles.NAMES.getValue(kind)}") }
            }
        }
        Text("Rekomendasi bersifat saran. Nilai profil tetap kamu atur manual di Minecraft.", color = TextDim, fontSize = 11.sp)
    }

    BenchmarkSection(state, benchmark)
}

@Composable
private fun Sparkline(values: List<Float>) {
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        if (values.size < 2) return@Canvas
        val stepX = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height * (1f - v.coerceIn(0f, 100f) / 100f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, NeonCyan, style = Stroke(width = 3f))
    }
}

private fun pressureLabel(p: MemoryPressure) = when (p) {
    MemoryPressure.LOW -> "Rendah"
    MemoryPressure.MODERATE -> "Sedang"
    MemoryPressure.HIGH -> "Tinggi"
    MemoryPressure.CRITICAL -> "Kritis"
    MemoryPressure.UNKNOWN -> "Tidak diketahui"
}

private fun tipText(t: MemoryTip) = when (t) {
    MemoryTip.CLOSE_BACKGROUND_APPS_MANUALLY -> "Tutup aplikasi lain secara manual sebelum bermain."
    MemoryTip.LOWER_RENDER_DISTANCE -> "Turunkan render distance di Minecraft."
    MemoryTip.USE_SMALLER_TEXTURE_PACK -> "Pakai resource pack beresolusi lebih kecil."
    MemoryTip.SMALL_RAM_DEVICE -> "RAM perangkat ini kecil; profil Performance paling aman."
}

private fun thermalStatusLabel(status: Int) = when (status) {
    0 -> "Normal"
    1 -> "Ringan"
    2 -> "Sedang"
    3 -> "Berat"
    4 -> "Kritis"
    5 -> "Darurat"
    6 -> "Mati"
    else -> "Kode $status"
}

private fun thermalLevelLabel(l: ThermalLevel) = when (l) {
    ThermalLevel.NORMAL -> "Normal"
    ThermalLevel.WARM -> "Hangat"
    ThermalLevel.HOT -> "Panas"
    ThermalLevel.CRITICAL -> "Kritis"
    ThermalLevel.UNKNOWN -> "Tidak diketahui"
}

private fun recommendationText(c: RecommendationCode) = when (c) {
    RecommendationCode.THERMAL_CRITICAL -> "Perangkat sangat panas. Berhenti bermain sampai dingin; sistem bisa menurunkan performa atau menutup aplikasi."
    RecommendationCode.THERMAL_HOT -> "Perangkat panas. Turunkan beban grafis agar suhu turun dan frame lebih stabil."
    RecommendationCode.THERMAL_WARM_VISUAL_PRIORITY -> "Perangkat mulai hangat dengan Visual Priority. Balanced menjaga kualitas dengan beban lebih ringan."
    RecommendationCode.MEMORY_PRESSURE -> "RAM tersisa sedikit. Tutup aplikasi lain secara manual sebelum bermain."
    RecommendationCode.MEMORY_SMALLER_TEXTURES -> "RAM terbatas. Resource pack beresolusi lebih kecil menghemat memori."
    RecommendationCode.VIBRANT_TOO_HEAVY -> "Profil aktif menyarankan Vibrant Visuals, tetapi perangkat ini kemungkinan besar terlalu lemah untuknya."
    RecommendationCode.CAN_RAISE_QUALITY -> "Perangkat tampak mampu lebih. Balanced bisa memberi visual lebih baik tanpa mengorbankan stabilitas."
    RecommendationCode.VIBRANT_NOT_SUPPORTED -> "Profil aktif menyarankan Vibrant Visuals, padahal database bersumber menyatakan tidak tersedia di versi Minecraft terpasang."
    RecommendationCode.VIBRANT_UNVERIFIED -> "Profil aktif menyarankan Vibrant Visuals, tetapi dukungannya belum terverifikasi untuk versimu. Nexora tidak bisa memastikan opsinya ada atau lancar."
    RecommendationCode.VIBRANT_INSUFFICIENT_DATA -> "Profil aktif menyarankan Vibrant Visuals, tetapi data perangkat belum cukup untuk menilainya (lihat halaman Perangkat)."
    RecommendationCode.VIBRANT_CAN_BE_TESTED -> "Dukungan Vibrant Visuals belum terverifikasi. Nexora tidak menyarankan mengaktifkannya, tetapi jika opsinya muncul di Minecraft-mu kamu boleh mengujinya sendiri lalu menandainya di halaman Kompatibilitas."
    RecommendationCode.BENCHMARK_POOR_OBSERVED -> "Catatan uji manualmu menunjukkan performa rendah atau patah-patah berat pada profil ini. Turunkan satu tingkat bila terasa mengganggu."
    RecommendationCode.BENCHMARK_GOOD_OBSERVED -> "Catatan uji manualmu konsisten lancar dan perangkat tenang. Kamu bisa mencoba Visual Priority."
    RecommendationCode.ALL_GOOD -> "Tidak ada masalah terdeteksi. Profil aktif sesuai kondisi saat ini."
}

private fun summaryBasisText(b: SummaryBasis, e: VibrantEvidence): String {
    val reason = when (b) {
        SummaryBasis.THERMAL -> "Alasan: status termal Android menunjukkan perangkat panas."
        SummaryBasis.MEMORY -> "Alasan: RAM tersisa sangat sedikit (diukur Nexora)."
        SummaryBasis.OBSERVED_PERFORMANCE -> "Alasan: catatan uji manual yang kamu masukkan."
        SummaryBasis.KEEP_CURRENT -> "Tidak ada alasan terukur untuk mengubah profil aktif."
        SummaryBasis.DEVICE_DEFAULT -> "Alasan: perangkat tenang dan kelasnya mampu."
    }
    val vibrant = when (e) {
        VibrantEvidence.SUPPORTED_VERIFIED, VibrantEvidence.SUPPORTED_USER_CONFIRMED -> ""
        else -> " Vibrant Visuals tidak disarankan karena dukungannya belum terbukti untuk perangkat dan versimu."
    }
    return reason + vibrant
}
