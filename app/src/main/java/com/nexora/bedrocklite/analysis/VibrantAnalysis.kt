package com.nexora.bedrocklite.analysis

import com.nexora.bedrocklite.advisor.MemoryAdvisor
import com.nexora.bedrocklite.advisor.MemoryAssessment
import com.nexora.bedrocklite.advisor.ThermalEvent
import com.nexora.bedrocklite.advisor.ThermalGuidance
import com.nexora.bedrocklite.advisor.ThermalGuidanceEngine
import com.nexora.bedrocklite.benchmark.BenchmarkEntry
import com.nexora.bedrocklite.benchmark.SessionAnalysis
import com.nexora.bedrocklite.compat.CompatDatabase
import com.nexora.bedrocklite.compat.CompatibilityIntelligence
import com.nexora.bedrocklite.compat.CompatibilityVerdict
import com.nexora.bedrocklite.compat.MinecraftInstall
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.device.DeviceCapabilityReport
import com.nexora.bedrocklite.device.DeviceEvidenceBuilder
import com.nexora.bedrocklite.device.EvidenceItem
import com.nexora.bedrocklite.device.valueOrNull
import com.nexora.bedrocklite.profiles.GraphicsProfile
import com.nexora.bedrocklite.recommend.AdvisorInput
import com.nexora.bedrocklite.recommend.ObservedTradeoff
import com.nexora.bedrocklite.recommend.RecommendationEngine
import com.nexora.bedrocklite.recommend.RecommendationSet
import com.nexora.bedrocklite.recommend.ResourcePackFacts
import com.nexora.bedrocklite.suitability.SuitabilityInput
import com.nexora.bedrocklite.suitability.SuitabilityReport
import com.nexora.bedrocklite.suitability.VibrantObservations
import com.nexora.bedrocklite.suitability.VibrantSuitabilityAnalyzer
import com.nexora.bedrocklite.compat.VibrantCompatState
import java.time.LocalDate

/** Membangun [SuitabilityInput] dari laporan perangkat. Nilai yang tidak terbaca tetap null (tidak ditebak). */
object SuitabilityInputFactory {
    fun glEsMajor(version: String?): Int? = version?.let { Regex("(\\d+)\\.(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }

    fun from(
        d: DeviceCapabilityReport,
        compat: VibrantCompatState,
        thermalStatus: Int?,
        observations: VibrantObservations,
    ): SuitabilityInput {
        val gpu = d.gpu.valueOrNull()
        return SuitabilityInput(
            totalRamMb = d.totalRamMb.valueOrNull(), availableRamMb = d.availableRamMb.valueOrNull(),
            systemLowMemory = d.systemLowMemory.valueOrNull(), lowRamDeviceFlag = d.lowRamDevice.valueOrNull(),
            cpuCores = d.cpuCores.valueOrNull(), gpuRendererKnown = gpu != null, softwareRenderer = gpu?.isSoftwareRenderer == true,
            vulkanLevel = d.vulkanLevel.valueOrNull(), glEsMajor = glEsMajor(d.glEsVersion.valueOrNull()),
            androidSdk = d.androidSdk, thermalStatus = thermalStatus ?: d.thermalStatus.valueOrNull(),
            powerSaveMode = d.powerSaveMode.valueOrNull(), compat = compat, observations = observations,
        )
    }
}

/** Hasil tahap pertama: tidak butuh profil aktif, sehingga bisa dipakai untuk membangun DeviceContext profil. */
data class VibrantCore(
    val verdict: CompatibilityVerdict,
    val legacyEvidence: VibrantEvidence,
    val suitability: SuitabilityReport,
    val thermal: ThermalGuidance,
    val evidence: List<EvidenceItem>,
    val observations: VibrantObservations,
    val tradeoff: ObservedTradeoff?,
)

data class VibrantAnalysis(val core: VibrantCore, val recommendations: RecommendationSet, val memory: MemoryAssessment)

object VibrantAnalysisAssembler {
    fun core(
        device: DeviceCapabilityReport, install: MinecraftInstall?, database: CompatDatabase, today: LocalDate,
        userConfirmedVersion: String?, thermalStatus: Int?, thermalEvents: List<ThermalEvent>, benchmarks: List<BenchmarkEntry>, nowMillis: Long,
    ): VibrantCore {
        val verdict = CompatibilityIntelligence(database, { today }).assess(install, userConfirmedVersion)
        val obs = SessionAnalysis.vibrantObservations(benchmarks, install?.versionName)
        val status = thermalStatus ?: device.thermalStatus.valueOrNull()
        val suit = VibrantSuitabilityAnalyzer.analyze(SuitabilityInputFactory.from(device, verdict.state, status, obs))
        val limited = device.classification.confidence == com.nexora.bedrocklite.device.Confidence.LIMITED
        return VibrantCore(
            verdict = verdict,
            legacyEvidence = CompatibilityIntelligence.toLegacyEvidence(verdict, limited),
            suitability = suit,
            thermal = ThermalGuidanceEngine.assess(status, device.androidSdk, thermalEvents, nowMillis),
            evidence = DeviceEvidenceBuilder.build(device),
            observations = obs,
            tradeoff = SessionAnalysis.observedTradeoff(benchmarks.filter { install?.versionName == null || it.minecraftVersion == install.versionName }),
        )
    }

    fun recommend(core: VibrantCore, device: DeviceCapabilityReport, profile: GraphicsProfile, packs: ResourcePackFacts?): VibrantAnalysis {
        val memory = MemoryAdvisor.assess(
            device.totalRamMb.valueOrNull(), device.availableRamMb.valueOrNull(), device.systemLowMemory.valueOrNull(), device.classification.tier,
        )
        val set = RecommendationEngine().recommend(
            AdvisorInput(
                suitability = core.suitability, compat = core.verdict, activeProfile = profile, tier = device.classification.tier,
                memory = memory, thermal = core.thermal, powerSave = device.powerSaveMode.valueOrNull(),
                lowRamDevice = device.lowRamDevice.valueOrNull(), resourcePacks = packs, tradeoff = core.tradeoff,
            ),
        )
        return VibrantAnalysis(core, set, memory)
    }
}
