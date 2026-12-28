package com.reader.app.data.importer

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

internal fun archive(dir: File, vararg entries: Pair<String, ByteArray>): File {
    val file = File.createTempFile("archive", ".zip", dir)
    ZipOutputStream(file.outputStream()).use { zip ->
        for ((name, bytes) in entries) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(bytes)
            zip.closeEntry()
        }
    }
    return file
}

internal fun ConvertedBook.pageAt(n: Int = 1) = File(root, "ch$n.xhtml").readText()

class ConversionTest {
    @get:Rule val temp = TemporaryFolder()

    private fun convert(data: ByteArray): ConvertedBook {
        val source = temp.newFile().apply { writeBytes(data) }
        return ConvertedBook(temp.newFolder(), computeBookAssetId(source), "A & B").also {
            TextBookImporter.convert(source, it)
        }
    }

    @Test fun detectionAndOriginalIdentity() {
        val file = temp.newFile().apply { writeText("Plain text") }
        assertEquals(BookFormat.TXT, detectFormat("A.TXT", file.readBytes(), file, "application/octet-stream"))
        assertEquals(BookFormat.TXT, detectFormat("A", file.readBytes(), file, "application/octet-stream"))
        assertTrue(runCatching { detectFormat("A.txt", byteArrayOf(0, 3), file, "text/plain") }.isFailure)
        assertTrue(runCatching { detectFormat("A.pdf", file.readBytes(), file, "application/pdf") }.isFailure)
        assertEquals(computeBookAssetId(file), convert(file.readBytes()).id)
        assertEquals(BookFormat.TXT, BookFormat.ebookAt("some/converted-txt.epub"))
        assertEquals(BookFormat.EPUB, BookFormat.ebookAt("some/extracted"))
    }

    @Test fun encodingAndMarkup() {
        val raw = "Crème & <s> €"
        for (cs in listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)) {
            val page = convert(("\uFEFF" + raw).toByteArray(cs)).pageAt()
            assertTrue(page.contains("Crème &amp; &lt;s&gt; €"))
            assertFalse(page.contains('\uFEFF'))
        }
        assertTrue(convert(raw.toByteArray(charset("windows-1252"))).pageAt().contains('€'))
        assertEquals("&lt;&amp;&quot;&apos;😀", xml("<&\"'\u0000\uD800😀"))
    }

    @Test fun headingsPoetryAndHardWraps() {
        val heads = listOf("Chapter 1", "CHAPTER I", "Part Two", "THE END")
        val long = "This prose is long enough to be a hard wrapped line from a book"
        val book = convert(heads.joinToString("\n\n") { "$it\n\n$long\ncontinued.\n\nOne\nTwo" }.toByteArray())
        assertEquals(heads, book.chapters)
        assertTrue(book.pageAt().contains("$long continued."))
        assertTrue(book.pageAt().contains("One<br/>Two"))
        assertEquals(2, convert(("a".repeat(30001) + "\n\nmore").toByteArray()).chapters.size)
    }

    @Test fun mimetypeContainerAndSpineAreReadableXml() {
        val book = convert("Chapter 1\n\nhello\n\nChapter 2\n\nworld".toByteArray())
        val file = EpubWriter.write(book, BookFormat.TXT)
        ZipFile(file).use { zip ->
            val first = zip.entries().nextElement()
            assertEquals("mimetype", first.name)
            assertEquals(ZipEntry.STORED, first.method)
            assertEquals("application/epub+zip", zip.getInputStream(first).bufferedReader().readText())
            val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            fun parse(path: String) = zip.getInputStream(zip.getEntry(path)).use { parser.parse(it) }
            val packagePath = parse("META-INF/container.xml").getElementsByTagName("rootfile")
                .item(0).attributes.getNamedItem("full-path").nodeValue
            val opf = parse(packagePath)
            val refs = opf.getElementsByTagName("itemref")
            assertEquals(2, refs.length)
            val items = opf.getElementsByTagName("item")
            for (i in 0 until refs.length) {
                val ref = refs.item(i).attributes.getNamedItem("idref").nodeValue
                val item = (0 until items.length).map { items.item(it).attributes }.single { it.getNamedItem("id").nodeValue == ref }
                assertEquals("html", parse(item.getNamedItem("href").nodeValue).documentElement.localName)
            }
            parse("nav.xhtml")
            parse("toc.ncx")
        }
    }

    @Test fun activeContentIsDiscarded() {
        val book = convert("Safe".toByteArray())
        val result = HtmlSanitizer.clean("""<script>LibreBridge.bad()</script><style>@import url(bad)</style>
            <iframe srcdoc="bad"></iframe><object>bad</object><embed src="bad"><form>bad</form>
            <p onclick="bad"><a href="jav&#x61;script:bad">OK</a><img src="file:///bad" alt="alt"/></p>""", book)
        assertFalse(result.contains("bad"))
        assertTrue(result.contains("OK</a>alt"))
    }

    @Test fun unsafePathsAndArchiveLimitsAreRejected() {
        val payload = ByteArray(32)
        for (bad in listOf("../name", "/root", "dir/../name", "C:/file", "a\\b")) {
            val zip = archive(temp.root, bad to payload)
            assertTrue(runCatching { SafeZipReader(zip, temp.newFolder()) }.isFailure)
        }
        val zip = archive(temp.root, "a" to payload, "b" to payload)
        assertTrue(runCatching { SafeZipReader(zip, temp.newFolder(), maxEntries = 1) }.isFailure)
        assertTrue(runCatching { SafeZipReader(zip, temp.newFolder(), maxEntry = 31) }.isFailure)
        assertTrue(runCatching { SafeZipReader(zip, temp.newFolder(), maxTotal = 63) }.isFailure)
    }

    @Test fun cancelledWriteRemovesPartialArchive() {
        var cancel = false
        val book = ConvertedBook(temp.newFolder(), "id", "Book") { if (cancel) throw kotlinx.coroutines.CancellationException() }
        book.chapter("One", "<p>Text</p>")
        cancel = true
        assertTrue(runCatching { EpubWriter.write(book, BookFormat.TXT) }.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        assertFalse(File(book.dir, "book.part").exists())
        assertFalse(File(book.dir, BookFormat.TXT.readingName).exists())
    }
}
