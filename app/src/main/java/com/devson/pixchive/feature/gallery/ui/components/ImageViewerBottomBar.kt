package com.devson.pixchive.feature.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun ImageViewerBottomBar(
    visible: Boolean,
    isFavorite: Boolean,
    onShareClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCopyClick: (() -> Unit)? = null,
    onBrowseFolderClick: (() -> Unit)? = null
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            shadowElevation = 8.dp
        ) {
            Box(
                modifier = Modifier
                    .background(
                        color = Color(0xFF1C1C1E).copy(alpha = 0.88f),
                        shape = RoundedCornerShape(32.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerActionButton(
                        icon = Icons.Default.Share,
                        description = "Share image",
                        onClick = onShareClick
                    )

                    if (onCopyClick != null) {
                        ViewerActionButton(
                            icon = Icons.Default.ContentCopy,
                            description = "Copy image to clipboard",
                            onClick = onCopyClick
                        )
                    }

                    ViewerActionButton(
                        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        description = if (isFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (isFavorite) Color(0xFFFF453A) else Color.White,
                        onClick = onFavoriteClick
                    )

                    ViewerActionButton(
                        icon = Icons.Default.Edit,
                        description = "Edit image with external app",
                        onClick = onEditClick
                    )

                    if (onBrowseFolderClick != null) {
                        ViewerActionButton(
                            icon = Icons.Default.FolderOpen,
                            description = "Browse parent folder",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onBrowseFolderClick
                        )
                    }

                    ViewerActionButton(
                        icon = Icons.Default.Delete,
                        description = "Delete image",
                        tint = Color.White,
                        onClick = onDeleteClick
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerActionButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}
