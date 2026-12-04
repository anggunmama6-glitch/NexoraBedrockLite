package com.nexora.bedrocklite.advisor

/** Riwayat berukuran tetap (buffer melingkar); sampel tertua dibuang saat penuh. Aman dipakai lintas thread. */
class SampleHistory<T>(private val capacity: Int) {
    init { require(capacity > 0) { "capacity harus > 0" } }

    private val items = ArrayDeque<T>()

    @Synchronized fun add(item: T) {
        if (items.size == capacity) items.removeFirst()
        items.addLast(item)
    }

    @Synchronized fun snapshot(): List<T> = items.toList()

    @Synchronized fun clear() = items.clear()
}
