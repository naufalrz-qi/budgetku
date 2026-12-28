package id.budgetku.layar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.budgetku.data.ArahHutang
import id.budgetku.data.BahanRencana
import id.budgetku.data.HutangBerjalan
import id.budgetku.data.KelompokKategori
import id.budgetku.data.Pantauan
import id.budgetku.inti.Perencana
import id.budgetku.inti.Periode

/** Urutannya sudah diuji untuk buta warna di latar terang dan gelap. Kalau diganti, uji lagi keduanya. */
private val CORAK_HUTANG = listOf(Corak.UNGU, Corak.TOSKA, Corak.JINGGA, Corak.BIRU, Corak.MERAH_MUDA)

/** Lebih dari setahun batangnya terlalu tipis. Yang lebih jauh tetap kelihatan di grafik sisa hutang. */
private const val BULAN_GRAFIK = 12

@Composable
fun TabHutang(p: Pantauan, onHutang: (Long) -> Unit) {
    var pilihan by rememberSaveable { mutableStateOf(ArahHutang.HUTANG) }
    val ada = ARAH.map { it.first }.filter { p.hutang[it].orEmpty().isNotEmpty() }
    if (ada.isEmpty()) {
        Text("Tidak ada hutang yang berjalan", style = MaterialTheme.typography.titleMedium)
        TeksRedup("Grafiknya muncul setelah ada hutang atau pinjaman yang belum lunas.", Modifier.padding(top = 4.dp))
        return
    }
    val arah = if (pilihan in ada) pilihan else ada.first()
    if (ada.size > 1) Segmen(ARAH, arah, { pilihan = it }, Modifier.padding(bottom = 16.dp))

    val daftar = p.hutang.getValue(arah)
    val akuBerhutang = arah == ArahHutang.HUTANG
    val sisa = daftar.sumOf { it.ringkas.sisa }
    val pokok = daftar.sumOf { it.ringkas.hutang.pokok }
    val dibayar = pokok - sisa
    val persennya = terbayar(dibayar, pokok)
    val kata = if (akuBerhutang) "sudah dibayar" else "sudah diterima"

    AngkaBesar(if (akuBerhutang) "Yang harus dibayar" else "Yang akan diterima", sisa)
    Box(Modifier.padding(top = 20.dp)) {
        Spidometer(dibayar.toFloat() / pokok, "$persennya $kata, ${uang(dibayar)} dari ${uang(pokok)}.") {
            Text(persennya, style = MaterialTheme.typography.headlineLarge)
            TeksRedup(kata)
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { TeksRedup("${uang(dibayar)} dari ${uang(pokok)}") }

    val seri = seriHutang(daftar)
    val bulan = p.mendatang.take(daftar.maxOf { it.jadwal.jatuh.last().first } + 1)
    if (bulan.size > 1) {
        val dekat = bulan.take(BULAN_GRAFIK)
        val isi = remember(daftar) {
            val tiap = seri.map { (_, isinya) -> setoranBulanan(isinya.map { it.jadwal }, dekat.size) }
            List(dekat.size) { b -> tiap.map { it[b].sum() } }
        }
        // Kosong kalau yang paling dekat pun jatuh temponya lebih dari setahun lagi.
        if (isi.any { it.sum() > 0 }) {
            SubJudul(if (akuBerhutang) "Setoran tiap bulan" else "Yang diterima tiap bulan")
            GrafikSetoran(dekat, isi, seri.map { it.first })
            if (bulan.size > BULAN_GRAFIK) TeksRedup("$BULAN_GRAFIK bulan pertama dari ${lamaBulan(bulan.size)}.", Modifier.padding(top = 4.dp))
        }
        SubJudul("Sisanya kalau ikut jadwal")
        GrafikSisaHutang(
            bulan, remember(daftar) { setoranBulanan(daftar.map { it.jadwal }, bulan.size).runningFold(sisa) { s, b -> s - b.sum() } },
        )
    }

    SubJudul(if (akuBerhutang) "Tiap hutang" else "Tiap peminjam")
    if (daftar.size > 1) {
        BatangBagian(seri.map { (s, _) -> s.nilai.toFloat() to s.warna }, Modifier.padding(bottom = 8.dp))
    }
    seri.forEach { (s, isinya) ->
        isinya.forEach { SatuHutangBerjalan(it, s, p.mendatang, kata) { onHutang(it.ringkas.hutang.id) } }
    }
}

/** [persen] menulis "<1%" untuk 0, padahal di sini 0 berarti memang belum dibayar sama sekali. */
private fun terbayar(dibayar: Long, pokok: Long) = if (dibayar == 0L) "0%" else persen(dibayar, pokok)

/** Warna tiap hutang beserta isinya. Kalau hutangnya banyak, yang kecil jadi satu warna abu-abu. */
@Composable
private fun seriHutang(daftar: List<HutangBerjalan>): List<Pair<Seri, List<HutangBerjalan>>> {
    val muat = if (daftar.size <= CORAK_HUTANG.size) daftar.size else CORAK_HUTANG.size - 1
    val besar = daftar.sortedByDescending { it.ringkas.sisa }.take(muat).toSet()
    val (sendiri, lain) = daftar.sortedBy { it.ringkas.hutang.id }.partition { it in besar }
    val warna = LocalWarna.current
    return sendiri.mapIndexed { i, h -> Seri(h.ringkas.hutang.pihak, warna[CORAK_HUTANG[i]], h.ringkas.sisa) to listOf(h) } +
        if (lain.isEmpty()) emptyList()
        else listOf(Seri("${lain.size} lainnya", warna[Corak.NETRAL], lain.sumOf { it.ringkas.sisa }) to lain)
}

@Composable
private fun SatuHutangBerjalan(h: HutangBerjalan, seri: Seri, mendatang: List<Periode>, kata: String, onKlik: () -> Unit) {
    val (hutang, dibayar) = h.ringkas
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onKlik).padding(vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(hutang.pihak, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            TeksNominal(uang(h.ringkas.sisa))
        }
        Meteran(dibayar.toFloat() / hutang.pokok, Modifier.padding(vertical = 8.dp), warna = seri.warna)
        val terakhir = mendatang[h.jadwal.jatuh.last().first]
        TeksRedup("${terbayar(dibayar, hutang.pokok)} $kata · selesai ${namaRentang(terakhir)}")
    }
}

@Composable
fun TabAnalisis(p: Pantauan, onRencana: () -> Unit) {
    val bahan = p.bahan
    val sorotan = remember(p) { sorotan(p.kini) }
    val temuan = remember(p) {
        Perencana.analisis(
            bahan.pemasukan, bahan.biasa, bahan.bulan, bahan.rata.takTerduga, bahan.hutang, bahan.danaAda, bahan.setelan?.total,
        )
    }
    if (sorotan.isNotEmpty()) {
        SubJudul("Sorotan ${namaRentang(p.kini.periode)}")
        sorotan.forEach { SatuTemuan(it) }
    }

    SubJudul("Ke mana uangmu pergi")
    val bagian = bagianUang(bahan)
    if (bagian.isEmpty()) {
        TeksRedup("Butuh catatan sebulan penuh, termasuk pemasukannya.")
    } else {
        val hutang = if (bahan.hutang.isEmpty()) "" else " Hutang memakai setoran yang harus dibayar tiap bulan."
        TeksRedup(
            "Rata-rata dari ${lamaBulan(bahan.bulan)} terakhir, satu kotak sama dengan 1%.$hutang", Modifier.padding(bottom = 12.dp),
        )
        Wafel(bagian)
    }

    // Bulan sebelum aplikasinya dipakai tidak perlu digambar.
    val arus = p.arus.dropWhile { it.masuk == 0L && it.keluar == 0L }
    if (arus.size > 1) {
        SubJudul("Sisa uang tiap bulan")
        GrafikSisa(arus)
    }

    SubJudul("Kesehatan keuangan")
    if (temuan.isEmpty()) TeksRedup("Isi pemasukan sebulan di Rencana keuangan, nanti analisisnya muncul di sini.")
    temuan.forEach { SatuTemuan(it) }
    TombolKedua("Buka rencana keuangan", Modifier.padding(top = 20.dp), onKlik = onRencana)
}

/** Kosong kalau belum ada catatan sebulan penuh. Kalau keluarnya melebihi pemasukan, tidak ada bagian sisa. */
@Composable
private fun bagianUang(bahan: BahanRencana): List<Seri> {
    if (bahan.bulan == 0 || bahan.pemasukan <= 0) return emptyList()
    val (keinginan, kebutuhan) = bahan.biasa.partition { it.kelompok == KelompokKategori.KEINGINAN }
    val keluar = listOf(
        Seri("Kebutuhan", KelompokKategori.KEBUTUHAN.warna, kebutuhan.sumOf { it.rata }),
        Seri("Keinginan", KelompokKategori.KEINGINAN.warna, keinginan.sumOf { it.rata }),
        Seri("Bayar hutang", LocalWarna.current[Corak.UNGU], bahan.hutang.sumOf { it.setoran }),
    )
    val sisa = Seri("Sisa", KelompokKategori.TABUNGAN.warna, bahan.pemasukan - keluar.sumOf { it.nilai })
    return (keluar + sisa).filter { it.nilai > 0 }
}
