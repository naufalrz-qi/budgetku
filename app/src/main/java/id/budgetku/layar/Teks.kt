package id.budgetku.layar

import id.budgetku.data.ArahHutang
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.Transaksi
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

// Mengubah data menjadi kalimat di layar. Fungsi biasa tanpa Android, jadi bisa diuji di komputer.

/** Semua nama yang muncul di daftar transaksi, termasuk yang sudah diarsipkan. Kuncinya id. */
data class Nama(
    val dompet: Map<Long, Dompet>,
    val kategori: Map<Long, Kategori>,
    val hutang: Map<Long, Hutang>,
) {
    fun judul(t: Transaksi): String {
        val hutang = hutang[t.hutangId]
        val pihak = hutang?.pihak.orEmpty()
        val akuBerhutang = hutang?.arah == ArahHutang.HUTANG
        return when (t.jenis) {
            JenisTransaksi.MASUK, JenisTransaksi.KELUAR -> kategori[t.kategoriId]?.nama.orEmpty()
            JenisTransaksi.MUTASI -> "${namaDompet(t.dompetId)} → ${namaDompet(t.dompetTujuanId)}"
            JenisTransaksi.HUTANG_MASUK -> if (akuBerhutang) "Pinjam dari $pihak" else "$pihak membayar"
            JenisTransaksi.HUTANG_KELUAR -> if (akuBerhutang) "Bayar hutang ke $pihak" else "Dipinjam $pihak"
            JenisTransaksi.PENYESUAIAN_TAMBAH, JenisTransaksi.PENYESUAIAN_KURANG -> "Penyesuaian saldo"
        }
    }

    fun keterangan(t: Transaksi): String = listOf(
        if (t.jenis == JenisTransaksi.MUTASI) "Pindah uang" else namaDompet(t.dompetId),
        t.catatan,
        if (t.takTerduga) "Tak terduga" else "",
    ).filter { it.isNotEmpty() }.joinToString(" · ")

    /** Uang awal hutang tidak bisa dihapus sendiri, karena ikut dengan hutangnya. */
    fun uangAwalHutang(t: Transaksi): Boolean = when (hutang[t.hutangId]?.arah) {
        ArahHutang.HUTANG -> t.jenis == JenisTransaksi.HUTANG_MASUK
        ArahHutang.PIUTANG -> t.jenis == JenisTransaksi.HUTANG_KELUAR
        null -> false
    }

    fun namaDompet(id: Long?): String = dompet[id]?.nama.orEmpty()
}

/**
 * 1 berarti uang masuk, -1 uang keluar, dan 0 hanya berpindah.
 * @param dilihatDari id dompet, diisi di halaman satu dompet karena di sana pindah uang punya arah.
 */
fun arahUang(t: Transaksi, dilihatDari: Long? = null): Int = when (t.jenis) {
    JenisTransaksi.MASUK, JenisTransaksi.HUTANG_MASUK, JenisTransaksi.PENYESUAIAN_TAMBAH -> 1
    JenisTransaksi.MUTASI -> when (dilihatDari) {
        null -> 0
        t.dompetTujuanId -> 1
        else -> -1
    }
    else -> -1
}

val JenisDompet.teks: String
    get() = when (this) {
        JenisDompet.TUNAI -> "Uang tunai"
        JenisDompet.BANK -> "Rekening bank"
        JenisDompet.DIGITAL -> "Dompet digital"
    }

private val INDONESIA = Locale.forLanguageTag("id-ID")
private val HARI_TANGGAL = DateTimeFormatter.ofPattern("EEEE, d MMM", INDONESIA)
private val HARI_TANGGAL_TAHUN = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", INDONESIA)

/** "Hari ini", "Kemarin", atau "Sabtu, 5 Des". Tahunnya ditulis kalau berbeda dengan tahun ini. */
fun kapan(tanggal: LocalDate, hariIni: LocalDate = LocalDate.now()): String = when {
    tanggal == hariIni -> "Hari ini"
    tanggal == hariIni.minusDays(1) -> "Kemarin"
    tanggal.year == hariIni.year -> HARI_TANGGAL.format(tanggal)
    else -> HARI_TANGGAL_TAHUN.format(tanggal)
}

/** Sisa hari sebelum transaksi yang dihapus dibuang permanen. Aturan 30 harinya ada di BukuKas.bersihkanSampah. */
fun sisaHariPulihkan(dihapus: LocalDate, hariIni: LocalDate = LocalDate.now()): Long =
    (30 - ChronoUnit.DAYS.between(dihapus, hariIni)).coerceAtLeast(1)
