package com.nexora.bedrocklite.resources

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.nexora.bedrocklite.compat.MINECRAFT_PACKAGE
import com.nexora.bedrocklite.device.Measured
import java.io.FileNotFoundException
import java.io.IOException

data class ScanResult(val packs: List<DiscoveredPack>, val ignoredItems: Int, val error: String?)

/**
 * Memindai folder yang DIPILIH pengguna lewat Storage Access Framework. Hanya membaca anak-anak langsung folder itu
 * (dan satu tingkat di dalam folder pack). Tidak ada akses ke lokasi lain, tidak ada penulisan, tidak menyentuh data Minecraft.
 */
class SafPackScanner(private val resolver: ContentResolver) {
    private class Child(val docId: String, val name: String, val mime: String?, val size: Long?, val modified: Long?) {
        val isDir get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
    }

    fun scan(treeUri: Uri): ScanResult {
        val rootId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (e: IllegalArgumentException) {
            return ScanResult(emptyList(), 0, "Folder tidak valid")
        }
        val items = try {
            children(treeUri, rootId)
        } catch (e: SecurityException) {
            return ScanResult(emptyList(), 0, "Izin folder hilang. Pilih folder lagi.")
        } catch (e: IOException) {
            return ScanResult(emptyList(), 0, "Folder tidak bisa dibaca")
        }
        var ignored = 0
        val packs = mutableListOf<DiscoveredPack>()
        for (c in items.take(MAX_CHILDREN)) {
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.docId)
            val pack = when {
                c.isDir -> scanDirectory(treeUri, c, uri)
                c.name.endsWith(".mcpack", true) || c.name.endsWith(".zip", true) -> scanArchive(c, uri)
                else -> null
            }
            if (pack == null) ignored++ else packs += pack
        }
        if (items.size > MAX_CHILDREN) ignored += items.size - MAX_CHILDREN
        return ScanResult(packs, ignored, null)
    }

    private fun scanArchive(c: Child, uri: Uri): DiscoveredPack {
        val stream = try {
            resolver.openInputStream(uri)
        } catch (e: FileNotFoundException) { null } catch (e: SecurityException) { null }
        stream ?: return failed(c, uri, "Berkas tidak bisa dibuka")
        val inspection = stream.use { ZipPackInspector.inspect(it) }.getOrElse {
            return failed(c, uri, "Arsip tidak valid atau rusak")
        }
        val note = if (inspection.truncated) "Pack besar: pemindaian dibatasi, info bisa tidak lengkap" else null
        val text = inspection.manifestText
            ?: return failed(c, uri, if (inspection.manifestTooLarge) "manifest.json terlalu besar" else "manifest.json tidak ditemukan", note)
        val manifest = PackManifestParser.parse(text).getOrElse { return failed(c, uri, "manifest.json tidak valid", note) }
        val resolution = TextureResolution.estimate(inspection.textureWidths)
        return DiscoveredPack(
            uri.toString(), c.name, false, c.size, c.modified,
            Measured.Value(manifest),
            resolution?.let { Measured.Value(it) } ?: Measured.Unavailable("Sampel tekstur blok tidak cukup"),
            note,
        )
    }

    private fun scanDirectory(treeUri: Uri, c: Child, uri: Uri): DiscoveredPack? {
        val inner = try { children(treeUri, c.docId) } catch (e: Exception) { return null }
        val manifestChild = inner.take(MAX_INNER).firstOrNull { it.name == "manifest.json" && !it.isDir } ?: return null
        val manifestUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, manifestChild.docId)
        val text = try {
            resolver.openInputStream(manifestUri)?.use { s ->
                val bytes = s.readBytes(PackManifestParser.MAX_BYTES + 1)
                if (bytes.size > PackManifestParser.MAX_BYTES) null else String(bytes, Charsets.UTF_8)
            }
        } catch (e: IOException) { null } catch (e: SecurityException) { null }
        text ?: return failed(c, uri, "manifest.json tidak terbaca")
        val manifest = PackManifestParser.parse(text).getOrElse { return failed(c, uri, "manifest.json tidak valid") }
        return DiscoveredPack(
            uri.toString(), c.name, true, null, c.modified,
            Measured.Value(manifest),
            Measured.Unavailable("Resolusi tidak dipindai untuk folder pack"),
        )
    }

    private fun failed(c: Child, uri: Uri, reason: String, note: String? = null) = DiscoveredPack(
        uri.toString(), c.name, c.isDir, c.size, c.modified,
        Measured.Unavailable(reason), Measured.Unavailable(reason), note,
    )

    private fun children(treeUri: Uri, parentId: String): List<Child> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val out = mutableListOf<Child>()
        resolver.query(childrenUri, cols, null, null, null)?.use { c ->
            while (c.moveToNext() && out.size < MAX_CHILDREN + 1) {
                out += Child(
                    c.getString(0), c.getString(1) ?: continue, c.getString(2),
                    if (c.isNull(3)) null else c.getLong(3),
                    if (c.isNull(4)) null else c.getLong(4),
                )
            }
        }
        return out
    }

    private fun java.io.InputStream.readBytes(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < max) {
            val n = read(buf, 0, minOf(buf.size, max - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    /** Hapus file/folder pack yang dipilih pengguna. Pemanggil WAJIB sudah mendapat konfirmasi eksplisit. */
    fun delete(docUri: Uri): Boolean = try {
        DocumentsContract.deleteDocument(resolver, docUri)
    } catch (e: FileNotFoundException) { false } catch (e: SecurityException) { false }

    companion object {
        const val MAX_CHILDREN = 300
        const val MAX_INNER = 100

        /**
         * Impor lewat mekanisme yang didukung: membuka berkas .mcpack dengan Minecraft resmi. Nexora tidak menyalin
         * atau mengubah apa pun; apakah Minecraft menerima URI ini ditentukan Minecraft sendiri.
         */
        fun importIntent(docUri: Uri): Intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(docUri, "application/octet-stream")
            .setPackage(MINECRAFT_PACKAGE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
