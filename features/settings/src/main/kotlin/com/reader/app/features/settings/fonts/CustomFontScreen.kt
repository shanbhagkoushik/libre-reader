package com.reader.app.features.settings.fonts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.features.library.theme.LibraryColors
import com.reader.app.features.library.theme.LibraryElevation
import com.reader.app.features.library.theme.LibraryShapes
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomFontScreen(
    modifier: Modifier = Modifier,
    onBackPress: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: CustomFontViewModel = viewModel()
    val colors = getLibraryColors()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pickFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.handleFontPickResult(
            requestCode = CustomFontManager.PICK_FONT_REQUEST_CODE,
            resultCode = result.resultCode,
            data = result.data,
        )
    }

    LaunchedEffect(pickFontLauncher) {
        viewModel.setPickFontLauncher(pickFontLauncher)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier.fillMaxWidth(),
                title = {
                    Text(
                        text = "Custom Fonts",
                        style = LibraryTypography.headlineMedium.copy(color = colors.onSurface),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onSurface,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.showAddFontDialog() }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add font",
                            tint = colors.onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surfaceElevated,
                    titleContentColor = colors.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CustomFontInfoCard(colors = colors)

            if (uiState.installedFonts.isEmpty()) {
                EmptyFontsCard(onAddFont = { viewModel.showAddFontDialog() }, colors = colors)
            } else {
                InstalledFontsCard(
                    fonts = uiState.installedFonts,
                    currentDefault = uiState.defaultCustomFont,
                    onPreview = { viewModel.showPreview(it) },
                    onSetDefault = { viewModel.setAsDefaultFont(it) },
                    onDelete = { viewModel.showDeleteConfirmation(it) },
                    colors = colors,
                )
            }
        }
    }

    if (uiState.showAddFontDialog) {
        AddFontDialog(
            onDismiss = { viewModel.dismissAddFontDialog() },
            onPickFont = { viewModel.pickFontFile() },
            colors = colors,
        )
    }
    uiState.showPreviewFont?.let { font ->
        FontPreviewDialog(
            font = font,
            onDismiss = { viewModel.dismissPreview() },
            onSetAsDefault = { viewModel.setAsDefaultFont(font) },
            colors = colors,
        )
    }
    uiState.showDeleteConfirmation?.let { font ->
        DeleteFontDialog(
            font = font,
            onDismiss = { viewModel.dismissDeleteConfirmation() },
            onConfirm = { viewModel.deleteFont(font) },
            colors = colors,
        )
    }
    uiState.showErrorMessage?.let { message ->
        MessageDialog(
            title = "Error",
            message = message,
            isError = true,
            onDismiss = { viewModel.dismissError() },
            colors = colors,
        )
    }
    uiState.showSuccessMessage?.let { message ->
        MessageDialog(
            title = "Success",
            message = message,
            isError = false,
            onDismiss = { viewModel.dismissSuccess() },
            colors = colors,
        )
    }
}

@Composable
fun CustomFontInfoCard(colors: LibraryColors) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = LibraryElevation.Level1),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
        shape = LibraryShapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Custom Fonts",
                    style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                )
            }
            Text(
                text = "Add your own .ttf or .otf font files. Fonts are stored inside the " +
                    "app's private storage and can be removed at any time.",
                style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
fun EmptyFontsCard(onAddFont: () -> Unit, colors: LibraryColors) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = LibraryElevation.Level1),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
        shape = LibraryShapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "No custom fonts installed",
                style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Pick a .ttf or .otf file to personalize your reading experience.",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAddFont) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Font")
            }
        }
    }
}

@Composable
fun InstalledFontsCard(
    fonts: List<CustomFontInfo>,
    currentDefault: String?,
    onPreview: (CustomFontInfo) -> Unit,
    onSetDefault: (CustomFontInfo) -> Unit,
    onDelete: (CustomFontInfo) -> Unit,
    colors: LibraryColors,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = LibraryElevation.Level1),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceElevated),
        shape = LibraryShapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Installed Fonts (${fonts.size})",
                style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
            )
            Divider(color = colors.divider)
            fonts.forEach { font ->
                FontListItem(
                    font = font,
                    isDefault = currentDefault == font.fontFamilyName,
                    onPreview = { onPreview(font) },
                    onSetDefault = { onSetDefault(font) },
                    onDelete = { onDelete(font) },
                    colors = colors,
                )
            }
        }
    }
}

@Composable
fun FontListItem(
    font: CustomFontInfo,
    isDefault: Boolean,
    onPreview: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
    colors: LibraryColors,
) {
    val borderColor = if (isDefault) colors.primary else colors.divider
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(if (isDefault) 2.dp else 1.dp, borderColor), LibraryShapes.small)
            .clip(LibraryShapes.small)
            .background(
                if (isDefault) colors.primary.copy(alpha = 0.08f) else colors.surface,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Aa", style = LibraryTypography.titleMedium.copy(color = colors.onSurface))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = font.displayName,
                        style = LibraryTypography.titleSmall.copy(color = colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isDefault) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Default",
                            style = LibraryTypography.labelSmall.copy(color = colors.primary),
                        )
                    }
                }
                Text(
                    text = "${font.supportDescription} • ${font.formattedSize}",
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onPreview) {
                Text("Preview", style = LibraryTypography.labelSmall.copy(color = colors.primary))
            }
            if (!isDefault) {
                TextButton(onClick = onSetDefault) {
                    Text(
                        "Set Default",
                        style = LibraryTypography.labelSmall.copy(color = colors.primary),
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete font",
                    tint = colors.error,
                )
            }
        }
    }
}

@Composable
fun AddFontDialog(
    onDismiss: () -> Unit,
    onPickFont: () -> Unit,
    colors: LibraryColors,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Add Custom Font",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Text(
                text = "Select a .ttf or .otf font file from your device. The file is " +
                    "validated and copied into the app before it is used.",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        },
        confirmButton = {
            TextButton(onClick = onPickFont) {
                Text("Choose File", style = LibraryTypography.labelLarge.copy(color = colors.primary))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "Cancel",
                    style = LibraryTypography.labelLarge.copy(color = colors.onSurfaceVariant),
                )
            }
        },
    )
}

@Composable
fun FontPreviewDialog(
    font: CustomFontInfo,
    onDismiss: () -> Unit,
    onSetAsDefault: () -> Unit,
    colors: LibraryColors,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Preview: ${font.displayName}",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "The quick brown fox jumps over the lazy dog.",
                        style = LibraryTypography.bodyMedium.copy(color = colors.onSurface),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                FontDetailRow(label = "Family", value = font.fontFamilyName, colors = colors)
                FontDetailRow(label = "Weight", value = font.fontWeight.toString(), colors = colors)
                FontDetailRow(label = "Style", value = font.fontStyle, colors = colors)
                FontDetailRow(label = "Glyphs", value = font.glyphCount.toString(), colors = colors)
                FontDetailRow(label = "Size", value = font.formattedSize, colors = colors)
                FontDetailRow(label = "Support", value = font.supportDescription, colors = colors)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSetAsDefault(); onDismiss() }) {
                Text(
                    "Set as Default",
                    style = LibraryTypography.labelLarge.copy(color = colors.primary),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", style = LibraryTypography.labelLarge.copy(color = colors.onSurfaceVariant))
            }
        },
    )
}

@Composable
fun FontDetailRow(label: String, value: String, colors: LibraryColors) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
        )
        Text(
            text = value,
            style = LibraryTypography.bodySmall.copy(color = colors.onSurface),
        )
    }
}

@Composable
fun DeleteFontDialog(
    font: CustomFontInfo,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    colors: LibraryColors,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete Font",
                style = LibraryTypography.titleLarge.copy(color = colors.error),
            )
        },
        text = {
            Text(
                text = "Delete \"${font.displayName}\"? This cannot be undone.",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text("Delete", style = LibraryTypography.labelLarge.copy(color = colors.error))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    "Cancel",
                    style = LibraryTypography.labelLarge.copy(color = colors.onSurfaceVariant),
                )
            }
        },
    )
}

@Composable
fun MessageDialog(
    title: String,
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    colors: LibraryColors,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isError) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    contentDescription = title,
                    tint = if (isError) colors.error else colors.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = LibraryTypography.titleMedium.copy(
                        color = if (isError) colors.error else colors.onSurface,
                    ),
                )
            }
        },
        text = {
            Text(
                text = message,
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", style = LibraryTypography.labelLarge.copy(color = colors.primary))
            }
        },
    )
}

@HiltViewModel
class CustomFontViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fontManager: CustomFontManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomFontUiState())
    val uiState: StateFlow<CustomFontUiState> = _uiState

    private var pickFontLauncher: ActivityResultLauncher<Intent>? = null

    init {
        loadFonts()
    }

    fun setPickFontLauncher(launcher: ActivityResultLauncher<Intent>) {
        pickFontLauncher = launcher
    }

    private fun loadFonts() {
        viewModelScope.launch(Dispatchers.IO) {
            val fonts = fontManager.getInstalledFonts()
            val default = getDefaultFontSetting()
            _uiState.update { state ->
                state.copy(installedFonts = fonts, defaultCustomFont = default)
            }
        }
    }

    private fun getDefaultFontSetting(): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DEFAULT_FONT, null)
    }

    private fun saveDefaultFontSetting(fontFamilyName: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEFAULT_FONT, fontFamilyName)
            .apply()
    }

    fun showAddFontDialog() {
        _uiState.update { it.copy(showAddFontDialog = true) }
    }

    fun dismissAddFontDialog() {
        _uiState.update { it.copy(showAddFontDialog = false) }
    }

    fun pickFontFile() {
        val launcher = pickFontLauncher
        if (launcher == null) {
            _uiState.update { it.copy(showErrorMessage = "Font picker is not available") }
            return
        }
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
        launcher.launch(intent)
        dismissAddFontDialog()
    }

    fun handleFontPickResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        val uri: Uri = data?.data ?: return
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = fontManager.installFontFromUri(uri)) {
                is FontInstallResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            installedFonts = fontManager.getInstalledFonts(),
                            showSuccessMessage = "Font \"${result.displayName}\" installed successfully!",
                        )
                    }
                }

                is FontInstallResult.Error -> {
                    _uiState.update { state -> state.copy(showErrorMessage = result.message) }
                }
            }
        }
    }

    fun showPreview(font: CustomFontInfo) {
        _uiState.update { it.copy(showPreviewFont = font) }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(showPreviewFont = null) }
    }

    fun showDeleteConfirmation(font: CustomFontInfo) {
        _uiState.update { it.copy(showDeleteConfirmation = font) }
    }

    fun dismissDeleteConfirmation() {
        _uiState.update { it.copy(showDeleteConfirmation = null) }
    }

    fun deleteFont(font: CustomFontInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = fontManager.deleteFont(font.fileName)
            if (success) {
                val currentDefault = _uiState.value.defaultCustomFont
                val newDefault = if (currentDefault == font.fontFamilyName) null else currentDefault
                if (newDefault != currentDefault) {
                    saveDefaultFontSetting(newDefault)
                }
                _uiState.update { state ->
                    state.copy(
                        installedFonts = fontManager.getInstalledFonts(),
                        defaultCustomFont = newDefault,
                        showDeleteConfirmation = null,
                        showSuccessMessage = "Font \"${font.displayName}\" deleted.",
                    )
                }
            } else {
                _uiState.update { it.copy(showErrorMessage = "Failed to delete font") }
            }
        }
    }

    fun setAsDefaultFont(font: CustomFontInfo) {
        if (font.fontFamilyName == "system" || font.fileName.isBlank()) {
            saveDefaultFontSetting(null)
            _uiState.update { it.copy(defaultCustomFont = null) }
        } else {
            saveDefaultFontSetting(font.fontFamilyName)
            _uiState.update { it.copy(defaultCustomFont = font.fontFamilyName) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(showErrorMessage = null) }
    }

    fun dismissSuccess() {
        _uiState.update { it.copy(showSuccessMessage = null) }
    }

    private companion object {
        const val PREFS_NAME = "font_prefs"
        const val KEY_DEFAULT_FONT = "default_custom_font"
    }
}

data class CustomFontUiState(
    val installedFonts: List<CustomFontInfo> = emptyList(),
    val defaultCustomFont: String? = null,
    val showAddFontDialog: Boolean = false,
    val showPreviewFont: CustomFontInfo? = null,
    val showDeleteConfirmation: CustomFontInfo? = null,
    val showErrorMessage: String? = null,
    val showSuccessMessage: String? = null,
)
