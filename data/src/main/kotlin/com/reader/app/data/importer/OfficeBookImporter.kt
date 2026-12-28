package com.reader.app.data.importer

import java.io.File
import org.xml.sax.Attributes

internal object DocxBookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        val files = SafeZipReader(source, book.work, check = book.check).files
        val document = files["word/document.xml"] ?: error("Missing Word document")
        files["docProps/core.xml"]?.let { readProperties(it, book) }
        val links = mutableMapOf<String, String>()
        files["word/_rels/document.xml.rels"]?.let { rels ->
            parseBookXml(rels, book, start = { tag, a ->
                if (tag == "Relationship") {
                    require(links.size < 50000) { "Too many document links" }
                    links[a.value("Id")] = a.value("Target")
                }
            })
        }
        val headings = mutableMapOf<String, Int>()
        files["word/styles.xml"]?.let { styles ->
            var id = ""
            parseBookXml(styles, book, start = { tag, a ->
                if (tag == "style") {
                    require(headings.size < 50000) { "Too many heading styles" }
                    id = a.value("styleId")
                }
                if (tag == "name") headingLevel(a.value("val"))?.let { headings[id] = it }
            })
        }
        OfficeBody(book, files, links, headings).word(document)
    }
}

private fun headingLevel(value: String) =
    Regex("""(?i)heading[ _-]*([1-9])""").matchEntire(value)?.groupValues?.get(1)?.toInt()

internal object OdtBookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        val files = SafeZipReader(source, book.work, check = book.check).files
        val document = files["content.xml"] ?: error("Missing OpenDocument content")
        files["meta.xml"]?.let { readProperties(it, book) }
        val body = OfficeBody(book, files)
        files["styles.xml"]?.let { body.readStyles(it) }
        body.odt(document)
    }
}

private fun readProperties(file: File, book: ConvertedBook) {
    var field = ""
    val value = StringBuilder()
    parseBookXml(file, book, start = { tag, _ ->
        if (tag in listOf("creator", "initial-creator", "title")) {
            field = tag
            value.setLength(0)
        }
    }, text = { if (field.isNotEmpty() && value.length < 512) value.append(it.take(512)) },
    end = { tag ->
        if (tag == field) {
            val clean = value.toString().trim()
            if (clean.isNotEmpty()) {
                if (field == "title") book.title = clean
                else if (field == "initial-creator" || book.author.isBlank()) book.author = clean
            }
            field = ""
        }
    })
}

private class OfficeBody(
    val book: ConvertedBook,
    val files: Map<String, File>,
    val links: Map<String, String> = emptyMap(),
    val headings: Map<String, Int> = emptyMap(),
) {
    private val blocks = ChapterBlocks(book)
    private val out = StringBuilder()
    private val paragraph = StringBuilder()
    private val label = StringBuilder()
    private val images = mutableMapOf<String, String?>()
    private var heading = 0
    private var inParagraph = false
    private var depth = 0
    private var skip = 0
    private var inBody = false
    private var sawBody = false
    private var tableDepth = 0
    private var listDepth = 0
    private var numbered = false
    private var wordList = false

    private fun add(text: String) {
        if (inParagraph) paragraph.append(text) else out.append(text)
        require(out.length + paragraph.length <= 3_500_000) { "Table or paragraph too large" }
    }

    private fun content(value: String) {
        if (!inParagraph) return
        add(xml(value))
        if (label.length < 500) label.append(value.take(500))
    }

    private fun image(path: String) {
        val file = files[path] ?: return
        val src = images.getOrPut(path) { book.image(file) } ?: return
        add("""<img src="$src" alt=""/>""")
    }

    private fun beginParagraph(level: Int = 0) {
        inParagraph = true
        paragraph.setLength(0)
        label.setLength(0)
        heading = level
        numbered = false
    }

    private fun endParagraph() {
        inParagraph = false
        if (!numbered) closeWordList()
        if (numbered && !wordList) { add("<ul>"); wordList = true }
        val tag = when {
            numbered -> "li"
            heading > 0 -> "h${heading.coerceAtMost(6)}"
            else -> "p"
        }
        val markup = "<$tag>$paragraph</$tag>"
        if (tableDepth == 0 && listDepth == 0 && !wordList) blocks.add(markup, heading, label.toString())
        else add(markup)
    }

    private fun drain() {
        if (tableDepth == 0 && listDepth == 0 && out.isNotEmpty()) {
            blocks.add(out.toString())
            out.setLength(0)
        }
    }

    private fun closeWordList() {
        if (wordList) {
            wordList = false
            add("</ul>")
            drain()
        }
    }

    private fun container(tag: String, opening: Boolean) {
        if (tag == "table" && opening) { closeWordList(); tableDepth++ }
        if (tag == "ul" && opening) listDepth++
        if (tag == "td" && !opening) closeWordList()
        add(if (opening) "<$tag>" else "</$tag>")
        if (tag == "table" && !opening) tableDepth--
        if (tag == "ul" && !opening) listDepth--
        if (!opening) drain()
    }

    private fun openLink(url: String) = add("""<a href="${xml(url)}">""")
    private fun open(tags: List<String>) = tags.forEach { add("<$it>") }
    private fun close(tags: List<String>) = tags.asReversed().forEach { add("</$it>") }

    fun word(document: File) {
        val containers = mapOf("tbl" to "table", "tr" to "tr", "tc" to "td")
        val style = mutableListOf<String>()
        var inText = false
        parseBookXml(document, book, start = { tag, a ->
            depth++
            if (depth == 1) require(tag == "document") { "Invalid Word document" }
            if (skip == 0 && tag in listOf("del", "moveFrom", "hdr", "ftr", "comment", "txbxContent", "rPrChange")) skip = depth
            if (skip == 0) when {
                tag == "body" -> { inBody = true; sawBody = true }
                !inBody -> Unit
                tag in containers -> container(containers.getValue(tag), true)
                tag == "p" -> beginParagraph()
                tag == "pStyle" -> heading = headings[a.value("val")] ?: headingLevel(a.value("val")) ?: 0
                tag == "numPr" -> numbered = true
                tag == "r" -> style.clear()
                tag in listOf("b", "i", "u") && a.value("val") !in listOf("false", "0", "off", "none") ->
                    style.add(tag)
                tag == "t" -> { inText = true; open(style) }
                tag == "tab" -> content(" ")
                tag == "br" || tag == "cr" -> add("<br/>")
                tag == "hyperlink" -> openLink(links[a.value("id")] ?: "#" + a.value("anchor"))
                tag == "blip" || tag == "imagedata" -> {
                    val target = links[a.value("embed").ifEmpty { a.value("id") }].orEmpty().removePrefix("/word/")
                    if (target.startsWith("media/")) image("word/$target")
                }
            }
        }, text = { if (skip == 0 && inText) content(it) }, end = { tag ->
            if (skip == 0 && inBody) when {
                tag == "t" -> { close(style); inText = false }
                tag == "hyperlink" -> add("</a>")
                tag == "p" -> endParagraph()
                tag in containers -> container(containers.getValue(tag), false)
                tag == "body" -> { closeWordList(); inBody = false }
            }
            if (depth == skip) skip = 0
            depth--
        })
        require(sawBody) { "Missing Word document body" }
        blocks.finish()
    }

    private val styles = mutableMapOf<String, List<String>>()
    private var styleName = ""

    private fun styleElement(tag: String, a: Attributes) {
        if (tag == "style") {
            styleName = a.value("name")
            require(styles.size < 50000) { "Too many text styles" }
            styles[styleName] = styles[a.value("parent-style-name")].orEmpty()
        } else if (tag == "text-properties" && styleName.isNotBlank()) {
            val tags = styles[styleName].orEmpty().toMutableSet()
            if (a.value("font-weight") == "bold") tags.add("b")
            if (a.value("font-style") == "italic") tags.add("i")
            if (a.value("text-underline-style") !in listOf("", "none")) tags.add("u")
            styles[styleName] = tags.toList()
        }
    }

    fun readStyles(file: File) = parseBookXml(file, book, start = ::styleElement)

    fun odt(document: File) {
        val containers = mapOf("table" to "table", "table-row" to "tr", "table-cell" to "td",
            "list" to "ul", "list-item" to "li")
        val spans = ArrayDeque<List<String>>()
        parseBookXml(document, book, start = { tag, a ->
            depth++
            if (depth == 1) require(tag == "document-content") { "Invalid OpenDocument" }
            if (skip == 0 && tag in listOf("annotation", "tracked-changes", "deletion", "scripts")) skip = depth
            if (skip == 0) when {
                tag == "text" -> { inBody = true; sawBody = true }
                !inBody -> styleElement(tag, a)
                tag in containers -> container(containers.getValue(tag), true)
                tag in listOf("p", "h", "span") -> {
                    if (tag != "span") beginParagraph(if (tag == "h") a.value("outline-level").toIntOrNull() ?: 1 else 0)
                    val style = styles[a.value("style-name")].orEmpty()
                    spans.addLast(style)
                    open(style)
                }
                tag == "a" -> openLink(a.value("href"))
                tag == "s" -> content(" ".repeat((a.value("c").toIntOrNull() ?: 1).coerceIn(1, 100)))
                tag == "tab" -> content(" ")
                tag == "line-break" -> add("<br/>")
                tag == "image" -> {
                    val path = a.value("href").removePrefix("./")
                    if (path.startsWith("Pictures/")) image(path)
                }
            }
        }, text = { if (skip == 0 && inBody) content(it) }, end = { tag ->
            if (skip == 0 && inBody) when {
                tag == "text" -> inBody = false
                tag in containers -> container(containers.getValue(tag), false)
                tag in listOf("p", "h", "span") -> {
                    close(spans.removeLast())
                    if (tag != "span") endParagraph()
                }
                tag == "a" -> add("</a>")
            }
            if (depth == skip) skip = 0
            depth--
        })
        require(sawBody) { "Missing OpenDocument text" }
        drain()
        blocks.finish()
    }
}
