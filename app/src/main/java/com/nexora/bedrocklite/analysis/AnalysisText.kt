package com.nexora.bedrocklite.analysis

import com.nexora.bedrocklite.advisor.ThermalAction
import com.nexora.bedrocklite.advisor.ThermalCondition
import com.nexora.bedrocklite.compat.CompatNote
import com.nexora.bedrocklite.compat.EvidenceFreshness
import com.nexora.bedrocklite.compat.EvidenceOrigin
import com.nexora.bedrocklite.compat.VibrantCompatState
import com.nexora.bedrocklite.device.Reliability

/** Teks Indonesia untuk layar Analisis Vibrant; dipisah agar kelengkapan `when` ditegakkan kompilator dan bisa dites. */
object AnalysisText {
    fun compatState(s: VibrantCompatState) = when (s) {
        VibrantCompatState.VERIFIED_SUPPORTED -> "Didukung (bukti bersumber terverifikasi)"
        VibrantCompatState.USER_CONFIRMED_SUPPORTED -> "Didukung menurut konfirmasimu sendiri"
        VibrantCompatState.NOT_SUPPORTED -> "Tidak didukung pada versi ini (menurut bukti)"
        VibrantCompatState.UNKNOWN -> "Belum diketahui"
        VibrantCompatState.INSUFFICIENT_EVIDENCE -> "Bukti belum cukup"
        VibrantCompatState.GAME_NOT_INSTALLED -> "Minecraft belum terpasang"
        VibrantCompatState.VERSION_NOT_VERIFIED -> "Versi game ini belum diverifikasi"
    }

    fun compatMeaning(s: VibrantCompatState) = when (s) {
        VibrantCompatState.VERIFIED_SUPPORTED, VibrantCompatState.USER_CONFIRMED_SUPPORTED ->
            "Ada dasar untuk menyarankan Vibrant Visuals pada versi ini."
        VibrantCompatState.NOT_SUPPORTED -> "Nexora tidak akan menyarankan mengaktifkannya pada versi ini."
        else -> "Nexora tidak punya bukti yang cukup, jadi tidak menyarankan mengaktifkan Vibrant Visuals. Ini bukan berarti tidak didukung."
    }

    fun origin(o: EvidenceOrigin) = when (o) {
        EvidenceOrigin.DATABASE -> "Database kompatibilitas Nexora"
        EvidenceOrigin.USER_CONFIRMATION -> "Konfirmasi pengguna"
        EvidenceOrigin.NONE -> "Tidak ada"
    }

    fun freshness(f: EvidenceFreshness) = when (f) {
        EvidenceFreshness.CURRENT -> "Bukti masih baru"
        EvidenceFreshness.OUTDATED -> "Bukti sudah lama, perlu diperiksa ulang"
        EvidenceFreshness.UNDATED -> "Bukti tanpa tanggal verifikasi"
        EvidenceFreshness.INVALID_FUTURE -> "Tanggal bukti tidak valid (di masa depan)"
    }

    fun note(n: CompatNote) = when (n) {
        CompatNote.VERSION_UNREADABLE -> "Versi Minecraft tidak terbaca dari paket."
        CompatNote.DATABASE_EMPTY -> "Database kompatibilitas belum berisi catatan (Nexora tidak mengarang data)."
        CompatNote.VERSION_NOT_IN_DATABASE -> "Versi ini belum ada di database."
        CompatNote.ENTRY_WITHOUT_CLAIM -> "Entri database ada tetapi tanpa klaim dukungan."
        CompatNote.EVIDENCE_TEXT_MISSING -> "Klaim di database tidak menyertakan ringkasan bukti."
        CompatNote.SOURCE_OR_DATE_MISSING -> "Klaim di database tidak lengkap (sumber atau tanggal hilang)."
        CompatNote.EVIDENCE_OUTDATED -> "Bukti sudah melewati batas umur dan perlu diperiksa ulang."
        CompatNote.EVIDENCE_DATE_IN_FUTURE -> "Tanggal verifikasi berada di masa depan sehingga tidak dipercaya."
        CompatNote.INSTALLED_NEWER_THAN_VERIFIED -> "Versi terpasang lebih baru daripada versi yang diverifikasi."
        CompatNote.VERSION_COMPARE_UNAVAILABLE -> "Versi tidak bisa dibandingkan secara numerik."
        CompatNote.USER_CONFIRMATION_OVERRIDDEN_BY_DATABASE -> "Database punya bukti sendiri, sehingga konfirmasimu tidak dipakai."
        CompatNote.USER_CONFIRMATION_CONFLICTS_WITH_DATABASE -> "Konfirmasimu bertentangan dengan database; hasil dijaga hati-hati."
        CompatNote.NON_STORE_INSTALL -> "Minecraft tidak dipasang dari toko resmi; Nexora tidak bisa memastikan keasliannya."
    }

    fun thermalCondition(c: ThermalCondition) = when (c) {
        ThermalCondition.UNAVAILABLE -> "Tidak tersedia"
        ThermalCondition.NORMAL -> "Normal"
        ThermalCondition.MODERATE -> "Sedang"
        ThermalCondition.SERIOUS -> "Serius"
        ThermalCondition.CRITICAL -> "Kritis"
    }

    fun thermalAction(a: ThermalAction) = when (a) {
        ThermalAction.NONE -> "Tidak ada tindakan"
        ThermalAction.MONITOR -> "Pantau saja"
        ThermalAction.REDUCE_GRAPHICS_LOAD -> "Pertimbangkan menurunkan beban grafis"
        ThermalAction.TAKE_A_BREAK -> "Istirahat sebentar agar perangkat mendingin"
        ThermalAction.STOP_AND_COOL_DOWN -> "Hentikan bermain dan biarkan perangkat mendingin"
    }

    const val THERMAL_DISCLAIMER =
        "Status termal adalah tingkat pembatasan yang dilaporkan Android, BUKAN suhu dalam derajat Celsius dan bukan pengukuran presisi."

    fun reliability(r: Reliability) = when (r) {
        Reliability.DIRECT_READING -> "Dibaca langsung"
        Reliability.DECLARED_BY_DRIVER_OR_VENDOR -> "Dilaporkan driver/produsen"
        Reliability.INDICATIVE_ONLY -> "Hanya petunjuk"
        Reliability.UNAVAILABLE -> "Tidak tersedia"
    }

    val MANUAL_STEPS = listOf(
        "Nexora tidak dapat mengubah pengaturan Minecraft. Semua perubahan dilakukan olehmu di dalam game.",
        "Buka Minecraft > Pengaturan > Video untuk mengubah render distance, simulation distance, dan Vibrant Visuals.",
        "Setelah mengubah, main beberapa menit lalu catat hasilnya di Performa > Uji performa manual agar saran berikutnya lebih tepat.",
    )
}
