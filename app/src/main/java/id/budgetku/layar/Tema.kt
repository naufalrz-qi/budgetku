package id.budgetku.layar

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Warna yang tidak disebut di sini memakai bawaan Material, yaitu ungu.
// primaryContainer dipakai untuk kepala layar utama, dan errorContainer untuk tombol hapus.
private val Terang = lightColorScheme(
    primary = Color(0xFF0B5D4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0B5D4E),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF0B5D4E),
    secondaryContainer = Color(0xFFDCEBE6),
    onSecondaryContainer = Color(0xFF10322B),
    background = Color(0xFFF7FAF9),
    onBackground = Color(0xFF14201D),
    surface = Color(0xFFF7FAF9),
    onSurface = Color(0xFF14201D),
    onSurfaceVariant = Color(0xFF4A5B56),
    outline = Color(0xFF4A5B56),
    outlineVariant = Color(0xFFD3DEDA),
    surfaceContainerLow = Color(0xFFF7FAF9),
    surfaceContainerHigh = Color(0xFFEDF3F1),
    surfaceContainerHighest = Color(0xFFDCEBE6),
    inverseSurface = Color(0xFF14201D),
    inverseOnSurface = Color(0xFFF7FAF9),
    inversePrimary = Color(0xFF7FD6BF),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF7A1812),
)

private val Gelap = darkColorScheme(
    primary = Color(0xFF7FD6BF),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF16302A),
    onPrimaryContainer = Color(0xFFE0E7E4),
    secondary = Color(0xFF7FD6BF),
    secondaryContainer = Color(0xFF1F3A34),
    onSecondaryContainer = Color(0xFFCDE9E1),
    background = Color(0xFF0F1513),
    onBackground = Color(0xFFE0E7E4),
    surface = Color(0xFF0F1513),
    onSurface = Color(0xFFE0E7E4),
    onSurfaceVariant = Color(0xFFA9B8B3),
    outline = Color(0xFFA9B8B3),
    outlineVariant = Color(0xFF2F3B37),
    surfaceContainerLow = Color(0xFF0F1513),
    surfaceContainerHigh = Color(0xFF1A2320),
    surfaceContainerHighest = Color(0xFF1F3A34),
    inverseSurface = Color(0xFFE0E7E4),
    inverseOnSurface = Color(0xFF0F1513),
    inversePrimary = Color(0xFF0B5D4E),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF5C1F1B),
    onErrorContainer = Color(0xFFF9DEDC),
)

@Composable
fun TemaBudgetku(isi: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Gelap else Terang, content = isi)
}
