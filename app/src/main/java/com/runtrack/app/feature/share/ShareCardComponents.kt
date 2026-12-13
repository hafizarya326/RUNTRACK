package com.runtrack.app.feature.share

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.runtrack.app.R
import com.runtrack.app.core.theme.RunTrackCheckerDark
import com.runtrack.app.core.theme.RunTrackCheckerLight
import com.runtrack.app.core.theme.RunTrackTheme
import com.runtrack.app.export.ShareCardAspect
import com.runtrack.app.export.ShareCardBackground
import com.runtrack.app.export.ShareCardColorOption
import com.runtrack.app.export.ShareCardConfig

@Composable
fun ShareCardPreviewFrame(
    previewImage: ImageBitmap?,
    aspect: ShareCardAspect,
    showCheckerboard: Boolean,
    isRendering: Boolean,
    modifier: Modifier = Modifier
) {
    val ratio = aspect.widthPx.toFloat() / aspect.heightPx.toFloat()
    val maxWidth = if (aspect == ShareCardAspect.PORTRAIT_9_16) 236.dp else 300.dp

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .aspectRatio(ratio),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (showCheckerboard) {
                    CheckerboardCanvas(modifier = Modifier.fillMaxSize())
                }
                if (previewImage != null) {
                    Image(
                        bitmap = previewImage,
                        contentDescription = stringResource(id = R.string.share_card_preview_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isRendering && previewImage == null) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun CheckerboardCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val color = if ((row + col) % 2 == 0) RunTrackCheckerLight else RunTrackCheckerDark
                drawRect(
                    color = color,
                    topLeft = Offset(col * cell, row * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

@Composable
fun ShareCardControlsSection(
    config: ShareCardConfig,
    hasDrawableRoute: Boolean,
    hasCalories: Boolean,
    hasCustomPhoto: Boolean,
    onSelectAspect: (ShareCardAspect) -> Unit,
    onSelectBackground: (ShareCardBackground) -> Unit,
    onPickPhotoClick: () -> Unit,
    onSelectTextColor: (ShareCardColorOption) -> Unit,
    onSelectRouteColor: (ShareCardColorOption) -> Unit,
    onToggleElement: ((ShareCardConfig) -> ShareCardConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OptionGroupCard(title = stringResource(id = R.string.share_card_section_aspect)) {
            SegmentedChoiceRow(
                options = listOf(
                    ShareCardAspect.PORTRAIT_9_16 to stringResource(id = R.string.share_card_aspect_story),
                    ShareCardAspect.SQUARE_1_1 to stringResource(id = R.string.share_card_aspect_square)
                ),
                selected = config.aspect,
                onSelect = onSelectAspect
            )
        }

        OptionGroupCard(title = stringResource(id = R.string.share_card_section_bg)) {
            SegmentedChoiceRow(
                options = listOf(
                    ShareCardBackground.TRANSPARENT to stringResource(id = R.string.share_card_bg_transparent),
                    ShareCardBackground.SOLID_BLACK to stringResource(id = R.string.share_card_bg_black),
                    ShareCardBackground.PHOTO to stringResource(id = R.string.share_card_bg_photo)
                ),
                selected = config.background,
                onSelect = { bg ->
                    if (bg == ShareCardBackground.PHOTO) {
                        if (hasCustomPhoto) onSelectBackground(bg) else onPickPhotoClick()
                    } else {
                        onSelectBackground(bg)
                    }
                }
            )
            if (config.background == ShareCardBackground.PHOTO) {
                OutlinedButton(
                    onClick = onPickPhotoClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.share_card_change_photo),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        OptionGroupCard(title = stringResource(id = R.string.share_card_section_text_color)) {
            SegmentedChoiceRow(
                options = colorOptions(),
                selected = config.textColor,
                onSelect = onSelectTextColor
            )
        }

        if (hasDrawableRoute && config.showRoute) {
            OptionGroupCard(title = stringResource(id = R.string.share_card_section_route_color)) {
                SegmentedChoiceRow(
                    options = listOf(
                        ShareCardColorOption.ACCENT to stringResource(id = R.string.share_card_color_accent),
                        ShareCardColorOption.WHITE to stringResource(id = R.string.share_card_color_white),
                        ShareCardColorOption.BLACK to stringResource(id = R.string.share_card_color_black)
                    ),
                    selected = config.routeColor,
                    onSelect = onSelectRouteColor
                )
            }
        }

        ShareCardElementsCard(
            config = config,
            hasDrawableRoute = hasDrawableRoute,
            hasCalories = hasCalories,
            onToggleElement = onToggleElement
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareCardElementsCard(
    config: ShareCardConfig,
    hasDrawableRoute: Boolean,
    hasCalories: Boolean,
    onToggleElement: ((ShareCardConfig) -> ShareCardConfig) -> Unit
) {
    OptionGroupCard(title = stringResource(id = R.string.share_card_section_elements)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_distance),
                selected = config.showDistance,
                enabled = true,
                onClick = { onToggleElement { it.copy(showDistance = !it.showDistance) } }
            )
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_pace),
                selected = config.showPace,
                enabled = true,
                onClick = { onToggleElement { it.copy(showPace = !it.showPace) } }
            )
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_duration),
                selected = config.showDuration,
                enabled = true,
                onClick = { onToggleElement { it.copy(showDuration = !it.showDuration) } }
            )
            ElementChip(
                label = stringResource(
                    id = if (hasDrawableRoute) R.string.share_card_toggle_route
                    else R.string.share_card_toggle_route_unavailable
                ),
                selected = config.showRoute && hasDrawableRoute,
                enabled = hasDrawableRoute,
                onClick = { onToggleElement { it.copy(showRoute = !it.showRoute) } }
            )
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_date),
                selected = config.showDate,
                enabled = true,
                onClick = { onToggleElement { it.copy(showDate = !it.showDate) } }
            )
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_name),
                selected = config.showName,
                enabled = true,
                onClick = { onToggleElement { it.copy(showName = !it.showName) } }
            )
            ElementChip(
                label = stringResource(id = R.string.share_card_toggle_speed),
                selected = config.showSpeed,
                enabled = true,
                onClick = { onToggleElement { it.copy(showSpeed = !it.showSpeed) } }
            )
            ElementChip(
                label = stringResource(
                    id = if (hasCalories) R.string.share_card_toggle_calories
                    else R.string.share_card_toggle_calories_unavailable
                ),
                selected = config.showCalories && hasCalories,
                enabled = hasCalories,
                onClick = { onToggleElement { it.copy(showCalories = !it.showCalories) } }
            )
        }
    }
}

@Composable
private fun ElementChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(text = label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = RunTrackTheme.extendedColors.accentSubtle,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            containerColor = RunTrackTheme.extendedColors.surfaceElevated,
            labelColor = MaterialTheme.colorScheme.onSurface
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
private fun colorOptions(): List<Pair<ShareCardColorOption, String>> = listOf(
    ShareCardColorOption.WHITE to stringResource(id = R.string.share_card_color_white),
    ShareCardColorOption.BLACK to stringResource(id = R.string.share_card_color_black),
    ShareCardColorOption.ACCENT to stringResource(id = R.string.share_card_color_accent)
)

@Composable
private fun OptionGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun <T> SegmentedChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else RunTrackTheme.extendedColors.surfaceElevated
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun ShareCardBottomActionBar(
    isExporting: Boolean,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onSaveClick,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            id = if (isExporting) R.string.share_card_working else R.string.share_card_action_save
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onShareClick,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.share_card_action_share),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
