package com.nexora.bedrocklite.device

data class DeviceCapabilityReport(
    val manufacturer: String,
    val model: String,
    val androidSdk: Int,
    val abis: List<String>,
    val totalRamMb: Measured<Long>,
    val availableRamMb: Measured<Long>,
    val systemLowMemory: Measured<Boolean>,
    val cpuCores: Measured<Int>,
    val socModel: Measured<String>,
    val gpu: Measured<GpuInfo>,
    val glEsVersion: Measured<String>,
    val vulkanLevel: Measured<Int>,
    val graphicsSupport: GraphicsSupport,
    val displayResolution: Measured<String>,
    val refreshRateHz: Measured<Float>,
    val storageFreeMb: Measured<Long>,
    val thermalStatus: Measured<Int>,
    val classification: DeviceClassification,
    val measuredAtMillis: Long,
    // ---- ditambahkan di 0.5.0; bawaan Unavailable agar kode/tes lama tetap valid ----
    val powerSaveMode: Measured<Boolean> = Measured.Unavailable("Tidak dibaca"),
    val lowRamDevice: Measured<Boolean> = Measured.Unavailable("Tidak dibaca"),
    /** Media performance class (Android 12+), dideklarasikan produsen; BUKAN ukuran performa grafis game. */
    val mediaPerformanceClass: Measured<Int> = Measured.Unavailable("Tidak dibaca"),
    /** Versi Vulkan terkemas dari fitur sistem FEATURE_VULKAN_HARDWARE_VERSION; null/Unavailable bila perangkat tidak mendeklarasikan. */
    val vulkanApiVersionPacked: Measured<Int> = Measured.Unavailable("Tidak dibaca"),
)
