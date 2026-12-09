package com.nexora.bedrocklite.advisor

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi

/**
 * Pendengar status termal resmi Android (API 29+). Hanya membaca; tidak mengubah frekuensi CPU/GPU.
 * start() idempoten dan stop() aman dipanggil berulang; listener selalu dilepas di onCleared ViewModel.
 * (Tidak dikompilasi di lingkungan pengembangan ini: butuh Android SDK. Status: IMPLEMENTED / NOT_VERIFIED.)
 */
class ThermalMonitor(private val context: Context, private val onStatus: (status: Int, timeMillis: Long) -> Unit) {
    private var listener: Any? = null

    /** False bila perangkat di bawah Android 10 sehingga API termal tidak ada. */
    @Synchronized
    fun start(): Boolean {
        if (Build.VERSION.SDK_INT < ThermalGuidanceEngine.MIN_API) return false
        if (listener == null) listener = Api29.register(context, onStatus)
        return true
    }

    @Synchronized
    fun stop() {
        if (Build.VERSION.SDK_INT < ThermalGuidanceEngine.MIN_API) return
        val l = listener ?: return
        Api29.unregister(context, l)
        listener = null
    }

    @RequiresApi(29)
    private object Api29 {
        fun register(context: Context, cb: (Int, Long) -> Unit): Any {
            val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val l = PowerManager.OnThermalStatusChangedListener { s -> cb(s, System.currentTimeMillis()) }
            power.addThermalStatusListener(context.mainExecutor, l)
            cb(power.currentThermalStatus, System.currentTimeMillis())
            return l
        }
        fun unregister(context: Context, l: Any) {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .removeThermalStatusListener(l as PowerManager.OnThermalStatusChangedListener)
        }
    }
}
