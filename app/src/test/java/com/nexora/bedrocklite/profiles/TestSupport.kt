package com.nexora.bedrocklite.profiles

import com.nexora.bedrocklite.compat.PerformanceOutlook
import com.nexora.bedrocklite.compat.VersionAvailability
import com.nexora.bedrocklite.compat.VibrantEvidence
import com.nexora.bedrocklite.device.DeviceTier
import com.nexora.bedrocklite.device.GraphicsSupport
import java.io.IOException

fun ctx(
    tier: DeviceTier = DeviceTier.MID,
    graphics: GraphicsSupport = GraphicsSupport.VULKAN,
    outlook: PerformanceOutlook = PerformanceOutlook.LIKELY_SMOOTH,
    version: VersionAvailability = VersionAvailability.AVAILABLE,
    evidence: VibrantEvidence = when (version) {
        VersionAvailability.AVAILABLE -> VibrantEvidence.SUPPORTED_VERIFIED
        VersionAvailability.NOT_AVAILABLE -> VibrantEvidence.NOT_SUPPORTED
        VersionAvailability.UNKNOWN -> VibrantEvidence.UNVERIFIED
        VersionAvailability.NOT_INSTALLED -> VibrantEvidence.NOT_INSTALLED
    },
) = DeviceContext(tier, graphics, outlook, evidence)

val SAMPLE_SETTINGS = GraphicsSettings(VibrantPreference.FAVOR_PERFORMANCE, 12, true, false, true, 32)

fun customProfile(id: String = "c-1", name: String = "Punyaku", settings: GraphicsSettings = SAMPLE_SETTINGS) =
    GraphicsProfile(id, name, ProfileKind.CUSTOM, "deskripsi", settings)

class InMemoryProfileStore(var content: String? = null) : ProfileStore {
    var failWrites = false
    var corruptBackup: String? = null
    override fun read(): String? = content
    override fun write(text: String) {
        if (failWrites) throw IOException("disk penuh")
        content = text
    }
    override fun backupCorrupt(text: String) { corruptBackup = text }
}

/** Generator id deterministik untuk tes. */
fun counterIds(): () -> String { var n = 0; return { "c-${++n}" } }
