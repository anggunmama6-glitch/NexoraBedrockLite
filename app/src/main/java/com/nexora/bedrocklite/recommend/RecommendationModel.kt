package com.nexora.bedrocklite.recommend

import com.nexora.bedrocklite.advisor.MemoryAssessment
import com.nexora.bedrocklite.advisor.ThermalGuidance
import com.nexora.bedrocklite.advisor.Urgency
import com.nexora.bedrocklite.compat.CompatibilityVerdict
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.profiles.ProfileKind
import com.nexora.bedrocklite.suitability.EvidenceConfidence
import com.nexora.bedrocklite.suitability.SuitabilityReport

/** Sepuluh kelompok rekomendasi; tiap kelompok dievaluasi modul terpisah. */
enum class RecommendationCategory {
    GRAPHICS_QUALITY, RENDER_DISTANCE, SIMULATION_DISTANCE, RESOURCE_PACKS, AVAILABLE_MEMORY,
    THERMAL, BACKGROUND_APPS, POWER_SAVING, STABILITY, VIBRANT_SUITABILITY,
}

/**
 * Siapa yang melakukan tindakan. Nexora TIDAK punya API resmi untuk mengubah pengaturan Minecraft, jadi tidak ada
 * rekomendasi MANUAL yang menargetkan Minecraft yang bisa berubah menjadi otomatis. [AUTOMATIC_IN_NEXORA] hanya sah
 * untuk tindakan di dalam aplikasi Nexora sendiri (mis. memilih profil).
 */
enum class ExecutionMode { MANUAL, AUTOMATIC_IN_NEXORA }

enum class ActionTarget { MINECRAFT_SETTINGS, ANDROID_SETTINGS, USER_BEHAVIOR, NEXORA_APP }

data class DetailedRecommendation(
    val id: String,
    val category: RecommendationCategory,
    val title: String,
    val explanation: String,
    val reason: String,
    val evidence: List<String>,
    val expectedBenefit: String,
    val potentialDownside: String,
    val confidence: EvidenceConfidence,
    /** Apa yang harus dilakukan pengguna ("Tidak ada" bila murni informasi). */
    val userAction: String,
    val mode: ExecutionMode,
    val target: ActionTarget,
    val urgency: Urgency,
    /** Profil yang bisa dipilih satu ketukan di Nexora; penerapan nilainya di Minecraft tetap manual. */
    val suggestedProfile: ProfileKind? = null,
    /** Nilai numerik yang disarankan (mis. render distance), bila ada. */
    val suggestedValue: Int? = null,
    val manualSteps: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "id kosong" }
        require(evidence.isNotEmpty()) { "rekomendasi '$id' wajib punya bukti" }
        require(reason.isNotBlank() && explanation.isNotBlank() && title.isNotBlank()) { "teks rekomendasi '$id' tidak boleh kosong" }
        require(mode != ExecutionMode.AUTOMATIC_IN_NEXORA || target == ActionTarget.NEXORA_APP) {
            "Tindakan otomatis hanya boleh menargetkan aplikasi Nexora, bukan Minecraft/Android"
        }
        require(target != ActionTarget.MINECRAFT_SETTINGS || mode == ExecutionMode.MANUAL) { "Pengaturan Minecraft hanya bisa manual" }
    }
}

/** Ringkasan analisis paket resource: hasil terpisah dari pengukuran gameplay. */
data class ResourcePackFacts(
    val analyzedPacks: Int,
    val highImpactPacks: Int,
    val moderateImpactPacks: Int,
    val unknownImpactPacks: Int,
    val maxTextureEdge: Int?,
)

/** Perbandingan pengamatan manual pengguna antara dua render distance (angka yang diisi pengguna, bukan ukuran Nexora). */
data class ObservedTradeoff(
    val fromRenderDistance: Int,
    val toRenderDistance: Int,
    val sessionsFrom: Int,
    val sessionsTo: Int,
    val smootherAtLower: Boolean,
    val observedFpsGain: Int?,
)

data class AdvisorInput(
    val suitability: SuitabilityReport,
    val compat: CompatibilityVerdict,
    val activeProfile: GraphicsProfile,
    val tier: DeviceTier,
    val memory: MemoryAssessment,
    val thermal: ThermalGuidance,
    val powerSave: Boolean?,
    val lowRamDevice: Boolean?,
    val resourcePacks: ResourcePackFacts? = null,
    val tradeoff: ObservedTradeoff? = null,
)

interface RecommendationModule {
    val category: RecommendationCategory
    fun evaluate(input: AdvisorInput): List<DetailedRecommendation>
}

data class RecommendationSet(
    val items: List<DetailedRecommendation>,
    /** Kategori yang dievaluasi tetapi tidak menghasilkan saran (bukan berarti "pasti baik", hanya tidak ada temuan). */
    val categoriesWithoutFindings: List<RecommendationCategory>,
)

/** Menjalankan modul-modul independen lalu mengurutkan hasil: urgensi tertinggi dulu, lalu urutan kategori. */
class RecommendationEngine(private val modules: List<RecommendationModule> = DefaultModules.all()) {
    fun recommend(input: AdvisorInput): RecommendationSet {
        val perModule = modules.map { m ->
            m.category to m.evaluate(input).also { list ->
                require(list.all { it.category == m.category }) { "Modul ${m.category} menghasilkan kategori lain" }
            }
        }
        val items = perModule.flatMap { it.second }.distinctBy { it.id }
            .sortedWith(compareByDescending<DetailedRecommendation> { it.urgency }.thenBy { it.category.ordinal }.thenBy { it.id })
        val quiet = RecommendationCategory.entries.filter { c -> items.none { it.category == c } }
        return RecommendationSet(items, quiet)
    }
}
