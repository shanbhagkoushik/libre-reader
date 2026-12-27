package com.reader.app.features.library.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.reader.app.ui.R
import com.reader.app.data.importer.BookFormat
import com.reader.app.ui.components.LibreSheetHeader
import com.reader.app.ui.theme.LibreDesignTokens
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette

private val conversionGroups = listOf(
    listOf(BookFormat.TXT, BookFormat.MARKDOWN, BookFormat.HTML),
    listOf(BookFormat.FB2, BookFormat.FBZ),
    listOf(BookFormat.DOCX, BookFormat.ODT, BookFormat.RTF),
)

val LIBRE_ALL_IMPORT_MIMES = BookFormat.pickerTypes
val LIBRE_EPUB_IMPORT_MIMES = arrayOf("application/epub+zip")
val LIBRE_PDF_IMPORT_MIMES = arrayOf("application/pdf")

/**
 * Import books from the system document picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportBooksBottomSheet(
    onDismiss: () -> Unit,
    onPickFiles: (Array<String>) -> Unit,
    palette: LibrePalette = LocalLibrePalette.current,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.surface,
        scrimColor = LibreDesignTokens.Scrim.copy(alpha = 0.34f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            LibreSheetHeader(
                title = "Bring your books",
                onClose = onDismiss,
                closeContainerColor = palette.pageBackground,
                palette = palette,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Text and document files are converted to EPUB on this device.",
                style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ImportFormatCard(
                    title = "EPUB",
                    subtitle = "Flows with your settings",
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPickFiles(LIBRE_EPUB_IMPORT_MIMES)
                    },
                )
                ImportFormatCard(
                    title = "PDF",
                    subtitle = "Keeps its original layout",
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPickFiles(LIBRE_PDF_IMPORT_MIMES)
                    },
                )
            }

            for (formats in conversionGroups) {
                Text(
                    text = formats.joinToString(" · ") { it.label },
                    style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LibreDesignTokens.SheetHorizontalPadding)
                        .clickable {
                            onDismiss()
                            val types = formats.flatMap { it.mimes.asList() } + "application/octet-stream"
                            onPickFiles(types.distinct().toTypedArray())
                        }
                        .padding(vertical = LibreDesignTokens.SheetRowPadding),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.accent)
                    .clickable {
                        onDismiss()
                        onPickFiles(LIBRE_ALL_IMPORT_MIMES)
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_libre_upload),
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = "Choose files",
                    style = LibreTextStyles.Label16Medium.copy(color = palette.onAccent),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "On-device. No account needed.\nYour reading stays yours.",
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
        }
    }
}

@Composable
private fun ImportFormatCard(
    title: String,
    subtitle: String,
    palette: LibrePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(108.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.pageBackground)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_libre_file),
            contentDescription = title,
            tint = palette.primaryText,
            modifier = Modifier.size(24.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
            )
            Text(
                text = subtitle,
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ImportProgressDialog(stage: String, cancel: () -> Unit) {
    val palette = LocalLibrePalette.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = cancel,
        containerColor = palette.surface,
        text = { Text(stage.ifBlank { "Importing…" }, color = palette.primaryText, style = LibreTextStyles.Body16) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = cancel) {
                Text("Cancel", color = palette.accent, style = LibreTextStyles.Label16Medium)
            }
        },
    )
}
