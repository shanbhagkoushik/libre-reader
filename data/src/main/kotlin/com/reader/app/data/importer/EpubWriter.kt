package com.reader.app.data.importer

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun xml(raw: String): String = buildString {
    var i = 0
    while (i < raw.length) {
        val c = raw.codePointAt(i)
        i += Character.charCount(c)
        when (c) {
            38 -> append("&amp;")
            60 -> append("&lt;")
            62 -> append("&gt;")
            34 -> append("&quot;")
            39 -> append("&apos;")
            9, 10, 13, in 32..0xd7ff, in 0xe000..0xfffd, in 0x10000..0x10ffff -> appendCodePoint(c)
        }
    }
}

internal class ConvertedBook(
    val dir: File,
    val id: String,
    var title: String,
    val check: () -> Unit = {},
) {
    var author = ""
    var language = "und"
    var description = ""
    var series = ""
    var sequence = ""
    var cover: String? = null
    val root = File(dir, "extracted").apply { mkdirs() }
    val work = File(dir, "work").apply { mkdirs() }
    val chapters = mutableListOf<String>()
    val images = linkedMapOf<String, String>()
    private var bytes = 0L

    /** Keep external links in the portable EPUB, but never navigate the bridge-enabled
     * reader to an external document. Show the destination as selectable text there. */
    fun prepareReaderCopy() {
        val link = Regex("""<a([^>]*) href="(https?://[^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        for (i in 1..chapters.size) {
            check()
            val file = File(root, "ch$i.xhtml")
            val page = file.readText()
            if ("<a " in page) file.writeText(link.replace(page) {
                "<span${it.groupValues[1]}>${it.groupValues[3]} (${it.groupValues[2]})</span>"
            })
        }
    }

    fun chapter(label: String, body: String) {
        check()
        if (body.isBlank()) return
        require(chapters.size < 10000 && body.length <= 4_000_000) { "Chapter too large or too many chapters" }
        val heading = label.trim().take(500).ifBlank { "Chapter ${chapters.size + 1}" }
        val content = HtmlSanitizer.clean(body, this)
        if (content.isBlank()) return
        chapters.add(heading)
        val document = page(heading, content)
        bytes += document.toByteArray().size
        require(bytes <= 256L * 1024 * 1024) { "Converted book is too large" }
        File(root, "ch${chapters.size}.xhtml").writeText(document)
    }

    fun page(label: String, content: String) = """
        <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
        <head><title>${xml(label)}</title><link rel="stylesheet" type="text/css" href="style.css" /></head>
        <body>$content</body></html>
    """.trimIndent()

    fun image(file: File): String? {
        check()
        require(file.length() <= 16L * 1024 * 1024) { "Embedded image is too large" }
        val head = ByteArray(12)
        if (file.inputStream().use { it.read(head) } < head.size) return null
        val signature = head.toString(Charsets.ISO_8859_1)
        val type = when {
            signature.startsWith("\u0089PNG\r\n\u001a\n") -> "png"
            signature.startsWith("\u00ff\u00d8\u00ff") -> "jpeg"
            signature.startsWith("GIF89a") || signature.startsWith("GIF87a") -> "gif"
            else -> return null
        }
        bytes += file.length()
        require(images.size < 5000 && bytes <= 256L * 1024 * 1024) { "Too many embedded images" }
        val name = "img${images.size}.$type"
        file.copyTo(File(root, name))
        images[name] = "image/$type"
        return name
    }
}

internal object EpubWriter {
    fun write(book: ConvertedBook, format: BookFormat): File = with(book) {
        require(chapters.isNotEmpty()) { "No readable content found" }
        val numbers = 1..chapters.size
        val modified = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val uid = xml("urn:sha256:$id")
        val name = xml(title.ifBlank { "Untitled" })
        val mime = "application/epub+zip".toByteArray()
        File(root, "mimetype").writeBytes(mime)
        File(root, "META-INF").mkdirs()
        File(root, "META-INF/container.xml").writeText("""
            <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
            <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
            </container>
        """.trimIndent())
        File(root, "style.css").writeText("img{max-width:100%;height:auto} pre{white-space:pre-wrap} code,pre{font-family:monospace} table{border-collapse:collapse}")
        val toc = numbers.joinToString("") { """<li><a href="ch$it.xhtml">${xml(chapters[it-1])}</a></li>""" }
        File(root, "nav.xhtml").writeText(page("Contents", """<nav epub:type="toc"><ol>$toc</ol></nav>"""))
        val points = numbers.joinToString("") {
            """<navPoint id="p$it" playOrder="$it"><navLabel><text>${xml(chapters[it-1])}</text></navLabel><content src="ch$it.xhtml"/></navPoint>"""
        }
        File(root, "toc.ncx").writeText("""
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
            <head><meta name="dtb:uid" content="$uid"/><meta name="dtb:depth" content="1"/>
            <meta name="dtb:totalPageCount" content="0"/><meta name="dtb:maxPageNumber" content="0"/></head>
            <docTitle><text>$name</text></docTitle><navMap>$points</navMap></ncx>
        """.trimIndent())
        File(root, "content.opf").writeText(buildString {
            append("""<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">""")
            append("""<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="uid">$uid</dc:identifier>""")
            append("<dc:title>$name</dc:title><dc:language>${xml(language)}</dc:language>")
            if (author.isNotBlank()) append("<dc:creator>${xml(author)}</dc:creator>")
            if (description.isNotBlank()) append("<dc:description>${xml(description)}</dc:description>")
            if (series.isNotBlank()) {
                append("""<meta property="belongs-to-collection" id="series">${xml(series)}</meta>""")
                append("""<meta refines="#series" property="collection-type">series</meta>""")
                sequence.toDoubleOrNull()?.let { append("""<meta refines="#series" property="group-position">$it</meta>""") }
            }
            append("""<meta property="dcterms:modified">$modified</meta></metadata><manifest>""")
            append("""<item id="nav" properties="nav" href="nav.xhtml" media-type="application/xhtml+xml"/>""")
            append("""<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>""")
            append("""<item id="css" href="style.css" media-type="text/css"/>""")
            for (i in numbers) append("""<item id="c$i" href="ch$i.xhtml" media-type="application/xhtml+xml"/>""")
            images.forEach { (path, type) ->
                val property = if (path == cover) """ properties="cover-image"""" else ""
                append("""<item id="$path" href="$path" media-type="$type"$property/>""")
            }
            append("""</manifest><spine toc="ncx">""")
            for (i in numbers) append("""<itemref idref="c$i"/>""")
            append("</spine></package>")
        })
        val target = File(dir, format.readingName)
        val partial = File(dir, "book.part")
        try {
            ZipOutputStream(partial.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = mime.size.toLong()
                    compressedSize = size
                    crc = CRC32().apply { update(mime) }.value
                })
                zip.write(mime)
                zip.closeEntry()
                val buffer = ByteArray(32768)
                for (file in root.walkTopDown().filter { it.isFile && it.name != "mimetype" }) {
                    zip.putNextEntry(ZipEntry(file.relativeTo(root).invariantSeparatorsPath))
                    file.inputStream().use { input ->
                        while (true) {
                            check()
                            val n = input.read(buffer)
                            if (n < 0) break
                            zip.write(buffer, 0, n)
                        }
                    }
                    zip.closeEntry()
                }
            }
            require(partial.renameTo(target)) { "Could not save EPUB" }
            target
        } finally {
            partial.delete()
        }
    }
}
