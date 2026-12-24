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
    val Cari = garis("M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0M16 16l4.5 4.5")
    val Kalender = garis("M4 5h16v15H4zM4 10h16M8 3v4M16 3v4M9 15h6")
    val Mundur = garis("M15 6l-6 6 6 6")
    val Mata = garis("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM9.2 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0")
    val MataTutup = garis("M4 4l16 16M9.5 5.9A9 9 0 0 1 12 5.5c6 0 9.5 6.5 9.5 6.5a17 17 0 0 1-3 3.7M6.3 7.5A16 16 0 0 0 2.5 12S6 18.5 12 18.5a9 9 0 0 0 4-.9M10 10a2.8 2.8 0 0 0 4 4")
    val Orang = garis("M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0M2.5 19.5c0-3.5 2.9-6 6.5-6s6.5 2.5 6.5 6M15.5 4.8a3.5 3.5 0 0 1 0 6.4M18 14.2c2.1.9 3.5 2.9 3.5 5.3")
    val Grafik = garis("M5 20v-8M12 20V4M19 20v-5")
    val Kamera = garis("M4 7.5h3.5L9 5h6l1.5 2.5H20V19H4zM8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0")
    val Galeri = garis("M4 5h16v14H4zM4 16l4.5-4.5 3.5 3.5 3-3 5 5M14.5 9h.01")
    val Awas = garis("M12 4l9 15.5H3zM12 10v4M12 16.8h.01")
    val UangMasuk = garis("M17 7 7 17M7 9v8h8")
    val UangKeluar = garis("M7 17 17 7M9 7h8v8")
    val Pindah = garis("M4 8.5h15M15 4.5l4 4-4 4M20 15.5H5M9 11.5l-4 4 4 4")
    val Timbang = garis("M5 9h14M5 15h14")
    val Dompet = garis("M4 7.5V18a1.5 1.5 0 0 0 1.5 1.5H20v-12H5.5A1.5 1.5 0 0 1 5.5 4.5H17v3M16 13.5h.01")
    val Label = garis("M4 4h8l8 8-8 8-8-8zM8 8h.01")
    val Sasaran = garis("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0-17 0M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 12h.01")
    val Kotak = garis("M4 8h16v11.5H4zM3 4.5h18V8H3zM10 12h4")
    val Gembok = garis("M5.5 11h13v9h-13zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val Riwayat = garis("M4 12a8 8 0 1 0 2.5-5.8L4 8.5M4 4v4.5h4.5M12 8v4.5l3 2")
    val Lonceng = garis("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 21h4")
    val Buang = garis("M5 7h14M9.5 7V4.5h5V7M7 7l1 12.5h8L17 7")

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
