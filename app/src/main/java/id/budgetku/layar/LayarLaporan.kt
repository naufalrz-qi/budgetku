package id.budgetku.layar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.budgetku.data.Laporan
import id.budgetku.data.Pantauan
import id.budgetku.data.SaldoDompet
import id.budgetku.data.TotalKategori
import id.budgetku.inti.Periode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lebih dari ini batangnya terlalu tipis untuk ditekan, jadi grafiknya tidak ditampilkan. */
private const val HARI_GRAFIK_MAKS = 62

/** Kategori yang berubahnya sedikit tidak ikut, supaya yang penting tidak tenggelam. */
private const val BEDA_MAKS = 6

enum class TabLaporan(val teks: String) { UANG("Uang"), HUTANG("Hutang"), ANALISIS("Analisis") }

/** Pilihan rentang dan dompet hanya untuk tab Uang. Tab Hutang dan Analisis selalu tentang hari ini. */
@Composable
fun LayarLaporan(
    pilihan: PilihanLaporan,
    hasil: HasilLaporan?,
    /** null berarti masih memuat. */
    pantauan: Pantauan?,
    dompet: List<SaldoDompet>,
    onRentang: (Rentang) -> Unit,
    onMundur: () -> Unit,
    onMaju: () -> Unit,
    onAwal: (LocalDate) -> Unit,
    onAkhir: (LocalDate) -> Unit,
    onDompet: (Long?) -> Unit,
    onKategori: (id: Long, rentang: Periode, dompetId: Long?) -> Unit,
    onHutang: (Long) -> Unit,
    onRencana: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(TabLaporan.UANG) }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Laporan")
        PrimaryTabRow(tab.ordinal) {
            TabLaporan.entries.forEach { t ->
                Tab(
                    t == tab, onClick = { tab = t }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    text = { TeksPas(t.teks, LocalContentColor.current, gaya = MaterialTheme.typography.titleSmall) },
                )
            }
        }
        if (tab != TabLaporan.UANG) {
            // Tiap tab punya posisi gulir sendiri.
            key(tab) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
                ) {
                    when {
                        pantauan == null -> Unit
                        tab == TabLaporan.HUTANG -> TabHutang(pantauan, onHutang)
                        else -> TabAnalisis(pantauan, onRencana)
                    }
                }
            }
            return@Column
        }
        Segmen(
            Rentang.entries.map { it to it.teks }, pilihan.rentang, onRentang, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                if (pilihan.rentang == Rentang.TANGGAL) PilihanTanggal(pilihan, onAwal, onAkhir)
                else if (hasil != null) GeserRentang(hasil, onMundur, onMaju)
                if (dompet.size > 1) {
                    BarisGeser {
                        Pilihan("Semua dompet", dipilih = pilihan.dompetId == null) { onDompet(null) }
                        dompet.forEach { d -> Pilihan(d.nama, dipilih = d.id == pilihan.dompetId, gaya = d.jenis.gaya) { onDompet(d.id) } }
                    }
                }
                PesanGalat(hasil?.pesan, Modifier.padding(20.dp))
            }
            hasil?.laporan?.let { laporan ->
                item { Column(Modifier.padding(horizontal = 20.dp)) { IsiLaporan(hasil, laporan, dompet, onKategori) } }
            }
        }
    }
}

@Composable
private fun GeserRentang(hasil: HasilLaporan, onMundur: () -> Unit, onMaju: () -> Unit) {
    val teks = namaRentang(Periode(hasil.awal, hasil.akhir))
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TombolIkon(Ikon.Mundur, "Sebelumnya", onMundur)
        Text(teks, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        IconButton(onMaju, enabled = hasil.akhir < LocalDate.now()) { Icon(Ikon.Lanjut, contentDescription = "Berikutnya") }
    }
}

@Composable
private fun PilihanTanggal(pilihan: PilihanLaporan, onAwal: (LocalDate) -> Unit, onAkhir: (LocalDate) -> Unit) {
    var memilih by rememberSaveable { mutableStateOf<String?>(null) }
    Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { IsianTekan("Dari", tanggalPendek(pilihan.awal), Ikon.Kalender) { memilih = "awal" } }
        Column(Modifier.weight(1f)) { IsianTekan("Sampai", tanggalPendek(pilihan.akhir), Ikon.Kalender) { memilih = "akhir" } }
    }
    when (memilih) {
        "awal" -> DialogTanggal(pilihan.awal, LocalDate.now(), { memilih = null }, onAwal)
        "akhir" -> DialogTanggal(pilihan.akhir, LocalDate.now(), { memilih = null }, onAkhir)
    }
}

@Composable
private fun IsiLaporan(
    hasil: HasilLaporan, laporan: Laporan, dompet: List<SaldoDompet>, onKategori: (id: Long, rentang: Periode, dompetId: Long?) -> Unit,
) {
    Column(Modifier.padding(top = 12.dp)) { AngkaBesar("Selisih", laporan.selisih) }
    KartuArus(laporan.masuk, laporan.keluar, Modifier.padding(top = 14.dp))
    hasil.lalu?.let {
        TeksRedup("Keluar ${sensor(bandingkan(laporan.keluar, it.laporan.keluar, it.rentang))}.", Modifier.padding(top = 10.dp))
    }
    val diluar = listOfNotNull(
        if (laporan.mutasi > 0) "pindah uang ${uang(laporan.mutasi)}" else null,
        if (laporan.hutangMasuk > 0) "uang hutang masuk ${uang(laporan.hutangMasuk)}" else null,
        if (laporan.hutangKeluar > 0) "uang hutang keluar ${uang(laporan.hutangKeluar)}" else null,
        if (laporan.penyesuaian != 0L) "penyesuaian saldo ${uang(laporan.penyesuaian)}" else null,
    )
    if (diluar.isNotEmpty()) TeksRedup("Tidak dihitung: ${diluar.joinToString(", ")}.", Modifier.padding(top = 10.dp))
    if (hasil.arus.any { it.masuk > 0 || it.keluar > 0 }) {
        SubJudul("Masuk dan keluar per ${hasil.pilihan.rentang.teks.lowercase()}")
        GrafikArus(hasil.arus)
    }
    if (laporan.masukPerKategori.isEmpty() && laporan.keluarPerKategori.isEmpty()) {
        TeksRedup("Belum ada pemasukan atau pengeluaran.", Modifier.padding(top = 24.dp))
        return
    }

    val hari = ChronoUnit.DAYS.between(hasil.awal, hasil.akhir).toInt() + 1
    if (hari in 2..HARI_GRAFIK_MAKS && laporan.keluarPerHari.isNotEmpty()) {
        val rentang = Periode(hasil.awal, hasil.akhir)
        val hariIni = LocalDate.now()
        SubJudul("Belanja harian")
        GrafikHarian(hasil.awal, hari, laporan.keluarPerHari, hasil.jatahRata)
        if (hari > 7) {
            SubJudul("Kalender belanja")
            KalenderBelanja(rentang, laporan.keluarPerHari, hariIni)
        }
        SubJudul("Belanja menumpuk")
        GrafikMenumpuk(
            rentang,
            kini = menumpuk(laporan.keluarPerHari, hasil.awal, (rentang.sisaHari(hasil.awal) - maxOf(0, rentang.sisaHari(hariIni) - 1)).coerceAtLeast(1)),
            lalu = hasil.lalu?.let { l -> menumpuk(l.keluarPerHari, l.penuh.awal, l.penuh.sisaHari(l.penuh.awal)) }.orEmpty(),
            budget = hasil.jatahTotal,
        )
    }
    // Rentang dan dompetnya ikut dibawa, supaya isinya sama dengan angka yang diketuk.
    val buka = { id: Long -> onKategori(id, Periode(hasil.awal, hasil.akhir), hasil.pilihan.dompetId) }
    DaftarKategori("Pengeluaran", laporan.keluarPerKategori, laporan.keluar, hasil.batas, buka)
    hasil.lalu?.let { l ->
        val beda = bedaKategori(laporan.keluarPerKategori, l.laporan.keluarPerKategori).take(BEDA_MAKS)
        if (beda.isNotEmpty()) {
            SubJudul("Naik turun dari ${namaRentang(l.rentang)}")
            GrafikBeda(beda)
        }
    }
    DaftarKategori("Pemasukan", laporan.masukPerKategori, laporan.masuk, emptyMap(), buka)
    if (hasil.pilihan.dompetId == null && dompet.size > 1) {
        SubJudul("Per dompet")
        laporan.perDompet.forEach { d -> Baris(d.nama, "Masuk ${uang(d.masuk)} · Keluar ${uang(d.keluar)}") }
    }
}

@Composable
private fun DaftarKategori(judul: String, daftar: List<TotalKategori>, total: Long, batas: Map<Long, Long>, onBuka: (Long) -> Unit) {
    if (daftar.isEmpty()) return
    SubJudul(judul)
    if (daftar.size > 1) DonatPorsi(judul, daftar, total)
    TeksRedup("Ketuk kategorinya untuk lihat transaksinya.")
    daftar.forEach { k ->
        val budget = batas[k.id]
        val lewat = budget != null && k.total > budget
        val gaya = gayaKategori(k.nama, k.id)
        Row(
            Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "Lihat transaksinya") { onBuka(k.id) }.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IkonBulat(gaya.ikon, gaya.warna)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(k.nama, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TeksNominal(uang(k.total))
                }
                Meteran(
                    k.total.toFloat() / (budget ?: total), Modifier.padding(vertical = 8.dp),
                    warna = if (lewat) LocalWarna.current.bahaya else gaya.warna,
                )
                when {
                    budget == null -> TeksRedup("${persen(k.total, total)} dari total · ${k.kali} kali")
                    lewat -> Lencana("Lewat ${uang(k.total - budget)} dari budget ${uang(budget)}", genting = true)
                    else -> TeksRedup("${persen(k.total, budget)} dari budget ${uang(budget)}")
                }
            }
        }
    }
}
