package com.nexora.bedrocklite.profiles

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

interface ProfileStore {
    /** Null bila belum ada berkas. */
    @Throws(IOException::class) fun read(): String?
    @Throws(IOException::class) fun write(text: String)
    @Throws(IOException::class) fun backupCorrupt(text: String)
}

/** Penyimpanan berkas dengan tulis-ke-temp lalu pindah (atomik bila didukung) agar tidak setengah tertulis. */
class FileProfileStore(private val dir: File, private val name: String = "profiles.json") : ProfileStore {
    private val file get() = File(dir, name)

    override fun read(): String? = if (file.exists()) file.readText(Charsets.UTF_8) else null

    override fun write(text: String) {
        dir.mkdirs()
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    override fun backupCorrupt(text: String) {
        dir.mkdirs()
        File(dir, "$name.corrupt").writeText(text, Charsets.UTF_8)
    }
}

object ProfileIo {
    /** Membaca stream teks UTF-8 dengan batas ukuran agar berkas impor raksasa tidak memenuhi memori. */
    @Throws(IOException::class)
    fun readLimited(input: InputStream, maxBytes: Int): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IOException("Berkas terlalu besar")
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }
}
