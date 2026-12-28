package com.reader.app.data.importer

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** No archive-controlled name becomes a disk path. */
internal class SafeZipReader(
    source: File,
    work: File,
    maxEntries: Int = 10_000,
    maxEntry: Long = 64L * 1024 * 1024,
    maxTotal: Long = 256L * 1024 * 1024,
    check: () -> Unit = {},
) {
    val files = linkedMapOf<String, File>()

    init {
        val names = hashSetOf<String>()
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        ZipFile(source).use { zip ->
            require(zip.size() in 1..maxEntries) { "Empty archive or too many entries" }
            for (entry in zip.entries()) {
                check()
                val name = entry.name.removeSuffix("/")
                require(name.split('/').none { it.isBlank() || it == ".." || it == "." } &&
                    name.none { it == '\\' || it == ':' || it.isISOControl() } && names.add(name)) {
                    "Unsafe or duplicate archive path"
                }
                if (entry.isDirectory) {
                    require(entry.size == 0L) { "Invalid directory entry" }
                    continue
                }
                require(entry.size in 0..maxEntry && entry.size <= maxTotal - total) { "Archive is too large" }
                val file = File(work, "entry-${files.size}")
                val crc = CRC32()
                var size = 0L
                zip.getInputStream(entry).use { input ->
                    file.outputStream().use { output ->
                        while (true) {
                            check()
                            val n = input.read(buffer)
                            if (n < 0) break
                            size += n
                            total += n
                            require(size <= maxEntry && total <= maxTotal) { "Archive is too large" }
                            crc.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                        }
                    }
                }
                require(size == entry.size && crc.value == entry.crc) { "Damaged archive entry" }
                files[name] = file
            }
        }
    }
}
