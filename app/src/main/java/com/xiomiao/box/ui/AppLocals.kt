package com.xiomiao.box.ui

import androidx.compose.runtime.compositionLocalOf
import com.xiomiao.box.data.AppSettings

val LocalAppSettings = compositionLocalOf { AppSettings() }
val LocalUpdateSettings = compositionLocalOf<((AppSettings) -> AppSettings) -> Unit> { {} }
