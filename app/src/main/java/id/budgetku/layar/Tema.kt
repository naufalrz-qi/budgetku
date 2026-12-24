package id.budgetku.layar

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Satu warna aksen (hijau) untuk tombol utama dan pilihan aktif. Warna grafik, kategori, dan dompet ada di Warna.kt.
// tertiary dipakai untuk peringatan kuning, dan error untuk peringatan merah.
// Warna yang tidak disebut di sini memakai bawaan Material, yaitu ungu.
private val Terang = lightColorScheme(
    primary = Color(0xFF0B5D4E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF0B5D4E),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF0B5D4E),
    secondaryContainer = Color(0xFFE1EFEA),
    onSecondaryContainer = Color(0xFF0A4539),
    tertiary = Color(0xFF7A4A00),
    tertiaryContainer = Color(0xFFFFEBC2),
    onTertiaryContainer = Color(0xFF523200),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111816),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111816),
    onSurfaceVariant = Color(0xFF56645F),
    outline = Color(0xFF7B8984),
    outlineVariant = Color(0xFFE4EAE8),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF3F6F5),
    surfaceContainerHigh = Color(0xFFF3F6F5),
    surfaceContainerHighest = Color(0xFFE9EEEC),
    inverseSurface = Color(0xFF1D2624),
    inverseOnSurface = Color(0xFFF3F6F5),
    inversePrimary = Color(0xFF7FD6BF),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFFDCD9),
    onErrorContainer = Color(0xFF7A1812),
)

private val Gelap = darkColorScheme(
    primary = Color(0xFF7FD6BF),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF12463B),
    onPrimaryContainer = Color(0xFFE6F4EF),
    secondary = Color(0xFF7FD6BF),
    secondaryContainer = Color(0xFF1B322C),
    onSecondaryContainer = Color(0xFFCDE9E1),
    tertiary = Color(0xFFFFCB7D),
    tertiaryContainer = Color(0xFF3B2A0C),
    onTertiaryContainer = Color(0xFFFFE0AF),
    background = Color(0xFF0D1110),
    onBackground = Color(0xFFE6ECEA),
    surface = Color(0xFF0D1110),
    onSurface = Color(0xFFE6ECEA),
    onSurfaceVariant = Color(0xFFA3B1AC),
    outline = Color(0xFF7D8B86),
    outlineVariant = Color(0xFF28312E),
    surfaceContainerLow = Color(0xFF151B19),
    surfaceContainer = Color(0xFF181F1D),
    surfaceContainerHigh = Color(0xFF181F1D),
    surfaceContainerHighest = Color(0xFF242D2A),
    inverseSurface = Color(0xFFE6ECEA),
    inverseOnSurface = Color(0xFF111816),
    inversePrimary = Color(0xFF0B5D4E),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF47191A),
    onErrorContainer = Color(0xFFF9DEDC),
)

/** Lebar tiap angka dibuat sama, supaya nominal di daftar lurus dan tidak bergoyang saat diketik. */
private fun TextStyle.rapi(ukuran: Int, tebal: FontWeight, jarak: Double = 0.0) = copy(
    fontSize = ukuran.sp, lineHeight = (ukuran * 1.25).sp, fontWeight = tebal,
    letterSpacing = jarak.em, fontFeatureSettings = "tnum",
)

private val Huruf = Typography().run {
    copy(
        displayMedium = displayMedium.rapi(44, FontWeight.SemiBold, -0.02),
        displaySmall = displaySmall.rapi(36, FontWeight.SemiBold, -0.02),
        headlineLarge = headlineLarge.rapi(32, FontWeight.SemiBold, -0.02),
        titleLarge = titleLarge.rapi(22, FontWeight.SemiBold, -0.01),
        titleMedium = titleMedium.rapi(16, FontWeight.Medium),
        titleSmall = titleSmall.rapi(14, FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp, fontFeatureSettings = "tnum"),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp, fontFeatureSettings = "tnum"),
    )
}

private val Bentuk = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TemaBudgetku(isi: @Composable () -> Unit) {
    val gelap = isSystemInDarkTheme()
    CompositionLocalProvider(LocalWarna provides if (gelap) WarnaGelap else WarnaTerang) {
        MaterialTheme(colorScheme = if (gelap) Gelap else Terang, typography = Huruf, shapes = Bentuk, content = isi)
    }
}
