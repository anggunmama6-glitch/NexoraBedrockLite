package com.nexora.bedrocklite.device

enum class DeviceTier { ENTRY, LOW, MID, HIGH }
enum class Signal { RAM, CPU, GRAPHICS_API, GPU_RENDERER }
enum class Confidence { FULL, LIMITED }
enum class GraphicsSupport { VULKAN, GLES3_ONLY, GLES2_OR_LOWER, UNKNOWN }

/** Null berarti sinyal tidak terukur. [vulkanLevel] -1 = fitur Vulkan tidak dilaporkan perangkat. */
data class ClassifierInput(
    val totalRamMb: Long?,
    val cpuCores: Int?,
    val vulkanLevel: Int?,
    val glEsMajor: Int?,
    /** null = tidak dipertimbangkan; false = renderer GPU tidak terbaca (mengurangi keyakinan). */
    val gpuRendererKnown: Boolean? = null,
    /** Renderer perangkat lunak (SwiftShader/llvmpipe) terdeteksi dari string driver. */
    val gpuIsSoftware: Boolean = false,
)

data class DeviceClassification(
    val tier: DeviceTier,
    val score: Int,
    val ramClassGb: Int?,
    val confidence: Confidence,
    val missingSignals: Set<Signal>,
    val tierCappedByRam: Boolean,
    val softwareRenderer: Boolean = false,
)

/**
 * Klasifikasi berbasis beberapa sinyal terukur (RAM, CPU, API grafis), bukan RAM saja.
 * Ini heuristik internal Nexora, bukan standar resmi.
 */
object DeviceClassifier {
    const val NO_VULKAN = -1

    /** RAM yang dilaporkan Android lebih kecil dari angka marketing, jadi dipetakan ke kelas terdekat. */
    fun ramClassGb(totalMb: Long): Int = when {
        totalMb < 1400 -> 1
        totalMb <= 2400 -> 2
        totalMb <= 3400 -> 3
        totalMb <= 4700 -> 4
        totalMb <= 7000 -> 6
        else -> 8
    }

    fun classify(input: ClassifierInput): DeviceClassification {
        val missing = mutableSetOf<Signal>()

        val ramClass = input.totalRamMb?.takeIf { it > 0 }?.let(::ramClassGb)
        if (ramClass == null) missing += Signal.RAM
        val ramPts = when (ramClass) {
            null, 1 -> 0
            2 -> 1
            3 -> 2
            4 -> 3
            6 -> 4
            else -> 5
        }

        val cores = input.cpuCores
        if (cores == null) missing += Signal.CPU
        val cpuPts = when {
            cores == null -> 0
            cores >= 8 -> 2
            cores >= 6 -> 1
            else -> 0
        }

        val vulkan = input.vulkanLevel
        val gl = input.glEsMajor
        if (vulkan == null && gl == null) missing += Signal.GRAPHICS_API
        val vulkanPts = when {
            vulkan == null -> 0
            vulkan >= 1 -> 2
            vulkan == 0 -> 1
            else -> 0
        }
        val glPts = if (gl != null && gl >= 3) 1 else 0
        val gfxPts = maxOf(vulkanPts, glPts)

        if (input.gpuRendererKnown == false) missing += Signal.GPU_RENDERER

        val score = ramPts + cpuPts + gfxPts
        val rawTier = when {
            score <= 2 -> DeviceTier.ENTRY
            score <= 4 -> DeviceTier.LOW
            score <= 6 -> DeviceTier.MID
            else -> DeviceTier.HIGH
        }
        val ramCap = when {
            ramClass == null -> null
            ramClass <= 2 -> DeviceTier.LOW
            ramClass <= 4 -> DeviceTier.MID
            else -> null
        }
        val capped = if (ramCap != null && rawTier > ramCap) ramCap else rawTier
        // Renderer perangkat lunak berarti tidak ada akselerasi GPU yang nyata: kelas dipaksa ENTRY.
        val tier = if (input.gpuIsSoftware) DeviceTier.ENTRY else capped

        return DeviceClassification(
            tier = tier,
            score = score,
            ramClassGb = ramClass,
            confidence = if (missing.isEmpty()) Confidence.FULL else Confidence.LIMITED,
            missingSignals = missing,
            tierCappedByRam = capped != rawTier,
            softwareRenderer = input.gpuIsSoftware,
        )
    }
}
