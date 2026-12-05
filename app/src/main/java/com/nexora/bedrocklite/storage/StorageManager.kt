package com.nexora.bedrocklite.storage

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Area penyimpanan MILIK NEXORA saja. Data Minecraft (dunia, data pemain, pembelian marketplace) tidak pernah
 * dipindai atau dihapus oleh kelas ini: yang dikelola hanya filesDir dan cacheDir aplikasi Nexora.
 */
enum class StorageArea { CONFIG, LOGS, CACHE, BACKUPS }

data class StorageEntry(val area: StorageArea, val bytes: Long, val fileCount: Int, val deletable: Boolean)

enum class StorageWarning { UNKNOWN, OK, LOW, CRITICAL }

data class StorageReport(
    val entries: List<StorageEntry>,
    val deviceFreeBytes: Long?,
    val deviceTotalBytes: Long?,
    val warning: StorageWarning,
) {
    val nexoraTotalBytes: Long get() = entries.sumOf { it.bytes }
    val reclaimableBytes: Long get() = entries.filter { it.deletable }.sumOf { it.bytes }
}

data class CleanResult(val deletedFiles: Int, val freedBytes: Long, val failedFiles: Int)

object StorageMath {
    const val LOW_BYTES = 500L * 1024 * 1024
    const val CRITICAL_BYTES = 200L * 1024 * 1024

    fun warning(freeBytes: Long?): StorageWarning = when {
        freeBytes == null || freeBytes < 0 -> StorageWarning.UNKNOWN
        freeBytes < CRITICAL_BYTES -> StorageWarning.CRITICAL
        freeBytes < LOW_BYTES -> StorageWarning.LOW
        else -> StorageWarning.OK
    }

    /** Ukuran total dan jumlah berkas biasa di bawah [root]. Symlink tidak pernah diikuti. */
    fun sizeOf(root: File): Pair<Long, Int> {
        var bytes = 0L
        var count = 0
        fun walk(p: Path) {
            if (Files.isSymbolicLink(p)) return
            if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    Files.newDirectoryStream(p).use { stream -> stream.forEach { walk(it) } }
                } catch (e: IOException) {
                    // Direktori tidak terbaca: dilewati.
                }
            } else if (Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
                bytes += try { Files.size(p) } catch (e: IOException) { 0L }
                count++
            }
        }
        if (root.exists()) walk(root.toPath())
        return bytes to count
    }
}

class NexoraStorageManager(private val filesDir: File, private val cacheDir: File) {
    private val logsDir get() = File(filesDir, LOGS_DIR)

    private fun isBackup(f: File) = f.isFile && (f.name.endsWith(".corrupt") || f.name.endsWith(".tmp"))

    fun analyze(deviceFreeBytes: Long?, deviceTotalBytes: Long?): StorageReport {
        val top = filesDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val config = top.filter { !isBackup(it) }
        val backups = top.filter { isBackup(it) }
        val (logBytes, logCount) = StorageMath.sizeOf(logsDir)
        val (cacheBytes, cacheCount) = StorageMath.sizeOf(cacheDir)
        return StorageReport(
            entries = listOf(
                StorageEntry(StorageArea.CONFIG, config.sumOf { it.length() }, config.size, deletable = false),
                StorageEntry(StorageArea.LOGS, logBytes, logCount, deletable = true),
                StorageEntry(StorageArea.CACHE, cacheBytes, cacheCount, deletable = true),
                StorageEntry(StorageArea.BACKUPS, backups.sumOf { it.length() }, backups.size, deletable = true),
            ),
            deviceFreeBytes = deviceFreeBytes,
            deviceTotalBytes = deviceTotalBytes,
            warning = StorageMath.warning(deviceFreeBytes),
        )
    }

    /**
     * Menghapus isi area yang boleh dibersihkan. CONFIG tidak pernah dihapus (diabaikan). UI wajib meminta
     * konfirmasi sebelum memanggil ini. Hanya menyentuh filesDir/cacheDir Nexora; symlink hanya dihapus sebagai
     * link-nya sendiri, targetnya tidak pernah disentuh.
     */
    fun clean(areas: Set<StorageArea>): CleanResult {
        val acc = Acc()
        if (StorageArea.CACHE in areas) deleteChildren(cacheDir, acc) { true }
        if (StorageArea.LOGS in areas) deleteChildren(logsDir, acc) { true }
        if (StorageArea.BACKUPS in areas) deleteChildren(filesDir, acc) { isBackup(it) }
        return CleanResult(acc.deleted, acc.freed, acc.failed)
    }

    private class Acc { var deleted = 0; var freed = 0L; var failed = 0 }

    private fun deleteChildren(root: File, acc: Acc, filter: (File) -> Boolean) {
        val children = root.listFiles() ?: return
        children.filter(filter).forEach { deleteTree(it.toPath(), acc) }
    }

    private fun deleteTree(path: Path, acc: Acc) {
        if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            val size = if (Files.isSymbolicLink(path)) 0L else try { Files.size(path) } catch (e: IOException) { 0L }
            try {
                Files.delete(path)
                acc.deleted++
                acc.freed += size
            } catch (e: IOException) {
                acc.failed++
            }
            return
        }
        try {
            Files.newDirectoryStream(path).use { s -> s.forEach { deleteTree(it, acc) } }
            Files.delete(path)
        } catch (e: IOException) {
            acc.failed++
        }
    }

    companion object {
        const val LOGS_DIR = "logs"
    }
}
