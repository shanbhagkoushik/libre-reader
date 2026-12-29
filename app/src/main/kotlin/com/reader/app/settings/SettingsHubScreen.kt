package com.reader.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreIconButton
import com.reader.app.ui.theme.LibreAppearanceMode
import com.reader.app.ui.theme.LibrePalette
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LibreThemeController
import com.reader.app.ui.theme.LocalLibrePalette

/**
 * Libre Reader settings hub (accessible from Home brand mark) with Appearance, Privacy, and Custom Fonts.
 */
@Composable
fun SettingsHubScreen(
    onSecurityClick: () -> Unit,
    onFontsClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLibrePalette.current
    val context = LocalContext.current
    val appearanceMode by LibreThemeController.appearanceMode.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LibreIconButton(
                iconRes = R.drawable.ic_libre_back,
                contentDescription = "Back",
                onClick = onBackClick,
                containerColor = palette.surface,
                iconTint = palette.primaryText,
            )
            Text(
                text = "Settings",
                style = LibreTextStyles.Headline30.copy(color = palette.primaryText),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "APPEARANCE",
                style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            )
            val modes = LibreAppearanceMode.values()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.toList().chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { mode ->
                            val selected = appearanceMode == mode
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) palette.container else palette.surface)
                                    .clickable {
                                        LibreThemeController.setAppearanceMode(context, mode)
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = mode.label,
                                    style = LibreTextStyles.Label14Medium.copy(color = palette.primaryText),
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_libre_check_20),
                                        contentDescription = null,
                                        tint = palette.primaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "PRIVACY & SECURITY",
                style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            )
            LibreSettingsEntry(
                title = "Security & encryption",
                subtitle = "Database encryption, biometric unlock, auto-lock",
                icon = Icons.Filled.Lock,
                palette = palette,
                onClick = onSecurityClick,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "TYPOGRAPHY",
                style = LibreTextStyles.Eyebrow.copy(color = palette.secondaryText),
            )
            LibreSettingsEntry(
                title = "Custom reading fonts",
                subtitle = "Install and manage custom font files",
                icon = Icons.Filled.TextFields,
                palette = palette,
                onClick = onFontsClick,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.container)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            com.reader.app.ui.components.LibreLogo(
                compact = true,
                palette = palette,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Libre Reader",
                    style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                )
                Text(
                    text = "Version ${com.reader.app.BuildConfig.VERSION_NAME}",
                    style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                )
            }
        }
    }
}

@Composable
private fun LibreSettingsEntry(
    title: String,
    subtitle: String,
    icon: ImageVector,
    palette: LibrePalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.surface)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.primaryText,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
            )
            Text(
                text = subtitle,
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            )
        }
    }
}
