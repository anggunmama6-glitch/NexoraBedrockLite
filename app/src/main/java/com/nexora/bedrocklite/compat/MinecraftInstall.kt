package com.nexora.bedrocklite.compat

const val MINECRAFT_PACKAGE = "com.mojang.minecraftpe"

/** Petunjuk asal instalasi saja. Ini BUKAN verifikasi keaslian aplikasi. */
enum class InstallerHint { GOOGLE_PLAY, OTHER_INSTALLER, UNKNOWN }

data class MinecraftInstall(
    val packageName: String,
    val versionName: String?,
    val versionCode: Long?,
    val installerHint: InstallerHint,
)
