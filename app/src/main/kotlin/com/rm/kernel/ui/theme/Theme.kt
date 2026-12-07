package com.rm.kernel.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val KernelColorScheme = darkColorScheme(
    primary = BrandGreen,
    onPrimary = TextPrimary,
    background = Background,
    onBackground = TextPrimary,
    surface = Card,
    onSurface = TextPrimary
)

@Composable
fun KernelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KernelColorScheme, content = content)
}
