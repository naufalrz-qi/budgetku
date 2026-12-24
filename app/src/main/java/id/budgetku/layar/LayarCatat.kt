package id.budgetku.layar

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.budgetku.data.Dompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.inti.Rupiah
import java.time.LocalDate

private const val PANJANG_CATATAN = 100
private const val SEHARI = 86_400_000L

/** Mencatat atau mengubah pemasukan dan pengeluaran. Kalkulator dan pindah uang menyusul. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayarCatat(
    isi: IsiCatat,
    nama: Nama,
    tombol: KeadaanTombol,
    onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit,
    onKetik: (String) -> Unit,
    onHapusAngka: () -> Unit,
    onRincian: () -> Unit,
    onSimpan: () -> Unit,
    onBatal: () -> Unit,
) {
    // Yang sudah diarsipkan hanya muncul kalau memang dipakai oleh transaksi yang sedang diubah.
    val kategori = nama.kategori.values
        .filter { it.arah.name == isi.jenis.name && (!it.diarsipkan || it.id == isi.kategoriId) }
        .sortedByDescending { isi.seringDipakai[it.id] ?: 0 }
    val dompet = nama.dompet.values.filter { !it.diarsipkan || it.id == isi.dompetId }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pendek = maxHeight < 640.dp
        // HP yang dimiringkan terlalu pendek untuk semua bagian, jadi seluruh layarnya digulir.
        val sangatPendek = maxHeight < 440.dp
        Column(if (sangatPendek) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 8.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TombolIkon(Ikon.Silang, "Batal", onBatal)
                if (isi.id == null) {
                    Segmen(
                        listOf(JenisTransaksi.KELUAR to "Keluar", JenisTransaksi.MASUK to "Masuk"),
                        isi.jenis, { jenis -> onUbahIsi { it.copy(jenis = jenis, kategoriId = null) } },
                    )
                } else {
                    Text("Ubah transaksi", style = MaterialTheme.typography.titleLarge)
                }
            }

            Column(Modifier.padding(horizontal = 20.dp)) {
                Nominal(isi.nominal, tombol.pesan)
            }
            PilihanKategori(
                kategori, isi.kategoriId, { id -> onUbahIsi { it.copy(kategoriId = id) } },
                if (sangatPendek) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()),
            )

            if (!pendek) {
                TeksRedup(
                    if (isi.jenis == JenisTransaksi.MASUK) "Masuk ke" else "Bayar dari",
                    Modifier.padding(start = 20.dp, top = 8.dp),
                )
            }
            BarisGeser {
                dompet.forEach { d -> Pilihan(d.nama, dipilih = d.id == isi.dompetId) { onUbahIsi { it.copy(dompetId = d.id) } } }
            }
            BarisGeser {
                AssistChip(
                    onClick = onRincian,
                    label = { Text(kapan(isi.tanggal), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(Ikon.Kalender, contentDescription = null) },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
                AssistChip(
                    onClick = onRincian,
                    label = { Text(isi.catatan.ifEmpty { "Catatan" }.take(18), style = MaterialTheme.typography.bodyLarge) },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
            }

            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)) {
                Tuts(if (pendek) 44.dp else 54.dp, onKetik, onHapusAngka)
                Spacer(Modifier.height(10.dp))
                TombolUtama(if (tombol.terkunci) "Menyimpan..." else "Simpan", aktif = !tombol.terkunci, onKlik = onSimpan)
            }
        }
    }
}

@Composable
private fun ColumnScope.Nominal(nominal: Long, pesan: String?) {
    Text(
        Rupiah.tulis(nominal),
        style = MaterialTheme.typography.displayMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.End,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 42.sp),
        modifier = Modifier.fillMaxWidth(),
    )
    HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
    PesanGalat(pesan, Modifier.align(Alignment.End).padding(top = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PilihanKategori(daftar: List<Kategori>, dipilih: Long?, onPilih: (Long) -> Unit, modifier: Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        daftar.forEach { k -> Pilihan(k.nama, dipilih = k.id == dipilih) { onPilih(k.id) } }
    }
}

@Composable
private fun BarisGeser(isi: @Composable () -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { isi() }
}

@Composable
private fun Tuts(tinggi: Dp, onKetik: (String) -> Unit, onHapus: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(listOf("7", "8", "9"), listOf("4", "5", "6"), listOf("1", "2", "3"), listOf("0", "000", null)).forEach { baris ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                baris.forEach { angka ->
                    FilledTonalButton(
                        onClick = { if (angka == null) onHapus() else onKetik(angka) },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(tinggi),
                    ) {
                        if (angka == null) Icon(Ikon.HapusAngka, contentDescription = "Hapus angka")
                        else Text(angka, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

/** Isian yang jarang diubah: tanggal, catatan, dan tanda tak terduga. */
@Composable
fun LembarRincian(isi: IsiCatat, onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit, onSelesai: () -> Unit) {
    var catatan by rememberSaveable { mutableStateOf(isi.catatan) }
    var pilihTanggal by rememberSaveable { mutableStateOf(false) }

    Baris("Tanggal", kapan(isi.tanggal), { pilihTanggal = true }) { Icon(Ikon.Kalender, contentDescription = null) }
    Spacer(Modifier.height(12.dp))
    IsianTeks("Catatan", catatan, PANJANG_CATATAN) { teks ->
        catatan = teks
        onUbahIsi { it.copy(catatan = teks) }
    }
    if (isi.jenis == JenisTransaksi.KELUAR) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(isi.takTerduga, role = Role.Switch) { nyala -> onUbahIsi { it.copy(takTerduga = nyala) } }
                .padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tak terduga", style = MaterialTheme.typography.titleMedium)
                TeksRedup("Misalnya sakit atau motor mogok")
            }
            Switch(checked = isi.takTerduga, onCheckedChange = null)
        }
    }
    TombolUtama("Selesai", Modifier.padding(top = 12.dp), onKlik = onSelesai)

    if (pilihTanggal) {
        DialogTanggal(isi.tanggal, onTutup = { pilihTanggal = false }) { tanggal -> onUbahIsi { it.copy(tanggal = tanggal) } }
    }
}

/** Tanggal setelah hari ini tidak bisa dipilih. BukuKas tetap memeriksanya lagi saat disimpan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogTanggal(tanggal: LocalDate, onTutup: () -> Unit, onPilih: (LocalDate) -> Unit) {
    val hariIni = LocalDate.now()
    val keadaan = rememberDatePickerState(
        // Kalender Material memakai UTC, jadi tanggalnya dihitung dari jumlah hari tanpa zona waktu.
        initialSelectedDateMillis = tanggal.toEpochDay() * SEHARI,
        yearRange = minOf(2000, tanggal.year)..hariIni.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= hariIni.toEpochDay() * SEHARI
        },
    )
    val terpilih = keadaan.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onTutup,
        confirmButton = {
            TextButton(
                enabled = terpilih != null,
                onClick = {
                    if (terpilih != null) onPilih(LocalDate.ofEpochDay(terpilih / SEHARI))
                    onTutup()
                },
            ) { Text("Pilih") }
        },
        dismissButton = { TextButton(onTutup) { Text("Batal") } },
    ) { DatePicker(keadaan) }
}
