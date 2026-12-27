package com.reader.app.data.importer

import java.io.File
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Decode complete quartets in chunks, including SAX inputs split inside a quartet. */
@OptIn(ExperimentalEncodingApi::class)
internal class ImageData(private val book: ConvertedBook) {
    private val pending = StringBuilder()
    private val file = File.createTempFile("embedded", ".bin", book.work)

    fun append(text: String) {
        for (ch in text) {
            if (!ch.isWhitespace()) pending.append(ch)
            if (pending.length == 32768) flush()
        }
    }

    private fun flush() {
        book.check()
        val bytes = Base64.decode(pending.toString())
        require(file.length() + bytes.size <= 16L * 1024 * 1024) { "Embedded image is too large" }
        file.appendBytes(bytes)
        pending.setLength(0)
    }

    fun finish(): String? {
        if (pending.isNotEmpty()) flush()
        val name = book.image(file)
        file.delete()
        return name
    }
}
