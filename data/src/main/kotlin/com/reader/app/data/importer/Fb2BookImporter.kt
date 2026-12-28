package com.reader.app.data.importer

import java.io.File

internal object Fb2BookImporter : BookFormatImporter {
    override fun convert(source: File, book: ConvertedBook) {
        val document = if (source.extension.equals("fbz", true) || source.extension.equals("zip", true)) {
            val files = SafeZipReader(source, book.work, check = book.check).files
            files.filterKeys { it.endsWith(".fb2", true) }.values.singleOrNull()
                ?: error("Select an archive containing exactly one FB2 book")
        } else source
        val data = FictionData(book)
        data.index(document)
        data.convertBodies(document)
    }
}

private class FictionData(val book: ConvertedBook) {
    private val images = mutableMapOf<String, String>()
    private val notes = mutableMapOf<String, File>()

    // Binary data and note bodies often come after the sections that use them.
    fun index(source: File) {
        val path = mutableListOf<String>()
        val value = StringBuilder()
        var image: ImageData? = null
        var key = ""
        var cover = ""
        var noteBody = false
        var noteId = ""
        var noteDepth = 0
        var author = mutableListOf<String>()
        val authors = mutableListOf<String>()
        parseBookXml(source, book, start = { tag, attrs ->
            if (path.isEmpty()) require(tag == "FictionBook") { "Not a FictionBook document" }
            path.add(tag)
            when {
                tag == "binary" -> {
                    key = attrs.value("id")
                    image = ImageData(book)
                }
                tag == "body" -> noteBody = attrs.value("name") in setOf("notes", "comments")
                noteBody && tag == "section" && noteDepth == 0 -> {
                    noteDepth = path.size
                    noteId = attrs.value("id")
                    value.setLength(0)
                }
                "title-info" in path -> when (tag) {
                    "author" -> author = mutableListOf()
                    "book-title", "lang", "annotation", "first-name", "middle-name", "last-name", "nickname" -> value.setLength(0)
                    "sequence" -> {
                        book.series = attrs.value("name").take(500)
                        book.sequence = attrs.value("number").take(40)
                    }
                    "image" -> if ("coverpage" in path) cover = attrs.value("href").removePrefix("#")
                }
            }
        }, text = { part ->
            if (image != null) image?.append(part)
            else if (noteDepth > 0 || "title-info" in path) {
                require(value.length + part.length <= 256000) { "FB2 metadata or note too long" }
                value.append(part)
            }
        }, end = { tag ->
            when {
                tag == "binary" -> {
                    image?.finish()?.let { images[key] = it }
                    image = null
                }
                tag == "body" -> noteBody = false
                noteDepth > 0 -> {
                    if (tag == "p") value.append(' ')
                    if (path.size == noteDepth && noteId.isNotBlank()) {
                        require(notes.size < 20000) { "Too many FB2 notes" }
                        require(noteId !in notes) { "Duplicate FB2 note identifier" }
                        val file = File(book.work, "note-${notes.size}")
                        file.writeText(value.toString().trim())
                        notes[noteId] = file
                    }
                    if (path.size == noteDepth) noteDepth = 0
                }
                "title-info" in path -> {
                    val field = value.toString().trim()
                    when (tag) {
                        "book-title" -> if (field.isNotBlank()) book.title = field.take(500)
                        "first-name", "middle-name", "last-name" -> if (field.isNotEmpty()) author.add(field)
                        "nickname" -> if (author.isEmpty()) author.add(field)
                        "author" -> if (author.isNotEmpty()) authors.add(author.joinToString(" "))
                        "lang" -> if (field.matches(Regex("[A-Za-z0-9-]{2,35}"))) book.language = field
                        "annotation" -> book.description = field
                        "p" -> value.append(' ')
                    }
                }
            }
            path.removeAt(path.lastIndex)
        })
        book.author = authors.joinToString(", ")
        book.cover = images[cover]
    }

    fun convertBodies(source: File) {
        val tags = mapOf("p" to "p", "strong" to "strong", "emphasis" to "em", "subtitle" to "h2",
            "poem" to "blockquote", "stanza" to "div", "v" to "div", "epigraph" to "blockquote",
            "cite" to "blockquote", "text-author" to "cite", "strikethrough" to "s", "code" to "code")
        var body = false
        val out = StringBuilder()
        val heading = StringBuilder()
        var inTitle = false
        var label = ""
        val references = linkedMapOf<String, String>()
        fun flush() {
            for ((id, anchor) in references) {
                val note = notes.getValue(id).readText()
                out.append("""<aside id="$anchor"><p>${xml(note)}</p></aside>""")
                require(out.length <= 4_000_000) { "Too many notes in this chapter" }
            }
            book.chapter(label, out.toString())
            out.setLength(0)
            references.clear()
            label = ""
        }
        parseBookXml(source, book, start = { tag, attrs ->
            if (tag == "body") body = attrs.value("name") !in setOf("notes", "comments")
            require(out.length <= 4_000_000) { "FB2 section too long" }
            if (body && !inTitle) when (tag) {
                "section" -> flush()
                "title" -> { inTitle = true; heading.setLength(0) }
                "empty-line" -> out.append("<br/>")
                "image" -> images[attrs.value("href").removePrefix("#")]?.let {
                    out.append("""<img src="$it" alt=""/>""")
                }
                "a" -> {
                    val href = attrs.value("href")
                    val id = href.removePrefix("#")
                    val target = if (attrs.value("type") == "note" && id in notes) {
                        "#" + references.getOrPut(id) { "note${references.size + 1}" }
                    } else href
                    out.append("""<a href="${xml(target)}">""")
                }
                else -> tags[tag]?.let { out.append("<$it>") }
            }
        }, text = { value ->
            if (body) {
                if (inTitle) heading.append(value) else out.append(xml(value))
                require(heading.length <= 32000 && out.length <= 4_000_000) { "FB2 section too long" }
            }
        }, end = { tag ->
            if (body) when {
                tag == "title" -> {
                    inTitle = false
                    label = heading.toString().trim()
                    out.append("<h1>${xml(label)}</h1>")
                }
                inTitle -> if (tag == "p") heading.append(' ')
                tag == "section" || tag == "body" -> flush()
                tag == "a" -> out.append("</a>")
                else -> tags[tag]?.let { out.append("</$it>") }
            }
            if (tag == "body") body = false
        })
    }
}
