package com.nexora.bedrocklite.compat

import com.nexora.bedrocklite.device.Confidence
import com.nexora.bedrocklite.device.DeviceClassification
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport

/** Ketersediaan fitur di versi game (dari database), terpisah dari kelayakan performa di perangkat. */
enum class VersionAvailability { NOT_INSTALLED, AVAILABLE, NOT_AVAILABLE, UNKNOWN }

/** Perkiraan heuristik Nexora, bukan persyaratan resmi Mojang. */
enum class PerformanceOutlook { LIKELY_SMOOTH, UNCERTAIN, UNLIKELY, NOT_ASSESSED }

/**
 * Tingkat bukti dukungan Vibrant Visuals. HANYA [SUPPORTED_VERIFIED] dan [SUPPORTED_USER_CONFIRMED] boleh
 * membuat Nexora menyarankan untuk mengaktifkannya. Sisanya tidak pernah dianggap terkonfirmasi.
 */
enum class VibrantEvidence {
    /** Database bersumber menyatakan tersedia di versi ini, dan data perangkat cukup. */
    SUPPORTED_VERIFIED,
    /** Pengguna sendiri menguji dan mengonfirmasi di versi terpasang (bukan verifikasi Nexora). */
    SUPPORTED_USER_CONFIRMED,
    /** Database bersumber menyatakan tidak tersedia di versi ini. */
    NOT_SUPPORTED,
    /** Tidak ada bukti ya/tidak untuk versi ini. */
    UNVERIFIED,
    /** Data perangkat tidak cukup untuk menilai (sinyal yang hilang dilaporkan di klasifikasi). */
    INSUFFICIENT_DATA,
    NOT_INSTALLED,
}

val VibrantEvidence.allowsEnableRecommendation: Boolean
    get() = this == VibrantEvidence.SUPPORTED_VERIFIED || this == VibrantEvidence.SUPPORTED_USER_CONFIRMED

enum class CompatWarning {
    NOT_INSTALLED,
    VERSION_UNREADABLE,
    VERSION_NOT_IN_DATABASE,
    DATABASE_EMPTY,
    NON_STORE_INSTALL,
    ENTRY_TIER_DEVICE,
    NO_MODERN_GRAPHICS_API,
    LIMITED_DEVICE_DATA,
}

data class CompatibilityReport(
    val install: MinecraftInstall?,
    val matchedEntry: VersionEntry?,
    val versionAvailability: VersionAvailability,
    val vibrantOutlook: PerformanceOutlook,
    val vibrantEvidence: VibrantEvidence,
    val warnings: List<CompatWarning>,
)

class CompatibilityEngine(private val database: CompatDatabase) {

    fun assess(
        install: MinecraftInstall?,
        device: DeviceClassification,
        graphics: GraphicsSupport,
        userConfirmedVibrantVersion: String? = null,
    ): CompatibilityReport {
        if (install == null) {
            return CompatibilityReport(
                install = null,
                matchedEntry = null,
                versionAvailability = VersionAvailability.NOT_INSTALLED,
                vibrantOutlook = PerformanceOutlook.NOT_ASSESSED,
                vibrantEvidence = VibrantEvidence.NOT_INSTALLED,
                warnings = listOf(CompatWarning.NOT_INSTALLED),
            )
        }

        val warnings = mutableListOf<CompatWarning>()
        if (install.installerHint == InstallerHint.OTHER_INSTALLER) warnings += CompatWarning.NON_STORE_INSTALL

        val version = install.versionName
        val entry = version?.let(::findEntry)
        val availability = when {
            version == null -> {
                warnings += CompatWarning.VERSION_UNREADABLE
                VersionAvailability.UNKNOWN
            }
            entry == null -> {
                warnings += if (database.entries.isEmpty()) CompatWarning.DATABASE_EMPTY
                else CompatWarning.VERSION_NOT_IN_DATABASE
                VersionAvailability.UNKNOWN
            }
            entry.vibrantVisualsAvailable == true -> VersionAvailability.AVAILABLE
            entry.vibrantVisualsAvailable == false -> VersionAvailability.NOT_AVAILABLE
            else -> VersionAvailability.UNKNOWN
        }

        val outlook = if (availability == VersionAvailability.NOT_AVAILABLE) {
            PerformanceOutlook.NOT_ASSESSED
        } else {
            assessPerformance(device, graphics, warnings)
        }

        val evidence = vibrantEvidence(install, availability, device, userConfirmedVibrantVersion)
        return CompatibilityReport(install, entry, availability, outlook, evidence, warnings)
    }

    /** Urutan keputusan: tidak ada game > database menolak > data perangkat kurang > database mengiyakan > konfirmasi pengguna > belum terverifikasi. */
    fun vibrantEvidence(
        install: MinecraftInstall?,
        availability: VersionAvailability,
        device: DeviceClassification,
        userConfirmedVersion: String?,
    ): VibrantEvidence = when {
        install == null -> VibrantEvidence.NOT_INSTALLED
        availability == VersionAvailability.NOT_AVAILABLE -> VibrantEvidence.NOT_SUPPORTED
        device.confidence == Confidence.LIMITED -> VibrantEvidence.INSUFFICIENT_DATA
        availability == VersionAvailability.AVAILABLE -> VibrantEvidence.SUPPORTED_VERIFIED
        userConfirmedVersion != null && userConfirmedVersion == install.versionName -> VibrantEvidence.SUPPORTED_USER_CONFIRMED
        else -> VibrantEvidence.UNVERIFIED
    }

    /** Prakiraan murni berbasis perangkat (tidak bergantung pada Minecraft terpasang atau tidak). */
    fun deviceOutlook(device: DeviceClassification, graphics: GraphicsSupport): PerformanceOutlook = when {
        graphics == GraphicsSupport.GLES2_OR_LOWER -> PerformanceOutlook.UNLIKELY
        device.tier == DeviceTier.ENTRY -> PerformanceOutlook.UNLIKELY
        (device.tier == DeviceTier.MID || device.tier == DeviceTier.HIGH) &&
            graphics == GraphicsSupport.VULKAN &&
            device.confidence == Confidence.FULL -> PerformanceOutlook.LIKELY_SMOOTH
        else -> PerformanceOutlook.UNCERTAIN
    }

    private fun assessPerformance(
        device: DeviceClassification,
        graphics: GraphicsSupport,
        warnings: MutableList<CompatWarning>,
    ): PerformanceOutlook {
        if (device.confidence == Confidence.LIMITED) warnings += CompatWarning.LIMITED_DEVICE_DATA
        if (graphics == GraphicsSupport.GLES2_OR_LOWER) {
            warnings += CompatWarning.NO_MODERN_GRAPHICS_API
        } else if (device.tier == DeviceTier.ENTRY) {
            warnings += CompatWarning.ENTRY_TIER_DEVICE
        }
        return deviceOutlook(device, graphics)
    }

    /** Prefix cocok pada batas titik ("1.21" cocok "1.21.80", bukan "1.210"); yang terpanjang menang. */
    internal fun findEntry(versionName: String): VersionEntry? =
        database.entries
            .filter { versionName == it.versionPrefix || versionName.startsWith(it.versionPrefix + ".") }
            .maxByOrNull { it.versionPrefix.length }
}
