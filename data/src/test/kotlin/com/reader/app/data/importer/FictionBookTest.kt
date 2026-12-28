package com.reader.app.data.importer

import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FictionBookTest {
    @get:Rule val temp = TemporaryFolder()

    private val document = """<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
      <description><title-info><book-title>Story</book-title><author><first-name>A</first-name><last-name>Writer</last-name></author>
      <lang>fr</lang><annotation><p>Summary</p></annotation><sequence name="Volume" number="2"/>
      <coverpage><image l:href="#cover"/></coverpage></title-info></description>
      <body><section><title><p>First</p></title><p>A <emphasis>word</emphasis><a type="note" l:href="#n">1</a></p>
      <image l:href="#cover"/><section><title><p>Next</p></title><poem><stanza><v>Verse</v></stanza></poem></section></section></body>
      <body name="notes"><section id="n"><p>Note text</p></section></body>
      <binary id="cover" content-type="image/png">iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aPmQAAAAASUVORK5CYII=</binary>
      </FictionBook>"""

    @Test fun zippedAndPlainResolveForwardReferences() {
        val bytes = document.toByteArray()
        val plain = temp.newFile().apply { writeBytes(bytes) }
        val zip = archive(temp.root, "folder/book.fb2" to bytes)
        for (source in listOf(plain, zip)) {
            val format = detectFormat(source.name, source.readBytes(), source, "application/octet-stream")
            assertEquals(if (source == plain) BookFormat.FB2 else BookFormat.FBZ, format)
            val book = ConvertedBook(temp.newFolder(), "id", "Fallback")
            Fb2BookImporter.convert(source, book)
            assertEquals(listOf("First", "Next"), book.chapters)
            assertEquals("A Writer", book.author)
            assertEquals("fr", book.language)
            assertEquals("Summary", book.description)
            assertEquals("Volume", book.series)
            assertEquals("2", book.sequence)
            assertTrue(book.pageAt().contains("<em>word</em>"))
            assertTrue(book.pageAt().contains("href=\"#note1\""))
            assertTrue(book.pageAt().contains("Note text"))
            assertTrue(book.pageAt(2).contains("Verse"))
            assertTrue(File(book.root, checkNotNull(book.cover)).isFile)
            ZipFile(EpubWriter.write(book, format)).use { epub ->
                val opf = epub.getInputStream(epub.getEntry("content.opf")).bufferedReader().readText()
                assertTrue(opf.contains("properties=\"cover-image\""))
            }
        }
    }

    @Test fun compoundExtensionAndFakeArchives() {
        assertEquals(BookFormat.FBZ, BookFormat.fromName("Story.FB2.ZIP"))
        val fake = temp.newFile().apply { writeText("Not an archive") }
        for (name in listOf("fake.fbz", "fake.zip")) {
            assertTrue(runCatching { detectFormat(name, fake.readBytes(), fake, "application/zip") }.isFailure)
        }
    }

    @Test fun rejectsDoctypesAndMultipleBooks() {
        val doc = temp.newFile().apply { writeText("<!DOCTYPE FictionBook [<!ENTITY a 'unsafe'>]>" + document) }
        val zip = archive(temp.root, "a.fb2" to document.toByteArray(), "b.fb2" to document.toByteArray())
        for (source in listOf(doc, zip)) {
            val book = ConvertedBook(temp.newFolder(), "id", "Title")
            assertTrue(runCatching { Fb2BookImporter.convert(source, book) }.isFailure)
        }
    }
}
