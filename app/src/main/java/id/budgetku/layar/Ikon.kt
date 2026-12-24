package id.budgetku.layar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ikon garis dari prototipe. Digambar sendiri supaya tidak perlu library ikon. */
object Ikon {
    val Beranda = garis("M4 11 12 4l8 7v9h-5v-6H9v6H4z")
    val Daftar = garis("M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01")
    val Tambah = garis("M12 5v14M5 12h14")
    val Atur = garis("M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    val Balik = garis("M19 12H5M11 6l-6 6 6 6")
    val Silang = garis("M6 6l12 12M18 6 6 18")
    val HapusAngka = garis("M9 5h11v14H9l-6-7zM12 9.5l5 5M17 9.5l-5 5")
    val Lanjut = garis("M9 6l6 6-6 6")
    val Kalender = garis("M4 5h16v15H4zM4 10h16M8 3v4M16 3v4M9 15h6")

    private fun garis(jalur: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(jalur),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}
