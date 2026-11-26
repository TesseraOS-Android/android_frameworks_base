package com.android.systemui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

object TesseraAccent {
    const val SETTING_KEY = "tessera_accent_color"
    const val DEFAULT_ARGB = 0xFF0050EF.toInt()

    @Composable
    fun color(): Color {
        val context = LocalContext.current
        val resolver = context.contentResolver
        var argb by remember {
            mutableIntStateOf(
                Settings.Secure.getInt(resolver, SETTING_KEY, DEFAULT_ARGB)
            )
        }
        DisposableEffect(resolver) {
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        argb = Settings.Secure.getInt(resolver, SETTING_KEY, DEFAULT_ARGB)
                    }
                }
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(SETTING_KEY),
                false,
                observer,
            )
            onDispose { resolver.unregisterContentObserver(observer) }
        }
        return Color(argb)
    }
}
