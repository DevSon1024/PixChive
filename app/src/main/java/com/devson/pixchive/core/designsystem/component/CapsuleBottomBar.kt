package com.devson.pixchive.core.designsystem.component

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devson.pixchive.core.designsystem.theme.PixchiveTheme
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LIQUID_CAPSULE_SHADER_SRC = """
    uniform float2 resolution;
    uniform float dragFraction;
    uniform float isDark;

    half4 main(float2 fragCoord) {
        float2 size = max(resolution, float2(1.0));
        float2 uv = fragCoord / size;
        float radius = size.y * 0.5;
        float2 center = size * 0.5;
        float2 p = fragCoord - center;
        float2 halfBox = max(size * 0.5 - float2(radius), float2(0.0));
        float2 q = abs(p) - halfBox;
        float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;

        float topHighlight = pow(clamp(1.0 - uv.y, 0.0, 1.0), 1.6);
        float edgeGlow = smoothstep(-10.0, 0.0, dist);
        float centerSheen = exp(-pow((uv.x - 0.5) * 1.9, 2.0)) * topHighlight;

        half3 baseCol = isDark > 0.5 ? half3(0.90, 0.93, 1.0) : half3(1.0, 1.0, 1.0);
        float baseAlpha = isDark > 0.5
            ? (0.16 + 0.08 * topHighlight + 0.06 * edgeGlow + 0.08 * dragFraction)
            : (0.46 + 0.20 * topHighlight + 0.12 * edgeGlow + 0.10 * dragFraction);

        float finalAlpha = clamp(baseAlpha + centerSheen * (0.08 + 0.06 * dragFraction), 0.0, 0.92);
        return half4(baseCol * finalAlpha, finalAlpha);
    }
"""

/**
 * Data model for capsule bottom navigation tab items.
 */
@Immutable
data class NavTabItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Data model for selection action items displayed inside the capsule during selection mode.
 */
@Immutable
data class SelectionActionItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val isDestructive: Boolean = false
)

/**
 * Floating Apple-style Liquid Glass capsule bottom bar with real-time backdrop blur/refraction,
 * elastic sliding capsule indicator, and long-press/drag scrubbing across navigation options.
 */
@Composable
fun CapsuleBottomBar(
    items: List<NavTabItem>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isSelectionActive: Boolean = false,
    selectionActions: List<SelectionActionItem> = emptyList(),
    liquidGlassEnabled: Boolean = LocalLiquidGlassEnabled.current,
    liveSwitchOnScrub: Boolean = LocalLiveTabSwitchOnScrub.current
) {
    if (items.isEmpty()) return

    val haptic = LocalHapticFeedback.current
    var lastClickTime by remember { mutableLongStateOf(0L) }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val backdropLayer = LocalBackdropGraphicsLayer.current
    val containerOffsetInRoot = LocalBackdropContainerOffset.current
    var pillOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    var pillSizePx by remember { mutableStateOf(IntSize.Zero) }

    val currentOnSelectTab by rememberUpdatedState(onTabSelected)
    val currentSelectedIndex by rememberUpdatedState(selectedTabIndex.coerceIn(0, items.lastIndex))
    val currentLiveSwitchOnScrub by rememberUpdatedState(liveSwitchOnScrub)

    var targetIndex by remember { mutableIntStateOf(selectedTabIndex.coerceIn(0, items.lastIndex)) }
    var movingForward by remember { mutableStateOf(true) }
    var isDragging by remember { mutableStateOf(false) }
    var dragCenterPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(selectedTabIndex) {
        if (!isDragging) {
            val clamped = selectedTabIndex.coerceIn(0, items.lastIndex)
            if (clamped != targetIndex) {
                movingForward = clamped > targetIndex
                targetIndex = clamped
            }
        }
    }

    var barWidthPx by remember { mutableIntStateOf(0) }
    var barHeightPx by remember { mutableIntStateOf(0) }
    val tabWidthPx = if (barWidthPx > 0) barWidthPx.toFloat() / items.size else 0f

    val leftTargetPx = if (isDragging && tabWidthPx > 0f) {
        (dragCenterPx - tabWidthPx / 2f).coerceIn(0f, (barWidthPx - tabWidthPx).coerceAtLeast(0f))
    } else {
        tabWidthPx * targetIndex
    }

    val rightTargetPx = if (isDragging && tabWidthPx > 0f) {
        leftTargetPx + tabWidthPx
    } else {
        tabWidthPx * (targetIndex + 1)
    }

    val leadingSpring = remember {
        spring<Float>(dampingRatio = 0.76f, stiffness = 1600f)
    }
    val trailingSpring = remember {
        spring<Float>(dampingRatio = 0.82f, stiffness = 1100f)
    }
    val dragTrackingSpring = remember {
        spring<Float>(dampingRatio = 0.88f, stiffness = 3600f)
    }

    val animatedLeftPx by animateFloatAsState(
        targetValue = leftTargetPx,
        animationSpec = when {
            isDragging -> dragTrackingSpring
            movingForward -> trailingSpring
            else -> leadingSpring
        },
        label = "capsule_pill_left"
    )

    val animatedRightPx by animateFloatAsState(
        targetValue = rightTargetPx,
        animationSpec = when {
            isDragging -> dragTrackingSpring
            movingForward -> leadingSpring
            else -> trailingSpring
        },
        label = "capsule_pill_right"
    )

    val dragFraction by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 900f),
        label = "capsule_pill_drag_lift"
    )

    val barBorderBrush = rememberLiquidGlassBorderBrush(
        isDark = isDark,
        liquidGlassEnabled = liquidGlassEnabled
    )

    val isSelectionMode = isSelectionActive && selectionActions.isNotEmpty()

    Box(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .widthIn(max = 360.dp)
            .then(if (isSelectionMode) Modifier.wrapContentWidth() else Modifier.fillMaxWidth()),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, barBorderBrush),
            tonalElevation = if (liquidGlassEnabled) 0.dp else 4.dp,
            shadowElevation = if (liquidGlassEnabled) 10.dp else 4.dp,
            modifier = Modifier
                .then(if (isSelectionMode) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
                .height(60.dp)
        ) {
            Box(
                modifier = Modifier
                    .then(if (isSelectionMode) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .onGloballyPositioned { coords ->
                        pillOffsetInRoot = coords.positionInRoot()
                    }
                    .onSizeChanged { size ->
                        pillSizePx = size
                    }
            ) {
                LiquidGlassBarBackground(
                    liquidGlassEnabled = liquidGlassEnabled,
                    isDark = isDark,
                    backdropLayer = backdropLayer,
                    pillOffsetInRoot = pillOffsetInRoot,
                    containerOffsetInRoot = containerOffsetInRoot,
                    pillSizePx = pillSizePx
                )

                AnimatedContent(
                    targetState = isSelectionMode,
                    transitionSpec = {
                        fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                            expandHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                            fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                            shrinkHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    },
                    label = "capsule_mode_transition"
                ) { isSelection ->
                    if (isSelection) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            selectionActions.forEach { action ->
                                val contentColor = if (action.isDestructive) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }

                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        action.onClick()
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Transparent
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .padding(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = action.icon,
                                            contentDescription = action.label,
                                            tint = contentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = action.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = contentColor
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 5.dp, vertical = 5.dp)
                                .pointerInput(items.size, barWidthPx) {
                                    if (barWidthPx <= 0 || tabWidthPx <= 0f) return@pointerInput
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val downX = down.position.x
                                        val downY = down.position.y
                                        val downIndex = (downX / tabWidthPx).toInt().coerceIn(0, items.lastIndex)
                                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis.coerceAtMost(220L)
                                        val touchSlop = viewConfiguration.touchSlop

                                        var isScrubbing = false
                                        var pointerReleased = false
                                        var currentHoverIndex = downIndex

                                        withTimeoutOrNull(longPressTimeout) {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (change == null || !change.pressed) {
                                                    pointerReleased = true
                                                    change?.consume()
                                                    break
                                                }
                                                val dx = abs(change.position.x - downX)
                                                val dy = abs(change.position.y - downY)
                                                if (dx > touchSlop && dx >= dy) {
                                                    isScrubbing = true
                                                    isDragging = true
                                                    dragCenterPx = change.position.x.coerceIn(
                                                        tabWidthPx / 2f,
                                                        (barWidthPx - tabWidthPx / 2f).coerceAtLeast(tabWidthPx / 2f)
                                                    )
                                                    currentHoverIndex = (change.position.x / tabWidthPx).toInt()
                                                        .coerceIn(0, items.lastIndex)
                                                    movingForward = currentHoverIndex >= targetIndex
                                                    targetIndex = currentHoverIndex
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (currentLiveSwitchOnScrub && currentHoverIndex != currentSelectedIndex) {
                                                        currentOnSelectTab(currentHoverIndex)
                                                    }
                                                    change.consume()
                                                    break
                                                }
                                            }
                                        }

                                        if (pointerReleased) {
                                            val now = System.currentTimeMillis()
                                            if (downIndex != targetIndex || downIndex != currentSelectedIndex) {
                                                lastClickTime = now
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                movingForward = downIndex > targetIndex
                                                targetIndex = downIndex
                                                currentOnSelectTab(downIndex)
                                            } else if (now - lastClickTime > 150L) {
                                                lastClickTime = now
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            return@awaitEachGesture
                                        }

                                        if (!isScrubbing) {
                                            isScrubbing = true
                                            isDragging = true
                                            dragCenterPx = downX.coerceIn(
                                                tabWidthPx / 2f,
                                                (barWidthPx - tabWidthPx / 2f).coerceAtLeast(tabWidthPx / 2f)
                                            )
                                            currentHoverIndex = downIndex
                                            targetIndex = downIndex
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (currentLiveSwitchOnScrub && downIndex != currentSelectedIndex) {
                                                currentOnSelectTab(downIndex)
                                            }
                                        }

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null) {
                                                isDragging = false
                                                targetIndex = currentSelectedIndex
                                                break
                                            }
                                            if (!change.pressed) {
                                                change.consume()
                                                isDragging = false
                                                val finalIndex = currentHoverIndex
                                                lastClickTime = System.currentTimeMillis()
                                                if (finalIndex != currentSelectedIndex) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    movingForward = finalIndex > currentSelectedIndex
                                                    targetIndex = finalIndex
                                                    currentOnSelectTab(finalIndex)
                                                } else {
                                                    targetIndex = finalIndex
                                                }
                                                break
                                            }

                                            change.consume()
                                            dragCenterPx = change.position.x.coerceIn(
                                                tabWidthPx / 2f,
                                                (barWidthPx - tabWidthPx / 2f).coerceAtLeast(tabWidthPx / 2f)
                                            )
                                            val nextIndex = (change.position.x / tabWidthPx).toInt()
                                                .coerceIn(0, items.lastIndex)
                                            if (nextIndex != currentHoverIndex) {
                                                currentHoverIndex = nextIndex
                                                movingForward = nextIndex > targetIndex
                                                targetIndex = nextIndex
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (currentLiveSwitchOnScrub) {
                                                    currentOnSelectTab(nextIndex)
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            LiquidIndicatorPill(
                                leftPx = animatedLeftPx,
                                rightPx = animatedRightPx,
                                barHeightPx = barHeightPx,
                                tabWidthPx = tabWidthPx,
                                dragFraction = dragFraction,
                                isDark = isDark,
                                liquidGlassEnabled = liquidGlassEnabled
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { size ->
                                        barWidthPx = size.width
                                        barHeightPx = size.height
                                    },
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items.forEachIndexed { index, tab ->
                                    val isSelected = index == targetIndex
                                    CapsuleNavTabItemView(
                                        item = tab,
                                        isSelected = isSelected,
                                        isScrubbing = isDragging && isSelected,
                                        liquidGlassEnabled = liquidGlassEnabled,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidIndicatorPill(
    leftPx: Float,
    rightPx: Float,
    barHeightPx: Int,
    tabWidthPx: Float,
    dragFraction: Float,
    isDark: Boolean,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (tabWidthPx <= 0f || barHeightPx <= 0) return

    val density = LocalDensity.current
    val minWidthPx = tabWidthPx * 0.45f
    val currentWidthPx = maxOf(rightPx - leftPx, minWidthPx)
    val widthDp = with(density) { currentWidthPx.toDp() }
    val heightDp = with(density) { barHeightPx.toDp() }

    val stretchFactor = ((currentWidthPx - tabWidthPx) / tabWidthPx).coerceIn(0f, 1f)
    val liftScale = 1f + (0.07f * dragFraction)
    val scaleY = (1f - (stretchFactor * 0.10f)) * liftScale
    val scaleX = (1f + (stretchFactor * 0.03f)) * liftScale

    val capsuleShader = remember(liquidGlassEnabled) {
        if (liquidGlassEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_CAPSULE_SHADER_SRC) }.getOrNull()
        } else {
            null
        }
    }

    val primaryTint = MaterialTheme.colorScheme.primaryContainer.copy(
        alpha = if (isDark) 0.45f else 0.55f
    )
    val fallbackBrush = remember(isDark, dragFraction, primaryTint) {
        Brush.verticalGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.24f + 0.08f * dragFraction),
                    Color.White.copy(alpha = 0.10f + 0.05f * dragFraction)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.65f + 0.12f * dragFraction),
                    Color.White.copy(alpha = 0.35f + 0.10f * dragFraction)
                )
            }
        )
    }

    val solidPillColor = MaterialTheme.colorScheme.primaryContainer
    val solidPillBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val rimBrush = remember(isDark, dragFraction, liquidGlassEnabled, solidPillBorderColor) {
        if (!liquidGlassEnabled) {
            Brush.verticalGradient(listOf(solidPillBorderColor, solidPillBorderColor))
        } else {
            Brush.verticalGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = 0.48f + 0.18f * dragFraction),
                        Color.White.copy(alpha = 0.12f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.Black.copy(alpha = 0.08f)
                    )
                }
            )
        }
    }

    Box(
        modifier = modifier
            .offset { IntOffset(x = leftPx.roundToInt(), y = 0) }
            .width(widthDp)
            .height(heightDp)
            .graphicsLayer {
                this.scaleY = scaleY
                this.scaleX = scaleX
            }
            .padding(horizontal = 2.dp)
            .clip(CircleShape)
            .drawBehind {
                if (!liquidGlassEnabled) {
                    drawRect(color = solidPillColor)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && capsuleShader != null) {
                    drawRect(color = primaryTint)
                    capsuleShader.setFloatUniform("resolution", size.width, size.height)
                    capsuleShader.setFloatUniform("dragFraction", dragFraction)
                    capsuleShader.setFloatUniform("isDark", if (isDark) 1f else 0f)
                    drawRect(brush = ShaderBrush(capsuleShader))
                } else {
                    drawRect(color = primaryTint)
                    drawRect(brush = fallbackBrush)
                }
            }
            .border(
                width = if (liquidGlassEnabled) (0.75 + 0.35 * dragFraction).dp else 0.5.dp,
                brush = rimBrush,
                shape = CircleShape
            )
    )
}

@Composable
private fun CapsuleNavTabItemView(
    item: NavTabItem,
    isSelected: Boolean,
    isScrubbing: Boolean,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val selectionFraction by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 2400f),
        label = "capsule_tab_selection"
    )

    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            if (liquidGlassEnabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 2400f),
        label = "capsule_tab_content_color"
    )

    val itemScale = 1f + (0.05f * selectionFraction) + (if (isScrubbing) 0.06f else 0f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .scale(itemScale)
            .semantics {
                contentDescription = item.label
                selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            if (selectionFraction < 0.99f) {
                Icon(
                    imageVector = item.unselectedIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 1f - selectionFraction
                            scaleX = 1f - (0.08f * selectionFraction)
                            scaleY = 1f - (0.08f * selectionFraction)
                        }
                )
            }
            if (selectionFraction > 0.01f) {
                Icon(
                    imageVector = item.selectedIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = selectionFraction
                            scaleX = 0.92f + (0.08f * selectionFraction)
                            scaleY = 0.92f + (0.08f * selectionFraction)
                        }
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 11.sp
        )
    }
}

/**
 * Text-only overload for simple tab lists.
 */
@JvmName("CapsuleBottomBarTabs")
@Composable
fun CapsuleBottomBar(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .padding(bottom = 16.dp)
            .height(54.dp)
            .wrapContentWidth()
            .graphicsLayer {
                shadowElevation = 8.dp.toPx()
                shape = RoundedCornerShape(28.dp)
                clip = true
            },
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { index, title ->
                val isSelected = selectedTabIndex == index

                val backgroundColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "bg_color"
                )

                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "content_color"
                )

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(backgroundColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTabSelected(index)
                            }
                        }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.sp
                        )
                    )
                }
            }
        }
    }
}

/**
 * Alias for backward compatibility.
 */
@Composable
fun CapsuleBottomNavigation(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    CapsuleBottomBar(
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onTabSelected = onTabSelected,
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
private fun CapsuleBottomBarPreview() {
    PixchiveTheme {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            CapsuleBottomBar(
                items = listOf(
                    NavTabItem("Home", Icons.Filled.Home, Icons.Outlined.Home),
                    NavTabItem("Gallery", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
                    NavTabItem("Library", Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark),
                    NavTabItem("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
                ),
                selectedTabIndex = 0,
                onTabSelected = {}
            )
        }
    }
}
