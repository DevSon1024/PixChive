package com.devson.pixchive.feature.gallery.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.devson.pixchive.core.data.FolderMetadata
import com.devson.pixchive.core.designsystem.component.bouncyClickable
import java.io.File

/**
 * Premium Material 3 Hero Header for Standard Gallery Image Albums.
 * Follows the high-end artwork presentation of FolderHeroHeader with a crisp edge-to-edge
 * cover photo, multi-stop vertical gradient scrim for seamless background blending, prominent
 * typography hierarchy, and glassmorphic top navigation buttons coordinated with selection mode.
 */
@Composable
fun StandardAlbumHeroHeader(
    albumName: String,
    coverImageUri: Any?,
    totalImages: Int,
    albumSizeFormatted: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionModeActive: Boolean = false,
    selectedCount: Int = 0,
    onClearSelection: () -> Unit = {},
    onSelectAll: () -> Unit = {},
    showTopControls: Boolean = true,
    overlineText: String = "PHOTO ALBUM",
    onOptionsClick: (() -> Unit)? = null,
    onActionClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val headerHeight = remember(configuration.screenHeightDp) {
        (configuration.screenHeightDp * 0.40f).coerceIn(280f, 380f).dp
    }

    val backgroundColor = MaterialTheme.colorScheme.background

    val imageRequest = remember(coverImageUri) {
        val builder = when (coverImageUri) {
            is File -> ImageRequest.Builder(context).data(coverImageUri)
            is String -> if (coverImageUri.isNotBlank()) {
                ImageRequest.Builder(context)
                    .data(if (coverImageUri.startsWith("/")) File(coverImageUri) else coverImageUri)
            } else null
            else -> coverImageUri?.let { ImageRequest.Builder(context).data(it) }
        }
        builder
            // Bypass 256px MediaStore thumbnail fetcher so hero cover decodes at crisp display resolution
            ?.setParameter("full_res", true)
            ?.size(1080)
            ?.allowRgb565(false)
            ?.allowHardware(true)
            ?.memoryCachePolicy(CachePolicy.ENABLED)
            ?.diskCachePolicy(CachePolicy.ENABLED)
            ?.crossfade(300)
            ?.build()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(headerHeight)
            .background(backgroundColor)
    ) {
        // 1. Edge-to-Edge Crisp Cover Photo
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = "$albumName Cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.TopCenter)
            )
        } else {
            // Elegant placeholder pattern if cover is unavailable
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                            )
                        )
                    )
            )
        }

        // 2. Top Scrim for Status Bar & Navigation Buttons (ensures high contrast)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.40f),
                            Color.Black.copy(alpha = 0.15f),
                            Color.Transparent
                        )
                    )
                )
        )

        // 3. Smooth Multi-Stop Bottom Gradient Scrim (Melt seamlessly into screen background)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.35f to Color.Transparent,
                        0.60f to backgroundColor.copy(alpha = 0.45f),
                        0.82f to backgroundColor.copy(alpha = 0.88f),
                        1.0f to backgroundColor
                    )
                )
        )

        // 4. Top Navigation Bar with Glassmorphic Floating Pills (Morphs smoothly during selection mode)
        val topControlsAlpha by animateFloatAsState(
            targetValue = if (showTopControls) 1f else 0f,
            animationSpec = tween(150),
            label = "hero_top_controls_alpha"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .graphicsLayer { alpha = topControlsAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back Button <-> Expanded Selection Counter Pill ("X  N selected")
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .height(44.dp)
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioLowBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .bouncyClickable(
                        onClick = if (isSelectionModeActive) onClearSelection else onNavigateBack
                    )
            ) {
                if (isSelectionModeActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(start = 12.dp, end = 16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear selection",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$selectedCount selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Options (Tune) <-> Select All Button
            if (isSelectionModeActive || onOptionsClick != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .bouncyClickable(
                            onClick = {
                                if (isSelectionModeActive) {
                                    onSelectAll()
                                } else {
                                    onOptionsClick?.invoke()
                                }
                            }
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSelectionModeActive) Icons.Default.SelectAll else Icons.Default.Tune,
                            contentDescription = if (isSelectionModeActive) "Select All" else "Options",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 5. Foreground Content: Left-Aligned Metadata (Bottom-Start)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Overline Text
            Text(
                text = overlineText.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Large Bold Album Name
            Text(
                text = albumName.ifEmpty { "Photo Album" },
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 34.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Subtitle Row: Images Count • Size
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val countText = if (totalImages == 1) "1 Photo" else "$totalImages Photos"
                Text(
                    text = countText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (albumSizeFormatted.isNotBlank() && albumSizeFormatted != "0 B") {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Text(
                        text = albumSizeFormatted,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Convenient overload accepting [FolderMetadata] directly.
 */
@Composable
fun StandardAlbumHeroHeader(
    metadata: FolderMetadata,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionModeActive: Boolean = false,
    overlineText: String = "PHOTO ALBUM",
    onOptionsClick: (() -> Unit)? = null
) {
    StandardAlbumHeroHeader(
        albumName = metadata.folderName,
        coverImageUri = metadata.coverImageUri,
        totalImages = metadata.totalImages,
        albumSizeFormatted = metadata.folderSizeFormatted,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
        isSelectionModeActive = isSelectionModeActive,
        overlineText = overlineText,
        onOptionsClick = onOptionsClick
    )
}
