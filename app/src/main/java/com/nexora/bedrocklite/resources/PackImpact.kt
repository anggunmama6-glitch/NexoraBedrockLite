package com.nexora.bedrocklite.resources

import com.nexora.bedrocklite.recommend.ResourcePackFacts

enum class PackImpact { LOW, MODERATE, HIGH, UNKNOWN }

/** Empat lapis informasi dipisah sengaja: ukuran berkas, tekstur, perkiraan Nexora, dan dampak ukur saat bermain. */
data class PackImpactAssessment(
    val fileSizeBytes: Long?,
    val textureEdge: Int?,
    val estimatedImpact: PackImpact,
    /** Nexora tidak bisa mengukur performa Minecraft; selalu null. Hanya benchmark manual pengguna yang bisa menjawabnya. */
    val measuredGameplayImpact: PackImpact? = null,
    val reason: String,
)

/**
 * Perkiraan dampak = HEURISTIK Nexora, bukan pengukuran. Ambang (didokumentasikan di docs/ARCHITECTURE.md):
 *  - sisi tekstur > 256 px -> HIGH; 129..256 -> MODERATE; <= 128 -> LOW
 *  - ukuran berkas >= 150 MB menaikkan LOW menjadi MODERATE (ukuran tidak selalu berarti tekstur: bisa audio/model)
 *  - tanpa data tekstur, ukuran saja paling tinggi MODERATE (tidak pernah HIGH); tanpa keduanya UNKNOWN
 */
object PackImpactAnalyzer {
    const val BIG_FILE_BYTES = 150L * 1024 * 1024
    const val HIGH_EDGE_ABOVE = 256
    const val LOW_EDGE_AT_MOST = 128

    fun assess(pack: DiscoveredPack): PackImpactAssessment {
        val edge = pack.resolutionOrNull
        val size = pack.sizeBytes?.takeIf { it >= 0 }
        val big = size != null && size >= BIG_FILE_BYTES
        val (impact, reason) = when {
            edge == null && size == null -> PackImpact.UNKNOWN to "Ukuran berkas dan resolusi tekstur tidak terbaca"
            edge == null -> if (big) PackImpact.MODERATE to "Berkas besar, resolusi tekstur tidak terbaca" else PackImpact.UNKNOWN to "Resolusi tekstur tidak terbaca"
            edge > HIGH_EDGE_ABOVE -> PackImpact.HIGH to "Tekstur sekitar ${edge}px per sisi"
            edge > LOW_EDGE_AT_MOST -> PackImpact.MODERATE to "Tekstur sekitar ${edge}px per sisi"
            big -> PackImpact.MODERATE to "Tekstur ringan (${edge}px) tetapi berkas sangat besar"
            else -> PackImpact.LOW to "Tekstur sekitar ${edge}px per sisi"
        }
        return PackImpactAssessment(size, edge, impact, null, reason)
    }

    fun facts(packs: List<DiscoveredPack>): ResourcePackFacts {
        val a = packs.filter { (it.manifest as? com.nexora.bedrocklite.device.Measured.Value)?.value?.kind != PackKind.BEHAVIOR }.map(::assess)
        return ResourcePackFacts(
            analyzedPacks = a.size,
            highImpactPacks = a.count { it.estimatedImpact == PackImpact.HIGH },
            moderateImpactPacks = a.count { it.estimatedImpact == PackImpact.MODERATE },
            unknownImpactPacks = a.count { it.estimatedImpact == PackImpact.UNKNOWN },
            maxTextureEdge = a.mapNotNull { it.textureEdge }.maxOrNull(),
        )
    }
}
