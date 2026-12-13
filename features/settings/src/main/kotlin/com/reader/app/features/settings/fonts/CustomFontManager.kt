package com.reader.app.features.settings.fonts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.text.font.FontFamily
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages custom font installation, validation and lookup.
 *
 * Fonts are copied into the app's private [Context.getFilesDir] under a "fonts"
 * sub-directory, with a small JSON metadata file stored next to them. Real font
 * table parsing is not required: a magic-byte / size sanity check is enough to
 * decide whether a picked file looks like a usable TTF/OTF font.
 */
@Singleton
class CustomFontManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        const val PICK_FONT_REQUEST_CODE = 0xF001

        private const val TAG = "CustomFontManager"
        private const val MAX_FONT_SIZE_BYTES = 50L * 1024L * 1024L
        private const val FONTS_DIR = "fonts"
        private const val METADATA_DIR = "fonts_metadata"
        private val SUPPORTED_EXTENSIONS = setOf("ttf", "otf", "ttc")
    }

    private val fontsDir: File by lazy {
        File(context.filesDir, FONTS_DIR).apply { mkdirs() }
    }

    private val metadataDir: File by lazy {
        File(context.filesDir, METADATA_DIR).apply { mkdirs() }
    }

    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    // ---------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------

    /**
     * Launch the Storage Access Framework file picker for a font file.
     */
    fun pickFontFile(activity: Activity, requestCode: Int = PICK_FONT_REQUEST_CODE) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "font/ttf",
                    "font/otf",
                    "application/x-font-ttf",
                    "application/x-font-otf",
                    "application/octet-stream",
                ),
            )
        }
        activity.startActivityForResult(intent, requestCode)
    }

    /**
     * Consume an activity result coming from [pickFontFile] or from a Compose
     * activity-result launcher (which delivers requestCode 0).
     */
    fun handleFontPickResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        onResult: (FontInstallResult) -> Unit,
    ) {
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        onResult(installFontFromUri(uri))
    }

    /**
     * Validate and install a font from a content [Uri].
     */
    fun installFontFromUri(uri: Uri): FontInstallResult {
        return try {
            val fontBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return FontInstallResult.Error("Cannot open the selected font file")

            val originalName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "font.ttf"
            val validation = validateFont(fontBytes, originalName)
            if (!validation.isValid) {
                return FontInstallResult.Error(
                    "Font validation failed: ${validation.errors.joinToString(", ")}"
                )
            }

            val fileName = generateSafeFontFileName(originalName)
            val destination = File(fontsDir, fileName)
            destination.writeBytes(fontBytes)
            saveFontMetadata(fileName, originalName, validation)

            // Warm the typeface cache. A failure here is not fatal: the file is
            // still recorded and can be loaded lazily later.
            loadTypefaceFromFile(destination)

            FontInstallResult.Success(
                fileName = fileName,
                displayName = validation.fontFamilyName,
                fontFamilyName = validation.fontFamilyName,
                fileSize = fontBytes.size.toLong(),
                glyphCount = validation.glyphCount,
                supportsLatin = validation.supportsLatin,
                supportsCjk = validation.supportsCjk,
                supportsRtl = validation.supportsRtl,
                licenseInfo = validation.licenseInfo,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install font", e)
            FontInstallResult.Error("Installation failed: ${e.message}")
        }
    }

    /**
     * All fonts that were previously installed, newest first.
     */
    fun getInstalledFonts(): List<CustomFontInfo> {
        val files = fontsDir.listFiles() ?: return emptyList()
        return files
            .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .sortedByDescending { it.lastModified() }
            .map { file -> readFontInfo(file) }
    }

    /**
     * Build a Compose [FontFamily] backed by the installed font file.
     */
    fun createFontFamily(font: CustomFontInfo): FontFamily {
        val typeface = typefaceFor(font.fileName)
        return if (typeface != null) FontFamily(typeface) else FontFamily.Default
    }

    /**
     * Delete an installed font and its metadata. Returns true on success.
     */
    fun deleteFont(fileName: String): Boolean {
        val fontFile = File(fontsDir, fileName)
        val metadataFile = File(metadataDir, "$fileName.json")
        typefaceCache.remove(fileName)

        var success = true
        if (fontFile.exists()) {
            success = fontFile.delete() && success
        }
        if (metadataFile.exists()) {
            success = metadataFile.delete() && success
        }
        return success
    }

    fun hasFont(fileName: String): Boolean = File(fontsDir, fileName).isFile

    fun getFontFilePath(fileName: String): String? {
        val file = File(fontsDir, fileName)
        return if (file.isFile) file.absolutePath else null
    }

    /**
     * Resolve a [Typeface] by family or display name.
     */
    fun getTypeface(familyName: String): Typeface? {
        val match = getInstalledFonts().firstOrNull {
            it.fontFamilyName.equals(familyName, ignoreCase = true) ||
                it.displayName.equals(familyName, ignoreCase = true) ||
                it.fileName.equals(familyName, ignoreCase = true)
        }
        return match?.let { typefaceFor(it.fileName) }
    }

    // ---------------------------------------------------------------------
    // Validation
    // ---------------------------------------------------------------------

    private fun validateFont(fontBytes: ByteArray, originalName: String): FontValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (fontBytes.size < 12) {
            errors += "File is too small to be a font."
        }
        if (fontBytes.size.toLong() > MAX_FONT_SIZE_BYTES) {
            errors += "Font file too large (max 50 MB)."
        }

        val isKnownFormat = when {
            fontBytes.size < 4 -> false
            isTag(fontBytes, 0, 0x00, 0x01, 0x00, 0x00) -> true // TrueType
            isTag(fontBytes, 0, 0x4F, 0x54, 0x54, 0x4F) -> true // "OTTO" (OpenType/CFF)
            isTag(fontBytes, 0, 0x74, 0x72, 0x75, 0x65) -> true // "true"
            isTag(fontBytes, 0, 0x74, 0x74, 0x63, 0x66) -> true // "ttcf" (collection)
            else -> false
        }
        if (!isKnownFormat) {
            errors += "Unsupported font format. Only .ttf and .otf files are supported."
        }

        val familyName = originalName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "Custom Font" }

        // We deliberately do not parse glyph tables; report conservative values
        // derived from the file itself.
        val glyphCount = if (isKnownFormat) estimateGlyphCount(fontBytes) else 0
        val supportsLatin = isKnownFormat
        val supportsCjk = false
        val supportsRtl = false

        if (isKnownFormat && glyphCount < 100) {
            warnings += "Font appears to have very limited glyph coverage."
        }

        return FontValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            fontFamilyName = familyName,
            glyphCount = glyphCount,
            supportsLatin = supportsLatin,
            supportsCjk = supportsCjk,
            supportsRtl = supportsRtl,
            licenseInfo = "Unknown",
            fontWeight = 400,
            fontStyle = "normal",
        )
    }

    private fun isTag(bytes: ByteArray, offset: Int, vararg expected: Int): Boolean {
        if (bytes.size < offset + expected.size) return false
        expected.forEachIndexed { index, value ->
            if ((bytes[offset + index].toInt() and 0xFF) != value) return false
        }
        return true
    }

    /**
     * Cheap, purely informative glyph estimate. The 'maxp' table starts with a
     * version and then numGlyphs, but we only scan for it best-effort.
     */
    private fun estimateGlyphCount(bytes: ByteArray): Int {
        val tag = byteArrayOf('m'.code.toByte(), 'a'.code.toByte(), 'x'.code.toByte(), 'p'.code.toByte())
        var index = 0
        while (index + 8 < bytes.size) {
            if (bytes[index] == tag[0] &&
                bytes[index + 1] == tag[1] &&
                bytes[index + 2] == tag[2] &&
                bytes[index + 3] == tag[3]
            ) {
                // Bytes 4..7 are offset, 8..11 length; numGlyphs follows the
                // 4-byte version at the target offset. Without parsing the
                // table directory we cannot follow the offset reliably, so use
                // the following two bytes as a rough estimate.
                val high = bytes[index + 8].toInt() and 0xFF
                val low = bytes[index + 9].toInt() and 0xFF
                val estimate = (high shl 8) or low
                if (estimate in 1..65535) return estimate
            }
            index++
        }
        return 0
    }

    // ---------------------------------------------------------------------
    // Metadata
    // ---------------------------------------------------------------------

    private fun saveFontMetadata(
        fileName: String,
        originalName: String,
        validation: FontValidationResult,
    ) {
        try {
            val json = JSONObject().apply {
                put("fileName", fileName)
                put("originalName", originalName)
                put("displayName", validation.fontFamilyName)
                put("fontFamilyName", validation.fontFamilyName)
                put("fontWeight", validation.fontWeight)
                put("fontStyle", validation.fontStyle)
                put("glyphCount", validation.glyphCount)
                put("supportsLatin", validation.supportsLatin)
                put("supportsCjk", validation.supportsCjk)
                put("supportsRtl", validation.supportsRtl)
                put("licenseInfo", validation.licenseInfo)
                put("installedAt", System.currentTimeMillis())
            }
            File(metadataDir, "$fileName.json").writeText(json.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Could not persist font metadata", e)
        }
    }

    private fun readFontInfo(file: File): CustomFontInfo {
        val defaults = CustomFontInfo(
            fileName = file.name,
            displayName = file.nameWithoutExtension.replace('_', ' ').replace('-', ' '),
            fontFamilyName = file.nameWithoutExtension.replace('_', ' ').replace('-', ' '),
            fileSize = file.length(),
            glyphCount = 0,
            supportsLatin = true,
            supportsCjk = false,
            supportsRtl = false,
            licenseInfo = "Unknown",
            fontWeight = 400,
            fontStyle = "normal",
            installedAt = file.lastModified(),
        )
        val metadataFile = File(metadataDir, "${file.name}.json")
        if (!metadataFile.isFile) return defaults
        return try {
            val json = JSONObject(metadataFile.readText())
            defaults.copy(
                displayName = json.optString("displayName", defaults.displayName),
                fontFamilyName = json.optString("fontFamilyName", defaults.fontFamilyName),
                fontWeight = json.optInt("fontWeight", defaults.fontWeight),
                fontStyle = json.optString("fontStyle", defaults.fontStyle),
                glyphCount = json.optInt("glyphCount", defaults.glyphCount),
                supportsLatin = json.optBoolean("supportsLatin", defaults.supportsLatin),
                supportsCjk = json.optBoolean("supportsCjk", defaults.supportsCjk),
                supportsRtl = json.optBoolean("supportsRtl", defaults.supportsRtl),
                licenseInfo = json.optString("licenseInfo", defaults.licenseInfo),
                installedAt = json.optLong("installedAt", defaults.installedAt),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not read font metadata for ${file.name}", e)
            defaults
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIndex)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun generateSafeFontFileName(originalName: String): String {
        val base = originalName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(40)
            .ifBlank { "font" }
        val extension = originalName.substringAfterLast('.', "ttf").lowercase()
            .takeIf { it in SUPPORTED_EXTENSIONS } ?: "ttf"
        return "${base}_${System.currentTimeMillis()}.$extension"
    }

    private fun typefaceFor(fileName: String): Typeface? {
        typefaceCache[fileName]?.let { return it }
        val file = File(fontsDir, fileName)
        if (!file.isFile) return null
        return loadTypefaceFromFile(file)
    }

    private fun loadTypefaceFromFile(file: File): Typeface? {
        return try {
            val typeface = Typeface.createFromFile(file)
            typefaceCache[file.name] = typeface
            typeface
        } catch (e: Exception) {
            Log.w(TAG, "Could not load typeface from ${file.name}", e)
            null
        }
    }
}

/**
 * Result of validating a picked font file.
 */
data class FontValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val fontFamilyName: String = "",
    val glyphCount: Int = 0,
    val supportsLatin: Boolean = false,
    val supportsCjk: Boolean = false,
    val supportsRtl: Boolean = false,
    val licenseInfo: String = "Unknown",
    val fontWeight: Int = 400,
    val fontStyle: String = "normal",
)

/**
 * Result of attempting to install a font.
 */
sealed interface FontInstallResult {
    data class Success(
        val fileName: String,
        val displayName: String,
        val fontFamilyName: String,
        val fileSize: Long,
        val glyphCount: Int,
        val supportsLatin: Boolean,
        val supportsCjk: Boolean,
        val supportsRtl: Boolean,
        val licenseInfo: String,
    ) : FontInstallResult

    data class Error(val message: String) : FontInstallResult
}

/**
 * Information about an installed custom font.
 */
data class CustomFontInfo(
    val fileName: String,
    val displayName: String,
    val fontFamilyName: String,
    val fileSize: Long,
    val glyphCount: Int = 0,
    val supportsLatin: Boolean = false,
    val supportsCjk: Boolean = false,
    val supportsRtl: Boolean = false,
    val licenseInfo: String = "Unknown",
    val fontWeight: Int = 400,
    val fontStyle: String = "normal",
    val installedAt: Long = System.currentTimeMillis(),
) {
    val formattedSize: String
        get() = when {
            fileSize < 1024L -> "$fileSize B"
            fileSize < 1024L * 1024L -> "${fileSize / 1024L} KB"
            else -> String.format("%.1f MB", fileSize / (1024.0 * 1024.0))
        }

    val supportDescription: String
        get() = buildList {
            if (supportsLatin) add("Latin")
            if (supportsCjk) add("CJK")
            if (supportsRtl) add("RTL")
        }.joinToString(", ").ifBlank { "Basic" }
}
