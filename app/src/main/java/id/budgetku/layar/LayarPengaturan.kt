package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.ArahKategori
import id.budgetku.data.Kategori
import id.budgetku.data.SifatKategori

/** Budget, sensor nominal, backup, dan ganti PIN menyusul bersama fiturnya. */
@Composable
fun LayarPengaturan(
    nama: Nama,
    onKembali: () -> Unit,
    onKategori: () -> Unit,
    onAktifkanDompet: (Long) -> Unit,
    onKunci: () -> Unit,
) {
    val arsip = nama.dompet.values.filter { it.diarsipkan }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Pengaturan", onKembali)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item { Baris("Kategori", "${nama.kategori.values.count { !it.diarsipkan }} kategori", onKategori) { IkonLanjut() } }
            if (arsip.isNotEmpty()) item { SubJudul("Dompet diarsipkan") }
            items(arsip, key = { it.id }) { d ->
                Baris(d.nama, d.jenis.teks) { TextButton({ onAktifkanDompet(d.id) }) { Text("Aktifkan") } }
            }
            item { TombolKedua("Kunci sekarang", Modifier.padding(top = 20.dp), onKlik = onKunci) }
        }
    }
}

@Composable
fun LayarKategori(
    nama: Nama,
    onKembali: () -> Unit,
    onBuka: (Kategori?, ArahKategori) -> Unit,
) {
    var arah by rememberSaveable { mutableStateOf(ArahKategori.KELUAR) }
    val daftar = nama.kategori.values.filter { it.arah == arah }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Kategori", onKembali)
        Segmen(
            listOf(ArahKategori.KELUAR to "Pengeluaran", ArahKategori.MASUK to "Pemasukan"),
            arah, { arah = it }, Modifier.padding(horizontal = 20.dp),
        )
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
            items(daftar, key = { it.id }) { k ->
                val keterangan = if (k.diarsipkan) "Diarsipkan" else k.sifat?.teks
                Baris(k.nama, keterangan, { onBuka(k, arah) }) { IkonLanjut() }
            }
            item { TombolKedua("Tambah kategori", Modifier.padding(top = 20.dp)) { onBuka(null, arah) } }
        }
    }
}

private val SifatKategori.teks get() = if (this == SifatKategori.TETAP) "Tetap" else "Harian"

@Composable
fun LembarKategori(
    form: Lembar.FormKategori,
    tombol: KeadaanTombol,
    onBerubah: () -> Unit,
    onSimpan: (nama: String, sifat: SifatKategori?) -> Unit,
    onArsipkan: () -> Unit,
) {
    var nama by rememberSaveable { mutableStateOf(form.kategori?.nama.orEmpty()) }
    var sifat by rememberSaveable { mutableStateOf(form.kategori?.sifat ?: SifatKategori.HARIAN) }

    IsianTeks("Nama kategori", nama, PANJANG_NAMA) { nama = it; onBerubah() }
    if (form.arah == ArahKategori.KELUAR) {
        TeksRedup("Sifat", Modifier.padding(top = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SifatKategori.entries.forEach { Pilihan(it.teks, dipilih = it == sifat) { sifat = it; onBerubah() } }
        }
        TeksRedup("Harian memakai jatah harian. Tetap disisihkan di awal bulan, misalnya sewa.", Modifier.padding(top = 4.dp))
    }
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))

    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val aktif = !tombol.terkunci
        if (form.kategori != null) {
            TombolKedua(if (form.kategori.diarsipkan) "Aktifkan" else "Arsipkan", Modifier.weight(1f), aktif, onKlik = onArsipkan)
        }
        TombolUtama("Simpan", Modifier.weight(1f), aktif) { onSimpan(nama, sifat) }
    }
}
