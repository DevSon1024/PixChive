package com.devson.pixchive

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.navigation.compose.rememberNavController
import com.devson.pixchive.core.data.PreferencesManager
import com.devson.pixchive.core.designsystem.component.LocalLiquidGlassEnabled
import com.devson.pixchive.core.designsystem.component.LocalLiveTabSwitchOnScrub
import com.devson.pixchive.core.designsystem.theme.AppThemePalette
import com.devson.pixchive.core.designsystem.theme.PixchiveTheme
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageViewerViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ExternalViewerUiState
import com.devson.pixchive.navigation.PixChiveApp

class MainActivity : ComponentActivity() {

    private val externalViewerViewModel: ExternalImageViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            navigationBarStyle = SystemBarStyle.auto(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // Only process the launching intent on initial activity creation or after process death.
        // On activity recreation (e.g. rotation, fold, theme changes), savedInstanceState is non-null,
        // and the ViewModel already retains the active image state (uiState !is Idle) to prevent reprocessing.
        // On process death, savedInstanceState is non-null but ViewModel uiState is Idle, so we process
        // the intent to allow session restoration via SavedStateHandle.
        if (savedInstanceState == null || externalViewerViewModel.uiState.value is ExternalViewerUiState.Idle) {
            handleIncomingIntent(intent)
        }

        setContent {
            val context = LocalContext.current
            val preferencesManager = remember { PreferencesManager(context) }
            val appTheme by preferencesManager.appThemeFlow.collectAsState(initial = "system")
            val dynamicColor by preferencesManager.dynamicColorFlow.collectAsState(initial = true)
            val selectedPaletteStr by preferencesManager.selectedPaletteFlow.collectAsState(initial = "BLUE")
            val selectedPalette = try { AppThemePalette.valueOf(selectedPaletteStr) } catch (e: Exception) { AppThemePalette.BLUE }
            val isNavBarTransparent by preferencesManager.navBarTransparentFlow.collectAsState(initial = true)
            val isLiquidGlassEnabled by preferencesManager.liquidGlassEnabledFlow.collectAsState(initial = true)
            val liveTabSwitchOnScrub by preferencesManager.liveTabSwitchOnScrubFlow.collectAsState(initial = false)

            // Determine if dark theme should be enabled based on preference
            val isDarkTheme = when (appTheme) {
                "light" -> false
                "dark" -> true
                else -> null
            }

            PixchiveTheme(
                forceDark = isDarkTheme,
                dynamicColor = dynamicColor,
                palette = selectedPalette,
                isNavBarTransparent = isNavBarTransparent
            ) {
                CompositionLocalProvider(
                    LocalLiquidGlassEnabled provides isLiquidGlassEnabled,
                    LocalLiveTabSwitchOnScrub provides liveTabSwitchOnScrub
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        PixChiveApp()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Store replacement intent so getIntent() stays synchronized with the current intent
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        externalViewerViewModel.handleIntent(this, intent)
    }
}
