package id.budgetku.layar

import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.budgetku.BuildConfig
import id.budgetku.data.ArahKategori
import id.budgetku.data.Kategori
import id.budgetku.data.KelompokKategori
import id.budgetku.data.LogAktivitas
import id.budgetku.data.SetelanBudget
import id.budgetku.data.SifatKategori
import id.budgetku.data.kelompokPasti
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LayarPengaturan(
    nama: Nama,
    budget: SetelanBudget?,
    backupTerakhir: LocalDate?,
    onKembali: () -> Unit,
    onBudget: () -> Unit,
    onKategori: () -> Unit,
    onSensor: (Boolean) -> Unit,
    onBackup: () -> Unit,
    onGantiPin: () -> Unit,
    onAktivitas: () -> Unit,
    onAktifkanDompet: (Long) -> Unit,
    onKunci: () -> Unit,
) {
    val arsip = nama.dompet.values.filter { it.diarsipkan }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Pengaturan", onKembali)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                val isiBudget = budget?.let { "${uang(it.total)} sebulan, gajian tanggal ${it.tanggalGajian}" } ?: "Belum diisi"
                Baris("Budget", isiBudget, onBudget, Ikon.Sasaran) { IkonLanjut() }
                Baris("Kategori", "${nama.kategori.values.count { !it.diarsipkan }} kategori", onKategori, Ikon.Label) { IkonLanjut() }
                BarisSakelar("Sembunyikan nominal", "Di semua layar dan notifikasi", LocalSensor.current, onSensor, Ikon.Mata)
                Baris(
                    "Backup", backupTerakhir?.let { "Terakhir ${tanggalPendek(it)}" } ?: "Belum pernah", onBackup, Ikon.Kotak,
                ) { IkonLanjut() }
                Baris("Ganti PIN", null, onGantiPin, Ikon.Gembok) { IkonLanjut() }
                Baris("Catatan aktivitas", null, onAktivitas, Ikon.Riwayat) { IkonLanjut() }
            }
            if (arsip.isNotEmpty()) item { SubJudul("Dompet diarsipkan") }
            items(arsip, key = { it.id }) { d ->
                Baris(d.nama, d.jenis.teks) { TextButton({ onAktifkanDompet(d.id) }) { Text("Aktifkan") } }
            }
            item {
                TombolKedua("Kunci sekarang", Modifier.padding(top = 24.dp), onKlik = onKunci)
                TeksRedup("Arunika Budget ${BuildConfig.VERSION_NAME}, oleh Arunika Solutions", Modifier.padding(top = 16.dp))
            }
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
    val daftar = nama.kategori.values.filter { it.arah == arah }.sortedBy { it.diarsipkan }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Kategori", onKembali) { TextButton({ onBuka(null, arah) }) { Text("Tambah") } }
        Segmen(
            listOf(ArahKategori.KELUAR to "Pengeluaran", ArahKategori.MASUK to "Pemasukan"),
            arah, { arah = it }, Modifier.padding(horizontal = 20.dp),
        )
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
            items(daftar, key = { it.id }) { k ->
                val keterangan = if (k.diarsipkan) "Diarsipkan" else k.sifat?.teks
                Baris(k.nama, keterangan, { onBuka(k, arah) }, gaya = gayaKategori(k.nama, k.id)) { IkonLanjut() }
            }
        }
    }
}

private val SifatKategori.teks get() = if (this == SifatKategori.TETAP) "Tetap" else "Harian"

@Composable
fun LembarKategori(
    form: Lembar.FormKategori,
    tombol: KeadaanTombol,
    onBerubah: () -> Unit,
    onSimpan: (nama: String, sifat: SifatKategori?, kelompok: KelompokKategori?) -> Unit,
    onArsipkan: () -> Unit,
) {
    var nama by rememberSaveable { mutableStateOf(form.kategori?.nama.orEmpty()) }
    var sifat by rememberSaveable { mutableStateOf(form.kategori?.sifat ?: SifatKategori.HARIAN) }
    var kelompok by rememberSaveable { mutableStateOf(form.kategori?.kelompokPasti ?: KelompokKategori.KEINGINAN) }

    IsianTeks("Nama kategori", nama, PANJANG_NAMA) { nama = it; onBerubah() }
    if (form.arah == ArahKategori.KELUAR) {
        Segmen(SifatKategori.entries.map { it to it.teks }, sifat, { sifat = it; onBerubah() }, Modifier.padding(top = 12.dp))
        TeksRedup(
            if (sifat == SifatKategori.HARIAN) "Memakai jatah harian, misalnya makan dan transportasi."
            else "Disisihkan duluan dari budget, misalnya sewa dan internet.",
            Modifier.padding(top = 8.dp),
        )
        // Dipakai untuk membagi budget otomatis.
        Segmen(
            listOf(KelompokKategori.KEBUTUHAN, KelompokKategori.KEINGINAN).map { it to it.teks }, kelompok,
            { kelompok = it; onBerubah() }, Modifier.padding(top = 12.dp),
        )
    }
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))

    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val aktif = !tombol.terkunci
        if (form.kategori != null) {
            TombolKedua(if (form.kategori.diarsipkan) "Aktifkan" else "Arsipkan", Modifier.weight(1f), aktif, onKlik = onArsipkan)
        }
        TombolUtama("Simpan", Modifier.weight(1f), aktif) { onSimpan(nama, sifat, kelompok) }
    }
}

private val JAM = DateTimeFormatter.ofPattern("HH.mm")

/** Apa saja yang berubah dan kapan, tanpa nominal dan nama. [error] hanya terkirim kalau pengguna membagikannya. */
@Composable
fun LayarAktivitas(daftar: List<LogAktivitas>?, error: String, onKembali: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        BarJudul("Catatan aktivitas", onKembali)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            if (error.isNotEmpty()) {
                item {
                    Kartu(Modifier.padding(vertical = 8.dp)) {
                        Text("Aplikasi pernah tertutup sendiri")
                        TeksRedup("Catatannya tidak berisi nominal atau nama.", Modifier.padding(top = 2.dp, bottom = 14.dp))
                        TombolKedua("Bagikan catatan error") {
                            val kirim = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, error)
                            context.startActivity(Intent.createChooser(kirim, null))
                        }
                    }
                }
            }
            if (daftar?.isEmpty() == true) item { TeksRedup("Belum ada aktivitas.") }
            items(daftar.orEmpty(), key = { it.id }) { log ->
                val waktu = LocalDateTime.ofInstant(Instant.ofEpochMilli(log.waktuUtc), ZoneId.systemDefault())
                Baris(judulLog(log), "${kapan(waktu.toLocalDate())}, ${JAM.format(waktu)}")
            }
        }
    }
}
