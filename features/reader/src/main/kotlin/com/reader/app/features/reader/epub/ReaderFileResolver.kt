package com.reader.app.features.reader.epub

import android.content.Context
import android.net.Uri
import org.w3c.dom.Element
import java.io.File
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException
import org.xml.sax.SAXNotRecognizedException
import org.xml.sax.SAXNotSupportedException

/** Raised when a book file cannot be located or read. */
class ReaderFileException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Turns the path stored on [com.reader.app.core.model.BookEntity] into a readable local file.
 *
 * Apple Books stores either a plain file path or a `content://` URI depending on how the book
 * was imported. ZipFile / PdfRenderer both need a real file, so content URIs are copied into the
 * app cache once.
 */
object ReaderFileResolver {

    data class EpubChapter(
        val file: File,
        val title: String,
        val spineIndex: Int,
    )

    fun resolve(context: Context, rawPath: String, assetId: String, cacheFileName: String): File {
        val path = rawPath.trim()
        if (path.isEmpty()) {
            throw ReaderFileException("No file is associated with this book.")
        }

        if (path.startsWith("content://") || path.startsWith("android.resource://")) {
            return copyUriToCache(context, Uri.parse(path), assetId, cacheFileName)
        }

        val direct = toFile(path)
        if (direct != null && direct.isFile) return direct

        // Some imported paths are percent-encoded.
        val decoded = runCatching { URLDecoder.decode(path, "UTF-8") }.getOrNull()
        if (decoded != null && decoded != path) {
            val decodedFile = toFile(decoded)
            if (decodedFile != null && decodedFile.isFile) return decodedFile
        }

        if (direct != null && direct.isDirectory) return direct

        throw ReaderFileException("The book file could not be found at its stored location.")
    }

    fun resolveEpubChapters(context: Context, rawPath: String, assetId: String): List<EpubChapter> {
        val root = resolve(context, rawPath, assetId, "source.epub")
        val extracted = if (root.isDirectory) root else File(root.parentFile, "extracted")
        if (!extracted.isDirectory) {
            throw ReaderFileException("The extracted EPUB content could not be found.")
        }

        val container = File(extracted, "META-INF/container.xml")
        val opfPath = parseXml(container).elementsByName("rootfile")
            .firstOrNull()?.getAttribute("full-path")
            ?.takeIf { it.isNotBlank() }
            ?: throw ReaderFileException("The EPUB package manifest is missing.")
        val opf = File(extracted, opfPath)
        val opfDocument = parseXml(opf)
        val manifest = opfDocument.elementsByName("item").associateBy { it.getAttribute("id") }
        val opfDirectory = opf.parentFile ?: extracted
        val spine = opfDocument.elementsByName("spine").firstOrNull()
            ?: throw ReaderFileException("The EPUB reading order is missing.")
        val navigationTitles = resolveNavigationTitles(extracted, opfDirectory, manifest, spine)

        return spine.childElements("itemref").mapIndexedNotNull { spineIndex, itemref ->
            val item = manifest[itemref.getAttribute("idref")] ?: return@mapIndexedNotNull null
            val href = item.getAttribute("href").substringBefore('#').substringBefore('?')
            val chapter = File(opfDirectory, decode(href)).canonicalFile
            if (!chapter.path.startsWith(extracted.canonicalPath + File.separator) || !chapter.isFile) {
                null
            } else {
                EpubChapter(
                    file = chapter,
                    title = navigationTitles[chapter.path] ?: chapter.nameWithoutExtension,
                    spineIndex = spineIndex,
                )
            }
        }.ifEmpty {
            throw ReaderFileException("The EPUB does not contain readable chapters.")
        }
    }

    private fun resolveNavigationTitles(
        extractedRoot: File,
        opfDirectory: File,
        manifest: Map<String, Element>,
        spine: Element,
    ): Map<String, String> {
        val navItem = manifest.values.firstOrNull {
            it.getAttribute("properties").split(Regex("\\s+")).contains("nav")
        }
        val navFile = navItem?.let { resolveInsideRoot(extractedRoot, opfDirectory, it.getAttribute("href")) }
        if (navFile != null && navFile.isFile) {
            val navDocument = parseXml(navFile)
            val titles = navDocument.elementsByName("a").mapNotNull { anchor ->
                val href = anchor.getAttribute("href").substringBefore('#').substringBefore('?')
                val target = resolveInsideRoot(extractedRoot, navFile.parentFile ?: opfDirectory, href)
                val title = anchor.textContent.trim().replace(Regex("\\s+"), " ")
                if (target != null && title.isNotBlank()) target.path to title else null
            }.toMap()
            if (titles.isNotEmpty()) return titles
        }

        val ncxItem = manifest[spine.getAttribute("toc")]
        val ncxFile = ncxItem?.let {
            resolveInsideRoot(extractedRoot, opfDirectory, it.getAttribute("href"))
        } ?: return emptyMap()
        if (!ncxFile.isFile) return emptyMap()
        return parseXml(ncxFile).elementsByName("navPoint").mapNotNull { point ->
            val source = point.childElements("content").firstOrNull()?.getAttribute("src")
                ?.substringBefore('#')?.substringBefore('?')
                ?: return@mapNotNull null
            val label = point.childElements("navLabel")
                .flatMap { it.childElements("text") }
                .firstOrNull()?.textContent?.trim()?.replace(Regex("\\s+"), " ")
                .orEmpty()
            val target = resolveInsideRoot(extractedRoot, ncxFile.parentFile ?: opfDirectory, source)
            if (target != null && label.isNotBlank()) target.path to label else null
        }.toMap()
    }

    private fun resolveInsideRoot(root: File, base: File, href: String): File? {
        if (href.isBlank()) return null
        return runCatching {
            File(base, decode(href)).canonicalFile.takeIf {
                it.path.startsWith(root.canonicalPath + File.separator)
            }
        }.getOrNull()
    }

    private fun toFile(path: String): File? = runCatching {
        if (path.startsWith("file:")) {
            Uri.parse(path).path?.let { File(it) }
        } else {
            File(path)
        }
    }.getOrNull()

    private fun copyUriToCache(
        context: Context,
        uri: Uri,
        assetId: String,
        cacheFileName: String
    ): File {
        val targetDir = File(File(context.cacheDir, "reader-sources"), safeFileName(assetId))
        if (!targetDir.isDirectory && !targetDir.mkdirs()) {
            throw ReaderFileException("Could not create a cache folder for this book.")
        }
        val target = File(targetDir, cacheFileName)
        if (target.isFile && target.length() > 0L) return target
        val temporary = File(targetDir, "$cacheFileName.part")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ReaderFileException("The book file could not be opened.")
            input.use { source ->
                temporary.outputStream().use { sink -> source.copyTo(sink) }
            }
            if (target.exists() && !target.delete()) {
                throw ReaderFileException("Could not refresh the cached book file.")
            }
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            return target
        } catch (t: ReaderFileException) {
            throw t
        } catch (t: Throwable) {
            throw ReaderFileException("The book file could not be copied into the app cache.", t)
        } finally {
            temporary.delete()
        }
    }

    internal fun safeFileName(value: String): String {
        val cleaned = value.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(64)
            .ifBlank { "book" }
        return "$cleaned-${Integer.toHexString(value.hashCode())}"
    }

    private fun parseXml(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            setFeatureIfSupported(
                "http://apache.org/xml/features/disallow-doctype-decl",
                true,
            )
            setFeatureIfSupported(
                "http://xml.org/sax/features/external-general-entities",
                false,
            )
            setFeatureIfSupported(
                "http://xml.org/sax/features/external-parameter-entities",
                false,
            )
        }
        return file.inputStream().use { factory.newDocumentBuilder().parse(it) }
    }

    private fun DocumentBuilderFactory.setFeatureIfSupported(
        name: String,
        value: Boolean,
    ) {
        try {
            setFeature(name, value)
        } catch (_: ParserConfigurationException) {
            // Android parser implementations differ in the optional XML security features.
        } catch (_: SAXNotRecognizedException) {
            // Keep the supported entity protections enabled on implementations that expose them.
        } catch (_: SAXNotSupportedException) {
            // Keep the supported entity protections enabled on implementations that expose them.
        }
    }

    private fun org.w3c.dom.Document.elementsByName(name: String): List<Element> =
        documentElement.childElements(name, recursive = true)

    private fun org.w3c.dom.Node.childElements(
        name: String,
        recursive: Boolean = false,
    ): List<Element> {
        val result = mutableListOf<Element>()
        val children = childNodes
        for (index in 0 until children.length) {
            val child = children.item(index)
            if (child is Element) {
                val localName = child.localName ?: child.tagName.substringAfter(':')
                if (localName == name) result += child
                if (recursive) result += child.childElements(name, true)
            }
        }
        return result
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
