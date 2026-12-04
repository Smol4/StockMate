package pl.stockmate.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(
    primary = Color(0xFF006B55),
    primaryContainer = Color(0xFF9BF2D5),
    onPrimaryContainer = Color(0xFF002119),
    secondaryContainer = Color(0xFFD5E8DE),
    onSecondaryContainer = Color(0xFF102019)
)
private val dark = darkColorScheme(
    primary = Color(0xFF7CD6B9),
    primaryContainer = Color(0xFF00513F),
    onPrimaryContainer = Color(0xFF9BF2D5),
    secondaryContainer = Color(0xFF364B41),
    onSecondaryContainer = Color(0xFFD5E8DE)
)

@Composable
fun StockMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}
