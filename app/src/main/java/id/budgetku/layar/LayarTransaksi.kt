package id.budgetku.layar

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Transaksi
import id.budgetku.inti.Rupiah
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
        OutlinedTextField(
            value = cari,
            onValueChange = { cari = it },
            placeholder = { Text("Cari kategori, catatan, atau nominal", maxLines = 1) },
            trailingIcon = if (cari.isEmpty()) null else ({ TombolIkon(Ikon.Silang, "Kosongkan pencarian") { cari = "" } }),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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

/** Dikelompokkan per hari, terbaru di atas. Dipakai di layar Transaksi dan di halaman satu dompet. */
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
    Baris(nama.judul(t), keterangan, { onLihat(t.id) }) {
        TeksNominal(tanda + Rupiah.tulis(t.nominal), if (arah > 0) MaterialTheme.colorScheme.primary else Color.Unspecified)
    }
}

/** Transaksi yang dihapus dalam 30 hari terakhir. */
@Composable
fun LayarSampah(daftar: List<Transaksi>?, nama: Nama, onKembali: () -> Unit, onPulihkan: (Transaksi) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BarJudul("Baru dihapus", onKembali)
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item { TeksRedup("Transaksi yang dihapus bisa dipulihkan selama 30 hari.") }
            if (daftar?.isEmpty() == true) {
                item { Text("Tidak ada yang baru dihapus.", Modifier.padding(top = 20.dp)) }
            }
            items(daftar.orEmpty(), key = { it.id }) { t ->
                val dihapus = Instant.ofEpochMilli(t.dihapusUtc ?: 0).atZone(ZoneId.systemDefault()).toLocalDate()
                Baris(
                    nama.judul(t),
                    "${Rupiah.tulis(t.nominal)} · ${kapan(LocalDate.parse(t.tanggalLokal))} · hilang dalam ${sisaHariPulihkan(dihapus)} hari",
                ) { TextButton({ onPulihkan(t) }) { Text("Pulihkan") } }
            }
        }
    }
}

@Composable
fun LembarLihat(
    lembar: Lembar.Lihat,
    nama: Nama,
    tombol: KeadaanTombol,
    onHapus: () -> Unit,
    onUbah: () -> Unit,
) {
    val t = lembar.transaksi
    Text(Rupiah.tulis(t.nominal), style = MaterialTheme.typography.displaySmall, maxLines = 1)
    Baris("Tanggal") { Text(kapan(LocalDate.parse(t.tanggalLokal))) }
    if (t.jenis != JenisTransaksi.MUTASI) Baris("Dompet") { Text(nama.namaDompet(t.dompetId)) }
    if (lembar.biayaAdmin > 0) Baris("Biaya admin") { Text(Rupiah.tulis(lembar.biayaAdmin)) }
    if (t.catatan.isNotEmpty()) Baris("Catatan", t.catatan)
    if (t.takTerduga) Baris("Tak terduga")

    val ikutYangLain = when {
        t.indukId != null -> "Ikut dengan pindah uangnya. Ubah atau hapus dari sana."
        nama.uangAwalHutang(t) -> "Uang awal ikut dengan hutangnya. Ubah atau hapus dari sana."
        else -> null
    }
    if (ikutYangLain != null) {
        TeksRedup(ikutYangLain, Modifier.padding(top = 16.dp))
        return
    }
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val aktif = !tombol.terkunci
        TombolKedua("Hapus", Modifier.weight(1f), aktif, bahaya = true, onKlik = onHapus)
        // Mengubah pindah uang menyusul bersama layar mutasi.
        if (t.jenis == JenisTransaksi.MASUK || t.jenis == JenisTransaksi.KELUAR) {
            TombolUtama("Ubah", Modifier.weight(1f), aktif, onUbah)
        }
    }
}
