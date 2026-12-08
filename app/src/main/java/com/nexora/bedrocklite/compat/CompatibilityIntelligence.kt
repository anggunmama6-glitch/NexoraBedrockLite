package com.nexora.bedrocklite.compat

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Status kompatibilitas Vibrant Visuals berbasis bukti dan sadar-versi. Ini tentang KETERSEDIAAN fitur di versi game,
 * terpisah dari kelayakan performa perangkat (lihat suitability). Informasi GPU hanya bukti pendukung dan tidak
 * pernah mengubah status ini menjadi "didukung".
 */
enum class VibrantCompatState {
    VERIFIED_SUPPORTED,
    USER_CONFIRMED_SUPPORTED,
    NOT_SUPPORTED,
    UNKNOWN,
    INSUFFICIENT_EVIDENCE,
    GAME_NOT_INSTALLED,
    VERSION_NOT_VERIFIED,
}

val VibrantCompatState.allowsEnableRecommendation: Boolean
    get() = this == VibrantCompatState.VERIFIED_SUPPORTED || this == VibrantCompatState.USER_CONFIRMED_SUPPORTED

enum class EvidenceFreshness { CURRENT, OUTDATED, UNDATED, INVALID_FUTURE }

enum class CompatNote {
    VERSION_UNREADABLE,
    DATABASE_EMPTY,
    VERSION_NOT_IN_DATABASE,
    ENTRY_WITHOUT_CLAIM,
    EVIDENCE_TEXT_MISSING,
    SOURCE_OR_DATE_MISSING,
    EVIDENCE_OUTDATED,
    EVIDENCE_DATE_IN_FUTURE,
    INSTALLED_NEWER_THAN_VERIFIED,
    VERSION_COMPARE_UNAVAILABLE,
    USER_CONFIRMATION_OVERRIDDEN_BY_DATABASE,
    USER_CONFIRMATION_CONFLICTS_WITH_DATABASE,
    NON_STORE_INSTALL,
}

enum class EvidenceOrigin { DATABASE, USER_CONFIRMATION, NONE }

data class CompatibilityVerdict(
    val state: VibrantCompatState,
    val origin: EvidenceOrigin,
    val installedVersion: String?,
    val entry: VersionEntry?,
    val freshness: EvidenceFreshness?,
    val evidenceAgeDays: Long?,
    val notes: List<CompatNote>,
) {
    val allowsEnableRecommendation: Boolean get() = state.allowsEnableRecommendation
    /** True bila bukti ada tetapi perlu diperiksa ulang (kedaluwarsa, versi lebih baru dari yang diverifikasi, dsb.). */
    val needsRecheck: Boolean
        get() = freshness == EvidenceFreshness.OUTDATED || CompatNote.INSTALLED_NEWER_THAN_VERIFIED in notes
}

/**
 * Menilai bukti kompatibilitas. Tidak ada klaim yang dikarang: tanpa entri bersumber lengkap hasilnya UNKNOWN atau
 * VERSION_NOT_VERIFIED. Tanggal hari ini disuntikkan agar tes deterministik.
 */
class CompatibilityIntelligence(
    private val database: CompatDatabase,
    private val today: () -> LocalDate = { LocalDate.now() },
    /**
     * Batas umur bukti sebelum ditandai kedaluwarsa. Pembenaran: Minecraft Bedrock merilis perubahan fitur grafis beberapa kali
     * per tahun, sehingga bukti lebih tua dari setahun tidak lagi dapat diandalkan tanpa verifikasi ulang. Ini kebijakan
     * Nexora, bukan angka resmi Mojang.
     */
    private val maxEvidenceAgeDays: Long = DEFAULT_MAX_EVIDENCE_AGE_DAYS,
) {
    fun assess(install: MinecraftInstall?, userConfirmedVersion: String? = null): CompatibilityVerdict {
        if (install == null) return verdict(VibrantCompatState.GAME_NOT_INSTALLED, EvidenceOrigin.NONE, null, null, null, null, emptyList())
        val notes = mutableListOf<CompatNote>()
        if (install.installerHint == InstallerHint.OTHER_INSTALLER) notes += CompatNote.NON_STORE_INSTALL

        val version = install.versionName
        if (version == null) {
            notes += CompatNote.VERSION_UNREADABLE
            return verdict(VibrantCompatState.VERSION_NOT_VERIFIED, EvidenceOrigin.NONE, null, null, null, null, notes)
        }
        val entry = findEntry(version)
        val userOk = userConfirmedVersion != null && userConfirmedVersion == version

        if (entry == null || entry.vibrantVisualsAvailable == null) {
            notes += when {
                entry != null -> CompatNote.ENTRY_WITHOUT_CLAIM
                database.entries.isEmpty() -> CompatNote.DATABASE_EMPTY
                else -> CompatNote.VERSION_NOT_IN_DATABASE
            }
            return when {
                userOk -> verdict(VibrantCompatState.USER_CONFIRMED_SUPPORTED, EvidenceOrigin.USER_CONFIRMATION, version, entry, null, null, notes)
                entry != null || database.entries.isEmpty() -> verdict(VibrantCompatState.UNKNOWN, EvidenceOrigin.NONE, version, entry, null, null, notes)
                else -> verdict(VibrantCompatState.VERSION_NOT_VERIFIED, EvidenceOrigin.NONE, version, null, null, null, notes)
            }
        }

        // ---- ada klaim di database ----
        val claim = entry.vibrantVisualsAvailable
        val verifiedOn = entry.verifiedOn?.takeIf { CompatDatabaseParser.isRealDate(it) }?.let(LocalDate::parse)
        val sourceOk = entry.source?.startsWith("https://") == true
        var freshness: EvidenceFreshness? = EvidenceFreshness.UNDATED
        var age: Long? = null
        if (verifiedOn != null) {
            age = ChronoUnit.DAYS.between(verifiedOn, today())
            freshness = when {
                age < 0 -> EvidenceFreshness.INVALID_FUTURE
                age > maxEvidenceAgeDays -> EvidenceFreshness.OUTDATED
                else -> EvidenceFreshness.CURRENT
            }
        }
        if (!sourceOk || verifiedOn == null) notes += CompatNote.SOURCE_OR_DATE_MISSING
        if (entry.evidence.isNullOrBlank()) notes += CompatNote.EVIDENCE_TEXT_MISSING
        if (freshness == EvidenceFreshness.OUTDATED) notes += CompatNote.EVIDENCE_OUTDATED
        if (freshness == EvidenceFreshness.INVALID_FUTURE) notes += CompatNote.EVIDENCE_DATE_IN_FUTURE

        val newer = installedNewerThanVerified(version, entry, notes)
        val complete = sourceOk && verifiedOn != null && !entry.evidence.isNullOrBlank() && freshness != EvidenceFreshness.INVALID_FUTURE

        if (!complete) {
            return verdict(VibrantCompatState.INSUFFICIENT_EVIDENCE, EvidenceOrigin.DATABASE, version, entry, freshness, age, notes)
        }
        return if (claim == true) {
            if (userOk) notes += CompatNote.USER_CONFIRMATION_OVERRIDDEN_BY_DATABASE
            verdict(VibrantCompatState.VERIFIED_SUPPORTED, EvidenceOrigin.DATABASE, version, entry, freshness, age, notes)
        } else {
            if (userOk) notes += CompatNote.USER_CONFIRMATION_CONFLICTS_WITH_DATABASE
            // Klaim "tidak tersedia" tidak berlaku untuk versi yang lebih baru dari yang diperiksa: fitur bisa saja sudah ditambahkan.
            if (newer) verdict(VibrantCompatState.VERSION_NOT_VERIFIED, EvidenceOrigin.DATABASE, version, entry, freshness, age, notes)
            else verdict(VibrantCompatState.NOT_SUPPORTED, EvidenceOrigin.DATABASE, version, entry, freshness, age, notes)
        }
    }

    private fun installedNewerThanVerified(version: String, entry: VersionEntry, notes: MutableList<CompatNote>): Boolean {
        val verified = entry.verifiedGameVersion ?: return false
        val cmp = VersionCompare.compare(version, verified)
        if (cmp == null) { notes += CompatNote.VERSION_COMPARE_UNAVAILABLE; return false }
        if (cmp > 0) { notes += CompatNote.INSTALLED_NEWER_THAN_VERIFIED; return true }
        return false
    }

    private fun verdict(
        state: VibrantCompatState, origin: EvidenceOrigin, version: String?, entry: VersionEntry?,
        freshness: EvidenceFreshness?, age: Long?, notes: List<CompatNote>,
    ) = CompatibilityVerdict(state, origin, version, entry, freshness, age, notes)

    /** Prefix cocok pada batas titik; yang terpanjang menang. */
    fun findEntry(versionName: String): VersionEntry? =
        database.entries
            .filter { versionName == it.versionPrefix || versionName.startsWith(it.versionPrefix + ".") }
            .maxByOrNull { it.versionPrefix.length }

    companion object {
        const val DEFAULT_MAX_EVIDENCE_AGE_DAYS = 365L

        /**
         * Sumber kebenaran tunggal untuk gerbang rekomendasi: menurunkan [VibrantEvidence] lama (dipakai profil/validator)
         * dari verdict baru. Urutan: tidak terpasang > ditolak > data perangkat kurang > didukung > belum terverifikasi.
         */
        fun toLegacyEvidence(v: CompatibilityVerdict, deviceDataLimited: Boolean): VibrantEvidence = when {
            v.state == VibrantCompatState.GAME_NOT_INSTALLED -> VibrantEvidence.NOT_INSTALLED
            v.state == VibrantCompatState.NOT_SUPPORTED -> VibrantEvidence.NOT_SUPPORTED
            deviceDataLimited -> VibrantEvidence.INSUFFICIENT_DATA
            v.state == VibrantCompatState.VERIFIED_SUPPORTED -> VibrantEvidence.SUPPORTED_VERIFIED
            v.state == VibrantCompatState.USER_CONFIRMED_SUPPORTED -> VibrantEvidence.SUPPORTED_USER_CONFIRMED
            else -> VibrantEvidence.UNVERIFIED
        }
    }
}
