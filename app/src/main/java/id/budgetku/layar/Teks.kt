package id.budgetku.layar

import id.budgetku.data.AlertBudget
import id.budgetku.data.ArahHutang
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.LogAktivitas
import id.budgetku.data.TingkatAlert
import id.budgetku.data.Transaksi
import id.budgetku.inti.Rupiah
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

val INDONESIA: Locale = Locale.forLanguageTag("id-ID")
private val HARI_TANGGAL = DateTimeFormatter.ofPattern("EEEE, d MMM", INDONESIA)
private val HARI_TANGGAL_TAHUN = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", INDONESIA)
private val TANGGAL = DateTimeFormatter.ofPattern("d MMM", INDONESIA)
private val TANGGAL_TAHUN = DateTimeFormatter.ofPattern("d MMM yyyy", INDONESIA)
private val BULAN_TAHUN = DateTimeFormatter.ofPattern("MMMM yyyy", INDONESIA)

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

/** "5 Des". Tahunnya ditulis kalau berbeda dengan tahun ini. */
fun tanggalPendek(tanggal: LocalDate, hariIni: LocalDate = LocalDate.now()): String =
    (if (tanggal.year == hariIni.year) TANGGAL else TANGGAL_TAHUN).format(tanggal)

fun namaBulan(tanggal: LocalDate): String = BULAN_TAHUN.format(tanggal)

fun tempo(tanggal: LocalDate, hariIni: LocalDate = LocalDate.now()): String =
    when (val hari = ChronoUnit.DAYS.between(hariIni, tanggal)) {
        0L -> "jatuh tempo hari ini"
        1L -> "jatuh tempo besok"
        else -> if (hari > 0) "$hari hari lagi" else "telat ${-hari} hari"
    }

fun judulHutang(hutang: Hutang): String =
    if (hutang.arah == ArahHutang.HUTANG) "Hutang ke ${hutang.pihak}" else "Dipinjam ${hutang.pihak}"

fun judulPengingat(hutang: Hutang): String =
    if (hutang.arah == ArahHutang.HUTANG) "Bayar ke ${hutang.pihak}" else "Tagih ${hutang.pihak}"

/** Contoh: "Jatah hari ini sudah 83% terpakai" atau "Jatah hari ini lewat Rp5.000". */
val AlertBudget.kalimat: String
    get() = if (tingkat == TingkatAlert.MERAH) "$nama lewat ${Rupiah.tulis(terpakai - batas)}"
    else "$nama sudah ${terpakai * 100 / batas}% terpakai"

/** Dipakai saat sensor aktif, untuk kalimat yang nominalnya sudah terlanjur ditulis. */
fun tutupNominal(teks: String): String = teks.replace(NOMINAL, NOMINAL_TERTUTUP)

const val NOMINAL_TERTUTUP = "Rp••••••"
private val NOMINAL = Regex("""\u2212?Rp\d+(\.\d+)*""")

fun judulLog(log: LogAktivitas): String = when (log.aksi) {
    "BUAT_PIN" -> "PIN dibuat"
    "GANTI_PIN" -> "PIN diganti"
    "Backup" -> "Backup dibuat"
    "Restore" -> "Data dipulihkan dari backup"
    else -> listOfNotNull(log.aksi, log.tabel).joinToString(" ")
}
