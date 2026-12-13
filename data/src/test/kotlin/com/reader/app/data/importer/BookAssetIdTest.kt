package com.reader.app.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

class BookAssetIdTest {

    @Test
    fun assetIdIncludesBytesBeyondTheFormerHeaderWindow() {
        val first = File.createTempFile("book-id-first", ".epub")
        val second = File.createTempFile("book-id-second", ".epub")
        try {
            val sharedPrefix = ByteArray(64 * 1024 + 128) { 0x41 }
            first.writeBytes(sharedPrefix + byteArrayOf(0x01))
            second.writeBytes(sharedPrefix + byteArrayOf(0x02))

            assertNotEquals(computeBookAssetId(first), computeBookAssetId(second))
            assertEquals(64, computeBookAssetId(first).length)
        } finally {
            first.delete()
            second.delete()
        }
    }
}
