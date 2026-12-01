package com.devson.pixchive.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import com.devson.pixchive.R

/**
 * Modern, theme-aware PixChive Logo component.
 * Renders the official PixChive line-art logo using the vector drawable
 * with dynamic theme color tinting.
 *
 * @param modifier Modifier for sizing and layout.
 * @param color Stroke line color, defaults to [MaterialTheme.colorScheme.primary].
 * @param tint Alias for [color] to allow flexible calling conventions.
 */
@Composable
fun PixchiveLogo(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    tint: Color = color
) {
    Image(
        painter = painterResource(id = R.drawable.ic_pixchive_logo),
        contentDescription = "PixChive Logo",
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier
    )
}
