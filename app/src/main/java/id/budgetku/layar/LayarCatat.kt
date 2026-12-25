package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.budgetku.data.BukuKas
import id.budgetku.data.Dompet
import id.budgetku.data.Foto
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.inti.Kalkulator
import id.budgetku.inti.Rupiah
import java.io.File
import java.time.LocalDate

const val PANJANG_CATATAN = 100
private val BIAYA_ADMIN = listOf(0L, 1_000L, 2_500L, 6_500L)

/** Mencatat atau mengubah pengeluaran, pemasukan, dan pindah uang. */
@Composable
fun LayarCatat(
    isi: IsiCatat,
    nama: Nama,
    tombol: KeadaanTombol,
    onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit,
    onJenis: (JenisTransaksi) -> Unit,
    onKetik: (String) -> Unit,
    onHapusAngka: () -> Unit,
    onKosongkan: () -> Unit,
    onHitung: () -> Unit,
    onPakaiRiwayat: (Long) -> Unit,
    onRincian: () -> Unit,
    onBiayaLain: () -> Unit,
    onSimpan: () -> Unit,
    onBatal: () -> Unit,
) {
    if (isi.kalkulator) {
        return KalkulatorLengkap(
            isi, tombol.pesan, onKetik, onHapusAngka, onKosongkan, onHitung, onPakaiRiwayat,
            onTutup = { onUbahIsi { it.copy(kalkulator = false) } },
        )
    }
    var pilihTanggal by rememberSaveable { mutableStateOf(false) }
    val pindah = isi.jenis == JenisTransaksi.MUTASI
    // Yang sudah diarsipkan hanya muncul kalau memang dipakai oleh transaksi yang sedang diubah.
    val dompet = nama.dompet.values.filter { !it.diarsipkan || it.id == isi.dompetId || it.id == isi.dompetTujuanId }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pendek = maxHeight < 660.dp
        // HP yang dimiringkan terlalu pendek untuk semua bagian, jadi seluruh layarnya digulir.
        val sangatPendek = maxHeight < 460.dp
        Column(if (sangatPendek) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TombolIkon(Ikon.Silang, "Batal", onBatal)
                if (isi.id == null) {
                    Segmen(
                        listOf(JenisTransaksi.KELUAR to "Keluar", JenisTransaksi.MASUK to "Masuk", JenisTransaksi.MUTASI to "Pindah"),
                        isi.jenis, onJenis,
                    )
                } else {
                    Text(if (pindah) "Ubah pindah uang" else "Ubah transaksi", style = MaterialTheme.typography.titleLarge)
                }
            }

            Nominal(isi, tombol.pesan, if (pendek) 32 else 40, TextAlign.Center)

            val tengah = if (sangatPendek) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState())
            if (pindah) {
                PilihanPindah(isi, dompet, onUbahIsi, onBiayaLain, tengah)
            } else {
                val kategori = nama.kategori.values
                    .filter { it.arah.name == isi.jenis.name && (!it.diarsipkan || it.id == isi.kategoriId) }
                    .sortedByDescending { isi.seringDipakai[it.id] ?: 0 }
                PilihanKategori(kategori, isi.kategoriId, { id -> onUbahIsi { it.copy(kategoriId = id) } }, tengah)
                PilihanDompet(if (isi.jenis == JenisTransaksi.MASUK) "Masuk ke" else "Bayar dari", dompet, isi.dompetId, pendek) { id ->
                    onUbahIsi { it.copy(dompetId = id) }
                }
            }

            Row(Modifier.padding(top = 4.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                BarisGeser(Modifier.weight(1f)) {
                    Pilihan(kapan(isi.tanggal), dipilih = false, Ikon.Kalender) { pilihTanggal = true }
                    Pilihan(isi.catatan.ifEmpty { "Catatan" }.take(18), dipilih = false, onPilih = onRincian)
                    Pilihan(if (isi.foto.isEmpty()) "Foto" else "${isi.foto.size} foto", dipilih = false, Ikon.Kamera, onPilih = onRincian)
                }
                FilledTonalIconButton({ onUbahIsi { it.copy(kalkulator = true) } }, Modifier.size(width = 64.dp, height = 40.dp)) {
                    Icon(Ikon.Kalkulator, contentDescription = "Buka kalkulator", tint = MaterialTheme.colorScheme.primary)
                }
            }

            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
                TutsRingkas(if (pendek) 42.dp else 50.dp, onKetik, onHapusAngka, onKosongkan)
                Spacer(Modifier.height(8.dp))
                TombolUtama(if (tombol.terkunci) "Menyimpan..." else "Simpan", aktif = !tombol.terkunci, onKlik = onSimpan)
            }
        }
    }
    if (pilihTanggal) {
        // Tanggal setelah hari ini tidak bisa dipilih. BukuKas tetap memeriksanya lagi saat disimpan.
        DialogTanggal(isi.tanggal, paling = LocalDate.now(), onTutup = { pilihTanggal = false }) { tanggal ->
            onUbahIsi { it.copy(tanggal = tanggal) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PilihanKategori(daftar: List<Kategori>, dipilih: Long?, onPilih: (Long) -> Unit, modifier: Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        daftar.forEach { k -> Pilihan(k.nama, dipilih = k.id == dipilih, gaya = gayaKategori(k.nama, k.id)) { onPilih(k.id) } }
    }
}

@Composable
private fun PilihanDompet(judul: String, daftar: List<Dompet>, dipilih: Long?, ringkas: Boolean = false, onPilih: (Long) -> Unit) {
    if (!ringkas) TeksRedup(judul, Modifier.padding(start = 20.dp, top = 4.dp))
    BarisGeser { daftar.forEach { d -> Pilihan(d.nama, dipilih = d.id == dipilih, gaya = d.jenis.gaya) { onPilih(d.id) } } }
}

@Composable
private fun PilihanPindah(
    isi: IsiCatat,
    dompet: List<Dompet>,
    onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit,
    onBiayaLain: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        PilihanDompet("Dari", dompet, isi.dompetId) { id ->
            onUbahIsi { it.copy(dompetId = id, dompetTujuanId = it.dompetTujuanId.takeIf { tujuan -> tujuan != id }) }
        }
        if (dompet.size < 2) {
            TeksRedup("Tambah satu dompet lagi untuk memindahkan uang.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            return
        }
        PilihanDompet("Ke", dompet.filter { it.id != isi.dompetId }, isi.dompetTujuanId) { id ->
            onUbahIsi { it.copy(dompetTujuanId = id) }
        }
        TeksRedup("Biaya admin", Modifier.padding(start = 20.dp, top = 4.dp))
        BarisGeser {
            BIAYA_ADMIN.forEach { biaya ->
                Pilihan(if (biaya == 0L) "Tanpa biaya" else Rupiah.tulis(biaya), dipilih = isi.biayaAdmin == biaya) {
                    onUbahIsi { it.copy(biayaAdmin = biaya) }
                }
            }
            val lain = isi.biayaAdmin !in BIAYA_ADMIN
            Pilihan(if (lain) Rupiah.tulis(isi.biayaAdmin) else "Lainnya", dipilih = lain, onPilih = onBiayaLain)
        }
    }
}

@Composable
fun LembarBiayaAdmin(isi: IsiCatat, onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit, onSelesai: () -> Unit) {
    IsianUang("Biaya admin", isi.biayaAdmin.takeIf { it > 0 }) { biaya -> onUbahIsi { it.copy(biayaAdmin = biaya ?: 0) } }
    TombolUtama("Selesai", Modifier.padding(top = 20.dp), onKlik = onSelesai)
}

/** Isian yang jarang dipakai: catatan, tanda tak terduga, dan foto nota. */
@Composable
fun LembarRincian(
    isi: IsiCatat,
    berkas: (nama: String) -> File,
    onUbahIsi: ((IsiCatat) -> IsiCatat) -> Unit,
    onPotret: () -> Unit,
    onGaleri: () -> Unit,
    onBuangFoto: (Foto) -> Unit,
    onSelesai: () -> Unit,
) {
    IsianTeks("Catatan", isi.catatan, PANJANG_CATATAN) { teks -> onUbahIsi { it.copy(catatan = teks) } }
    if (isi.jenis == JenisTransaksi.KELUAR) {
        BarisSakelar("Tak terduga", "Misalnya sakit atau motor mogok", isi.takTerduga, { nyala -> onUbahIsi { it.copy(takTerduga = nyala) } })
    }
    SubJudul("Foto nota") { TeksRedup("${isi.foto.size} dari ${BukuKas.MAKS_FOTO}") }
    DeretFoto(isi.foto.map { it.nama }, berkas, onBuang = { nama -> isi.foto.find { it.nama == nama }?.let(onBuangFoto) })
    if (isi.foto.size < BukuKas.MAKS_FOTO) {
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TombolKedua("Kamera", Modifier.weight(1f), aktif = !isi.memuatFoto, onKlik = onPotret)
            TombolKedua("Galeri", Modifier.weight(1f), aktif = !isi.memuatFoto, onKlik = onGaleri)
        }
    }
    if (isi.memuatFoto) TeksRedup("Menyimpan foto...", Modifier.padding(top = 8.dp))
    PesanGalat(isi.pesanFoto, Modifier.padding(top = 8.dp))
    TombolUtama("Selesai", Modifier.padding(top = 20.dp), onKlik = onSelesai)
}
