/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settingslib.spa.framework.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private const val TESSERA_ACCENT_KEY = "tessera_accent_color"
private const val DEFAULT_COBALT = 0xFF0050EF.toInt()

private fun readTesseraAccent(context: Context): Color {
    return try {
        val raw = Settings.Secure.getInt(context.contentResolver, TESSERA_ACCENT_KEY, DEFAULT_COBALT)
        Color(raw or 0xFF000000.toInt())
    } catch (_: Throwable) {
        Color(DEFAULT_COBALT)
    }
}

@Composable
internal fun materialColorScheme(isDarkTheme: Boolean): ColorScheme {
    val context = LocalContext.current
    var accent by remember { mutableStateOf(readTesseraAccent(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                accent = readTesseraAccent(context)
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(TESSERA_ACCENT_KEY),
                false,
                observer,
            )
        } catch (_: Throwable) {
        }
        onDispose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Throwable) {
            }
        }
    }
    return remember(accent) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent,
            onPrimaryContainer = Color.White,
            secondary = accent,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF1F1F1F),
            onSecondaryContainer = Color.White,
            tertiary = accent,
            onTertiary = Color.White,
            background = Color.Black,
            onBackground = Color.White,
            surface = Color.Black,
            onSurface = Color.White,
            surfaceVariant = Color.Black,
            onSurfaceVariant = Color(0xFF999999),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color.Black,
            surfaceContainerHigh = Color(0xFF111111),
            surfaceContainerHighest = Color(0xFF1F1F1F),
            outline = Color(0xFF333333),
            outlineVariant = Color(0xFF222222),
        )
    }
}

val ColorScheme.divider: Color
    get() = Color(0xFF222222)

val ColorScheme.surfaceTone: Color
    get() = Color.Black

val ColorScheme.settingsBackground: Color
    get() = Color.Black
