package com.nexora.bedrocklite.compat

/** Perbandingan nomor versi bertitik ("1.21.80.24"). Null bila salah satu bukan angka-bertitik murni (tidak ditebak). */
object VersionCompare {
    private val PATTERN = Regex("^\\d+(\\.\\d+)*$")

    fun parse(version: String): List<Int>? {
        val v = version.trim()
        if (!PATTERN.matches(v)) return null
        val parts = v.split('.').map { it.toIntOrNull() ?: return null }
        return parts
    }

    /** Negatif: a < b, 0: sama, positif: a > b; segmen yang hilang dianggap 0. Null bila tidak bisa dibandingkan. */
    fun compare(a: String, b: String): Int? {
        val pa = parse(a) ?: return null
        val pb = parse(b) ?: return null
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
