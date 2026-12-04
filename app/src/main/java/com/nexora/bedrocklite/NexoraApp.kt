package com.nexora.bedrocklite

import android.app.Application
import com.nexora.bedrocklite.device.DeviceAnalyzer
import com.nexora.bedrocklite.launch.MinecraftLaunchManager
import com.nexora.bedrocklite.profiles.FileProfileStore
import com.nexora.bedrocklite.profiles.ProfileManager

class NexoraApp : Application() {
    val deviceAnalyzer by lazy { DeviceAnalyzer(this) }
    val launchManager by lazy { MinecraftLaunchManager(this) }
    val profileManager by lazy { ProfileManager(FileProfileStore(filesDir)) }
}
