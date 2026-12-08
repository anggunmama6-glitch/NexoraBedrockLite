package com.nexora.bedrocklite.device

/** Dari mana sebuah nilai berasal. */
enum class EvidenceSource {
    ACTIVITY_MANAGER, BUILD_INFO, GL_DRIVER_QUERY, SYSTEM_FEATURE_FLAG, POWER_MANAGER, DISPLAY_MANAGER, FILESYSTEM_STAT, JVM_RUNTIME,
}

/** Seberapa jauh nilai itu boleh dipercaya. */
enum class Reliability {
    /** Dibaca langsung dari sistem pada saat pengukuran (bisa berubah setelahnya). */
    DIRECT_READING,
    /** Dilaporkan driver/produsen; tidak bisa diverifikasi independen oleh Nexora. */
    DECLARED_BY_DRIVER_OR_VENDOR,
    /** Hanya petunjuk; jangan dipakai sebagai bukti tunggal. */
    INDICATIVE_ONLY,
    UNAVAILABLE,
}

data class EvidenceItem(
    val key: String,
    val label: String,
    val value: String?,
    val source: EvidenceSource,
    val reliability: Reliability,
    /** Catatan keterbatasan (Indonesia) atau alasan data tidak tersedia. */
    val caveat: String?,
)

/** Menyusun daftar bukti perangkat beserta sumber dan keandalannya, murni dari [DeviceCapabilityReport]. */
object DeviceEvidenceBuilder {
    fun build(r: DeviceCapabilityReport): List<EvidenceItem> {
        val out = mutableListOf<EvidenceItem>()
        fun <T> add(
            key: String, label: String, m: Measured<T>, source: EvidenceSource, reliability: Reliability,
            caveat: String? = null, fmt: (T) -> String = { it.toString() },
        ) {
            when (m) {
                is Measured.Value -> out += EvidenceItem(key, label, fmt(m.value), source, reliability, caveat)
                is Measured.Unavailable -> out += EvidenceItem(key, label, null, source, Reliability.UNAVAILABLE, m.reason)
            }
        }
        add("ram_total", "RAM total", r.totalRamMb, EvidenceSource.ACTIVITY_MANAGER, Reliability.DIRECT_READING,
            "Angka yang tersedia untuk sistem; biasanya lebih kecil dari angka kemasan.") { "$it MB" }
        add("ram_available", "RAM tersedia", r.availableRamMb, EvidenceSource.ACTIVITY_MANAGER, Reliability.DIRECT_READING,
            "Cuplikan sesaat; berubah cepat dan bukan jaminan memori untuk game.") { "$it MB" }
        add("low_memory", "Sistem low-memory", r.systemLowMemory, EvidenceSource.ACTIVITY_MANAGER, Reliability.DIRECT_READING) { if (it) "Ya" else "Tidak" }
        add("low_ram_device", "Perangkat berlabel RAM rendah", r.lowRamDevice, EvidenceSource.ACTIVITY_MANAGER, Reliability.DECLARED_BY_DRIVER_OR_VENDOR,
            "Label dari konfigurasi produsen.") { if (it) "Ya" else "Tidak" }
        add("cpu_cores", "Core CPU terlihat", r.cpuCores, EvidenceSource.JVM_RUNTIME, Reliability.INDICATIVE_ONLY,
            "Bisa lebih sedikit dari core fisik (core nonaktif/hemat daya) dan tidak menunjukkan kecepatan.")
        add("soc", "SoC", r.socModel, EvidenceSource.BUILD_INFO, Reliability.DECLARED_BY_DRIVER_OR_VENDOR, "Nama dari produsen.")
        add("gpu_renderer", "GPU (renderer)", r.gpu.map { it.renderer }, EvidenceSource.GL_DRIVER_QUERY, Reliability.DECLARED_BY_DRIVER_OR_VENDOR,
            "Dibaca dari driver grafis. Nama GPU hanya bukti pendukung, bukan bukti performa Minecraft.")
        add("gpu_vendor", "GPU (vendor)", r.gpu.map { it.vendor ?: "Tidak dilaporkan" }, EvidenceSource.GL_DRIVER_QUERY, Reliability.DECLARED_BY_DRIVER_OR_VENDOR)
        add("gles", "OpenGL ES", r.glEsVersion, EvidenceSource.ACTIVITY_MANAGER, Reliability.DECLARED_BY_DRIVER_OR_VENDOR,
            "Versi tertinggi yang dideklarasikan perangkat. Tidak menunjukkan dukungan Vulkan.")
        val vk = r.vulkanLevel.valueOrNull()
        out += if (vk != null && vk >= 0) {
            val packed = r.vulkanApiVersionPacked.valueOrNull()?.let(VulkanVersion::decode)
            EvidenceItem("vulkan", "Vulkan", "Hardware level $vk" + (packed?.let { ", API $it" } ?: ""), EvidenceSource.SYSTEM_FEATURE_FLAG,
                Reliability.DECLARED_BY_DRIVER_OR_VENDOR, "Flag fitur sistem dari produsen. Tidak membuktikan Minecraft memakai Vulkan di perangkat ini.")
        } else {
            EvidenceItem("vulkan", "Vulkan", null, EvidenceSource.SYSTEM_FEATURE_FLAG, Reliability.UNAVAILABLE,
                "Perangkat tidak mendeklarasikan Vulkan. Ini bukan bukti bahwa Vulkan tidak ada, hanya tidak dilaporkan.")
        }
        add("power_save", "Mode hemat daya", r.powerSaveMode, EvidenceSource.POWER_MANAGER, Reliability.DIRECT_READING) { if (it) "Aktif" else "Tidak aktif" }
        add("perf_class", "Media performance class", r.mediaPerformanceClass, EvidenceSource.BUILD_INFO, Reliability.DECLARED_BY_DRIVER_OR_VENDOR,
            "Dideklarasikan produsen untuk video/kamera/ML, bukan ukuran performa game.") { "Kelas $it" }
        add("thermal", "Status termal Android", r.thermalStatus, EvidenceSource.POWER_MANAGER, Reliability.DIRECT_READING,
            "Status tingkat-sistem, bukan suhu dalam derajat.")
        add("refresh", "Refresh rate layar", r.refreshRateHz, EvidenceSource.DISPLAY_MANAGER, Reliability.DIRECT_READING) { "%.0f Hz".format(it) }
        add("storage", "Penyimpanan kosong", r.storageFreeMb, EvidenceSource.FILESYSTEM_STAT, Reliability.DIRECT_READING) { "$it MB" }
        return out
    }

    private fun <T, R> Measured<T>.map(f: (T) -> R): Measured<R> = when (this) {
        is Measured.Value -> Measured.Value(f(value))
        is Measured.Unavailable -> this
    }
}
