package com.devson.pixchive.feature.reader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * A tactile, ergonomically proportioned vertical slider for landscape reader navigation.
 * Positioned on the right side of the screen for comfortable one-handed thumb scrubbing.
 */
@Composable
fun VerticalReaderSlider(
    pageCount: Int,
    currentPage: Int,
    sliderDragging: Boolean,
    sliderDragValue: Float,
    onSliderValueChange: (Float) -> Unit,
    onSliderValueFinished: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pageCount <= 1) return

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var lastHapticPage by remember { mutableIntStateOf(currentPage) }

    // Track the active scrub target safely across gestures
    var currentScrubTarget by remember { mutableFloatStateOf(currentPage.toFloat()) }
    LaunchedEffect(currentPage, sliderDragging) {
        if (!sliderDragging) {
            currentScrubTarget = currentPage.toFloat()
        }
    }

    val displayValue = if (sliderDragging) sliderDragValue else currentPage.toFloat()
    val maxPage = (pageCount - 1).toFloat()
    val fraction = if (maxPage > 0f) (displayValue / maxPage).coerceIn(0f, 1f) else 0f

    val thumbHeightDp = if (sliderDragging) 50.dp else 44.dp
    val thumbWidthDp = if (sliderDragging) 40.dp else 34.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }

    val animatedThumbWidth by animateDpAsState(
        targetValue = thumbWidthDp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "thumbWidth"
    )
    val animatedThumbHeight by animateDpAsState(
        targetValue = thumbHeightDp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "thumbHeight"
    )

    val currentScrubPage = (fraction * maxPage).roundToInt().coerceIn(0, pageCount - 1)

    // Tactile haptic feedback on page transition
    LaunchedEffect(currentScrubPage) {
        if (sliderDragging && currentScrubPage != lastHapticPage) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            lastHapticPage = currentScrubPage
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
        modifier = modifier
    ) {
        // Floating Page Pill Bubble to the left of the vertical slider while dragging
        AnimatedVisibility(
            visible = sliderDragging,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                shadowElevation = 8.dp,
                modifier = Modifier.padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "${currentScrubPage + 1}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                    Text(
                        text = " / $pageCount",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }

        // Tactile Vertical Slider Container
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f)
                    )
                )
            ),
            shadowElevation = 8.dp,
            modifier = Modifier
                .width(52.dp)
                .height(270.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            ) {
                // Top Page Badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = "1",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Interactive Track and Thumb area
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .onSizeChanged { trackHeightPx = it.height.toFloat() }
                        .pointerInput(trackHeightPx, maxPage) {
                            detectTapGestures { offset ->
                                if (trackHeightPx > 0f) {
                                    val availableHeight = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                                    val clampedY = (offset.y - thumbHeightPx / 2f).coerceIn(0f, availableHeight)
                                    val tapFraction = clampedY / availableHeight
                                    val target = (tapFraction * maxPage).coerceIn(0f, maxPage)
                                    currentScrubTarget = target
                                    onSliderValueChange(target)
                                    onSliderValueFinished(target)
                                }
                            }
                        }
                        .pointerInput(trackHeightPx, maxPage) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (trackHeightPx > 0f) {
                                        val availableHeight = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                                        val clampedY = (offset.y - thumbHeightPx / 2f).coerceIn(0f, availableHeight)
                                        val dragFraction = clampedY / availableHeight
                                        val target = (dragFraction * maxPage).coerceIn(0f, maxPage)
                                        currentScrubTarget = target
                                        onSliderValueChange(target)
                                    }
                                },
                                onDragEnd = {
                                    onSliderValueFinished(currentScrubTarget)
                                },
                                onDragCancel = {
                                    onSliderValueFinished(currentScrubTarget)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (trackHeightPx > 0f) {
                                        val availableHeight = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                                        val clampedY = (change.position.y - thumbHeightPx / 2f).coerceIn(0f, availableHeight)
                                        val dragFraction = clampedY / availableHeight
                                        val target = (dragFraction * maxPage).coerceIn(0f, maxPage)
                                        currentScrubTarget = target
                                        onSliderValueChange(target)
                                    }
                                }
                            )
                        }
                ) {
                    // Background Track
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .fillMaxHeight()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(4.dp)
                            )
                    )

                    // Active Track Fill (from top to thumb center)
                    val activeTrackHeightFraction = fraction.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .width(8.dp)
                            .fillMaxHeight(activeTrackHeightFraction)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                        MaterialTheme.colorScheme.primary
                                    )
                                ),
                                shape = RoundedCornerShape(4.dp)
                            )
                    )

                    // Thumb Handle
                    val thumbTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
                    val thumbOffsetPx = fraction * thumbTravelPx

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset(x = 0, y = thumbOffsetPx.roundToInt()) }
                            .size(width = animatedThumbWidth, height = animatedThumbHeight)
                            .shadow(
                                elevation = if (sliderDragging) 8.dp else 3.dp,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .background(
                                MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(14.dp)
                            )
                    ) {
                        // Tactile physical grip ridges
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(9.dp)
                                    .height(2.5.dp)
                                    .background(
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                        shape = RoundedCornerShape(1.5.dp)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(2.5.dp)
                                    .background(
                                        MaterialTheme.colorScheme.onPrimary,
                                        shape = RoundedCornerShape(1.5.dp)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .width(9.dp)
                                    .height(2.5.dp)
                                    .background(
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                        shape = RoundedCornerShape(1.5.dp)
                                    )
                            )
                        }
                    }
                }

                // Bottom Page Badge
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = "$pageCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
