package com.reader.app.data.importer

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebBookTest {
    @get:Rule val temp = TemporaryFolder()

    private fun convert(text: String, converter: BookFormatImporter): ConvertedBook {
        val source = temp.newFile().apply { writeText(text) }
        val book = ConvertedBook(temp.newFolder(), "id", "Fallback")
        converter.convert(source, book)
        return book
    }

    @Test fun markdownMetadataStructureAndHostileMarkup() {
        val book = convert("""
            ---
            title: 'Paper'
            author: Writer
            ---
            ## First

            - One
            - Two

            | A | B |
            |---|---|
            | x | y |

            ~~~
            a < b
            ~~~

            ![Unavailable](photo.png)

            <script>LibreBridge.bad()</script>

            ## Next

            [Page](https://example.org/)
        """.trimIndent(), MarkdownBookImporter)
        assertEquals("Paper", book.title)
        assertEquals("Writer", book.author)
        assertEquals(listOf("First", "Next"), book.chapters)
        val page = book.pageAt()
        for (part in listOf("<table>", "<li>", "<code>", "Unavailable", "a &lt; b")) assertTrue(page, part in page)
        assertFalse("LibreBridge" in page)
        assertTrue("https://example.org/" in book.pageAt(2))
        book.prepareReaderCopy()
        assertFalse("href=\"https:" in book.pageAt(2))
    }

    @Test fun htmlNestedSectionsImagesAndSanitization() {
        val png = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aPmQAAAAASUVORK5CYII="
        val book = convert("""<html><head><title>A &amp; B</title></head><body><main>
            <h1>First</h1><h2>Child</h2><p onload="bad()">Safe <a href="javascript:bad()">link</a></p>
            <form><p>bad</p></form><svg onload="bad"></svg><img src="data:image/png;base64,$png">
            <h1>Next</h1><img src="https://example.org/i" alt="Description"></main></body></html>""", HtmlBookImporter)
        assertEquals("A & B", book.title)
        assertEquals(listOf("First", "Next"), book.chapters)
        assertFalse("bad" in book.pageAt())
        assertTrue("<img src=\"img0.png\"" in book.pageAt())
        assertTrue("Description" in book.pageAt(2))
        assertEquals(1, book.images.size)
    }
}
