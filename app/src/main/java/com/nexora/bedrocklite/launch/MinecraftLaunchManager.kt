package com.nexora.bedrocklite.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.nexora.bedrocklite.compat.InstallerHint
import com.nexora.bedrocklite.compat.MINECRAFT_PACKAGE
import com.nexora.bedrocklite.compat.MinecraftInstall

sealed interface LaunchResult {
    data object Success : LaunchResult
    data object NotInstalled : LaunchResult
    data object NoLaunchIntent : LaunchResult
    data class Failed(val reason: String) : LaunchResult
}

/** Mendeteksi dan membuka Minecraft resmi lewat intent standar. Tidak mengontrol game setelah dibuka. */
class MinecraftLaunchManager(private val context: Context) {

    private val pm: PackageManager get() = context.packageManager

    fun detect(): MinecraftInstall? {
        val info: PackageInfo = try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(MINECRAFT_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(MINECRAFT_PACKAGE, 0)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }

        val code: Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()

        return MinecraftInstall(
            packageName = MINECRAFT_PACKAGE,
            versionName = info.versionName?.takeIf { it.isNotBlank() },
            versionCode = code,
            installerHint = installerHint(),
        )
    }

    fun launch(): LaunchResult {
        if (detect() == null) return LaunchResult.NotInstalled
        val intent = pm.getLaunchIntentForPackage(MINECRAFT_PACKAGE) ?: return LaunchResult.NoLaunchIntent
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            LaunchResult.Success
        } catch (e: ActivityNotFoundException) {
            LaunchResult.Failed(e.message ?: "Activity tidak ditemukan")
        } catch (e: SecurityException) {
            LaunchResult.Failed(e.message ?: "Ditolak sistem")
        }
    }

    private fun installerHint(): InstallerHint {
        val installer: String? = runCatching {
            if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(MINECRAFT_PACKAGE).installingPackageName
            else @Suppress("DEPRECATION") pm.getInstallerPackageName(MINECRAFT_PACKAGE)
        }.getOrNull()
        return when (installer) {
            null -> InstallerHint.UNKNOWN
            "com.android.vending" -> InstallerHint.GOOGLE_PLAY
            else -> InstallerHint.OTHER_INSTALLER
        }
    }
}
