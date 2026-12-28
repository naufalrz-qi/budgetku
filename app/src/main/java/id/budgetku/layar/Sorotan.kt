package id.budgetku.layar

import id.budgetku.data.PeriodeKini
import id.budgetku.data.TingkatAlert
import id.budgetku.data.TotalHari
import id.budgetku.data.TotalKategori
import id.budgetku.inti.Periode
import id.budgetku.inti.Rupiah
import id.budgetku.inti.Tanggungan
import id.budgetku.inti.Temuan
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Hitungan di balik grafik dan kalimat di Laporan. Tidak ada yang menggambar di sini, supaya bisa diuji tanpa HP.

/** Lebih banyak atau lebih sedikit dibanding rentang sebelumnya. [beda] lebih dari 0 berarti naik. */
data class BedaKategori(val id: Long, val nama: String, val beda: Long)

/** Yang berubah paling banyak ada di atas. Yang tidak berubah tidak ikut. */
fun bedaKategori(kini: List<TotalKategori>, lalu: List<TotalKategori>): List<BedaKategori> {
    val sebelum = lalu.associate { it.id to it.total }
    val hilang = lalu.filter { l -> kini.none { it.id == l.id } }.map { BedaKategori(it.id, it.nama, -it.total) }
    return (kini.map { BedaKategori(it.id, it.nama, it.total - (sebelum[it.id] ?: 0)) } + hilang)
        .filter { it.beda != 0L }.sortedByDescending { abs(it.beda) }
}

/** Contoh: "Rp350.000 lebih banyak dari 1 Nov – 14 Nov". */
fun bandingkan(kini: Long, lalu: Long, rentangLalu: Periode): String =
    if (kini == lalu) "sama dengan ${namaRentang(rentangLalu)}"
    else "${Rupiah.tulis(abs(kini - lalu))} lebih ${if (kini > lalu) "banyak" else "sedikit"} dari ${namaRentang(rentangLalu)}"

/** Jumlah dari hari pertama sampai tiap hari, untuk [hari] hari sejak [awal]. */
fun menumpuk(isi: List<TotalHari>, awal: LocalDate, hari: Int): List<Long> {
    val total = isi.associate { it.tanggal to it.total }
    var jumlah = 0L
    return List(hari) { jumlah += total[awal.plusDays(it.toLong()).toString()] ?: 0; jumlah }
}

/** Membagi [petak] kotak menurut besarnya. Jumlahnya selalu pas, dan kotak sisa diberikan ke pecahan yang paling besar. */
fun bagiPetak(nilai: List<Long>, petak: Int = 100): List<Int> {
    val total = nilai.sum()
    if (total <= 0) return nilai.map { 0 }
    val hasil = nilai.map { (it * petak / total).toInt() }.toMutableList()
    nilai.indices.sortedByDescending { nilai[it] * petak % total }.take(petak - hasil.sum()).forEach { hasil[it]++ }
    return hasil
}

/**
 * Tingkat boros tiap hari, dari 0 sampai [tingkat] - 1 untuk yang paling boros. Dilihat dari urutannya dan bukan nominalnya,
 * supaya satu hari yang sangat boros tidak membuat semua hari lain kelihatan sama.
 */
fun tingkatBoros(isi: List<TotalHari>, tingkat: Int): Map<LocalDate, Int> {
    val urut = isi.map { it.total }.sorted()
    return isi.associate { LocalDate.parse(it.tanggal) to ((urut.lastIndexOf(it.total) + 1) * tingkat - 1) / urut.size }
}

/** Yang jatuh tempo di tiap bulan mendatang. Baris luar adalah bulannya, baris dalam urutannya sama dengan [hutang]. */
fun setoranBulanan(hutang: List<Tanggungan>, bulan: Int): List<List<Long>> =
    List(bulan) { ke -> hutang.map { h -> h.jatuh.filter { it.first == ke }.sumOf { it.second } } }

/** Kesimpulan dari catatan periode ini, dari yang paling umum. Yang datanya belum cukup tidak ditulis. */
fun sorotan(k: PeriodeKini): List<Temuan> {
    val harian = k.laporan.keluarPerHari.filter { LocalDate.parse(it.tanggal) >= k.sejak }
    return listOfNotNull(
        k.lalu?.let {
            val isi = bandingkan(k.laporan.keluar, it.laporan.keluar, it.rentang).replaceFirstChar(Char::uppercase)
            Temuan("Pengeluaran", "$isi.", info = k.laporan.keluar > it.laporan.keluar)
        },
        k.lalu?.let { bedaKategori(k.laporan.keluarPerKategori, it.laporan.keluarPerKategori).firstOrNull { b -> b.beda > 0 } }?.let {
            Temuan("Naik paling banyak", "${it.nama}, bertambah ${Rupiah.tulis(it.beda)}.", info = true)
        },
        k.perkiraan?.let { kira ->
            val isi = "Kalau polanya sama, belanja harian jadi ${Rupiah.tulis(kira)} sampai ${tanggalPendek(k.periode.akhir, k.hariIni)}"
            when {
                k.budgetHarian == null -> Temuan("Perkiraan", "$isi.", info = true)
                kira > k.budgetHarian ->
                    Temuan("Perkiraan", "$isi, lebih ${Rupiah.tulis(kira - k.budgetHarian)} dari budget.", TingkatAlert.KUNING)
                else -> Temuan("Perkiraan", "$isi, masih di dalam budget.")
            }
        },
        harian.maxByOrNull { it.total }?.takeIf { harian.size > 1 }?.let {
            Temuan("Hari paling boros", "${kapan(LocalDate.parse(it.tanggal), k.hariIni)}, ${Rupiah.tulis(it.total)}.", info = true)
        },
        k.jatahRata?.takeIf { it > 0 }?.let { jatah ->
            val hari = ChronoUnit.DAYS.between(k.sejak, k.hariIni).toInt() + 1
            val aman = hari - harian.count { it.total > jatah }
            Temuan("Jatah harian", "$aman dari $hari hari tidak lewat jatah rata-rata ${Rupiah.tulis(jatah)}.", info = aman < hari)
        },
    )
}
