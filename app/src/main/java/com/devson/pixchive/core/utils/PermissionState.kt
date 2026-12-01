package com.devson.pixchive.core.utils

import androidx.compose.runtime.Immutable

@Immutable
sealed class PermissionState {
    @Immutable
    object Granted : PermissionState()
    @Immutable
    object Denied : PermissionState()
    @Immutable
    object PermanentlyDenied : PermissionState()
    @Immutable
    object NotRequested : PermissionState()
}

@Immutable
data class PermissionUiState(
    val permissionState: PermissionState = PermissionState.NotRequested,
    val showRationaleDialog: Boolean = false,
    val showSettingsDialog: Boolean = false
)