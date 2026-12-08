package com.nexora.bedrocklite.device

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ConfigurationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.Display
import com.nexora.bedrocklite.advisor.MemorySample

/** Mengumpulkan kemampuan perangkat lewat API Android resmi. Tidak ada nilai yang dikarang. */
class DeviceAnalyzer(private val context: Context) {
    private val gpuInspector = EglGpuInspector()
    @Volatile private var cachedGpu: Measured<GpuInfo>? = null

    fun analyze(): DeviceCapabilityReport {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager

        val memInfo = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val totalRam: Measured<Long> =
            if (memInfo.totalMem > 0) Measured.Value(memInfo.totalMem / MB)
            else Measured.Unavailable("Android tidak melaporkan total RAM")
        val availRam: Measured<Long> =
            if (memInfo.availMem >= 0) Measured.Value(memInfo.availMem / MB)
            else Measured.Unavailable("Android tidak melaporkan RAM tersedia")

        val cores = Runtime.getRuntime().availableProcessors()
        val cpuCores: Measured<Int> =
            if (cores > 0) Measured.Value(cores) else Measured.Unavailable("Jumlah core tidak terbaca")

        val soc: Measured<String> = if (Build.VERSION.SDK_INT >= 31) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
                ?.let { Measured.Value(it) } ?: Measured.Unavailable("Produsen tidak melaporkan model SoC")
        } else Measured.Unavailable("Perlu Android 12 ke atas")

        val glInfo: ConfigurationInfo? = am.deviceConfigurationInfo
        val glPacked = glInfo?.reqGlEsVersion ?: ConfigurationInfo.GL_ES_VERSION_UNDEFINED
        val glMajor: Int? = if (glPacked != ConfigurationInfo.GL_ES_VERSION_UNDEFINED) glPacked ushr 16 else null
        val glMinor: Int = glPacked and 0xFFFF
        val glText: Measured<String> =
            if (glMajor != null) Measured.Value("$glMajor.$glMinor")
            else Measured.Unavailable("Versi OpenGL ES tidak dilaporkan")

        val vulkanFeature = pm.systemAvailableFeatures
            ?.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
        val vulkanLevel = vulkanFeature?.version ?: DeviceClassifier.NO_VULKAN
        val vulkanVersion: Measured<Int> = pm.systemAvailableFeatures
            ?.firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?.let { Measured.Value(it.version) }
            ?: Measured.Unavailable("Perangkat tidak mendeklarasikan versi Vulkan")

        val graphics = when {
            vulkanLevel >= 0 -> GraphicsSupport.VULKAN
            glMajor != null && glMajor >= 3 -> GraphicsSupport.GLES3_ONLY
            glMajor != null -> GraphicsSupport.GLES2_OR_LOWER
            else -> GraphicsSupport.UNKNOWN
        }

        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)
        val resolution: Measured<String> = display?.mode
            ?.let { Measured.Value("${it.physicalWidth}x${it.physicalHeight}") }
            ?: Measured.Unavailable("Display tidak terbaca")
        val refresh: Measured<Float> = display?.refreshRate
            ?.let { Measured.Value(it) } ?: Measured.Unavailable("Refresh rate tidak terbaca")

        val storage: Measured<Long> = runCatching {
            Measured.Value(StatFs(Environment.getDataDirectory().path).availableBytes / MB)
        }.getOrElse { Measured.Unavailable("Penyimpanan tidak terbaca") }

        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal: Measured<Int> = if (Build.VERSION.SDK_INT >= 29) {
            Measured.Value(power.currentThermalStatus)
        } else Measured.Unavailable("Perlu Android 10 ke atas")
        val powerSave: Measured<Boolean> = Measured.Value(power.isPowerSaveMode)
        val lowRam: Measured<Boolean> = Measured.Value(am.isLowRamDevice)
        val perfClass: Measured<Int> = if (Build.VERSION.SDK_INT >= 31) {
            Build.VERSION.MEDIA_PERFORMANCE_CLASS.takeIf { it > 0 }?.let { Measured.Value(it) }
                ?: Measured.Unavailable("Perangkat tidak mendeklarasikan performance class")
        } else Measured.Unavailable("Perlu Android 12 ke atas")

        // Renderer GPU tidak berubah selama proses hidup; hanya hasil sukses yang di-cache agar kegagalan dicoba ulang.
        val gpu: Measured<GpuInfo> = cachedGpu ?: gpuInspector.inspect().also { if (it is Measured.Value) cachedGpu = it }
        val gpuInfo = gpu.valueOrNull()

        val classification = DeviceClassifier.classify(
            ClassifierInput(
                totalRamMb = totalRam.valueOrNull(),
                cpuCores = cpuCores.valueOrNull(),
                vulkanLevel = vulkanLevel,
                glEsMajor = glMajor,
                gpuRendererKnown = gpuInfo != null,
                gpuIsSoftware = gpuInfo?.isSoftwareRenderer == true,
            )
        )

        return DeviceCapabilityReport(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidSdk = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.toList(),
            totalRamMb = totalRam,
            availableRamMb = availRam,
            systemLowMemory = Measured.Value(memInfo.lowMemory),
            cpuCores = cpuCores,
            socModel = soc,
            gpu = gpu,
            glEsVersion = glText,
            vulkanLevel = Measured.Value(vulkanLevel),
            graphicsSupport = graphics,
            displayResolution = resolution,
            refreshRateHz = refresh,
            storageFreeMb = storage,
            thermalStatus = thermal,
            classification = classification,
            measuredAtMillis = System.currentTimeMillis(),
            powerSaveMode = powerSave,
            lowRamDevice = lowRam,
            mediaPerformanceClass = perfClass,
            vulkanApiVersionPacked = vulkanVersion,
        )
    }

    /** Pembacaan RAM ringan (tanpa analisis penuh) untuk pemantauan berkala. Null bila Android tidak melaporkan. */
    fun sampleMemory(nowMillis: Long = System.currentTimeMillis()): MemorySample? {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (mi.totalMem <= 0 || mi.availMem < 0) return null
        val rt = Runtime.getRuntime()
        return MemorySample(
            timeMillis = nowMillis,
            totalMb = mi.totalMem / MB,
            availableMb = mi.availMem / MB,
            systemLowMemory = mi.lowMemory,
            nexoraHeapMb = (rt.totalMemory() - rt.freeMemory()) / MB,
        )
    }

    private companion object {
        const val MB = 1024L * 1024L
    }
}
