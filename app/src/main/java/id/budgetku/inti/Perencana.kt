package id.budgetku.inti

import id.budgetku.data.KelompokKategori.KEBUTUHAN
import id.budgetku.data.KelompokKategori.KEINGINAN
import id.budgetku.data.KelompokKategori.TABUNGAN
import id.budgetku.data.TingkatAlert
import java.time.LocalDate

// Rencana keuangan: dari kebiasaan belanja dan hutang menjadi usulan budget. Hanya mengusulkan, tidak mengubah data.

/**
 * Seberapa cepat mengejar target. Makin agresif, makin sedikit belanjanya dan makin cepat hutangnya lunas.
 * Namanya tersimpan di pengaturan, jadi jangan diganti.
 *
 * @param kebutuhan dipakai selama belum ada catatan belanja sebulan penuh.
 * @param keinginan persen paling banyak untuk keinginan.
 * @param tabungan persen yang dituju untuk tabungan, termasuk hutang.
 * @param hematKebutuhan persen yang dikurangi dari kebutuhan harian. Tagihan tetap tidak pernah dikurangi.
 * @param hematKeinginan persen yang dikurangi dari keinginan.
 * @param potongMaks persen keinginan yang paling banyak dikurangi demi mencapai [tabungan], supaya rencananya masuk akal.
 * @param percepat persen sisa uang untuk mempercepat hutang. Selebihnya masuk dana darurat.
 * @param bulanDarurat target dana darurat, dalam bulan kebutuhan.
 */
enum class GayaRencana(
    val kebutuhan: Int, val keinginan: Int, val tabungan: Int,
    val hematKebutuhan: Int, val hematKeinginan: Int, val potongMaks: Int,
    val percepat: Int, val bulanDarurat: Int,
) {
    KONSERVATIF(55, 30, 15, hematKebutuhan = 0, hematKeinginan = 0, potongMaks = 20, percepat = 0, bulanDarurat = 6),
    MODERAT(50, 30, 20, hematKebutuhan = 5, hematKeinginan = 20, potongMaks = 50, percepat = 50, bulanDarurat = 4),
    AGRESIF(50, 20, 30, hematKebutuhan = 10, hematKeinginan = 40, potongMaks = 80, percepat = 80, bulanDarurat = 3),
}

/**
 * Satu hutang yang belum lunas.
 *
 * @param jatuh bulan ke berapa dan sisa yang harus dibayar di bulan itu, urut. Bulan 0 adalah periode ini dan semua yang telat.
 * @param sudahSetor true kalau periode ini sudah ada pembayaran.
 */
data class Tanggungan(val hutangId: Long, val jatuh: List<Pair<Int, Long>>, val sudahSetor: Boolean = false) {
    val sisa: Long get() = jatuh.sumOf { it.second }
    val periodeIni: Long get() = jatuh.filter { it.first == 0 }.sumOf { it.second }

    /** 0 kalau setoran periode ini sudah beres, jadi hitungannya mulai dari periode depan. */
    private val awal get() = if (sudahSetor && periodeIni == 0L) 0 else 1

    /** Setoran per bulan yang paling kecil, asal tiap jatuh tempo tetap terbayar. Hutang sekali bayar jadi dicicil. */
    val setoran: Long
        get() {
            var terkumpul = 0L
            return jatuh.maxOfOrNull { (bulan, nominal) ->
                terkumpul += nominal
                val kali = bulan + awal
                (terkumpul + kali - 1) / kali
            } ?: 0
        }

    /** Berapa bulan lagi lunas kalau hanya mengikuti jadwal. */
    val bulan: Int get() = (jatuh.lastOrNull()?.first ?: 0) + awal
}

/** Uang yang harus ada dari hari ini sampai [sampai], yaitu sehari sebelum gajian berikutnya. */
data class Kesiapan(val sampai: LocalDate, val hutang: Long, val tagihan: Long, val belanja: Long, val uang: Long) {
    val total get() = hutang + tagihan + belanja

    /** Kurang dari 0 berarti uangnya belum cukup. */
    val sisa get() = uang - total
}

data class UsulanRencana(
    val gaya: GayaRencana,
    /** Bagian tabungannya sudah termasuk hutang. */
    val rencana: Rencana,
    /** Id kategori ke batas sebulan. */
    val perKategori: Map<Long, Long>,
    /** Lebih dari 0 berarti pemasukan tidak cukup untuk kebutuhan dan hutang, sebesar ini kurangnya tiap bulan. */
    val kurang: Long,
    // Pembagian jatah tabungan di bulan pertama. Jumlahnya sama dengan rencana.nominal(TABUNGAN).
    val hutang: Long,
    val percepat: Long,
    val darurat: Long,
    val bebas: Long,
    val targetDarurat: Long,
    /** Id hutang ke setoran bulan pertama. Jumlahnya sama dengan [hutang] ditambah [percepat]. */
    val setoranPertama: Map<Long, Long>,
    /** Id hutang ke berapa bulan lagi lunas. Yang tidak ada berarti belum lunas dalam [Perencana.BULAN_MAKS] bulan. */
    val lunas: Map<Long, Int>,
    /** Berapa bulan lagi dana daruratnya terkumpul. 0 berarti sudah, null berarti terlalu lama. */
    val daruratPenuh: Int?,
)

/** Letak [nilai] di batang yang ujungnya [puncak], dengan tanda di [batas]. */
data class Ukuran(val nilai: Long, val batas: Long, val puncak: Long = 100)

/** Satu hasil analisis. [tingkat] null berarti sehat, atau hanya keterangan kalau [info]. */
data class Temuan(
    val judul: String, val isi: String, val tingkat: TingkatAlert? = null, val info: Boolean = false, val ukuran: Ukuran? = null,
)

object Perencana {
    const val BULAN_MAKS = 360

    /** Batas umum cicilan dibanding pemasukan. Di atas [HUTANG_BERAT], cicilannya menghabiskan lebih dari separuh gaji. */
    private const val HUTANG_AMAN = 30
    private const val HUTANG_BERAT = 50
    private const val KEINGINAN_WAJAR = 30
    private const val PAS_PASAN = 90
    private const val BULAN_AMAN = 3
    private const val BULAN_CUKUP = 6
    private const val BULAN_TAK_TERDUGA = 3

    /**
     * Tagihan tetap dan setoran hutang didahulukan, lalu kebutuhan harian, keinginan, dan sisanya ditabung.
     *
     * @param biasa boleh hanya berisi tagihan tetap kalau [adaCatatan] false.
     * @param adaCatatan false berarti belum ada catatan sebulan penuh, jadi dipakai pola umum milik [gaya].
     * @param danaAda uang yang tidak terpakai sampai gajian berikutnya, dianggap sebagai awal dana darurat.
     */
    fun usulkan(
        gaya: GayaRencana, pemasukan: Long, biasa: List<Kebiasaan>, adaCatatan: Boolean, hutang: List<Tanggungan>, danaAda: Long,
    ): UsulanRencana {
        tolakJika(pemasukan <= 0) { "Isi pemasukan sebulan dulu." }
        // Dibulatkan ke atas, supaya rupiahnya tidak pernah kurang dari yang dibutuhkan.
        fun persen(nominal: Long) = minOf(100, (nominal * 100 + pemasukan - 1) / pemasukan).toInt()
        val (tetap, harian) = biasa.partition { it.tetap }
        val tetapKebutuhan = tetap.filter { it.kelompok != KEINGINAN }.sumOf { ribuanKeAtas(it.rata) }
        val tetapKeinginan = tetap.filter { it.kelompok == KEINGINAN }.sumOf { ribuanKeAtas(it.rata) }
        val harianKebutuhan = harian.filter { it.kelompok != KEINGINAN }.sumOf { it.rata }
        val harianKeinginan = harian.filter { it.kelompok == KEINGINAN }.sumOf { it.rata }

        val setoran = hutang.sumOf { it.setoran }
        val wajib = persen(setoran)
        val butuh = tetapKebutuhan + harianKebutuhan * (100 - gaya.hematKebutuhan) / 100
        val kebutuhan = maxOf(persen(butuh), if (adaCatatan) 0 else gaya.kebutuhan).coerceAtMost(100 - wajib).coerceAtLeast(1)

        val biasanya = if (adaCatatan) persen(tetapKeinginan + harianKeinginan) else gaya.keinginan
        val dihemat = if (adaCatatan) biasanya * (100 - gaya.hematKeinginan) / 100 else biasanya
        val keinginan = minOf(dihemat, gaya.keinginan, 100 - kebutuhan - maxOf(gaya.tabungan, wajib))
            .coerceAtLeast(maxOf(biasanya * (100 - gaya.potongMaks) / 100, persen(tetapKeinginan)))
            .coerceAtMost(100 - kebutuhan - wajib).coerceAtLeast(0)

        val rencana = Rencana(pemasukan, kebutuhan, keinginan, 100 - kebutuhan - keinginan)
        val target = rencana.nominal(KEBUTUHAN) * gaya.bulanDarurat
        val kurang = maxOf(0, butuh + tetapKeinginan + setoran - pemasukan)
        // Kalau pemasukannya saja kurang, yang tersisa hanya pembulatan dan bukan uang untuk mempercepat hutang.
        return jalankan(gaya, if (kurang > 0) 0 else gaya.percepat, rencana, hutang, danaAda, target)
            .copy(perKategori = rencana.usulan(biasa), kurang = kurang)
    }

    /**
     * Mencoba rencananya bulan demi bulan. Dari sisa setelah setoran wajib, [percepat] persen dipakai mempercepat hutang,
     * dan yang dipercepat adalah hutang dengan sisa paling kecil, supaya cicilannya cepat hilang.
     */
    private fun jalankan(
        gaya: GayaRencana, percepat: Int, rencana: Rencana, hutang: List<Tanggungan>, danaAda: Long, target: Long,
    ): UsulanRencana {
        val sisa = hutang.associate { it.hutangId to it.sisa }.toMutableMap()
        val lunas = mutableMapOf<Long, Int>()
        var dana = danaAda
        var hasil = UsulanRencana(
            gaya, rencana, emptyMap(), 0, 0, 0, 0, 0, target, emptyMap(), lunas, daruratPenuh = if (dana >= target) 0 else null,
        )
        for (bulan in 1..BULAN_MAKS) {
            var kantong = rencana.nominal(TABUNGAN)
            fun bayar(id: Long, paling: Long): Long {
                val masuk = minOf(kantong, paling, sisa.getValue(id))
                kantong -= masuk
                sisa[id] = sisa.getValue(id) - masuk
                if (sisa[id] == 0L && id !in lunas) lunas[id] = bulan
                return masuk
            }

            val wajib = hutang.sumOf { bayar(it.hutangId, it.setoran) }
            val batas = kantong * percepat / 100
            var dipercepat = 0L
            sisa.entries.sortedBy { it.value }.map { it.key }.forEach { dipercepat += bayar(it, batas - dipercepat) }
            val darurat = minOf(kantong, maxOf(0, target - dana))
            dana += darurat
            if (bulan == 1) {
                hasil = hasil.copy(
                    hutang = wajib, percepat = dipercepat, darurat = darurat, bebas = kantong - darurat,
                    setoranPertama = hutang.associate { it.hutangId to it.sisa - sisa.getValue(it.hutangId) },
                )
            }
            if (dana >= target && hasil.daruratPenuh == null) hasil = hasil.copy(daruratPenuh = bulan)
            if (lunas.size == hutang.size && hasil.daruratPenuh != null) break
        }
        return hasil
    }

    /**
     * Kondisi keuangan sekarang, sebelum rencana apa pun dipakai.
     *
     * @param bulan jumlah bulan yang tercatat penuh.
     * @param takTerduga rata-rata pengeluaran bertanda tak terduga sebulan.
     * @param budget budget belanja yang sedang dipakai, atau null kalau belum ada.
     */
    fun analisis(
        pemasukan: Long, biasa: List<Kebiasaan>, bulan: Int, takTerduga: Long, hutang: List<Tanggungan>, danaAda: Long, budget: Long?,
    ): List<Temuan> {
        if (pemasukan <= 0) return emptyList()
        val setoran = hutang.sumOf { it.setoran }
        fun persen(nominal: Long) = nominal * 100 / pemasukan
        return listOfNotNull(
            if (bulan == 0) null else (biasa.sumOf { it.rata } + setoran).let { keluar ->
                val nama = if (setoran > 0) "Belanja dan hutang" else "Belanja"
                val isi = "$nama ${Rupiah.tulis(keluar)} sebulan"
                val ukuran = Ukuran(persen(keluar), batas = 100)
                when {
                    keluar > pemasukan ->
                        Temuan("Arus uang", "$isi, lebih ${Rupiah.tulis(keluar - pemasukan)} dari pemasukan.", TingkatAlert.MERAH, ukuran = ukuran)
                    persen(keluar) >= PAS_PASAN ->
                        Temuan("Arus uang", "$isi, hampir menghabiskan pemasukan.", TingkatAlert.KUNING, ukuran = ukuran)
                    else -> Temuan("Arus uang", "$isi, ${persen(keluar)}% dari pemasukan.", ukuran = ukuran)
                }
            },
            if (setoran == 0L) null else Temuan(
                "Beban hutang",
                "Butuh ${Rupiah.tulis(setoran)} sebulan, ${persen(setoran)}% dari pemasukan. Umumnya paling banyak $HUTANG_AMAN%.",
                when {
                    persen(setoran) > HUTANG_BERAT -> TingkatAlert.MERAH
                    persen(setoran) > HUTANG_AMAN -> TingkatAlert.KUNING
                    else -> null
                },
                ukuran = Ukuran(persen(setoran), HUTANG_AMAN.toLong()),
            ),
            biasa.filter { it.kelompok != KEINGINAN }.sumOf { it.rata }.takeIf { it > 0 && bulan > 0 }?.let { kebutuhan ->
                val persepuluh = danaAda * 10 / kebutuhan
                Temuan(
                    "Dana darurat",
                    if (persepuluh == 0L) "Uangmu pas-pasan sampai gajian. Umumnya punya cadangan 3 sampai 6 bulan kebutuhan."
                    else "Uang yang tidak terpakai cukup untuk ${persepuluh / 10},${persepuluh % 10} bulan kebutuhan. Umumnya 3 sampai 6 bulan.",
                    if (persepuluh < BULAN_AMAN * 10) TingkatAlert.KUNING else null,
                    ukuran = Ukuran(persepuluh, batas = BULAN_AMAN * 10L, puncak = BULAN_CUKUP * 10L),
                )
            },
            persen(biasa.filter { it.kelompok == KEINGINAN }.sumOf { it.rata }).takeIf { it > KEINGINAN_WAJAR }?.let {
                Temuan(
                    "Keinginan", "Memakai $it% pemasukan. Umumnya paling banyak $KEINGINAN_WAJAR%.", TingkatAlert.KUNING,
                    ukuran = Ukuran(it, KEINGINAN_WAJAR.toLong()),
                )
            },
            budget?.takeIf { it + setoran > pemasukan }?.let {
                val hutangnya = if (setoran > 0) " ditambah hutang ${Rupiah.tulis(setoran)}" else ""
                Temuan("Budget sekarang", "${Rupiah.tulis(it)}$hutangnya melebihi pemasukan. Perlu disesuaikan.", TingkatAlert.KUNING)
            },
            Temuan(
                "Dana tak terduga",
                if (bulan < BULAN_TAK_TERDUGA) "Data belum cukup. Butuh catatan $BULAN_TAK_TERDUGA bulan."
                else "Siapkan ${Rupiah.tulis(takTerduga)} sebulan, rata-rata dari $bulan bulan terakhir.",
                info = true,
            ),
        )
    }
}
