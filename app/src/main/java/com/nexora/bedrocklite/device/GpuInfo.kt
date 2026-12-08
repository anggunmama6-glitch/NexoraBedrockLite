package com.nexora.bedrocklite.device

/** String persis dari driver grafis (hasil query GL), bukan tebakan. */
data class GpuInfo(
    val renderer: String,
    val vendor: String?,
    val glVersion: String?,
    /** Terdeteksi dari string renderer (mis. SwiftShader/llvmpipe), bukan dari spesifikasi hardware. */
    val isSoftwareRenderer: Boolean,
)

object GpuInfoParser {
    private const val MAX_LEN = 120
    private val SOFTWARE_MARKERS = listOf("swiftshader", "llvmpipe", "softpipe", "software rasterizer")

    /** Null/kosong = tidak tersedia. Tidak ada nama GPU yang ditebak atau ditambahkan. */
    fun parse(renderer: String?, vendor: String?, version: String?): Measured<GpuInfo> {
        val r = renderer?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } }
            ?: return Measured.Unavailable("Driver tidak melaporkan renderer GL")
        val lower = r.lowercase()
        return Measured.Value(
            GpuInfo(
                renderer = r,
                vendor = vendor?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } },
                glVersion = version?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } },
                isSoftwareRenderer = SOFTWARE_MARKERS.any { it in lower },
            )
        )
    }
}
