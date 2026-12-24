package id.budgetku.layar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    onRincian: () -> Unit,
    onBiayaLain: () -> Unit,
    onSimpan: () -> Unit,
    onBatal: () -> Unit,
) {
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 8.dp, end = 20.dp),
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

            Nominal(isi, tombol.pesan, if (pendek) 34 else 44)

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

            BarisGeser(Modifier.padding(top = 4.dp)) {
                Pilihan(kapan(isi.tanggal), dipilih = false, Ikon.Kalender) { pilihTanggal = true }
                Pilihan(isi.catatan.ifEmpty { "Catatan" }.take(18), dipilih = false, onPilih = onRincian)
                Pilihan(if (isi.foto.isEmpty()) "Foto" else "${isi.foto.size} foto", dipilih = false, Ikon.Kamera, onPilih = onRincian)
            }

            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp)) {
                Tuts(if (pendek) 46.dp else 56.dp, onKetik, onHapusAngka, onKosongkan)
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

/** Hasil hitungannya selalu yang paling besar, dan hitungannya sendiri ada di atasnya. */
@Composable
private fun Nominal(isi: IsiCatat, pesan: String?, ukuran: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TeksRedup(if (Kalkulator.adaOperator(isi.ketikan)) Kalkulator.tampil(isi.ketikan) else "")
        Text(
            // Angka yang sedang diketik tetap terlihat walau sensor aktif, supaya bisa diperiksa.
            isi.nominal?.let(Rupiah::tulis) ?: "Rp\u2013",
            style = MaterialTheme.typography.displayMedium,
            color = if (isi.ketikan.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = ukuran.sp),
            modifier = Modifier.fillMaxWidth(),
        )
        PesanGalat(pesan, Modifier.padding(top = 4.dp))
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tuts(tinggi: Dp, onKetik: (String) -> Unit, onHapus: () -> Unit, onKosongkan: () -> Unit) {
    listOf("789÷", "456×", "123\u2212").forEach { baris ->
        Row { baris.forEach { SatuTuts(it.toString(), tinggi, Modifier.weight(1f)) { onKetik(it.toString()) } } }
    }
    Row {
        SatuTuts("0", tinggi, Modifier.weight(1f)) { onKetik("0") }
        SatuTuts("000", tinggi, Modifier.weight(1f)) { onKetik("000") }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f).height(tinggi).clip(MaterialTheme.shapes.medium).combinedClickable(
                role = Role.Button, onLongClickLabel = "Kosongkan nominal", onLongClick = onKosongkan, onClick = onHapus,
            ),
        ) { Icon(Ikon.HapusAngka, contentDescription = "Hapus angka", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        SatuTuts("+", tinggi, Modifier.weight(1f)) { onKetik("+") }
    }
}

@Composable
private fun SatuTuts(teks: String, tinggi: Dp, modifier: Modifier, onKlik: () -> Unit) {
    val dibaca = when (teks) {
        "+" -> "tambah"
        "\u2212" -> "kurang"
        "×" -> "kali"
        "÷" -> "bagi"
        else -> null
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(tinggi).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onKlik)
            .then(if (dibaca == null) Modifier else Modifier.semantics { contentDescription = dibaca }),
    ) {
        Text(
            teks,
            style = MaterialTheme.typography.headlineSmall,
            color = if (dibaca == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
        )
    }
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
