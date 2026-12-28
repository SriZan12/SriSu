package com.srisu.srisu.features.moments.presentation

import androidx.compose.runtime.Composable
import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable internal actual fun MomentSystemBars(lightTop: Boolean, lightBottom: Boolean) {
    val view = LocalView.current
    val window = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>().firstOrNull()?.window ?: return
    LifecycleResumeEffect(view, lightTop, lightBottom) {
        val controller = WindowCompat.getInsetsController(window, view)
        val previousTop = controller.isAppearanceLightStatusBars
        val previousBottom = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = lightTop
        controller.isAppearanceLightNavigationBars = lightBottom
        onPauseOrDispose {
            controller.isAppearanceLightStatusBars = previousTop
            controller.isAppearanceLightNavigationBars = previousBottom
        }
    }
}
