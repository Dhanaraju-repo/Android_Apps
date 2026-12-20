package com.example.ui.components

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun LightStatusBarIcons() {
    val context = LocalContext.current
    val view = LocalView.current
    val window = (context as? Activity)?.window

    if (window != null && !view.isInEditMode) {
        DisposableEffect(window, view) {
            val controller = WindowCompat.getInsetsController(window, view)
            val previousAppearance = controller.isAppearanceLightStatusBars
            controller.isAppearanceLightStatusBars = true

            onDispose {
                controller.isAppearanceLightStatusBars = previousAppearance
            }
        }
    }
}
