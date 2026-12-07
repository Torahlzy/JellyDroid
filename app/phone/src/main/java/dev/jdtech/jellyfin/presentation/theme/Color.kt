package dev.jdtech.jellyfin.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

val lightScheme = lightColorScheme()
val darkScheme = darkColorScheme()

// Material 3 的 ColorScheme 没有警告色槽位，单独提供随深浅主题切换的警告色。
val lightWarningColor = Color(0xFFB02E00)
val darkWarningColor = Color(0xFFFFB68F)

val LocalWarningColor = compositionLocalOf { lightWarningColor }

val MaterialTheme.warningColor: Color
    @Composable get() = LocalWarningColor.current
