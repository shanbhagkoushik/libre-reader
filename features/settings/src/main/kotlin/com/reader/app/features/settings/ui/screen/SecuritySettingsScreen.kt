package com.reader.app.features.settings.ui.screen

import android.content.Context
import android.net.Uri
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reader.app.core.database.EncryptedDatabaseProvider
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
fun SecuritySettingsScreen(
    modifier: Modifier = Modifier,
    onBackPress: () -> Unit = {},
) {
    val viewModel: SecuritySettingsViewModel = viewModel()
    val colors = getLibraryColors()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportData(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importData(uri)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier.fillMaxWidth(),
                title = {
                    Text(
                        text = "Security",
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
            SecuritySection(
                title = "Database Encryption",
                icon = Icons.Filled.Security,
                colors = colors,
            ) {
                EncryptionSettingsCard(
                    isEnabled = uiState.isEncryptionEnabled,
                    hasMasterPassword = uiState.hasMasterPassword,
                    onToggle = { enabled ->
                        if (enabled) {
                            viewModel.showSetupMasterPasswordDialog()
                        } else {
                            viewModel.showDisableEncryptionDialog()
                        }
                    },
                    onChangePassword = { viewModel.showChangePasswordDialog() },
                    colors = colors,
                )
            }

            if (uiState.isEncryptionEnabled && uiState.hasMasterPassword) {
                SecuritySection(
                    title = "Biometric Unlock",
                    icon = Icons.Filled.Fingerprint,
                    colors = colors,
                ) {
                    BiometricSettingsCard(
                        isEnabled = uiState.isBiometricEnabled,
                        isBiometricAvailable = uiState.isBiometricAvailable,
                        biometricType = uiState.biometricType,
                        onToggle = { enabled -> viewModel.setBiometricEnabled(enabled) },
                        colors = colors,
                    )
                }

                SecuritySection(
                    title = "Auto-Lock",
                    icon = Icons.Filled.Lock,
                    colors = colors,
                ) {
                    AutoLockSettingsCard(
                        timeoutMinutes = uiState.autoLockTimeoutMinutes,
                        onTimeoutChange = { minutes -> viewModel.setAutoLockTimeout(minutes) },
                        colors = colors,
                    )
                }
            }

            SecuritySection(
                title = "Data Management",
                icon = Icons.Filled.Info,
                colors = colors,
            ) {
                DataManagementCard(
                    onExportData = {
                        exportLauncher.launch("reader-library-backup.db")
                    },
                    onImportData = {
                        importLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                    },
                    onDeleteAllData = { viewModel.showDeleteAllDataDialog() },
                    colors = colors,
                )
            }

            InfoCard(colors = colors)
        }
    }

    if (uiState.showSetupMasterPasswordDialog) {
        SetupMasterPasswordDialog(
            onDismiss = { viewModel.dismissSetupMasterPasswordDialog() },
            onConfirm = { password, confirmPassword ->
                viewModel.setupMasterPassword(password, confirmPassword)
            },
            colors = colors,
        )
    }
    if (uiState.showChangePasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { viewModel.dismissChangePasswordDialog() },
            onConfirm = { oldPassword, newPassword, confirmPassword ->
                viewModel.changeMasterPassword(oldPassword, newPassword, confirmPassword)
            },
            colors = colors,
        )
    }
    if (uiState.showDisableEncryptionDialog) {
        DisableEncryptionDialog(
            onDismiss = { viewModel.dismissDisableEncryptionDialog() },
            onConfirm = { password -> viewModel.disableEncryption(password) },
            colors = colors,
        )
    }
    if (uiState.showDeleteAllDataDialog) {
        DeleteAllDataDialog(
            onDismiss = { viewModel.dismissDeleteAllDataDialog() },
            onConfirm = { viewModel.deleteAllData() },
            colors = colors,
        )
    }
    uiState.showErrorMessage?.let { message ->
        SecurityMessageDialog(
            title = "Error",
            message = message,
            isError = true,
            onDismiss = { viewModel.dismissError() },
            colors = colors,
        )
    }
    uiState.showSuccessMessage?.let { message ->
        SecurityMessageDialog(
            title = "Success",
            message = message,
            isError = false,
            onDismiss = { viewModel.dismissSuccess() },
            colors = colors,
        )
    }
}

@Composable
fun SecuritySection(
    title: String,
    icon: ImageVector,
    colors: LibraryColors,
    content: @Composable () -> Unit,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                )
            }
            Divider(color = colors.divider)
            content()
        }
    }
}

@Composable
fun EncryptionSettingsCard(
    isEnabled: Boolean,
    hasMasterPassword: Boolean,
    onToggle: (Boolean) -> Unit,
    onChangePassword: () -> Unit,
    colors: LibraryColors,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Encrypt Database",
                    style = LibraryTypography.bodyLarge.copy(color = colors.onSurface),
                )
                Text(
                    text = if (hasMasterPassword) {
                        "Your data is protected with AES-256 encryption"
                    } else {
                        "Enable to protect your library data"
                    },
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                )
            }
            Switch(checked = isEnabled, onCheckedChange = onToggle)
        }
        if (hasMasterPassword) {
            Divider(color = colors.divider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onChangePassword) {
                    Text(
                        text = "Change Master Password",
                        style = LibraryTypography.labelLarge.copy(color = colors.primary),
                    )
                }
            }
        }
    }
}

@Composable
fun BiometricSettingsCard(
    isEnabled: Boolean,
    isBiometricAvailable: Boolean,
    biometricType: String,
    onToggle: (Boolean) -> Unit,
    colors: LibraryColors,
) {
    if (!isBiometricAvailable) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Biometric authentication is not available on this device",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Unlock with $biometricType",
                    style = LibraryTypography.bodyLarge.copy(color = colors.onSurface),
                )
                Text(
                    text = "Use biometrics to unlock the database",
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                )
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = onToggle,
                enabled = isBiometricAvailable,
            )
        }
    }
}

@Composable
fun AutoLockSettingsCard(
    timeoutMinutes: Int,
    onTimeoutChange: (Int) -> Unit,
    colors: LibraryColors,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Auto-lock timeout",
            style = LibraryTypography.bodyLarge.copy(color = colors.onSurface),
        )
        Text(
            text = "Automatically lock the database after inactivity",
            style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(1, 5, 15, 30, 60).forEach { minutes ->
                val isSelected = timeoutMinutes == minutes
                val label = when (minutes) {
                    60 -> "1 hour"
                    else -> "$minutes min"
                }
                OutlinedButton(
                    onClick = { onTimeoutChange(minutes) },
                    modifier = Modifier.weight(1f),
                    shape = LibraryShapes.small,
                ) {
                    Text(
                        text = label,
                        style = LibraryTypography.labelSmall.copy(
                            color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun DataManagementCard(
    onExportData: () -> Unit,
    onImportData: () -> Unit,
    onDeleteAllData: () -> Unit,
    colors: LibraryColors,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DataActionRow(
            title = "Export Data",
            subtitle = "Database only; imported book files aren't included",
            actionLabel = "Export",
            actionColor = colors.primary,
            onAction = onExportData,
            colors = colors,
        )
        Divider(color = colors.divider)
        DataActionRow(
            title = "Import Data",
            subtitle = "Restore a database backup from this installation",
            actionLabel = "Import",
            actionColor = colors.primary,
            onAction = onImportData,
            colors = colors,
        )
        Divider(color = colors.divider)
        DataActionRow(
            title = "Delete All Data",
            subtitle = "Permanently delete all books, annotations and settings",
            actionLabel = "Delete",
            actionColor = colors.error,
            onAction = onDeleteAllData,
            colors = colors,
        )
    }
}

@Composable
fun DataActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    actionColor: androidx.compose.ui.graphics.Color,
    onAction: () -> Unit,
    colors: LibraryColors,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = LibraryTypography.bodyMedium.copy(color = colors.onSurface))
            Text(
                text = subtitle,
                style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
            )
        }
        TextButton(onClick = onAction) {
            Text(text = actionLabel, style = LibraryTypography.labelLarge.copy(color = actionColor))
        }
    }
}

@Composable
fun InfoCard(colors: LibraryColors) {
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
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "About Encryption",
                    style = LibraryTypography.titleMedium.copy(color = colors.onSurface),
                )
            }
            Text(
                text = "The app uses SQLCipher with AES-256 encryption to protect your " +
                    "reading data. Your master password is never stored - only a derived key " +
                    "is kept in the Android Keystore, which is hardware-backed when available.",
                style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
            )
            Text(
                text = "If you forget your master password, use 'Delete All Data' to reset " +
                    "the app, but all local data will be permanently lost.",
                style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
fun SetupMasterPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    colors: LibraryColors,
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val passwordsMatch = password == confirmPassword && password.length >= 8
    val errorMessage = if (password.isNotEmpty() && confirmPassword.isNotEmpty() && !passwordsMatch) {
        "Passwords do not match (minimum 8 characters)"
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Set Master Password",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Create a master password to encrypt your database. This " +
                        "password cannot be recovered if forgotten.",
                    style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Master Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = LibraryTypography.bodySmall.copy(color = colors.error),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (passwordsMatch) onConfirm(password, confirmPassword) },
                enabled = passwordsMatch,
            ) {
                Text(
                    "Set Password",
                    style = LibraryTypography.labelLarge.copy(color = colors.primary),
                )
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
fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
    colors: LibraryColors,
) {
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val passwordsMatch = newPassword == confirmPassword && newPassword.length >= 8
    val errorMessage = if (newPassword.isNotEmpty() &&
        confirmPassword.isNotEmpty() &&
        !passwordsMatch
    ) {
        "New passwords do not match (minimum 8 characters)"
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Change Master Password",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Enter your current password and a new password.",
                    style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                )
                OutlinedTextField(
                    value = oldPassword,
                    onValueChange = { oldPassword = it },
                    label = { Text("Current Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("New Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm New Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = LibraryTypography.bodySmall.copy(color = colors.error),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (passwordsMatch) onConfirm(oldPassword, newPassword, confirmPassword)
                },
                enabled = passwordsMatch,
            ) {
                Text(
                    "Change Password",
                    style = LibraryTypography.labelLarge.copy(color = colors.primary),
                )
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
fun DisableEncryptionDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    colors: LibraryColors,
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Disable Encryption",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.CenterHorizontally),
                )
                Text(
                    text = "Disabling encryption decrypts your database. Your master " +
                        "password is required to confirm.",
                    style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Warning: your data will no longer be protected at rest.",
                    style = LibraryTypography.bodySmall.copy(color = colors.error),
                    textAlign = TextAlign.Center,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Master Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty(),
            ) {
                Text("Disable", style = LibraryTypography.labelLarge.copy(color = colors.error))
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
fun DeleteAllDataDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    colors: LibraryColors,
) {
    var confirmationText by remember { mutableStateOf("") }
    val isConfirmed = confirmationText == "DELETE"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete All Data",
                style = LibraryTypography.titleLarge.copy(color = colors.onSurface),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.CenterHorizontally),
                )
                Text(
                    text = "This permanently deletes ALL local data: books, collections, " +
                        "annotations, progress and settings. Export a local backup first " +
                        "if you may need to restore this data later.",
                    style = LibraryTypography.bodyMedium.copy(color = colors.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Type \"DELETE\" to confirm",
                    style = LibraryTypography.bodySmall.copy(color = colors.onSurfaceVariant),
                )
                OutlinedTextField(
                    value = confirmationText,
                    onValueChange = { confirmationText = it },
                    label = { Text("Confirmation") },
                    singleLine = true,
                    isError = confirmationText.isNotEmpty() && !isConfirmed,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = isConfirmed) {
                Text(
                    "Delete Everything",
                    style = LibraryTypography.labelLarge.copy(color = colors.error),
                )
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
fun SecurityMessageDialog(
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
class SecuritySettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val encryptionProvider: EncryptedDatabaseProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecurityUiState())
    val uiState: StateFlow<SecurityUiState> = _uiState

    init {
        loadState()
    }

    private fun loadState() {
        _uiState.update { state ->
            state.copy(
                isEncryptionEnabled = encryptionProvider.isEncryptionEnabled,
                hasMasterPassword = encryptionProvider.hasMasterPassword,
                isBiometricEnabled = getBiometricEnabled(),
                autoLockTimeoutMinutes = getAutoLockTimeout(),
            )
        }
        checkBiometricAvailability()
    }

    private fun checkBiometricAvailability() {
        val biometricManager = BiometricManager.from(context)
        val canAuthenticate = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        val biometricType = when {
            biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS -> "Fingerprint"
            biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS -> "Face Recognition"
            else -> "Biometric"
        }
        _uiState.update { state ->
            state.copy(
                isBiometricAvailable = canAuthenticate == BiometricManager.BIOMETRIC_SUCCESS,
                biometricType = biometricType,
            )
        }
    }

    fun showSetupMasterPasswordDialog() {
        _uiState.update { it.copy(showSetupMasterPasswordDialog = true) }
    }

    fun dismissSetupMasterPasswordDialog() {
        _uiState.update { it.copy(showSetupMasterPasswordDialog = false) }
    }

    fun setupMasterPassword(password: String, confirmPassword: String) {
        if (password != confirmPassword) {
            showError("Passwords do not match")
            return
        }
        if (password.length < 8) {
            showError("Password must be at least 8 characters")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                encryptionProvider.initializeEncryption(password)
                _uiState.update { state ->
                    state.copy(
                        isEncryptionEnabled = true,
                        hasMasterPassword = true,
                        showSetupMasterPasswordDialog = false,
                        showSuccessMessage = "Master password set successfully. Database is now encrypted.",
                    )
                }
                com.reader.app.core.database.AppDatabase.clearInstance()
            } catch (e: Exception) {
                showError("Failed to set master password: ${e.message}")
            }
        }
    }

    fun showChangePasswordDialog() {
        _uiState.update { it.copy(showChangePasswordDialog = true) }
    }

    fun dismissChangePasswordDialog() {
        _uiState.update { it.copy(showChangePasswordDialog = false) }
    }

    fun changeMasterPassword(oldPassword: String, newPassword: String, confirmPassword: String) {
        if (newPassword != confirmPassword) {
            showError("New passwords do not match")
            return
        }
        if (newPassword.length < 8) {
            showError("Password must be at least 8 characters")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val success = encryptionProvider.changeMasterPassword(oldPassword, newPassword)
                if (success) {
                    _uiState.update { state ->
                        state.copy(
                            showChangePasswordDialog = false,
                            showSuccessMessage = "Master password changed successfully.",
                        )
                    }
                    com.reader.app.core.database.AppDatabase.clearInstance()
                } else {
                    showError("Current password is incorrect")
                }
            } catch (e: Exception) {
                showError("Failed to change password: ${e.message}")
            }
        }
    }

    fun showDisableEncryptionDialog() {
        _uiState.update { it.copy(showDisableEncryptionDialog = true) }
    }

    fun dismissDisableEncryptionDialog() {
        _uiState.update { it.copy(showDisableEncryptionDialog = false) }
    }

    fun disableEncryption(password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = encryptionProvider.unlockWithMasterPassword(password)
                if (key != null) {
                    val success = encryptionProvider.disableEncryption()
                    if (success) {
                        _uiState.update { state ->
                            state.copy(
                                isEncryptionEnabled = false,
                                hasMasterPassword = false,
                                isBiometricEnabled = false,
                                showDisableEncryptionDialog = false,
                                showSuccessMessage = "Encryption disabled. Database is no longer encrypted.",
                            )
                        }
                        com.reader.app.core.database.AppDatabase.clearInstance()
                    } else {
                        showError("Failed to disable encryption")
                    }
                } else {
                    showError("Incorrect master password")
                }
            } catch (e: Exception) {
                showError("Failed to disable encryption: ${e.message}")
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isBiometricEnabled = enabled) }
        saveBiometricEnabled(enabled)
    }

    fun setAutoLockTimeout(minutes: Int) {
        _uiState.update { it.copy(autoLockTimeoutMinutes = minutes) }
        saveAutoLockTimeout(minutes)
    }

    fun exportData(destination: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val database = context.getDatabasePath("reader_database")
                if (!database.isFile) {
                    showError("The library database is not available yet")
                    return@launch
                }
                val output = context.contentResolver.openOutputStream(destination, "wt")
                    ?: throw IllegalStateException("Could not open the selected backup file")
                database.inputStream().use { input ->
                    output.use { input.copyTo(it) }
                }
                showSuccess("Library backup exported successfully")
            } catch (e: Exception) {
                showError("Export failed: ${e.message}")
            }
        }
    }

    fun importData(source: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                com.reader.app.core.database.AppDatabase.clearInstance()
                val database = context.getDatabasePath("reader_database")
                database.parentFile?.let { parent ->
                    if (!parent.exists()) parent.mkdirs()
                }
                val temporary = File(database.parentFile, "${database.name}.import")
                val input = context.contentResolver.openInputStream(source)
                    ?: throw IllegalStateException("Could not open the selected backup")
                temporary.outputStream().use { output ->
                    input.use { it.copyTo(output) }
                }
                if (temporary.length() < 16) {
                    temporary.delete()
                    throw IllegalStateException("The selected file is not a valid SQLite backup")
                }
                File(database.absolutePath + "-wal").delete()
                File(database.absolutePath + "-shm").delete()
                if (database.exists() && !database.delete()) {
                    temporary.delete()
                    throw IllegalStateException("Could not replace the existing library")
                }
                if (!temporary.renameTo(database)) {
                    temporary.copyTo(database, overwrite = true)
                    temporary.delete()
                }
                showSuccess("Library backup imported successfully")
            } catch (e: Exception) {
                showError("Import failed: ${e.message}")
            }
        }
    }

    fun showDeleteAllDataDialog() {
        _uiState.update { it.copy(showDeleteAllDataDialog = true) }
    }

    fun dismissDeleteAllDataDialog() {
        _uiState.update { it.copy(showDeleteAllDataDialog = false) }
    }

    fun deleteAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                encryptionProvider.deleteAllData()
                _uiState.update { state ->
                    state.copy(
                        isEncryptionEnabled = false,
                        hasMasterPassword = false,
                        isBiometricEnabled = false,
                        showDeleteAllDataDialog = false,
                        showSuccessMessage = "All data deleted successfully.",
                    )
                }
                com.reader.app.core.database.AppDatabase.clearInstance()
            } catch (e: Exception) {
                showError("Failed to delete data: ${e.message}")
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(showErrorMessage = null) }
    }

    fun dismissSuccess() {
        _uiState.update { it.copy(showSuccessMessage = null) }
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(showErrorMessage = message) }
    }

    private fun showSuccess(message: String) {
        _uiState.update { it.copy(showSuccessMessage = message) }
    }

    private fun getBiometricEnabled(): Boolean {
        return context.getSharedPreferences(SECURITY_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    private fun saveBiometricEnabled(enabled: Boolean) {
        context.getSharedPreferences(SECURITY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
            .apply()
    }

    private fun getAutoLockTimeout(): Int {
        return context.getSharedPreferences(SECURITY_PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_AUTO_LOCK_TIMEOUT, 5)
    }

    private fun saveAutoLockTimeout(minutes: Int) {
        context.getSharedPreferences(SECURITY_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_AUTO_LOCK_TIMEOUT, minutes)
            .apply()
    }

    private companion object {
        const val SECURITY_PREFS = "security_prefs"
        const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        const val KEY_AUTO_LOCK_TIMEOUT = "auto_lock_timeout"
    }
}

data class SecurityUiState(
    val isEncryptionEnabled: Boolean = false,
    val hasMasterPassword: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val isBiometricAvailable: Boolean = false,
    val biometricType: String = "Biometric",
    val autoLockTimeoutMinutes: Int = 5,
    val showSetupMasterPasswordDialog: Boolean = false,
    val showChangePasswordDialog: Boolean = false,
    val showDisableEncryptionDialog: Boolean = false,
    val showDeleteAllDataDialog: Boolean = false,
    val showErrorMessage: String? = null,
    val showSuccessMessage: String? = null,
)
