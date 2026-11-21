package com.devson.pixchive.feature.gallery.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.devson.pixchive.core.utils.FormatUtils
import com.devson.pixchive.feature.gallery.model.ExternalImageSession
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageItem

@Composable
fun ExternalImageDetailsDialog(
    item: ExternalImageItem,
    session: ExternalImageSession? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Image Details",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(16.dp))

                // Metadata Rows
                DetailItem(label = "File Name", value = item.displayName)
                DetailItem(label = "MIME Type", value = item.mimeType)

                if (item.size > 0L) {
                    DetailItem(label = "File Size", value = FormatUtils.formatFileSize(item.size))
                }

                if (item.width > 0 && item.height > 0) {
                    DetailItem(label = "Dimensions", value = "${item.width} x ${item.height}")
                }

                if (item.dateModified > 0L) {
                    DetailItem(label = "Date", value = FormatUtils.formatDateTime(item.dateModified))
                }

                session?.folderIdentity?.let { folder ->
                    DetailItem(label = "Parent Folder", value = folder.folderName)
                    if (folder.folderPath.isNotBlank()) {
                        DetailItem(label = "Folder Location", value = folder.folderPath)
                    }
                }

                if (session?.mediaStoreId != null) {
                    DetailItem(label = "MediaStore ID", value = session.mediaStoreId.toString())
                }

                DetailItem(
                    label = "URI",
                    value = item.uri.toString(),
                    actionIcon = Icons.Default.ContentCopy,
                    onActionClick = {
                        clipboardManager.setText(AnnotatedString(item.uri.toString()))
                        Toast.makeText(context, "URI copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Dismiss Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailItem(
    label: String,
    value: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onActionClick: (() -> Unit)? = null
) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (actionIcon != null && onActionClick != null) {
                IconButton(onClick = onActionClick, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = "Copy",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
