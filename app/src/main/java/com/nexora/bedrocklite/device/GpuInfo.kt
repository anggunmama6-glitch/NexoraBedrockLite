package com.nexora.bedrocklite.device

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20

/** String persis dari driver grafis (hasil query GL), bukan tebakan. */
data class GpuInfo(
    val renderer: String,
    val vendor: String?,
    val glVersion: String?,
    /** Terdeteksi dari string renderer (mis. SwiftShader/llvmpipe), bukan dari spesifikasi hardware. */
    val isSoftwareRenderer: Boolean,
)

object GpuInfoParser {
    private const val MAX_LEN = 120
    private val SOFTWARE_MARKERS = listOf("swiftshader", "llvmpipe", "softpipe", "software rasterizer")

    /** Null/kosong = tidak tersedia. Tidak ada nama GPU yang ditebak atau ditambahkan. */
    fun parse(renderer: String?, vendor: String?, version: String?): Measured<GpuInfo> {
        val r = renderer?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } }
            ?: return Measured.Unavailable("Driver tidak melaporkan renderer GL")
        val lower = r.lowercase()
        return Measured.Value(
            GpuInfo(
                renderer = r,
                vendor = vendor?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } },
                glVersion = version?.trim()?.take(MAX_LEN)?.takeIf { it.isNotEmpty() && it.none { c -> c.isISOControl() } },
                isSoftwareRenderer = SOFTWARE_MARKERS.any { it in lower },
            )
        )
    }
}

/**
 * Membaca GL_RENDERER/GL_VENDOR lewat konteks OpenGL ES 2 off-screen (pbuffer 1x1).
 * WAJIB dipanggil dari thread latar: konteks EGL terikat ke thread pemanggil dan semua resource
 * dibuat serta dilepas di dalam satu panggilan. Gagal di langkah mana pun = Unavailable dengan alasan.
 */
class EglGpuInspector {
    fun inspect(): Measured<GpuInfo> {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        var initialized = false
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return Measured.Unavailable("EGL display tidak tersedia")

            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                return Measured.Unavailable("eglInitialize gagal (kode ${EGL14.eglGetError()})")
            }
            initialized = true

            val configAttrs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, count, 0) || count[0] < 1 || configs[0] == null) {
                return Measured.Unavailable("Tidak ada konfigurasi EGL OpenGL ES 2 yang cocok")
            }
            val config = configs[0]

            context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            if (context == EGL14.EGL_NO_CONTEXT) {
                return Measured.Unavailable("eglCreateContext gagal (kode ${EGL14.eglGetError()})")
            }
            surface = EGL14.eglCreatePbufferSurface(
                display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
            )
            if (surface == EGL14.EGL_NO_SURFACE) {
                return Measured.Unavailable("eglCreatePbufferSurface gagal (kode ${EGL14.eglGetError()})")
            }
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                return Measured.Unavailable("eglMakeCurrent gagal (kode ${EGL14.eglGetError()})")
            }
            return GpuInfoParser.parse(
                GLES20.glGetString(GLES20.GL_RENDERER),
                GLES20.glGetString(GLES20.GL_VENDOR),
                GLES20.glGetString(GLES20.GL_VERSION),
            )
        } catch (e: RuntimeException) {
            return Measured.Unavailable("Inspeksi grafis gagal: ${e.javaClass.simpleName}")
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY && initialized) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }
}
