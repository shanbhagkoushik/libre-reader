package com.reader.app.features.library.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reader.app.features.library.model.BookDisplayModel
import com.reader.app.features.library.theme.CoverAspectRatio
import com.reader.app.features.library.theme.LibraryTypography
import com.reader.app.features.library.theme.getLibraryColors
import com.reader.app.ui.R
import com.reader.app.ui.components.LibreBookCoverArtwork
import com.reader.app.ui.theme.LibreTextStyles
import com.reader.app.ui.theme.LocalLibrePalette

@Composable
fun BookCover(
    model: BookDisplayModel,
    modifier: Modifier = Modifier,
    aspectRatio: Float = CoverAspectRatio.PORTRAIT,
    showProgressBadge: Boolean = true,
    showContentTypeBadge: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalLibrePalette.current
    val clickableModifier = if (onClick != null) {
        Modifier.clickable { onClick() }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(clickableModifier)
            .aspectRatio(aspectRatio),
    ) {
        LibreBookCoverArtwork(
            title = model.book.title,
            author = model.book.author,
            seed = model.book.assetId,
            coverPath = model.book.coverUrl,
            cornerRadius = 14.dp,
            titleFontSize = 18.sp,
            authorFontSize = 8.5.sp,
            progress = model.displayProgress,
            showProgress = showProgressBadge && model.hasProgress,
            palette = palette,
            modifier = Modifier.matchParentSize(),
        )

        if (showContentTypeBadge && model.book.isPdf) {
            Text(
                text = "PDF",
                style = LibreTextStyles.Micro10.copy(color = Color(0xFFF5EAD2)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x66101A15))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridItem(
    model: BookDisplayModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onInfoClick: (() -> Unit)? = null,
) {
    val palette = LocalLibrePalette.current
    Column(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onInfoClick,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            LibreBookCoverArtwork(
                title = model.book.title,
                author = model.book.author,
                seed = model.book.assetId,
                coverPath = model.book.coverUrl,
                cornerRadius = 16.dp,
                titleFontSize = 18.sp,
                authorFontSize = 8.5.sp,
                progress = model.displayProgress,
                showProgress = model.hasProgress,
                palette = palette,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.66f),
            )
            if (onInfoClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x3D101A15))
                        .clickable(onClick = onInfoClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_libre_more),
                        contentDescription = "Book details",
                        tint = Color(0xFFF5EAD2),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = model.book.title,
            style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = model.book.author.ifBlank { model.contentTypeLabel },
            style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun BookListItem(
    model: BookDisplayModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalLibrePalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .clickable { onClick() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibreBookCoverArtwork(
            title = model.book.title,
            author = model.book.author,
            seed = model.book.assetId,
            coverPath = model.book.coverUrl,
            cornerRadius = 10.dp,
            compactMini = true,
            palette = palette,
            modifier = Modifier
                .width(52.dp)
                .height(74.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.book.title,
                style = LibreTextStyles.Label16Medium.copy(color = palette.primaryText),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = model.book.author.ifBlank { model.contentTypeLabel },
                style = LibreTextStyles.Caption12.copy(color = palette.secondaryText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (model.hasProgress) {
                ReadingProgressBar(
                    progress = model.displayProgress,
                    color = palette.accent,
                    trackColor = palette.progressTrack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
                Text(
                    text = model.formattedProgress,
                    style = LibreTextStyles.Micro10.copy(color = palette.secondaryText),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
fun ReadingProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(height)
                .background(color),
        )
    }
}

@Composable
fun RatingStars(
    rating: Int,
    maxRating: Int = 5,
    size: Dp = 16.dp,
    interactive: Boolean = false,
    onRatingChange: ((Int) -> Unit)? = null,
) {
    val palette = LocalLibrePalette.current
    Row {
        for (index in 1..maxRating) {
            val filled = index <= rating
            Icon(
                imageVector = if (filled) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier
                    .size(size)
                    .then(
                        if (interactive && onRatingChange != null) {
                            Modifier.clickable { onRatingChange(index) }
                        } else {
                            Modifier
                        }
                    ),
            )
        }
    }
}

@Composable
fun ExpandableText(
    text: String,
    maxLines: Int = 4,
    style: TextStyle = LibraryTypography.bodyMedium,
    color: Color = getLibraryColors().onSurface,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(
            text = text,
            style = style.copy(color = color),
            maxLines = if (expanded) Int.MAX_VALUE else maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (expanded) "Show less" else "Show more",
            style = LibraryTypography.labelMedium.copy(color = getLibraryColors().primary),
            modifier = Modifier
                .padding(top = 4.dp)
                .clickable { expanded = !expanded },
        )
    }
}
