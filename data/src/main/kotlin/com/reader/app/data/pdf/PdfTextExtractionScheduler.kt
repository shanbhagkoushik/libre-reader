package com.reader.app.data.pdf

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.reader.app.core.model.BookEntity
import com.reader.app.core.model.PdfExtractionState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules and cancels background per-book PDF text extraction via [WorkManager].
 * Uses unique work per `assetId` with [ExistingWorkPolicy.KEEP] and requires battery not low.
 */
@Singleton
class PdfTextExtractionScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun enqueue(assetId: String) {
        if (assetId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val uniqueName = uniqueWorkName(assetId)
        val request = OneTimeWorkRequestBuilder<PdfTextExtractionWorker>()
            .setInputData(workDataOf(PdfTextExtractionWorker.KEY_ASSET_ID to assetId))
            .setConstraints(constraints)
            .addTag(uniqueName)
            .addTag(TAG_ALL_PDF_EXTRACTION)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueIfNeeded(book: BookEntity) {
        if (book.isPdf && PdfExtractionState.shouldSchedule(book.textExtractionStatus)) {
            enqueue(book.assetId)
        }
    }

    fun cancel(assetId: String) {
        if (assetId.isBlank()) return
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(assetId))
    }

    companion object {
        const val TAG_ALL_PDF_EXTRACTION = "pdf_text_extraction"

        fun uniqueWorkName(assetId: String): String = "pdf_text_extract_$assetId"
    }
}
