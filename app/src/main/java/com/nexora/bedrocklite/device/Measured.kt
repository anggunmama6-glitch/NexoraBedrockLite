package com.nexora.bedrocklite.device

/** Membedakan nilai yang benar-benar terukur dari informasi yang tidak tersedia. */
sealed interface Measured<out T> {
    data class Value<out T>(val value: T) : Measured<T>
    data class Unavailable(val reason: String) : Measured<Nothing>
}

fun <T> Measured<T>.valueOrNull(): T? = (this as? Measured.Value<T>)?.value
