package id.budgetku.layar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import id.budgetku.data.JenisDompet
import id.budgetku.data.KelompokKategori

enum class Corak { BIRU, JINGGA, TOSKA, KUNING, MERAH_MUDA, HIJAU, UNGU, MERAH, NETRAL }

/**
 * Warna yang artinya sama di semua layar: [masuk] dan [keluar] untuk arus uang, [awas] dan [bahaya] hanya untuk
 * peringatan. Corak dipakai kategori dan dompet, dan selalu ditemani ikon serta nama.
 *
 * Nilainya sudah diuji untuk buta warna di latar terang dan gelap. Kalau diganti, uji lagi keduanya.
 */
class WarnaData(val masuk: Color, val keluar: Color, private val corak: List<Color>) {
    val awas = Color(0xFFFBB315)
    val bahaya = Color(0xFFDC3C3D)

    operator fun get(pilihan: Corak): Color = corak[pilihan.ordinal]
}

private fun corak(vararg warna: Long) = warna.map { Color(it) }

val WarnaTerang = WarnaData(
    masuk = Color(0xFF0E9F7C),
    keluar = Color(0xFFF0682A),
    corak = corak(
        0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647, 0xFF8A9691,
    ),
)
val WarnaGelap = WarnaData(
    masuk = Color(0xFF00A888),
    keluar = Color(0xFFE76624),
    corak = corak(
        0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263, 0xFF7D8B86,
    ),
)

val LocalWarna = staticCompositionLocalOf { WarnaTerang }

data class Gaya(val ikon: ImageVector, val corak: Corak) {
    val warna: Color @Composable @ReadOnlyComposable get() = LocalWarna.current[corak]
}

/** Dicocokkan dengan awal tiap kata di nama kategori. Yang lebih atas menang. */
private val GAYA = listOf(
    listOf("makan", "minum", "kopi", "jajan", "resto", "sarapan") to Gaya(Ikon.Makan, Corak.JINGGA),
    listOf("transport", "bensin", "parkir", "ojek", "ojol", "motor", "mobil", "tol", "servis") to Gaya(Ikon.Mobil, Corak.BIRU),
    listOf("belanja", "pasar", "baju", "pakaian", "skincare", "kosmetik") to Gaya(Ikon.Belanja, Corak.TOSKA),
    listOf("kesehatan", "obat", "dokter", "sakit", "bpjs") to Gaya(Ikon.Sehat, Corak.MERAH),
    listOf("hiburan", "nonton", "game", "liburan", "wisata", "hobi", "langganan") to Gaya(Ikon.Tiket, Corak.UNGU),
    listOf("sewa", "kos", "kontrakan", "rumah", "kpr") to Gaya(Ikon.Beranda, Corak.MERAH_MUDA),
    listOf("listrik", "air", "gas", "pdam", "token") to Gaya(Ikon.Listrik, Corak.KUNING),
    listOf("internet", "pulsa", "wifi", "kuota", "telepon") to Gaya(Ikon.Internet, Corak.HIJAU),
    listOf("sekolah", "kuliah", "pendidikan", "kursus", "buku", "spp") to Gaya(Ikon.Buku, Corak.BIRU),
    listOf("gaji", "upah", "honor", "freelance", "proyek", "usaha", "jualan") to Gaya(Ikon.Koper, Corak.HIJAU),
    listOf("bonus", "hadiah", "thr", "kado", "sedekah", "zakat", "donasi") to Gaya(Ikon.Hadiah, Corak.KUNING),
    listOf("biaya", "bunga", "denda", "pajak", "admin") to Gaya(Ikon.Nota, Corak.NETRAL),
    listOf("lain") to Gaya(Ikon.Titik, Corak.NETRAL),
)

/** Kategori buatan sendiri yang namanya tidak dikenal tetap punya warna sendiri, dan warnanya tidak berubah-ubah. */
fun gayaKategori(nama: String, id: Long): Gaya {
    val kata = nama.lowercase().split(Regex("[^a-z]+"))
    return GAYA.firstOrNull { (awalan, _) -> kata.any { k -> awalan.any(k::startsWith) } }?.second
        ?: Gaya(Ikon.Label, Corak.entries[(id % (Corak.entries.size - 1)).toInt()])
}

val KelompokKategori.teks: String
    get() = when (this) {
        KelompokKategori.KEBUTUHAN -> "Kebutuhan"
        KelompokKategori.KEINGINAN -> "Keinginan"
        KelompokKategori.TABUNGAN -> "Tabungan"
    }

val KelompokKategori.warna: Color
    @Composable @ReadOnlyComposable get() = LocalWarna.current[
        when (this) {
            KelompokKategori.KEBUTUHAN -> Corak.BIRU
            KelompokKategori.KEINGINAN -> Corak.JINGGA
            KelompokKategori.TABUNGAN -> Corak.TOSKA
        }
    ]

val JenisDompet.gaya: Gaya
    get() = when (this) {
        JenisDompet.TUNAI -> Gaya(Ikon.Uang, Corak.HIJAU)
        JenisDompet.BANK -> Gaya(Ikon.Bank, Corak.BIRU)
        JenisDompet.DIGITAL -> Gaya(Ikon.Ponsel, Corak.UNGU)
    }
