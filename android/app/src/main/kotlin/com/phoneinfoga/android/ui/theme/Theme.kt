package com.phoneinfoga.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Sky700,
    onPrimary = Color.White,
    secondary = Slate500,
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
)

private val DarkColors = darkColorScheme(
    primary = Sky400,
    onPrimary = Slate900,
    secondary = Sky300,
    background = Slate900,
    onBackground = Slate50,
    surface = Slate800,
    onSurface = Slate50,
)

/** Status colours that have to flip with the theme. */
data class StatusColors(
    val success: Color,
    val warning: Color,
    val error: Color,
)

val LocalStatusColors: ProvidableCompositionLocal<StatusColors> = compositionLocalOf {
    StatusColors(StatusSuccess, StatusWarning, StatusError)
}

@Composable
fun PhoneInfogaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Material You is available from Android 12; opt in when we can.
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> DarkColors
        else -> LightColors
    }

    val statusColors = if (darkTheme) {
        StatusColors(StatusSuccessDark, StatusWarningDark, StatusErrorDark)
    } else {
        StatusColors(StatusSuccess, StatusWarning, StatusError)
    }

    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhoneInfogaTypography,
            content = content,
        )
    }
}
