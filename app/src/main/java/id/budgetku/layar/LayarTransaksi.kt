package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.budgetku.data.Hutang
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Transaksi
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

/** Banyaknya transaksi yang dimuat sekali jalan. Sisanya menyusul saat daftar digulir sampai bawah. */
const val SEKALI_MUAT = 200

private enum class Saringan(val teks: String, val jenis: List<JenisTransaksi>) {
    SEMUA("Semua", JenisTransaksi.entries),
    KELUAR("Keluar", listOf(JenisTransaksi.KELUAR)),
    MASUK("Masuk", listOf(JenisTransaksi.MASUK)),
    PINDAH("Pindah uang", listOf(JenisTransaksi.MUTASI)),
    HUTANG("Hutang", listOf(JenisTransaksi.HUTANG_MASUK, JenisTransaksi.HUTANG_KELUAR)),
}

@Composable
fun LayarTransaksi(
    nama: Nama,
    ambil: (cari: String, jenis: List<JenisTransaksi>, batas: Int) -> Flow<List<Transaksi>>,
    onLihat: (Long) -> Unit,
    onSampah: () -> Unit,
) {
    var cari by rememberSaveable { mutableStateOf("") }
    var saringan by rememberSaveable { mutableStateOf(Saringan.SEMUA) }
    var batas by rememberSaveable { mutableIntStateOf(SEKALI_MUAT) }
    val daftar = remember(cari, saringan, batas) { ambil(cari, saringan.jenis, batas) }
        .collectAsStateWithLifecycle(initialValue = null).value

    Column(Modifier.fillMaxSize()) {
        BarJudul("Transaksi") { TextButton(onSampah) { Text("Baru dihapus") } }
        IsianCari("Cari kategori, catatan, atau nominal", cari, { cari = it }, Modifier.padding(horizontal = 20.dp))
        BarisGeser(Modifier.padding(top = 8.dp)) {
            Saringan.entries.forEach { Pilihan(it.teks, dipilih = it == saringan) { saringan = it } }
        }
        if (daftar != null) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                if (daftar.isEmpty()) {
                    item {
                        val menyaring = cari.isNotBlank() || saringan != Saringan.SEMUA
                        TeksRedup(
                            if (menyaring) "Tidak ada transaksi yang cocok." else "Belum ada transaksi.",
                            Modifier.padding(top = 24.dp),
                        )
                    }
                }
                daftarTransaksi(daftar, batas, nama, onLihat, onMuatLagi = { batas += SEKALI_MUAT })
            }
        }
    }
}

/** Transaksi di balik satu baris kategori di Laporan. */
@Composable
fun LayarIsiKategori(tempat: Tempat.IsiKategori, transaksi: List<Transaksi>?, nama: Nama, onKembali: () -> Unit, onLihat: (Long) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BarJudul(nama.kategori[tempat.id]?.nama.orEmpty(), onKembali)
        if (transaksi == null) return@Column
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                val dompet = tempat.dompetId?.let { " · ${nama.namaDompet(it)}" }.orEmpty()
                AngkaBesar(namaRentang(tempat.rentang) + dompet, transaksi.sumOf { it.nominal })
                // Bisa kosong kalau transaksi terakhirnya baru dihapus atau dipindah ke kategori lain dari halaman ini.
                TeksRedup(if (transaksi.isEmpty()) "Sudah tidak ada transaksi di sini." else "${transaksi.size} transaksi", Modifier.padding(top = 4.dp))
            }
            daftarTransaksi(transaksi, batas = Int.MAX_VALUE, nama, onLihat, onMuatLagi = {})
        }
    }
}

/** Dikelompokkan per hari, terbaru di atas. Dipakai di layar Transaksi, halaman satu dompet, dan isi kategori. */
fun LazyListScope.daftarTransaksi(
    daftar: List<Transaksi>,
    batas: Int,
    nama: Nama,
    onLihat: (Long) -> Unit,
    onMuatLagi: () -> Unit,
    dilihatDari: Long? = null,
) {
    daftar.groupBy { it.tanggalLokal }.forEach { (tanggal, isi) ->
        item(key = tanggal) { SubJudul(kapan(LocalDate.parse(tanggal))) }
        items(isi, key = { it.id }) { SatuTransaksi(it, nama, nama.keterangan(it), dilihatDari, onLihat) }
    }
    // Baris kosong ini baru dibuat saat pengguna menggulir sampai ke bawah.
    if (daftar.size >= batas) item(key = "muat lagi") { LaunchedEffect(batas) { onMuatLagi() } }
}

@Composable
fun SatuTransaksi(t: Transaksi, nama: Nama, keterangan: String, dilihatDari: Long? = null, onLihat: (Long) -> Unit) {
    val arah = arahUang(t, dilihatDari)
    val tanda = if (arah > 0) "+" else if (arah < 0) "\u2212" else ""
    Baris(nama.judul(t), keterangan, { onLihat(t.id) }, gaya = gayaTransaksi(t, nama)) {
        TeksNominal(tanda + uang(t.nominal), if (arah > 0) MaterialTheme.colorScheme.primary else Color.Unspecified)
    }
}

private fun gayaTransaksi(t: Transaksi, nama: Nama): Gaya = when (t.jenis) {
    JenisTransaksi.MASUK, JenisTransaksi.KELUAR -> gayaKategori(nama.kategori[t.kategoriId]?.nama.orEmpty(), t.kategoriId ?: 0)
    JenisTransaksi.MUTASI -> Gaya(Ikon.Pindah, Corak.NETRAL)
    JenisTransaksi.HUTANG_MASUK, JenisTransaksi.HUTANG_KELUAR -> Gaya(Ikon.Orang, Corak.UNGU)
    JenisTransaksi.PENYESUAIAN_TAMBAH, JenisTransaksi.PENYESUAIAN_KURANG -> Gaya(Ikon.Timbang, Corak.NETRAL)
}

/** Transaksi dan hutang yang dihapus dalam 30 hari terakhir. */
@Composable
fun LayarSampah(
    transaksi: List<Transaksi>?,
    hutang: List<Hutang>?,
    nama: Nama,
    onKembali: () -> Unit,
    onPulihkanTransaksi: (Long) -> Unit,
    onPulihkanHutang: (Long) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul("Baru dihapus", onKembali)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item { TeksRedup("Bisa dipulihkan selama 30 hari.") }
            if (transaksi?.isEmpty() == true && hutang?.isEmpty() == true) {
                item { TeksRedup("Tidak ada yang baru dihapus.", Modifier.padding(top = 24.dp)) }
            }
            items(hutang.orEmpty(), key = { "hutang ${it.id}" }) { h ->
                Baris(judulHutang(h), "${uang(h.pokok)} · ${sisaWaktu(h.dihapusUtc)}") {
                    TextButton({ onPulihkanHutang(h.id) }) { Text("Pulihkan") }
                }
            }
            items(transaksi.orEmpty(), key = { it.id }) { t ->
                Baris(nama.judul(t), "${uang(t.nominal)} · ${kapan(LocalDate.parse(t.tanggalLokal))} · ${sisaWaktu(t.dihapusUtc)}") {
                    TextButton({ onPulihkanTransaksi(t.id) }) { Text("Pulihkan") }
                }
            }
        }
    }
}

private fun sisaWaktu(dihapusUtc: Long?): String {
    val dihapus = Instant.ofEpochMilli(dihapusUtc ?: 0).atZone(ZoneId.systemDefault()).toLocalDate()
    return "hilang dalam ${sisaHariPulihkan(dihapus)} hari"
}

@Composable
fun LembarLihat(
    lembar: Lembar.Lihat,
    nama: Nama,
    tombol: KeadaanTombol,
    berkas: (nama: String) -> File,
    onHapus: () -> Unit,
    onUbah: () -> Unit,
    onHutang: (Long) -> Unit,
) {
    val t = lembar.transaksi
    Text(uang(t.nominal), style = MaterialTheme.typography.displaySmall, maxLines = 1, modifier = Modifier.padding(bottom = 8.dp))
    Rincian("Tanggal", kapan(LocalDate.parse(t.tanggalLokal)))
    if (t.jenis != JenisTransaksi.MUTASI) Rincian("Dompet", nama.namaDompet(t.dompetId))
    if (lembar.biayaAdmin > 0) RincianUang("Biaya admin", lembar.biayaAdmin)
    if (t.catatan.isNotEmpty()) Rincian("Catatan", t.catatan)
    if (t.takTerduga) Rincian("Tak terduga", "Ya")
    DeretFoto(lembar.foto, berkas)

    val ikutYangLain = when {
        t.indukId != null -> "Ikut dengan pindah uangnya. Ubah atau hapus dari sana."
        nama.uangAwalHutang(t) -> "Uang awal ikut dengan hutangnya. Ubah atau hapus dari sana."
        else -> null
    }
    if (ikutYangLain != null) TeksRedup(ikutYangLain, Modifier.padding(top = 16.dp))
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val aktif = !tombol.terkunci
        if (ikutYangLain == null) TombolKedua("Hapus", Modifier.weight(1f), aktif, bahaya = true, onKlik = onHapus)
        when {
            t.hutangId != null -> TombolKedua("Lihat hutang", Modifier.weight(1f), aktif) { onHutang(t.hutangId) }
            t.indukId == null && t.jenis in BISA_DIUBAH -> TombolUtama("Ubah", Modifier.weight(1f), aktif, onUbah)
        }
    }
}

private val BISA_DIUBAH = setOf(JenisTransaksi.MASUK, JenisTransaksi.KELUAR, JenisTransaksi.MUTASI)

@Composable
fun Rincian(nama: String, isi: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeksRedup(nama)
        Text(isi, Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

/** Seperti [Rincian], tapi nominalnya selalu utuh. Kalau sempit, namanya yang turun baris. */
@Composable
fun RincianUang(nama: String, nominal: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeksRedup(nama, Modifier.weight(1f))
        Text(uang(nominal))
    }
}
