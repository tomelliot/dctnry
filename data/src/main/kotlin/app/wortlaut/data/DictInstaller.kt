package app.wortlaut.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * The dictionary ships uncompressed in the APK and is copied to internal storage once per
 * dictionary build (framework SQLite cannot open a file at an offset inside an APK).
 * The copy is a kernel-side transfer from the asset's file descriptor; later launches only stat a file.
 */
object DictInstaller {
    private const val ASSET = "dict.db"

    fun dbFile(context: Context): File = File(context.noBackupFilesDir, "dict-${DictStamp.HASH}.db")

    /** True when this build's dictionary is already in place (no first-run copy needed). */
    fun isInstalled(context: Context): Boolean = dbFile(context).length() == DictStamp.SIZE

    /** Returns the installed DB file, copying it out of the APK if this build's copy is missing. */
    fun ensureInstalled(context: Context): File {
        val target = dbFile(context)
        if (target.length() == DictStamp.SIZE) return target

        val dir = target.parentFile!!
        dir.listFiles { f -> f.name.startsWith("dict-") }?.forEach { it.delete() }
        val tmp = File(dir, "dict-${DictStamp.HASH}.tmp")
        try {
            context.assets.openFd(ASSET).use { afd ->
                afd.createInputStream().channel.use { src ->
                    FileOutputStream(tmp).channel.use { dst ->
                        var pos = 0L
                        val size = afd.length
                        while (pos < size) pos += dst.transferFrom(src, pos, size - pos)
                        dst.force(false)
                    }
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            // Asset was compressed after all (should not happen with noCompress): plain stream copy.
            context.assets.open(ASSET).use { src -> FileOutputStream(tmp).use { src.copyTo(it, 1 shl 16) } }
        }
        check(tmp.renameTo(target)) { "could not move dictionary into place" }
        return target
    }
}
