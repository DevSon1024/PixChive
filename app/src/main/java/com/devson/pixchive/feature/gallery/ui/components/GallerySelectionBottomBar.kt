package com.devson.pixchive.feature.gallery.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.devson.pixchive.core.data.FileOperationsViewModel
import com.devson.pixchive.core.data.models.GalleryImage
import com.devson.pixchive.core.designsystem.component.LiquidGlassBarBackground
import com.devson.pixchive.core.designsystem.component.LocalBackdropContainerOffset
import com.devson.pixchive.core.designsystem.component.LocalBackdropGraphicsLayer
import com.devson.pixchive.core.designsystem.component.LocalLiquidGlassEnabled
import com.devson.pixchive.core.designsystem.component.rememberLiquidGlassBorderBrush
import com.devson.pixchive.core.utils.shareMedia

/**
 * Floating Liquid Glass / Solid Capsule Selection Action Bar that morphs smoothly during selection mode.
 */
@Composable
fun GallerySelectionBottomBar(
    selectedImages: List<GalleryImage> = emptyList(),
    selectedCount: Int = selectedImages.size,
    fileOpsViewModel: FileOperationsViewModel? = null,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
    liquidGlassEnabled: Boolean = LocalLiquidGlassEnabled.current,
    backdropLayer: GraphicsLayer? = LocalBackdropGraphicsLayer.current,
    containerOffsetInRoot: Offset = LocalBackdropContainerOffset.current
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var pillOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    var pillSizePx by remember { mutableStateOf(IntSize.Zero) }

    val barBorderBrush = rememberLiquidGlassBorderBrush(
        isDark = isDark,
        liquidGlassEnabled = liquidGlassEnabled
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 16.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = if (liquidGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, barBorderBrush),
            tonalElevation = if (liquidGlassEnabled) 0.dp else 6.dp,
            shadowElevation = if (liquidGlassEnabled) 12.dp else 10.dp,
            modifier = Modifier
                .wrapContentWidth()
                .onGloballyPositioned { coords ->
                    pillOffsetInRoot = coords.positionInRoot()
                    pillSizePx = coords.size
                }
        ) {
            Box(
                modifier = Modifier
                    .wrapContentWidth()
                    .clip(CircleShape)
            ) {
                LiquidGlassBarBackground(
                    liquidGlassEnabled = liquidGlassEnabled,
                    isDark = isDark,
                    backdropLayer = backdropLayer,
                    pillOffsetInRoot = pillOffsetInRoot,
                    containerOffsetInRoot = containerOffsetInRoot,
                    pillSizePx = pillSizePx
                )

                Row(
                    modifier = Modifier
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.55f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CapsuleActionButton(
                        icon = Icons.AutoMirrored.Filled.DriveFileMove,
                        label = "Move",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMove()
                        }
                    )
                    CapsuleActionButton(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCopy()
                        }
                    )
                    AnimatedVisibility(
                        visible = selectedCount == 1,
                        enter = expandHorizontally(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            expandFrom = Alignment.CenterHorizontally
                        ) + fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)) + scaleIn(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            initialScale = 0.7f
                        ),
                        exit = shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            shrinkTowards = Alignment.CenterHorizontally
                        ) + fadeOut(animationSpec = spring(stiffness = Spring.StiffnessLow)) + scaleOut(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            targetScale = 0.7f
                        )
                    ) {
                        CapsuleActionButton(
                            icon = Icons.Filled.DriveFileRenameOutline,
                            label = "Rename",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRename()
                            }
                        )
                    }
                    AnimatedVisibility(
                        visible = selectedImages.isNotEmpty(),
                        enter = expandHorizontally(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            expandFrom = Alignment.CenterHorizontally
                        ) + fadeIn(animationSpec = spring(stiffness = Spring.StiffnessLow)) + scaleIn(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            initialScale = 0.7f
                        ),
                        exit = shrinkHorizontally(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            shrinkTowards = Alignment.CenterHorizontally
                        ) + fadeOut(animationSpec = spring(stiffness = Spring.StiffnessLow)) + scaleOut(
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                            targetScale = 0.7f
                        )
                    ) {
                        CapsuleActionButton(
                            icon = Icons.Filled.Share,
                            label = "Share",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                shareMedia(context, selectedImages)
                            }
                        )
                    }
                    CapsuleActionButton(
                        icon = Icons.Filled.Info,
                        label = "Info",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onInfo()
                        }
                    )
                    CapsuleActionButton(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (fileOpsViewModel != null) {
                                showDeleteDialog = true
                            } else {
                                onDelete()
                            }
                        },
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showDeleteDialog) {
        val uris: List<Uri> = selectedImages.map { it.uri }
        val itemCount = if (selectedCount > 0) selectedCount else uris.size
        ModernDeleteDialog(
            itemCount = itemCount,
            onMoveToRecycleBin = {
                fileOpsViewModel?.deleteImages(context, uris, trash = true)
                showDeleteDialog = false
            },
            onDeletePermanently = {
                fileOpsViewModel?.deleteImages(context, uris, trash = false)
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

@Composable
private fun ModernDeleteDialog(
    itemCount: Int,
    onMoveToRecycleBin: () -> Unit,
    onDeletePermanently: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (itemCount == 1) "Delete 1 Image?" else "Delete $itemCount Images?",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Choose whether to move the selected media to the Recycle Bin or permanently erase it from your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                // Move to Recycle Bin option card
                Surface(
                    onClick = onMoveToRecycleBin,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestoreFromTrash,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Move to Recycle Bin",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Restore anytime from Recycle Bin",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Delete Permanently option card
                Surface(
                    onClick = onDeletePermanently,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Delete Permanently",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Erased immediately, cannot be undone",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CapsuleActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}
