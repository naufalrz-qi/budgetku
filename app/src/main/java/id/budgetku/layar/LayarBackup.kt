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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun LayarBackup(
    isi: IsiBackup,
    terakhir: LocalDate?,
    tombol: KeadaanTombol,
    onUbah: ((IsiBackup) -> IsiBackup) -> Unit,
    onBuat: () -> Unit,
    onPilihFile: () -> Unit,
    onTanya: () -> Unit,
    onPulihkan: () -> Unit,
    onKembali: () -> Unit,
) {
    val aktif = !tombol.terkunci
    Column(Modifier.fillMaxSize().imePadding()) {
        BarJudul("Backup", onKembali)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Segmen(listOf(false to "Buat backup", true to "Pulihkan"), isi.memulihkan, { baru ->
                onUbah { IsiBackup(memulihkan = baru) }
            })
            if (isi.memulihkan) {
                TeksRedup("Kembalikan data dari file yang pernah kamu buat, misalnya setelah ganti HP.", Modifier.padding(vertical = 6.dp))
                IsianTekan("File backup", isi.namaSumber.ifEmpty { "Pilih file" }, Ikon.Kotak, onPilihFile)
                IsianSandi("Password backup", isi.password) { teks -> onUbah { it.copy(password = teks) } }
                Peringatan("Semua data di HP ini diganti dengan isi backup.")
                PesanGalat(tombol.pesan)
                TombolUtama(if (aktif) "Pulihkan" else "Memulihkan...", aktif = aktif, onKlik = onTanya)
            } else {
                TeksRedup(
                    "Satu file berisi semua data dan foto nota, dikunci dengan password. " +
                        (terakhir?.let { "Backup terakhir ${tanggalPendek(it)}." } ?: "Kamu belum pernah backup."),
                    Modifier.padding(vertical = 6.dp),
                )
                IsianSandi("Buat password", isi.password) { teks -> onUbah { it.copy(password = teks) } }
                IsianSandi("Ulangi password", isi.ulangi) { teks -> onUbah { it.copy(ulangi = teks) } }
                Peringatan("Password yang lupa tidak bisa dipulihkan, dan backupnya tidak bisa dibuka lagi. Catat di tempat aman.")
                PesanGalat(tombol.pesan)
                TombolUtama(if (aktif) "Pilih tempat simpan" else "Membuat backup...", aktif = aktif, onKlik = onBuat)
                TeksRedup("Simpan di luar HP, misalnya Google Drive atau laptop. Backup di HP yang sama ikut hilang kalau HP hilang.")
            }
        }
    }
    if (isi.yakin) {
        val batal = { onUbah { it.copy(yakin = false) } }
        AlertDialog(
            onDismissRequest = batal,
            title = { Text("Ganti semua data?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Data yang sekarang ada di HP ini hilang dan diganti isi ${isi.namaSumber}. PIN tidak berubah.") },
            confirmButton = { TextButton(onPulihkan) { Text("Ganti") } },
            dismissButton = { TextButton(batal) { Text("Batal") } },
        )
    }
}
