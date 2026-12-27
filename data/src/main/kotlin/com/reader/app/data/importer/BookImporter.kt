package com.reader.app.data.importer

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.ReadingProgressEntity
import com.reader.app.data.pdf.PdfTextExtractionScheduler
import com.reader.app.data.repository.BookRepository
import com.reader.app.data.repository.ReadingProgressRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Imports user-picked documents into the local library.
 *
 * Files are copied into app-private storage (`filesDir/books/<assetId>/`), so no
 * external storage permission is required: the source is always a SAF URI granted
 * by the picker.
 */
@Singleton
class BookImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bookRepository: BookRepository,
    private val readingProgressRepository: ReadingProgressRepository,
    private val pdfTextExtractionScheduler: PdfTextExtractionScheduler,
) {

    sealed interface ImportResult {
        data class Success(
            val assetId: String,
            val title: String,
            val contentType: Int,
        ) : ImportResult

        data class Failure(val message: String) : ImportResult
    }

    /** Serializes imports so two picker results cannot race on the same asset directory. */
    private val importMutex = Mutex()

    /**
     * Copies the document behind [uri] into app storage, extracts metadata and
     * inserts the corresponding [BookEntity].
     *
     * Always returns a result; IO and parse errors are reported as [ImportResult.Failure].
     */
    suspend fun import(uri: Uri, progress: ImportProgress = ImportProgress {}): ImportResult = withContext(Dispatchers.IO) {
        importMutex.withLock {
            try {
                importInternal(uri, progress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing read permission for picked document", e)
                ImportResult.Failure("Cannot read the selected file")
            } catch (e: Exception) {
                Log.w(TAG, "Book import failed", e)
                ImportResult.Failure("Import failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    // ------------------------------------------------------------------
    // Import pipeline
    // ------------------------------------------------------------------

    private suspend fun importInternal(uri: Uri, progress: ImportProgress): ImportResult {
        val ctx = currentCoroutineContext()
        val checkpoint = { ctx.ensureActive() }
        progress.report("Reading document…")
        val displayName = queryDisplayName(uri)
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Untitled"
        val mimeHint = try {
            context.contentResolver.getType(uri)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read mime type", e)
            null
        }

        val tempFile = File.createTempFile("book-import-", ".tmp", context.cacheDir)
        try {
            val fileSize = copyToTempFile(uri, tempFile, checkpoint)
                ?: return ImportResult.Failure("Could not open the selected file")
            if (fileSize <= 0L) {
                return ImportResult.Failure("The selected file is empty")
            }

            val header = readHeader(tempFile, HEADER_BYTES)
            val assetId = computeBookAssetId(tempFile, checkpoint)
            if (bookRepository.getByAssetId(assetId) != null) {
                return ImportResult.Failure("This book is already in your library")
            }
            val fileType = detectFormat(displayName, header, tempFile, mimeHint)
            if (fileType == BookFormat.PDF && readPdfPageCount(tempFile) <= 0) {
                return ImportResult.Failure("The selected PDF could not be opened")
            }

            val booksRoot = File(context.filesDir, BOOKS_DIR)
            if (!booksRoot.exists() && !booksRoot.mkdirs() && !booksRoot.isDirectory) {
                return ImportResult.Failure("Could not create the books directory")
            }

            progress.report("Preparing ${fileType.label}…")
            if (fileType != BookFormat.PDF && fileType != BookFormat.EPUB) {
                return importConverted(tempFile, booksRoot, assetId, displayName, fileType, progress, checkpoint)
            }
            // The database has no record for this ID. Only orphaned files can remain.
            val bookDir = File(booksRoot, assetId)
            if (bookDir.exists()) {
                bookDir.deleteRecursively()
            }
            if (!bookDir.exists() && !bookDir.mkdirs() && !bookDir.isDirectory) {
                return ImportResult.Failure("Could not create storage for the imported book")
            }

            val extension = sanitizeExtension(displayName.substringAfterLast('.', ""))
                ?: when (fileType) {
                    BookFormat.EPUB -> "epub"
                    else -> "pdf"
                }
            val sourceFile = File(bookDir, "source.$extension")
            if (!moveFile(tempFile, sourceFile)) {
                return ImportResult.Failure("Could not save the selected file")
            }

            return when (fileType) {
                BookFormat.EPUB -> importEpub(assetId, displayName, sourceFile, bookDir, fileSize)
                else -> importPdf(assetId, displayName, sourceFile, fileSize)
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private suspend fun importConverted(
        source: File,
        books: File,
        id: String,
        name: String,
        format: BookFormat,
        progress: ImportProgress,
        checkpoint: () -> Unit,
    ): ImportResult {
        val stage = File(books, ".pending-$id")
        val destination = File(books, id)
        if (stage.exists()) stage.deleteRecursively()
        check(stage.mkdir()) { "Could not prepare import" }
        try {
            val suffix = format.extensions.firstOrNull { name.endsWith(".$it", true) }
            val extension = suffix ?: format.extensions.first()
            val original = File(stage, "source.$extension")
            check(moveFile(source, original)) { "Could not keep the original document" }
            val title = (if (suffix != null) name.dropLast(suffix.length + 1) else name).substringAfterLast('/')
                .trim().ifBlank { "Untitled" }
            val book = ConvertedBook(stage, id, title, checkpoint)
            val converter = when (format) {
                BookFormat.TXT -> TextBookImporter
                BookFormat.MARKDOWN -> MarkdownBookImporter
                BookFormat.HTML -> HtmlBookImporter
                BookFormat.FB2, BookFormat.FBZ -> Fb2BookImporter
                BookFormat.DOCX -> DocxBookImporter
                BookFormat.ODT -> OdtBookImporter
                BookFormat.RTF -> RtfBookImporter
                else -> error("Unsupported document")
            }
            converter.convert(original, book)
            progress.report("Writing EPUB…")
            val epub = EpubWriter.write(book, format)
            val metadata = ZipFile(epub).use { readEpubMetadata(it) }
            require(metadata.spineCount == book.chapters.size) { "Incomplete EPUB" }
            book.prepareReaderCopy()
            check(book.work.deleteRecursively()) { "Could not clean conversion files" }
            val now = System.currentTimeMillis()
            val record = BookEntity(
                assetId = id, assetGuid = id, title = book.title, sortTitle = book.title.lowercase(Locale.ROOT),
                author = book.author, sortAuthor = book.author.lowercase(Locale.ROOT),
                contentType = BookEntity.CONTENT_TYPE_EBOOK, fileSize = original.length(),
                path = File(destination, epub.name).absolutePath, epubId = metadata.identifier,
                coverUrl = book.cover?.let { File(destination, "extracted/$it").absolutePath }.orEmpty(),
                seriesId = book.series, sequenceNumber = book.sequence.toDoubleOrNull() ?: 0.0,
                sequenceDisplayName = book.sequence, creationDate = now, modificationDate = now, lastEngagedDate = now,
            )
            progress.report("Saving to library…")
            checkpoint()
            // Do not interrupt publication between the directory rename and Room registration.
            withContext(NonCancellable) {
                if (destination.exists()) check(destination.deleteRecursively())
                check(stage.renameTo(destination)) { "Could not save the converted book" }
                try {
                    bookRepository.insert(record)
                } catch (failure: Exception) {
                    destination.deleteRecursively()
                    throw failure
                }
                ensureProgress(id, null, metadata.spineCount, 0)
            }
            return ImportResult.Success(id, book.title, record.contentType)
        } finally {
            if (stage.exists()) stage.deleteRecursively()
        }
    }

    private suspend fun importPdf(
        assetId: String,
        displayName: String,
        sourceFile: File,
        fileSize: Long,
    ): ImportResult {
        val title = displayNameWithoutExtension(displayName).ifBlank { "Untitled" }
        val pageCount = readPdfPageCount(sourceFile)
        val now = System.currentTimeMillis()
        val existingBook = bookRepository.getByAssetId(assetId)
        val existingProgress = readingProgressRepository.getByAssetId(assetId)

        val book = BookEntity(
            assetId = assetId,
            assetGuid = assetId,
            title = title,
            sortTitle = title.lowercase(Locale.getDefault()),
            author = "",
            sortAuthor = "",
            contentType = BookEntity.CONTENT_TYPE_PDF,
            pageCount = pageCount,
            fileSize = fileSize,
            path = sourceFile.absolutePath,
            isSample = false,
            isLocked = false,
            creationDate = existingBook?.creationDate?.takeIf { it > 0L } ?: now,
            modificationDate = now,
            lastEngagedDate = now,
        )

        // OnConflictStrategy.REPLACE on the DAO, so a re-import overwrites the row.
        bookRepository.insert(book)
        ensureProgress(
            assetId = assetId,
            preserved = existingProgress,
            totalChapters = 0,
            totalPages = pageCount,
        )
        pdfTextExtractionScheduler.enqueue(assetId)
        Log.i(TAG, "Imported PDF $assetId ($pageCount pages)")
        return ImportResult.Success(assetId, title, BookEntity.CONTENT_TYPE_PDF)
    }

    private suspend fun importEpub(
        assetId: String,
        displayName: String,
        sourceFile: File,
        bookDir: File,
        fileSize: Long,
    ): ImportResult {
        val extractedDir = File(bookDir, "extracted")
        if (!extractedDir.exists() && !extractedDir.mkdirs() && !extractedDir.isDirectory) {
            return ImportResult.Failure("Could not create a folder for the EPUB")
        }

        val metadata: EpubMetadata
        try {
            ZipFile(sourceFile).use { zip ->
                if (zip.getEntry(CONTAINER_PATH) == null) {
                    extractedDir.deleteRecursively()
                    return ImportResult.Failure("Unsupported file")
                }
                metadata = readEpubMetadata(zip)
                extractZip(zip, extractedDir)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read EPUB archive", e)
            extractedDir.deleteRecursively()
            return ImportResult.Failure("Not a valid EPUB file")
        }

        val title = metadata.title.trim().ifBlank {
            displayNameWithoutExtension(displayName).ifBlank { "Untitled" }
        }
        val author = metadata.creators
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
        val now = System.currentTimeMillis()
        val existingBook = bookRepository.getByAssetId(assetId)
        val existingProgress = readingProgressRepository.getByAssetId(assetId)

        val coverPath = metadata.coverHref
            ?.let { href -> File(extractedDir, href) }
            ?.takeIf { it.isFile }
            ?.absolutePath
            ?: ""

        val book = BookEntity(
            assetId = assetId,
            assetGuid = assetId,
            title = title,
            sortTitle = title.lowercase(Locale.getDefault()),
            author = author,
            sortAuthor = author.lowercase(Locale.getDefault()),
            contentType = BookEntity.CONTENT_TYPE_EBOOK,
            fileSize = fileSize,
            path = extractedDir.absolutePath,
            epubId = metadata.identifier,
            coverUrl = coverPath,
            isSample = false,
            isLocked = false,
            creationDate = existingBook?.creationDate?.takeIf { it > 0L } ?: now,
            modificationDate = now,
            lastEngagedDate = now,
        )

        bookRepository.insert(book)
        ensureProgress(
            assetId = assetId,
            preserved = existingProgress,
            totalChapters = metadata.spineCount,
            totalPages = 0,
        )
        Log.i(TAG, "Imported EPUB $assetId (${metadata.spineCount} spine items)")
        return ImportResult.Success(assetId, title, BookEntity.CONTENT_TYPE_EBOOK)
    }

    /**
     * Inserts a reading-progress row for a freshly imported book when one is missing.
     * A REPLACE insert of the book cascades the old progress row away, so any progress
     * captured before the insert is restored here rather than silently discarded.
     */
    private suspend fun ensureProgress(
        assetId: String,
        preserved: ReadingProgressEntity?,
        totalChapters: Int,
        totalPages: Int,
    ) {
        if (readingProgressRepository.getByAssetId(assetId) != null) return

        val progress = if (preserved != null) {
            preserved.copy(
                assetId = assetId,
                totalChapters = if (totalChapters > 0) totalChapters else preserved.totalChapters,
                totalPages = if (totalPages > 0) totalPages else preserved.totalPages,
            )
        } else {
            ReadingProgressEntity.create(assetId).copy(
                totalChapters = totalChapters,
                totalPages = totalPages,
            )
        }
        readingProgressRepository.insert(progress)
    }

    // ------------------------------------------------------------------
    // File helpers
    // ------------------------------------------------------------------

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index < 0 || !cursor.moveToFirst()) {
                    null
                } else {
                    cursor.getString(index)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query display name", e)
            null
        }
    }

    private fun copyToTempFile(uri: Uri, target: File, checkpoint: () -> Unit): Long? {
        val input: InputStream = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            Log.w(TAG, "openInputStream failed", e)
            null
        } ?: return null

        return input.use { stream ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    checkpoint()
                    val read = stream.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    total += read
                    if (total > MAX_FILE_BYTES) {
                        throw IOException("File is too large")
                    }
                }
                output.flush()
                total
            }
        }
    }

    private fun readHeader(file: File, maxBytes: Int): ByteArray {
        val length = minOf(file.length(), maxBytes.toLong()).toInt()
        if (length <= 0) return ByteArray(0)
        val bytes = ByteArray(length)
        file.inputStream().use { stream ->
            var offset = 0
            while (offset < length) {
                val read = stream.read(bytes, offset, length - offset)
                if (read < 0) break
                offset += read
            }
            if (offset != length) {
                return bytes.copyOf(offset)
            }
        }
        return bytes
    }

    private fun toHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val builder = StringBuilder(bytes.size * 2)
        for (byte in bytes) {
            val value = byte.toInt() and 0xFF
            builder.append(hexChars[value ushr 4])
            builder.append(hexChars[value and 0x0F])
        }
        return builder.toString()
    }

    private fun moveFile(source: File, target: File): Boolean {
        if (source.renameTo(target)) return true
        return try {
            source.copyTo(target, overwrite = true)
            source.delete()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to move imported file", e)
            false
        }
    }

    private fun sanitizeExtension(raw: String): String? {
        val cleaned = raw.trim().lowercase(Locale.getDefault())
        if (cleaned.isEmpty() || cleaned.length > 5) return null
        if (!cleaned.all { it in 'a'..'z' || it in '0'..'9' }) return null
        return cleaned
    }

    private fun displayNameWithoutExtension(displayName: String): String {
        val name = displayName.substringAfterLast('/').trim()
        if (name.isEmpty()) return ""
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot).trim() else name
    }

    // ------------------------------------------------------------------
    // PDF
    // ------------------------------------------------------------------

    private fun readPdfPageCount(file: File): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return 0
        var descriptor: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor)
            renderer.pageCount
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read PDF page count", e)
            0
        } finally {
            try {
                renderer?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to close PdfRenderer", e)
            }
            try {
                descriptor?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to close PDF descriptor", e)
            }
        }
    }

    // ------------------------------------------------------------------
    // EPUB parsing
    // ------------------------------------------------------------------

    private fun readEpubMetadata(zip: ZipFile): EpubMetadata {
        val containerEntry = zip.getEntry(CONTAINER_PATH)
            ?: throw IOException("EPUB is missing META-INF/container.xml")
        val containerDoc = parseXml(ByteArrayInputStream(readZipEntry(zip, containerEntry)))
        val opfPath = findFirstElement(containerDoc, "rootfile")
            ?.getAttribute("full-path")
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException("EPUB container has no rootfile")

        val opfEntry = zip.getEntry(opfPath)
            ?: throw IOException("EPUB is missing its OPF package")
        val opfDoc = parseXml(ByteArrayInputStream(readZipEntry(zip, opfEntry)))

        val metadataElement = findFirstElement(opfDoc, "metadata") ?: opfDoc.documentElement
        val title = textOfFirst(metadataElement, "title").orEmpty()
        val creators = findElements(metadataElement, "creator").mapNotNull { it.textContent?.trim() }
        val identifier = textOfFirst(metadataElement, "identifier").orEmpty()
        // dc:language is parsed for completeness; BookEntity has no language column yet.
        val language = textOfFirst(metadataElement, "language").orEmpty()
        if (language.isNotEmpty()) {
            Log.d(TAG, "EPUB language: $language")
        }

        val manifestItems = findElements(opfDoc, "item")
        val coverMetaId = findElements(opfDoc, "meta")
            .firstOrNull { it.getAttribute("name").equals("cover", ignoreCase = true) }
            ?.getAttribute("content")
        val coverItem = manifestItems.firstOrNull {
            it.getAttribute("properties").split(' ', '\t')
                .any { property -> property == "cover-image" }
        } ?: coverMetaId?.let { id ->
            manifestItems.firstOrNull { it.getAttribute("id") == id }
        }
        val coverHref = coverItem?.getAttribute("href")
            ?.takeIf { it.isNotBlank() }
            ?.let { resolveRelativePath(opfPath, it) }

        val spine = findFirstElement(opfDoc, "spine")
        val spineCount = if (spine != null) countChildElements(spine, "itemref") else 0

        return EpubMetadata(
            title = title,
            creators = creators,
            identifier = identifier,
            coverHref = coverHref,
            spineCount = spineCount,
        )
    }

    private fun parseXml(input: InputStream): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        disableDtd(factory)
        val builder = factory.newDocumentBuilder()
        return input.use { builder.parse(it) }
    }

    private fun disableDtd(factory: DocumentBuilderFactory) {
        trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true)
        trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false)
        trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false)
        trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    }

    private fun trySetFeature(factory: DocumentBuilderFactory, feature: String, value: Boolean = true) {
        try {
            factory.setFeature(feature, value)
        } catch (e: Exception) {
            Log.d(TAG, "XML feature not supported: $feature")
        }
    }

    private fun readZipEntry(zip: ZipFile, entry: java.util.zip.ZipEntry): ByteArray {
        zip.getInputStream(entry).use { stream -> return stream.readBytes() }
    }

    private fun resolveRelativePath(baseEntryPath: String, href: String): String {
        val withoutFragment = href.substringBefore('#').substringBefore('?')
        val decoded = try {
            URLDecoder.decode(withoutFragment, "UTF-8")
        } catch (e: Exception) {
            withoutFragment
        }
        val baseDirectory = baseEntryPath.substringBeforeLast('/', "")
        val combined = if (baseDirectory.isEmpty()) decoded else "$baseDirectory/$decoded"
        return normalizeEntryPath(combined)
    }

    private fun normalizeEntryPath(path: String): String {
        val segments = ArrayList<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.size - 1)
                else -> segments.add(segment)
            }
        }
        return segments.joinToString("/")
    }

    private fun findFirstElement(parent: Node, localName: String): Element? {
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node is Element) {
                if (matchesLocalName(node, localName)) return node
                val nested = findFirstElement(node, localName)
                if (nested != null) return nested
            }
        }
        return null
    }

    private fun findElements(parent: Node, localName: String): List<Element> {
        val result = ArrayList<Element>()
        collectElements(parent, localName, result)
        return result
    }

    private fun collectElements(parent: Node, localName: String, out: MutableList<Element>) {
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node is Element) {
                if (matchesLocalName(node, localName)) out.add(node)
                collectElements(node, localName, out)
            }
        }
    }

    private fun countChildElements(parent: Node, localName: String): Int {
        var count = 0
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node is Element && matchesLocalName(node, localName)) count++
        }
        return count
    }

    private fun matchesLocalName(element: Element, localName: String): Boolean {
        val name = element.localName ?: element.tagName
        return name == localName || name.substringAfter(':') == localName
    }

    private fun textOfFirst(parent: Node, localName: String): String? {
        return findFirstElement(parent, localName)?.textContent?.trim()?.takeIf { it.isNotEmpty() }
    }

    // ------------------------------------------------------------------
    // EPUB extraction
    // ------------------------------------------------------------------

    private fun extractZip(zip: ZipFile, targetDir: File) {
        val rootPath = targetDir.canonicalPath
        val entries = zip.entries()
        var entryCount = 0
        var totalBytes = 0L

        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            entryCount++
            if (entryCount > MAX_ENTRIES) {
                throw IOException("EPUB contains too many entries")
            }

            val name = entry.name
            if (name.isBlank()) continue

            val target = File(targetDir, name)
            val canonicalPath = target.canonicalPath
            if (canonicalPath != rootPath && !canonicalPath.startsWith(rootPath + File.separator)) {
                throw IOException("Blocked zip-slip entry: $name")
            }

            if (entry.isDirectory) {
                if (!target.exists() && !target.mkdirs()) {
                    throw IOException("Unable to create directory: $name")
                }
                continue
            }

            target.parentFile?.let { parent ->
                if (!parent.exists() && !parent.mkdirs()) {
                    throw IOException("Unable to create directory for: $name")
                }
            }

            zip.getInputStream(entry).use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        totalBytes += read
                        if (totalBytes > MAX_EXTRACTED_BYTES) {
                            throw IOException("EPUB contents are too large")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Models
    // ------------------------------------------------------------------

    private data class EpubMetadata(
        val title: String,
        val creators: List<String>,
        val identifier: String,
        val coverHref: String?,
        val spineCount: Int,
    )

    private companion object {
        const val TAG = "BookImporter"
        const val BOOKS_DIR = "books"
        const val CONTAINER_PATH = "META-INF/container.xml"
        const val HEADER_BYTES = 64 * 1024
        const val COPY_BUFFER_SIZE = 32 * 1024
        const val MAX_ENTRIES = 20_000
        const val MAX_EXTRACTED_BYTES = 512L * 1024L * 1024L
        const val MAX_FILE_BYTES = 1024L * 1024L * 1024L
    }
}

internal fun computeBookAssetId(file: File, checkpoint: () -> Unit = {}): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(32 * 1024)
        while (true) {
            checkpoint()
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
    }
    val hash = digest.digest()
    val hex = "0123456789abcdef"
    return buildString(hash.size * 2) {
        hash.forEach { byte ->
            val value = byte.toInt() and 0xFF
            append(hex[value ushr 4])
            append(hex[value and 0x0F])
        }
    }
}

/**
 * Convenience alias so the result type is reachable both as [BookImporter.ImportResult]
 * and as [ImportResult] from the same package.
 */
typealias ImportResult = BookImporter.ImportResult
