package id.budgetku.inti

import id.budgetku.data.TingkatAlert
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Aturan bisnis dari PRD. Semuanya fungsi biasa: angka masuk, angka keluar, tanpa database.

/** Input pengguna yang ditolak. [message] sudah berupa kalimat yang siap ditampilkan. */
class InputDitolak(pesan: String) : Exception(pesan)

fun tolakJika(salah: Boolean, pesan: () -> String) {
    if (salah) throw InputDitolak(pesan())
}

fun wajibLebihDariNol(nominal: Long) = tolakJika(nominal <= 0) { "Nominal harus lebih dari Rp0." }

object Kalkulator {
    private const val MAKSIMAL = 999_999_999_999
    private const val PANJANG_ANGKA = 12
    private const val PANJANG_TEKS = 60
    private val OPERATOR = charArrayOf('+', '\u2212', '×', '÷')
    private val bagian = Regex("""\d+|[+\u2212×÷]""")

    /**
     * Menambahkan satu [tuts] ke [teks]: angka, "000", atau operator. Ketikan yang tidak masuk akal diabaikan,
     * dan operator baru menggantikan operator yang terakhir diketik.
     */
    fun tekan(teks: String, tuts: String): String {
        val angkaAkhir = teks.takeLastWhile(Char::isDigit)
        return when {
            tuts[0] in OPERATOR -> if (teks.isEmpty()) teks else teks.trimEnd(*OPERATOR) + tuts
            tuts == "000" && angkaAkhir.all { it == '0' } -> teks
            angkaAkhir.length + tuts.length > PANJANG_ANGKA || teks.length + tuts.length > PANJANG_TEKS -> teks
            angkaAkhir == "0" -> teks.dropLast(1) + tuts
            else -> teks + tuts
        }
    }

    fun adaOperator(teks: String): Boolean = teks.any { it in OPERATOR }

    /** "25000+12500×2" menjadi "25.000 + 12.500 × 2". */
    fun tampil(teks: String): String = bagian.findAll(teks).joinToString(" ") {
        if (it.value[0].isDigit()) Rupiah.tulis(it.value.toLong()).removePrefix("Rp") else it.value
    }

    /** "25.000 + 12.500 × 2" menjadi 50000. Kali dan bagi lebih dulu, operator di ujung diabaikan. */
    fun hitung(teks: String): Long {
        val isi = bagian.findAll(teks.replace(".", "")).map { it.value }.toList().dropLastWhile { !it[0].isDigit() }
        if (isi.isEmpty()) return 0
        tolakJika(isi.withIndex().any { (ke, x) -> x[0].isDigit() != (ke % 2 == 0) }) { "Hitungannya belum lengkap." }

        val suku = ArrayDeque(listOf(BigDecimal(isi[0])))
        for (ke in 1 until isi.size step 2) {
            val angka = BigDecimal(isi[ke + 1])
            when (isi[ke]) {
                "+" -> suku += angka
                "×" -> suku += suku.removeLast() * angka
                "÷" -> {
                    tolakJika(angka.signum() == 0) { "Tidak bisa dibagi nol." }
                    suku += suku.removeLast().divide(angka, MathContext.DECIMAL64)
                }
                else -> suku += -angka
            }
        }
        val hasil = suku.fold(BigDecimal.ZERO, BigDecimal::add).setScale(0, RoundingMode.HALF_UP)
        tolakJika(hasil > BigDecimal(MAKSIMAL)) { "Nominal terlalu besar." }
        return hasil.toLong()
    }
}

/** Satu periode budget: dari tanggal gajian sampai sehari sebelum gajian berikutnya. */
data class Periode(val awal: LocalDate, val akhir: LocalDate) {
    /** Termasuk [hari] itu sendiri. */
    fun sisaHari(hari: LocalDate): Int = ChronoUnit.DAYS.between(hari, akhir).toInt() + 1

    /** Hari pertama yang dihitung: [mulaiPakai] kalau aplikasi baru dipakai di tengah periode ini, selain itu [awal]. */
    fun sejak(mulaiPakai: LocalDate?): LocalDate = if (mulaiPakai != null && mulaiPakai in awal..akhir) mulaiPakai else awal

    /** Bagian [nominal] untuk hari-hari dari [sejak] sampai akhir periode. */
    fun porsi(nominal: Long, sejak: LocalDate): Long = nominal * sisaHari(sejak) / sisaHari(awal)

    companion object {
        fun yangMemuat(hari: LocalDate, tanggalGajian: Int): Periode {
            val bulanIni = YearMonth.from(hari)
            val mulai = if (hari < gajianDi(bulanIni, tanggalGajian)) bulanIni.minusMonths(1) else bulanIni
            return Periode(gajianDi(mulai, tanggalGajian), gajianDi(mulai.plusMonths(1), tanggalGajian).minusDays(1))
        }

        /** Gajian tanggal 31 memakai hari terakhir di bulan yang lebih pendek. */
        private fun gajianDi(bulan: YearMonth, tanggal: Int) = bulan.atDay(minOf(tanggal, bulan.lengthOfMonth()))
    }
}

data class Jatah(
    val periode: Periode,
    /** Budget semua kategori harian di periode ini. Di periode pertama sudah dipotong sesuai sisa hari. */
    val budgetHarian: Long,
    val jatahHariIni: Long,
    val terpakaiHariIni: Long,
    /** Lebih dari 0 berarti budget harian sebulan sudah habis, sebesar ini kelebihannya. */
    val kelebihan: Long,
    /** Jatah besok kalau hari ini tidak belanja lagi. null di hari terakhir periode. */
    val jatahBesok: Long?,
) {
    val sisaHariIni get() = jatahHariIni - terpakaiHariIni

    companion object {
        /**
         * @param sejak hasil [Periode.sejak]. [terpakaiSebelumnya] juga harus dihitung mulai hari itu.
         * @param jatahTetap angka per hari pilihan pengguna, atau 0 kalau dibagi rata ke sisa hari.
         */
        fun hitung(
            hari: LocalDate, periode: Periode, budgetTotal: Long, budgetTetap: Long,
            terpakaiSebelumnya: Long, terpakaiHariIni: Long, jatahTetap: Long = 0, sejak: LocalDate = periode.awal,
        ): Jatah {
            val budgetHarian = periode.porsi(budgetTotal - budgetTetap, sejak)
            val sisa = budgetHarian - terpakaiSebelumnya
            val sisaHari = periode.sisaHari(hari)
            return Jatah(
                periode = periode,
                budgetHarian = budgetHarian,
                jatahHariIni = if (jatahTetap > 0) jatahTetap else maxOf(0, sisa) / sisaHari,
                terpakaiHariIni = terpakaiHariIni,
                kelebihan = maxOf(0, terpakaiHariIni - sisa),
                jatahBesok = when {
                    sisaHari <= 1 -> null
                    jatahTetap > 0 -> jatahTetap
                    else -> maxOf(0, sisa - terpakaiHariIni) / (sisaHari - 1)
                },
            )
        }
    }
}

/** null berarti aman. Kategori tetap hanya punya merah, karena sewa yang dibayar pas 100% itu normal. */
fun tingkatAlert(terpakai: Long, batas: Long, ambangPersen: Int, kategoriTetap: Boolean = false): TingkatAlert? = when {
    terpakai > batas -> TingkatAlert.MERAH
    !kategoriTetap && terpakai > 0 && terpakai * 100 >= batas * ambangPersen -> TingkatAlert.KUNING
    else -> null
}

object Cicilan {
    /** Sisa pembagian ditaruh di cicilan terakhir. */
    fun bagi(pokok: Long, kali: Int): List<Long> {
        val satu = pokok / kali
        return List(kali) { ke -> if (ke < kali - 1) satu else pokok - satu * (kali - 1) }
    }

    /** Selalu dihitung dari tanggal pertama, jadi 31 Januari, 28 Februari, lalu kembali ke 31 Maret. */
    fun tempo(pertama: LocalDate, kali: Int): List<LocalDate> = List(kali) { pertama.plusMonths(it.toLong()) }

    /** Pembayaran mengurangi jadwal tertua lebih dulu. Hasilnya sisa tiap jadwal. */
    fun sisaTiapJadwal(jadwal: List<Long>, dibayar: Long): List<Long> {
        var kantong = dibayar
        return jadwal.map { nominal ->
            val masuk = minOf(kantong, nominal)
            kantong -= masuk
            nominal - masuk
        }
    }

    /** 3 hari sebelum, 1 hari sebelum, hari jatuh tempo, lalu tiap hari sampai telat 7 hari. */
    fun perluDiingatkan(hari: LocalDate, tempo: LocalDate): Boolean =
        ChronoUnit.DAYS.between(hari, tempo).toInt().let { it == 3 || it == 1 || it in -7..0 }
}
