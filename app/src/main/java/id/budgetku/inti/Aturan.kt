package id.budgetku.inti

import id.budgetku.data.KelompokKategori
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
    private val bagian = Regex("""\d+(,\d*)?|[+\u2212×÷()%]""")

    /**
     * Menambahkan satu [tuts] ke [teks]: angka, "000", koma, operator, "%", atau "()" yang memilih sendiri kurung buka
     * atau tutup. Ketikan yang tidak masuk akal diabaikan, dan operator baru menggantikan operator yang terakhir diketik.
     */
    fun tekan(teks: String, tuts: String): String {
        val angkaAkhir = teks.takeLastWhile { it.isDigit() || it == ',' }
        val akhir = teks.lastOrNull()
        val baru = when {
            tuts[0] in OPERATOR -> teks.trimEnd(',', *OPERATOR).let { if (it.isEmpty() || it.endsWith('(')) teks else it + tuts }
            tuts == "%" -> if (angkaAkhir.isEmpty() && akhir != ')') teks else teks.trimEnd(',') + tuts
            tuts == "()" -> when {
                akhir == null || akhir == '(' || akhir in OPERATOR -> "$teks("
                teks.count { it == '(' } > teks.count { it == ')' } -> teks.trimEnd(',') + ")"
                else -> teks.trimEnd(',') + "×("
            }
            akhir == ')' || akhir == '%' -> tekan("$teks×", tuts)
            tuts == "," -> if (',' in angkaAkhir) teks else if (angkaAkhir.isEmpty()) "${teks}0," else "$teks,"
            tuts == "000" && angkaAkhir.all { it == '0' } -> teks
            angkaAkhir.length + tuts.length > PANJANG_ANGKA -> teks
            angkaAkhir == "0" -> teks.dropLast(1) + tuts
            else -> teks + tuts
        }
        return if (baru.length > PANJANG_TEKS) teks else baru
    }

    /** false berarti [teks] sudah berupa satu angka utuh, jadi tidak ada yang perlu dihitung. */
    fun adaHitungan(teks: String): Boolean = teks.trimStart('\u2212').any { !it.isDigit() }

    /** true berarti [teks] sedang menunggu angka berikutnya. */
    fun menungguAngka(teks: String): Boolean = teks.isNotEmpty() && (teks.last() == '(' || teks.last() in OPERATOR)

    /** "25000+12500×2" menjadi "25.000 + 12.500 × 2". */
    fun tampil(teks: String): String = bagian.findAll(teks).joinToString("") {
        val isi = it.value
        when {
            isi[0].isDigit() -> Rupiah.tulis(isi.substringBefore(',').toLong()).removePrefix("Rp") + isi.dropWhile(Char::isDigit)
            isi[0] in OPERATOR -> " $isi "
            else -> isi
        }
    }.trim()

    /** "25.000 + 12.500 × 2" menjadi 50000. Operator dan kurung buka di ujung diabaikan, kurung tutup boleh tidak ditulis. */
    fun hitung(teks: String): Long {
        val isi = bagian.findAll(teks.replace(".", "")).map { it.value }.toList().dropLastWhile { it[0] == '(' || it[0] in OPERATOR }
        if (isi.isEmpty()) return 0
        val hasil = Hitungan(isi).semua().setScale(0, RoundingMode.HALF_UP)
        tolakJika(hasil.abs() > BigDecimal(MAKSIMAL)) { "Nominal terlalu besar." }
        return hasil.toLong()
    }

    /** Membaca [isi] dari kiri ke kanan. Kurung paling dulu, lalu persen, kali dan bagi, dan terakhir tambah dan kurang. */
    private class Hitungan(private val isi: List<String>) {
        private var ke = 0

        /** true berarti suku yang baru dibaca hanya sebuah persen, misalnya "10%" tapi bukan "10% × 5". */
        private var persen = false

        fun semua(): BigDecimal = jumlah().also { tolakJika(ke < isi.size) { BELUM } }

        private fun ambil(vararg yang: String): String? = isi.getOrNull(ke)?.takeIf { it in yang }?.also { ke++ }

        /** "200.000 − 10%" berarti dipotong 10% dari 200.000, sama seperti kalkulator HP. */
        private fun jumlah(): BigDecimal {
            var hasil = kaliBagi()
            while (true) {
                val tanda = ambil("+", "\u2212") ?: return hasil.also { persen = false }
                val suku = kaliBagi().let { if (persen) it * hasil else it }
                hasil = if (tanda == "+") hasil + suku else hasil - suku
            }
        }

        private fun kaliBagi(): BigDecimal {
            var hasil = angka()
            while (true) {
                val tanda = ambil("×", "÷") ?: return hasil
                val berikut = angka()
                tolakJika(tanda == "÷" && berikut.signum() == 0) { "Tidak bisa dibagi nol." }
                hasil = if (tanda == "×") hasil * berikut else hasil.divide(berikut, MathContext.DECIMAL64)
                persen = false
            }
        }

        private fun angka(): BigDecimal {
            if (ambil("\u2212") != null) return -angka()
            val hasil = if (ambil("(") != null) jumlah().also { ambil(")") } else {
                val teks = isi.getOrNull(ke++)
                tolakJika(teks == null || !teks[0].isDigit()) { BELUM }
                BigDecimal(teks!!.replace(',', '.'))
            }
            persen = ambil("%") != null
            return if (persen) hasil.movePointLeft(2) else hasil
        }
    }

    private const val BELUM = "Hitungannya belum lengkap."
}

/** Satu periode budget: dari tanggal gajian sampai sehari sebelum gajian berikutnya. */
data class Periode(val awal: LocalDate, val akhir: LocalDate) {
    /** Termasuk [hari] itu sendiri. */
    fun sisaHari(hari: LocalDate): Int = ChronoUnit.DAYS.between(hari, akhir).toInt() + 1

    /** Hari pertama yang dihitung: [mulaiPakai] kalau aplikasi baru dipakai di tengah periode ini, selain itu [awal]. */
    fun sejak(mulaiPakai: LocalDate?): LocalDate = if (mulaiPakai != null && mulaiPakai in awal..akhir) mulaiPakai else awal

    /** Berapa periode dari periode ini ke periode yang memuat [hari]. 0 berarti di periode ini atau sudah lewat. */
    fun bulanKe(hari: LocalDate, tanggalGajian: Int): Int =
        ChronoUnit.MONTHS.between(YearMonth.from(awal), YearMonth.from(yangMemuat(hari, tanggalGajian).awal)).toInt().coerceAtLeast(0)

    /**
     * Pengeluaran sampai akhir periode kalau rata-rata per harinya tetap sama.
     * Dibulatkan ke ribuan, karena memang hanya perkiraan. null di minggu pertama, karena satu belanja besar saja sudah membuatnya meleset jauh, dan di hari terakhir.
     */
    fun perkiraan(terpakai: Long, sejak: LocalDate, hari: LocalDate): Long? {
        val lewat = ChronoUnit.DAYS.between(sejak, hari).toInt() + 1
        return if (lewat < 7 || hari >= akhir) null else (terpakai * sisaHari(sejak) / lewat + 500) / 1_000 * 1_000
    }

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

/** Pengeluaran sebulan yang biasa di satu kategori. */
data class Kebiasaan(val kategoriId: Long, val kelompok: KelompokKategori, val tetap: Boolean, val rata: Long)

/** Pembagian [pemasukan] sebulan dalam persen. Budget belanjanya adalah kebutuhan ditambah keinginan. */
data class Rencana(val pemasukan: Long, val kebutuhan: Int = 50, val keinginan: Int = 30, val tabungan: Int = 20) {
    val persen get() = kebutuhan + keinginan + tabungan
    val belanja get() = nominal(KelompokKategori.KEBUTUHAN) + nominal(KelompokKategori.KEINGINAN)

    fun nominal(kelompok: KelompokKategori): Long = pemasukan / 100 * bagian(kelompok) + pemasukan % 100 * bagian(kelompok) / 100

    fun bagian(kelompok: KelompokKategori): Int = when (kelompok) {
        KelompokKategori.KEBUTUHAN -> kebutuhan
        KelompokKategori.KEINGINAN -> keinginan
        KelompokKategori.TABUNGAN -> tabungan
    }

    fun ganti(kelompok: KelompokKategori, persen: Int): Rencana = when (kelompok) {
        KelompokKategori.KEBUTUHAN -> copy(kebutuhan = persen)
        KelompokKategori.KEINGINAN -> copy(keinginan = persen)
        KelompokKategori.TABUNGAN -> copy(tabungan = persen)
    }

    fun periksa() {
        tolakJika(pemasukan <= 0) { "Isi pemasukan sebulan dulu." }
        tolakJika(persen != 100) { "Totalnya baru $persen%. Harus pas 100%.".replace(if (persen > 100) "baru " else "", "") }
        tolakJika(belanja <= 0) { "Sisakan sebagian untuk belanja." }
    }

    /**
     * Batas tiap kategori dari kebiasaan. Kategori tetap dipakai apa adanya, karena sewa tidak bisa dihemat harian.
     * Kategori harian dikecilkan bersama-sama kalau kelompoknya melebihi porsinya di rencana ini.
     */
    fun usulan(biasa: List<Kebiasaan>): Map<Long, Long> = biasa.groupBy { it.kelompok }.flatMap { (kelompok, isi) ->
        val (tetap, harian) = isi.partition { it.tetap }
        val ruang = maxOf(0, nominal(kelompok) - tetap.sumOf { it.rata })
        val kecilkan = minOf(1.0, ruang.toDouble() / maxOf(1, harian.sumOf { it.rata }))
        tetap.map { it.kategoriId to ribuanKeAtas(it.rata) } +
            harian.map { it.kategoriId to (it.rata * kecilkan).toLong() / 1_000 * 1_000 }
    }.toMap()
}

fun ribuanKeAtas(nominal: Long): Long = (nominal + 999) / 1_000 * 1_000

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
