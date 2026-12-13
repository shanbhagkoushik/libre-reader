package com.reader.app.features.library.ui.screen

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reader.app.ui.components.LibreLogo
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette
import kotlinx.coroutines.delay

/**
 * Libre Reader splash screen.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalLibrePalette.current
    var started by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }

    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0.35f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "splashLoading",
    )

    LaunchedEffect(Unit) {
        started = true
        delay(920L)
        if (!completed) {
            completed = true
            onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.container)
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!completed) {
                    completed = true
                    onFinished()
                }
            }
            .padding(horizontal = 32.dp, vertical = 48.dp),
    ) {
        // Quiet frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.pageBackground)
                .padding(horizontal = 24.dp, vertical = 32.dp),
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LibreLogo(
                    compact = false,
                    palette = palette,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Libre Reader",
                    style = LibreTextStyles.Display40.copy(color = palette.primaryText),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Your books. Your pace.",
                    style = LibreTextStyles.Body16.copy(color = palette.secondaryText),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(28.dp))
                // 80×3dp loading rail with accent fill
                Box(
                    modifier = Modifier
                        .width(80.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.container),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0.2f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.accent),
                    )
                }
            }

            Text(
                text = "A LITTLE ROOM TO READ",
                style = LibreTextStyles.Eyebrow.copy(
                    color = palette.secondaryText,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
