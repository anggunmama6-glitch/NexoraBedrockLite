package com.nexora.bedrocklite.benchmark

import com.nexora.bedrocklite.recommend.ObservedTradeoff
import com.nexora.bedrocklite.suitability.VibrantObservations

/** Seluruh angka di sini berasal dari isian pengguna; hasil turunan selalu berlabel "isian pengguna", bukan ukuran Nexora. */
enum class ComparisonVerdict { NOT_COMPARABLE, INSUFFICIENT_DATA, A_SMOOTHER, B_SMOOTHER, NO_CLEAR_DIFFERENCE }

enum class Confounder { DIFFERENT_MINECRAFT_VERSION, VERSION_UNKNOWN, DIFFERENT_RESOURCE_PACKS, DIFFERENT_THERMAL, DIFFERENT_SESSION_LENGTH, VIBRANT_UNKNOWN }

data class FieldDifference(val field: String, val a: String, val b: String)

data class SessionComparison(
    val verdict: ComparisonVerdict,
    val differences: List<FieldDifference>,
    val confounders: Set<Confounder>,
    val fpsAvgDelta: Int?,
    /** Selalu true: semua nilai berasal dari isian pengguna. */
    val userEnteredOnly: Boolean = true,
)

/** Isian formulir benchmark manual (semuanya dari pengguna). */
data class BenchmarkForm(
    val avgFps: Int?, val minFps: Int?, val maxFps: Int?, val stutter: StutterLevel, val notes: String,
    val minecraftVersion: String?, val vibrant: TriState, val renderDistance: Int?, val resourcePacks: List<String>,
    val loading: LoadingBehavior, val smoothness: Smoothness,
)

object SessionAnalysis {
    const val LONG_SESSION_SECONDS = 20 * 60
    private const val SESSION_LENGTH_RATIO = 2.0

    private fun good(e: BenchmarkEntry) = e.stutter != StutterLevel.MANY && e.smoothness in setOf(Smoothness.SMOOTH, Smoothness.VERY_SMOOTH)
    private fun poor(e: BenchmarkEntry) = e.stutter == StutterLevel.MANY || e.smoothness in setOf(Smoothness.UNPLAYABLE, Smoothness.CHOPPY)
    private fun rated(e: BenchmarkEntry) = e.smoothness != Smoothness.NOT_RECORDED

    fun compare(a: BenchmarkEntry, b: BenchmarkEntry): SessionComparison {
        val diffs = mutableListOf<FieldDifference>()
        fun d(n: String, x: Any?, y: Any?) { if (x != y) diffs += FieldDifference(n, x?.toString() ?: "-", y?.toString() ?: "-") }
        d("profil", a.profileName, b.profileName); d("vibrant", a.vibrantEnabled, b.vibrantEnabled)
        d("render distance", a.renderDistance, b.renderDistance); d("versi", a.minecraftVersion, b.minecraftVersion)
        d("resource pack", a.resourcePacks.sorted(), b.resourcePacks.sorted()); d("FPS rata-rata", a.manualAvgFps, b.manualAvgFps)
        d("kemulusan", a.smoothness, b.smoothness); d("stutter", a.stutter, b.stutter); d("loading", a.loading, b.loading)

        val c = mutableSetOf<Confounder>()
        if (a.minecraftVersion == null || b.minecraftVersion == null) c += Confounder.VERSION_UNKNOWN
        else if (a.minecraftVersion != b.minecraftVersion) c += Confounder.DIFFERENT_MINECRAFT_VERSION
        if (a.resourcePacks.toSet() != b.resourcePacks.toSet()) c += Confounder.DIFFERENT_RESOURCE_PACKS
        if (a.vibrantEnabled == TriState.UNKNOWN || b.vibrantEnabled == TriState.UNKNOWN) c += Confounder.VIBRANT_UNKNOWN
        val ta = a.measuredThermalStatus; val tb = b.measuredThermalStatus
        if (ta != null && tb != null && (ta >= 2) != (tb >= 2)) c += Confounder.DIFFERENT_THERMAL
        val sa = a.sessionSeconds; val sb = b.sessionSeconds
        if (sa != null && sb != null && maxOf(sa, sb).toDouble() / minOf(sa, sb).coerceAtLeast(1) > SESSION_LENGTH_RATIO) c += Confounder.DIFFERENT_SESSION_LENGTH

        val delta = if (a.manualAvgFps != null && b.manualAvgFps != null) a.manualAvgFps - b.manualAvgFps else null
        val verdict = when {
            Confounder.DIFFERENT_MINECRAFT_VERSION in c -> ComparisonVerdict.NOT_COMPARABLE
            !rated(a) || !rated(b) -> ComparisonVerdict.INSUFFICIENT_DATA
            a.smoothness > b.smoothness -> ComparisonVerdict.A_SMOOTHER
            b.smoothness > a.smoothness -> ComparisonVerdict.B_SMOOTHER
            else -> ComparisonVerdict.NO_CLEAR_DIFFERENCE
        }
        return SessionComparison(verdict, diffs, c, delta)
    }

    /** Ringkasan pengamatan sesi dengan Vibrant ON (laporan pengguna). Sesi dengan status UNKNOWN/OFF tidak dihitung. */
    fun vibrantObservations(entries: List<BenchmarkEntry>, minecraftVersion: String? = null): VibrantObservations {
        val on = entries.filter { it.vibrantEnabled == TriState.ON && (minecraftVersion == null || it.minecraftVersion == minecraftVersion) }
        val long = on.filter { (it.sessionSeconds ?: 0) >= LONG_SESSION_SECONDS }
        val g = on.count { good(it) }; val p = on.count { poor(it) && !good(it) }
        return VibrantObservations(
            sessions = on.size, goodSessions = g, poorSessions = p,
            sessionsWithManyStutter = on.count { it.stutter == StutterLevel.MANY },
            longSessions = long.size, longSessionsGood = long.count { good(it) }, longSessionsPoor = long.count { poor(it) },
        )
    }

    /** Perbandingan render distance terendah vs tertinggi yang masing-masing punya >= [minSessions] sesi Vibrant ON bernilai kemulusan. */
    fun observedTradeoff(entries: List<BenchmarkEntry>, minSessions: Int = 2): ObservedTradeoff? {
        val by = entries.filter { it.vibrantEnabled == TriState.ON && it.renderDistance != null && rated(it) }.groupBy { it.renderDistance!! }
            .filterValues { it.size >= minSessions }
        if (by.size < 2) return null
        val lo = by.keys.min(); val hi = by.keys.max()
        fun avg(l: List<BenchmarkEntry>) = l.map { it.smoothness.ordinal }.average()
        val l = by.getValue(lo); val h = by.getValue(hi)
        val fl = l.mapNotNull { it.manualAvgFps }; val fh = h.mapNotNull { it.manualAvgFps }
        val gain = if (fl.isNotEmpty() && fh.isNotEmpty()) (fl.average() - fh.average()).toInt() else null
        return ObservedTradeoff(hi, lo, h.size, l.size, avg(l) > avg(h), gain)
    }
}
