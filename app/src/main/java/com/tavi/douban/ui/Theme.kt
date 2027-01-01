package com.tavi.douban.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// 无动态取色时的兜底：低饱和的豆绿
private val Light = lightColorScheme(
    primary = Color(0xFF3B6939), onPrimary = Color.White,
    primaryContainer = Color(0xFFBCF0B4), onPrimaryContainer = Color(0xFF002204),
    secondaryContainer = Color(0xFFD7E8CD), onSecondaryContainer = Color(0xFF111F0F),
    background = Color(0xFFF8FAF0), surface = Color(0xFFF8FAF0),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F5EA),
    surfaceContainer = Color(0xFFECEFE4), surfaceContainerHigh = Color(0xFFE6E9DF),
    surfaceContainerHighest = Color(0xFFE1E4D9), onSurface = Color(0xFF191D17),
    onSurfaceVariant = Color(0xFF42493F), outlineVariant = Color(0xFFC2C9BB),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA1D39A), onPrimary = Color(0xFF0A390F),
    primaryContainer = Color(0xFF235024), onPrimaryContainer = Color(0xFFBCF0B4),
    secondaryContainer = Color(0xFF3C4B37), onSecondaryContainer = Color(0xFFD7E8CD),
    background = Color(0xFF11140F), surface = Color(0xFF11140F),
    surfaceContainerLowest = Color(0xFF0C0F0A), surfaceContainerLow = Color(0xFF191D17),
    surfaceContainer = Color(0xFF1D211B), surfaceContainerHigh = Color(0xFF282B25),
    surfaceContainerHighest = Color(0xFF32362F), onSurface = Color(0xFFE1E4D9),
    onSurfaceVariant = Color(0xFFC2C9BB), outlineVariant = Color(0xFF42493F),
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AppTheme(themeMode: Int = 0, dynamic: Boolean = true, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !dark
            ctrl.isAppearanceLightNavigationBars = !dark
        }
    }
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
