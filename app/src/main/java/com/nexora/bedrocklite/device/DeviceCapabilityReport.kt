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
    val gpuRenderer: Measured<String>,
    val glEsVersion: Measured<String>,
    val vulkanLevel: Measured<Int>,
    val graphicsSupport: GraphicsSupport,
    val displayResolution: Measured<String>,
    val refreshRateHz: Measured<Float>,
    val storageFreeMb: Measured<Long>,
    val thermalStatus: Measured<Int>,
    val classification: DeviceClassification,
    val measuredAtMillis: Long,
)
