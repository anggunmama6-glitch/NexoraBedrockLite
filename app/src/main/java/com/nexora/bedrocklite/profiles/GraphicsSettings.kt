package com.nexora.bedrocklite.profiles

/**
 * Semua nilai di sini adalah REKOMENDASI yang diatur manual oleh pengguna di Minecraft.
 * Nexora tidak punya API resmi untuk mengubah pengaturan grafis Minecraft, jadi tidak ada kunci
 * konfigurasi internal game yang dipakai atau diubah.
 */
enum class VibrantPreference { OFF, FAVOR_PERFORMANCE, FAVOR_VISUALS }

data class GraphicsSettings(
    val vibrant: VibrantPreference,
    val renderDistanceChunks: Int,
    val fancyLeaves: Boolean,
    val beautifulSkies: Boolean,
    val smoothLighting: Boolean,
    /** Resolusi tekstur maksimum yang disarankan untuk resource pack (piksel per sisi). */
    val maxTextureResolution: Int,
) {
    companion object {
        /** Batas validasi Nexora, bukan batas resmi game. */
        val RENDER_DISTANCE_RANGE = 2..96
        val TEXTURE_RESOLUTIONS = listOf(16, 32, 64, 128, 256, 512)
    }
}
