package com.nexora.bedrocklite.advisor

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nexora.bedrocklite.MainActivity

/** TEST hanya dipakai tombol "kirim notifikasi uji"; kebijakan tidak pernah menghasilkannya. */
enum class ThermalNotice { HOT, CRITICAL, RECOVERED, TEST }

/**
 * Kebijakan notifikasi (logika murni): satu notifikasi per tingkat dalam [minIntervalMillis], eskalasi HOT->CRITICAL
 * boleh langsung, notifikasi pemulihan hanya setelah ada peringatan sebelumnya dan bila diizinkan.
 */
class ThermalNotificationPolicy(private val minIntervalMillis: Long = 10 * 60 * 1000L) {
    private val last = mutableMapOf<ThermalNotice, Long>()
    private var elevatedNotified = false

    @Synchronized
    fun decide(level: ThermalLevel, nowMillis: Long, enabled: Boolean, recoveryEnabled: Boolean): ThermalNotice? {
        if (!enabled) { elevatedNotified = false; return null }
        return when (level) {
            ThermalLevel.HOT -> throttled(ThermalNotice.HOT, nowMillis)
            ThermalLevel.CRITICAL -> throttled(ThermalNotice.CRITICAL, nowMillis)
            ThermalLevel.NORMAL -> if (elevatedNotified) {
                elevatedNotified = false
                if (recoveryEnabled) ThermalNotice.RECOVERED else null
            } else null
            ThermalLevel.WARM, ThermalLevel.UNKNOWN -> null
        }
    }

    private fun throttled(n: ThermalNotice, now: Long): ThermalNotice? {
        val prev = last[n]
        if (prev != null && now - prev < minIntervalMillis) return null
        last[n] = now
        elevatedNotified = true
        return n
    }
}

/** Notifikasi hanya muncul saat proses Nexora hidup (tidak ada service latar). Menghormati izin POST_NOTIFICATIONS (Android 13+). */
class ThermalNotifier(private val context: Context) {
    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL_ID, "Peringatan suhu perangkat", NotificationManager.IMPORTANCE_DEFAULT)
        channel.description = "Peringatan saat status termal Android menjadi panas atau kritis, dan saat pulih."
        nm.createNotificationChannel(channel)
    }

    /** Mengembalikan true bila notifikasi benar-benar diposting. */
    fun notify(notice: ThermalNotice): Boolean {
        if (!hasPermission() || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        ensureChannel()
        val (title, text) = when (notice) {
            ThermalNotice.HOT -> "Perangkat panas" to "Turunkan beban grafis atau istirahat sebentar agar frame tetap stabil."
            ThermalNotice.CRITICAL -> "Perangkat sangat panas" to "Berhenti bermain sampai dingin; sistem bisa menurunkan performa atau menutup aplikasi."
            ThermalNotice.RECOVERED -> "Suhu perangkat kembali normal" to "Status termal sudah normal."
            ThermalNotice.TEST -> "Notifikasi uji Nexora" to "Peringatan suhu akan tampil seperti ini."
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    companion object {
        const val CHANNEL_ID = "thermal_warnings"
        const val NOTIFICATION_ID = 4001
    }
}
