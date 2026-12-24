package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import id.budgetku.inti.Jatah

/**
 * Cukup dua isian: budget sebulan dan tanggal gajian. Sisanya opsional, dan yang jarang diubah
 * disembunyikan di balik "Atur lebih lanjut".
 */
@Composable
fun LayarBudget(
    isi: IsiBudget,
    pratinjau: Jatah?,
    peringatan: String?,
    nama: Nama,
    tombol: KeadaanTombol,
    onUbah: ((IsiBudget) -> IsiBudget) -> Unit,
    onSimpan: (disetujui: Boolean) -> Unit,
    onBatalSimpan: () -> Unit,
    onKembali: () -> Unit,
) {
    val kategori = nama.kategori.values.filter { it.arah == ArahKategori.KELUAR && (!it.diarsipkan || it.id in isi.perKategori) }
    val harian = kategori.filter { it.sifat == SifatKategori.HARIAN }
    var lanjut by rememberSaveable {
        mutableStateOf(isi.pakaiJatahTetap || isi.ambangPersen != 80 || harian.any { it.id in isi.perKategori })
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BarJudul("Budget", onKembali) { if (isi.pertama) TextButton(onKembali) { Text("Isi nanti") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                IsianUang("Budget sebulan", isi.total) { baru -> onUbah { it.copy(total = baru) } }
                IsianAngka("Tanggal gajian", isi.tanggalGajian, 2, "tiap bulan") { baru -> onUbah { it.copy(tanggalGajian = baru) } }
            }
            TeksRedup("Budget dihitung dari gajian sampai sehari sebelum gajian berikutnya.", Modifier.padding(top = 8.dp))

            SubJudul("Kebutuhan tetap")
            TeksRedup("Disisihkan duluan, jadi bayar sewa tidak menghabiskan jatah harian.", Modifier.padding(bottom = 10.dp))
            BudgetKategori(kategori.filter { it.sifat == SifatKategori.TETAP }, isi, onUbah)

            TextButton({ lanjut = !lanjut }, Modifier.padding(top = 12.dp)) {
                Text(if (lanjut) "Sembunyikan pilihan lain" else "Atur lebih lanjut")
            }
            if (lanjut) {
                SubJudul("Jatah per hari")
                Segmen(listOf(false to "Dibagi rata", true to "Tetap"), isi.pakaiJatahTetap, { baru -> onUbah { it.copy(pakaiJatahTetap = baru) } })
                if (isi.pakaiJatahTetap) {
                    IsianUang("Jatah per hari", isi.jatahTetap, Modifier.padding(top = 10.dp)) { baru -> onUbah { it.copy(jatahTetap = baru) } }
                } else {
                    TeksRedup("Hemat hari ini menaikkan jatah besok.", Modifier.padding(top = 8.dp))
                }
                SubJudul("Batas per kategori")
                TeksRedup("Kosongkan kalau tidak perlu dibatasi.", Modifier.padding(bottom = 10.dp))
                BudgetKategori(harian, isi, onUbah)
                SubJudul("Peringatan kuning")
                IsianAngka("Muncul saat terpakai", isi.ambangPersen, 3, "persen") { baru -> onUbah { it.copy(ambangPersen = baru) } }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
            if (pratinjau != null) Rincian("Jatah hari ini jadi", uang(pratinjau.jatahHariIni))
            PesanGalat(tombol.pesan, Modifier.padding(bottom = 8.dp))
            TombolUtama(if (tombol.terkunci) "Menyimpan..." else "Simpan", aktif = !tombol.terkunci) { onSimpan(false) }
        }
    }

    if (peringatan != null) {
        AlertDialog(
            onDismissRequest = onBatalSimpan,
            title = { Text("Ganti tanggal gajian?", style = MaterialTheme.typography.titleLarge) },
            text = { Text(peringatan) },
            confirmButton = { TextButton({ onSimpan(true) }) { Text("Ganti") } },
            dismissButton = { TextButton(onBatalSimpan) { Text("Batal") } },
        )
    }
}

@Composable
private fun BudgetKategori(daftar: List<Kategori>, isi: IsiBudget, onUbah: ((IsiBudget) -> IsiBudget) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        daftar.forEach { k ->
            IsianUang(k.nama, isi.perKategori[k.id]?.takeIf { it > 0 }) { baru ->
                onUbah { it.copy(perKategori = it.perKategori + (k.id to (baru ?: 0))) }
            }
        }
    }
}
