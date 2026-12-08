package com.nexora.bedrocklite.device

/** Mengurai versi Vulkan terkemas Android: (major shl 22) or (minor shl 12) or patch. */
object VulkanVersion {
    data class Decoded(val major: Int, val minor: Int, val patch: Int) { override fun toString() = "$major.$minor.$patch" }

    fun decode(packed: Int): Decoded? {
        if (packed <= 0) return null
        val major = packed ushr 22
        val minor = (packed ushr 12) and 0x3FF
        val patch = packed and 0xFFF
        return if (major in 1..9) Decoded(major, minor, patch) else null
    }
}
