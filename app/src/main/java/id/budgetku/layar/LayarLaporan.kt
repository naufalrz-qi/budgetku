package id.budgetku.layar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.budgetku.data.Laporan
import id.budgetku.data.SaldoDompet
import id.budgetku.data.TotalHari
import id.budgetku.data.TotalKategori
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lebih dari ini batangnya terlalu tipis untuk ditekan, jadi grafiknya tidak ditampilkan. */
private const val HARI_GRAFIK_MAKS = 62

@Composable
fun LayarLaporan(
    pilihan: PilihanLaporan,
    hasil: HasilLaporan?,
    dompet: List<SaldoDompet>,
    onRentang: (Rentang) -> Unit,
    onMundur: () -> Unit,
    onMaju: () -> Unit,
    onAwal: (LocalDate) -> Unit,
    onAkhir: (LocalDate) -> Unit,
    onDompet: (Long?) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul("Laporan")
        Segmen(Rentang.entries.map { it to it.teks }, pilihan.rentang, onRentang, Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                if (pilihan.rentang == Rentang.TANGGAL) PilihanTanggal(pilihan, onAwal, onAkhir)
                else if (hasil != null) GeserRentang(hasil, onMundur, onMaju)
                if (dompet.size > 1) {
                    BarisGeser {
                        Pilihan("Semua dompet", dipilih = pilihan.dompetId == null) { onDompet(null) }
                        dompet.forEach { d -> Pilihan(d.nama, dipilih = d.id == pilihan.dompetId) { onDompet(d.id) } }
                    }
                }
                PesanGalat(hasil?.pesan, Modifier.padding(20.dp))
            }
            hasil?.laporan?.let { laporan ->
                item { Column(Modifier.padding(horizontal = 20.dp)) { IsiLaporan(hasil, laporan, dompet) } }
            }
        }
    }
}

@Composable
private fun GeserRentang(hasil: HasilLaporan, onMundur: () -> Unit, onMaju: () -> Unit) {
    val sebulanPenuh = hasil.awal.dayOfMonth == 1 && hasil.akhir.plusDays(1).dayOfMonth == 1
    val teks = when {
        hasil.pilihan.rentang == Rentang.HARI -> kapan(hasil.awal)
        hasil.pilihan.rentang == Rentang.BULAN && sebulanPenuh -> namaBulan(hasil.awal)
        else -> "${tanggalPendek(hasil.awal)} \u2013 ${tanggalPendek(hasil.akhir)}"
    }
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
private fun IsiLaporan(hasil: HasilLaporan, laporan: Laporan, dompet: List<SaldoDompet>) {
    Column(Modifier.padding(top = 12.dp)) { AngkaBesar("Selisih", laporan.selisih) }
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Jumlah("Masuk", laporan.masuk, Modifier.weight(1f))
        Jumlah("Keluar", laporan.keluar, Modifier.weight(1f))
    }
    val diluar = listOfNotNull(
        if (laporan.mutasi > 0) "pindah uang ${uang(laporan.mutasi)}" else null,
        if (laporan.penyesuaian != 0L) "penyesuaian saldo ${uang(laporan.penyesuaian)}" else null,
    )
    if (diluar.isNotEmpty()) TeksRedup("Tidak dihitung: ${diluar.joinToString(", ")}.", Modifier.padding(top = 10.dp))
    if (laporan.masukPerKategori.isEmpty() && laporan.keluarPerKategori.isEmpty()) {
        TeksRedup("Belum ada pemasukan atau pengeluaran.", Modifier.padding(top = 24.dp))
        return
    }

    val hari = ChronoUnit.DAYS.between(hasil.awal, hasil.akhir).toInt() + 1
    if (hari in 2..HARI_GRAFIK_MAKS && laporan.keluarPerHari.isNotEmpty()) {
        SubJudul("Belanja harian")
        GrafikHarian(hasil.awal, hari, laporan.keluarPerHari)
    }
    DaftarKategori("Pengeluaran", laporan.keluarPerKategori, laporan.keluar, hasil.batas)
    DaftarKategori("Pemasukan", laporan.masukPerKategori, laporan.masuk, emptyMap())
    if (hasil.pilihan.dompetId == null && dompet.size > 1) {
        SubJudul("Per dompet")
        laporan.perDompet.forEach { d -> Baris(d.nama, "Masuk ${uang(d.masuk)} · Keluar ${uang(d.keluar)}") }
    }
}

@Composable
private fun Jumlah(nama: String, nominal: Long, modifier: Modifier) {
    Kartu(modifier) {
        TeksRedup(nama)
        Text(uang(nominal), style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
private fun DaftarKategori(judul: String, daftar: List<TotalKategori>, total: Long, batas: Map<Long, Long>) {
    if (daftar.isEmpty()) return
    SubJudul(judul)
    daftar.forEach { k ->
        val budget = batas[k.id]
        val lewat = budget != null && k.total > budget
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(k.nama, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TeksNominal(uang(k.total))
            }
            Meteran(
                k.total.toFloat() / (budget ?: total), Modifier.padding(vertical = 8.dp),
                warna = if (lewat) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            TeksRedup(
                when {
                    budget == null -> "${persen(k.total, total)} dari total · ${k.kali} kali"
                    lewat -> "Lewat ${uang(k.total - budget)} dari budget ${uang(budget)}"
                    else -> "${persen(k.total, budget)} dari budget ${uang(budget)}"
                },
                genting = lewat,
            )
        }
    }
}

private fun persen(bagian: Long, total: Long): String = when (val p = bagian * 100 / total) {
    0L -> "<1%"
    else -> "$p%"
}

/** Satu batang per hari. Ketuk untuk membaca nilainya. Awalnya menunjuk ke hari yang paling boros. */
@Composable
private fun GrafikHarian(awal: LocalDate, jumlahHari: Int, isi: List<TotalHari>) {
    val total = remember(isi) { isi.associate { ChronoUnit.DAYS.between(awal, LocalDate.parse(it.tanggal)).toInt() to it.total } }
    val terboros = total.maxBy { it.value }
    var dipilih by remember(isi) { mutableStateOf(terboros.key) }

    TeksRedup(kapan(awal.plusDays(dipilih.toLong())) + if (dipilih == terboros.key) ", paling boros" else "")
    Text(uang(total[dipilih] ?: 0), style = MaterialTheme.typography.titleLarge)

    val terang = MaterialTheme.colorScheme.primary
    val redup = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val dasar = MaterialTheme.colorScheme.outlineVariant
    val keterangan = "Grafik belanja harian, ${isi.size} hari ada belanja. Paling boros: " +
        "${kapan(awal.plusDays(terboros.key.toLong()))} sebesar ${uang(terboros.value)}."
    Canvas(
        Modifier.fillMaxWidth().height(132.dp).padding(top = 12.dp).semantics { contentDescription = keterangan }
            .pointerInput(jumlahHari) {
                detectTapGestures { dipilih = (it.x / size.width * jumlahHari).toInt().coerceIn(0, jumlahHari - 1) }
            },
    ) {
        val lebar = size.width / jumlahHari
        val batang = (lebar - 2.dp.toPx()).coerceIn(1f, 24.dp.toPx())
        val bulat = CornerRadius(minOf(4.dp.toPx(), batang / 2))
        val bawah = size.height - 1.dp.toPx()
        drawLine(dasar, Offset(0f, bawah), Offset(size.width, bawah), 1.dp.toPx())
        total.forEach { (hari, nominal) ->
            val tinggi = (bawah * nominal / terboros.value).coerceAtLeast(2.dp.toPx())
            val kotak = Rect(Offset(hari * lebar + (lebar - batang) / 2, bawah - tinggi), Size(batang, tinggi))
            val bentuk = Path().apply { addRoundRect(RoundRect(kotak, topLeft = bulat, topRight = bulat)) }
            drawPath(bentuk, if (hari == dipilih) terang else redup)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        TeksRedup(tanggalPendek(awal))
        TeksRedup(tanggalPendek(awal.plusDays(jumlahHari - 1L)))
    }
}
