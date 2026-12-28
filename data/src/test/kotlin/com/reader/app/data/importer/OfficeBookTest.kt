package com.reader.app.data.importer

import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
class OfficeBookTest {
    @get:Rule val temp = TemporaryFolder()
    private val image = kotlin.io.encoding.Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aPmQAAAAASUVORK5CYII=")

    private fun convert(source: File, format: BookFormat, importer: BookFormatImporter): ConvertedBook {
        assertEquals(format, detectFormat("document", source.readBytes(), source, "application/octet-stream"))
        val book = ConvertedBook(temp.newFolder(), "id", "Original")
        importer.convert(source, book)
        ZipFile(EpubWriter.write(book, format)).use { epub ->
            val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            for (entry in epub.entries()) {
                if (entry.name.substringAfterLast('.') in setOf("xhtml", "xml", "opf", "ncx")) {
                    epub.getInputStream(entry).use { parser.parse(it) }
                }
            }
        }
        assertEquals("Title", book.title)
        assertEquals("Writer", book.author)
        return book
    }

    @Test fun wordRelationshipsHeadingsAndDeletions() {
        val source = archive(temp.root,
            "docProps/core.xml" to "<properties><title>Title</title><creator>Writer</creator></properties>".toByteArray(),
            "word/_rels/document.xml.rels" to """<Relationships><Relationship Id="image" Target="media/image.png"/>
                <Relationship Id="link" Target="https://example.org/"/></Relationships>""".toByteArray(),
            "word/media/image.png" to image,
            "word/document.xml" to """<w:document xmlns:w="urn:word" xmlns:r="urn:relationships"><w:body>
              <w:p><w:pPr><w:pStyle w:val="Heading2"/></w:pPr><w:r><w:t>One</w:t></w:r></w:p>
              <w:p><w:hyperlink r:id="link"><w:r><w:rPr><w:b/><w:i/><w:u/></w:rPr><w:t>Look</w:t></w:r></w:hyperlink>
              <w:del><w:r><w:t>deleted</w:t></w:r></w:del><w:r><w:blip r:embed="image"/></w:r></w:p>
              <w:p><w:pPr><w:numPr/></w:pPr><w:r><w:t>Item</w:t></w:r></w:p>
              <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
              <w:p><w:pStyle w:val="Heading2"/><w:r><w:t>Two</w:t></w:r></w:p>
            </w:body></w:document>""".toByteArray())
        val book = convert(source, BookFormat.DOCX, DocxBookImporter)
        assertEquals(listOf("One", "Two"), book.chapters)
        val page = book.pageAt()
        for (part in listOf("<b>", "<i>", "<u>", "<li>", "<table>", "Cell", "img0.png", "https://example.org/")) {
            assertTrue(page, part in page)
        }
        assertFalse("deleted" in page)
    }

    @Test fun odtImportsStylesListsAndPictures() {
        val source = archive(temp.root,
            "meta.xml" to "<meta><title>Title</title><initial-creator>Writer</initial-creator></meta>".toByteArray(),
            "Pictures/a.png" to image,
            "content.xml" to """<document-content xmlns:t="urn:text"><style name="s"><text-properties font-weight="bold" font-style="italic"/></style>
              <body><t:text><t:h outline-level="1">First</t:h>
              <t:p><t:span style-name="s">Look</t:span><image href="Pictures/a.png"/></t:p>
              <list><list-item><t:p>item</t:p></list-item></list>
              <table><table-row><table-cell><t:p>Cell</t:p></table-cell></table-row></table>
              </t:text></body></document-content>""".toByteArray())
        val page = convert(source, BookFormat.ODT, OdtBookImporter).pageAt()
        for (part in listOf("<b>", "<i>", "<li>", "Cell", "img0.png")) assertTrue(page, part in page)
    }

    @Test fun rejectsDamagedAndMislabeledDocuments() {
        val file = temp.newFile().apply { writeText("""{\rtf1\ansi missing closing brace""") }
        val zip = archive(temp.root, "content.xml" to "<wrong/>".toByteArray())
        assertTrue(runCatching { detectFormat("file.docx", zip.readBytes(), zip, null) }.isFailure)
        assertTrue(runCatching { detectFormat("file.odt", file.readBytes(), file, null) }.isFailure)
        for ((source, converter) in listOf(zip to OdtBookImporter, file to RtfBookImporter)) {
            val book = ConvertedBook(temp.newFolder(), "id", "Fallback")
            assertTrue(runCatching { converter.convert(source, book) }.isFailure)
            assertTrue(book.dir.listFiles().orEmpty().none { it.extension == "epub" || it.extension == "part" })
        }
    }

    @Test fun rtfGroupsEncodingAndBinary() {
        val source = temp.newFile().apply {
            writeText("""{\rtf1\ansi\ansicpg1251{\info{\title Title}{\author Writer}}{\fonttbl hidden}
              {\b Bold} {\i Italic} {\ul Underline}\par \u9731? \'cf\'f0{\pict\bin3 {}x}}""")
        }
        val page = convert(source, BookFormat.RTF, RtfBookImporter).pageAt()
        for (part in listOf("<b>Bold</b>", "<i>Italic</i>", "<u>Underline</u>", "☃ Пр", "</p>")) assertTrue(page, part in page)
        assertFalse("hidden" in page)
        assertFalse("?" in page)
    }
}
