package com.reader.app.data.pdf

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Manages scratch directories created for PdfBox-Android temp-file-backed parsing,
 * ensuring per-run temp files are deleted in `finally` and any leftovers from an
 * interrupted process are purged at app startup.
 */
object PdfTempFileCleaner {

    const val TEMP_ROOT_DIR_NAME = "pdfbox_extract_tmp"
    private const val TAG = "PdfTempFileCleaner"

    fun tempRootDir(context: Context): File =
        File(context.cacheDir, TEMP_ROOT_DIR_NAME)

    fun createRunTempDir(context: Context, assetId: String): File {
        val safeId = assetId.take(24).replace(Regex("[^A-Za-z0-9_-]"), "_")
        val dir = File(tempRootDir(context), "run_${safeId}_${System.nanoTime()}")
        dir.mkdirs()
        return dir
    }

    fun deleteDirQuietly(dir: File?) {
        if (dir == null) return
        try {
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete temporary PDF extraction directory ${dir.path}", e)
        }
    }

    fun cleanLeftoverTempFiles(context: Context) {
        try {
            val root = tempRootDir(context)
            if (!root.exists()) return
            root.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to clean leftover PDF extraction temp files", e)
        }
    }
}
