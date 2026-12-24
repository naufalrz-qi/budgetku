package id.budgetku.layar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import kotlinx.coroutines.flow.collectLatest

/** Semua layar setelah aplikasi terbuka: menentukan halaman mana yang tampil dan menyambungkan tombolnya. */
@Composable
fun LayarUtama(db: BudgetkuDatabase, buku: BukuKas, onKunci: () -> Unit) {
    val utama = viewModel { UtamaViewModel(db, buku) }
    val catat = viewModel { CatatViewModel(db, buku, utama) }

    val tumpukan by utama.tumpukan.collectAsStateWithLifecycle()
    val lembar by utama.lembar.collectAsStateWithLifecycle()
    val saldo = utama.saldo.collectAsStateWithLifecycle().value ?: return
    val nama = utama.nama.collectAsStateWithLifecycle().value ?: return
    val tempat = tumpukan.lastOrNull() ?: return
    val diTab = tempat == Tempat.Beranda || tempat == Tempat.Transaksi

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(utama) {
        // collectLatest: kabar baru langsung menggantikan yang lama, tidak mengantre.
        utama.kabar.collectLatest { kabar ->
            val singkat = kabar.tombol == null && kabar.teks.length < 40
            val hasil = snackbar.showSnackbar(
                message = kabar.teks,
                actionLabel = kabar.tombol,
                duration = if (singkat) SnackbarDuration.Short else SnackbarDuration.Long,
            )
            if (hasil == SnackbarResult.ActionPerformed) kabar.aksi()
        }
    }

    // Kabar "Tersimpan" dari catatan sebelumnya letaknya tepat di atas tombol Simpan.
    LaunchedEffect(tempat) { if (tempat == Tempat.Catat) snackbar.currentSnackbarData?.dismiss() }

    BackHandler(enabled = tumpukan.size > 1) { if (tempat == Tempat.Catat) catat.batal() else utama.kembali() }

    // Menyimpan kata pencarian dan posisi gulir tiap halaman selama pengguna membuka halaman lain.
    val ingatan = rememberSaveableStateHolder()
    Scaffold(
        bottomBar = { if (diTab) BarBawah(tempat, onPilih = utama::keTab, onCatat = catat::mulaiBaru) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { batas ->
        Box(Modifier.padding(batas).consumeWindowInsets(batas)) {
            ingatan.SaveableStateProvider(tempat.toString()) {
                when (tempat) {
                    Tempat.Mulai -> LayarMulai(
                        dompet = saldo,
                        onTambah = utama::dompetBaru,
                        onUbah = utama::ubahDompet,
                        onSelesai = { utama.keTab(Tempat.Beranda) },
                    )
                    Tempat.Beranda -> {
                        val terakhir by remember { utama.transaksi(batas = 4) }.collectAsStateWithLifecycle(null)
                        LayarBeranda(
                            dompet = saldo,
                            terakhir = terakhir,
                            nama = nama,
                            onPengaturan = { utama.buka(Tempat.Pengaturan) },
                            onTambahDompet = { utama.dompetBaru() },
                            onDompet = { utama.buka(Tempat.Dompet(it)) },
                            onSemuaTransaksi = { utama.keTab(Tempat.Transaksi) },
                            onLihat = utama::lihat,
                        )
                    }
                    Tempat.Transaksi -> LayarTransaksi(
                        nama = nama,
                        ambil = { cari, jenis, jumlah -> utama.transaksi(jumlah, cari, jenis) },
                        onLihat = utama::lihat,
                        onSampah = { utama.buka(Tempat.Sampah) },
                    )
                    Tempat.Catat -> {
                        val isi by catat.isi.collectAsStateWithLifecycle()
                        val tombol by catat.tombol.keadaan.collectAsStateWithLifecycle()
                        isi?.let {
                            LayarCatat(
                                isi = it,
                                nama = nama,
                                tombol = tombol,
                                onUbahIsi = catat::ubahIsi,
                                onKetik = catat::ketik,
                                onHapusAngka = catat::hapusAngka,
                                onRincian = { utama.bukaLembar(Lembar.Rincian) },
                                onSimpan = catat::simpan,
                                onBatal = catat::batal,
                            )
                        }
                    }
                    Tempat.Sampah -> {
                        val daftar by remember { utama.sampah() }.collectAsStateWithLifecycle(null)
                        LayarSampah(daftar, nama, onKembali = utama::kembali, onPulihkan = utama::pulihkan)
                    }
                    Tempat.Pengaturan -> LayarPengaturan(
                        nama = nama,
                        onKembali = utama::kembali,
                        onKategori = { utama.buka(Tempat.Kategori) },
                        onAktifkanDompet = utama::aktifkanDompet,
                        onKunci = {
                            utama.keHalamanAwal()
                            onKunci()
                        },
                    )
                    Tempat.Kategori -> LayarKategori(
                        nama = nama,
                        onKembali = utama::kembali,
                        onBuka = { kategori, arah -> utama.bukaLembar(Lembar.FormKategori(kategori, arah)) },
                    )
                    is Tempat.Dompet -> {
                        var jumlah by rememberSaveable { mutableIntStateOf(SEKALI_MUAT) }
                        val transaksi by remember(jumlah) { utama.transaksi(jumlah, dompetId = tempat.id) }
                            .collectAsStateWithLifecycle(null)
                        // null sesaat setelah dompetnya dihapus, sebelum halamannya ikut tertutup.
                        nama.dompet[tempat.id]?.let { dompet ->
                            LayarDompet(
                                dompet = dompet,
                                saldo = saldo.find { it.id == dompet.id }?.saldo ?: 0,
                                transaksi = transaksi,
                                batas = jumlah,
                                nama = nama,
                                onKembali = utama::kembali,
                                onUbah = { utama.ubahDompet(dompet.id) },
                                onLihat = utama::lihat,
                                onMuatLagi = { jumlah += SEKALI_MUAT },
                            )
                        }
                    }
                }
            }
        }
    }

    lembar?.let { LembarBawah(it, nama, utama, catat) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LembarBawah(lembar: Lembar, nama: Nama, utama: UtamaViewModel, catat: CatatViewModel) {
    val tombol by utama.tombol.keadaan.collectAsStateWithLifecycle()
    val isi by catat.isi.collectAsStateWithLifecycle()
    val judul = when (lembar) {
        is Lembar.Lihat -> nama.judul(lembar.transaksi)
        Lembar.Rincian -> "Rincian"
        is Lembar.FormDompet -> if (lembar.dompet == null) "Tambah dompet" else "Ubah dompet"
        is Lembar.FormKategori -> if (lembar.kategori == null) "Tambah kategori" else "Ubah kategori"
    }
    ModalBottomSheet(
        onDismissRequest = utama::tutupLembar,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    judul,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TombolIkon(Ikon.Silang, "Tutup", utama::tutupLembar)
            }
            when (lembar) {
                is Lembar.Lihat -> LembarLihat(
                    lembar, nama, tombol,
                    onHapus = utama::hapusTransaksi,
                    onUbah = { catat.mulaiUbah(lembar.transaksi) },
                )
                Lembar.Rincian -> isi?.let { LembarRincian(it, catat::ubahIsi, onSelesai = utama::tutupLembar) }
                is Lembar.FormDompet -> LembarDompet(
                    lembar, tombol,
                    onBerubah = utama.tombol::isianBerubah,
                    onSimpan = utama::simpanDompet,
                    onArsipkan = utama::arsipkanDompet,
                    onHapus = utama::hapusDompet,
                )
                is Lembar.FormKategori -> LembarKategori(
                    lembar, tombol,
                    onBerubah = utama.tombol::isianBerubah,
                    onSimpan = utama::simpanKategori,
                    onArsipkan = utama::arsipkanKategori,
                )
            }
        }
    }
}

/** Tab Hutang dan Laporan ditambahkan di sini bersama fiturnya. */
@Composable
private fun BarBawah(tempat: Tempat, onPilih: (Tempat) -> Unit, onCatat: () -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
            selected = tempat == Tempat.Beranda,
            onClick = { onPilih(Tempat.Beranda) },
            icon = { Icon(Ikon.Beranda, contentDescription = null) },
            label = { Text("Beranda") },
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            FloatingActionButton(
                onClick = onCatat,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Ikon.Tambah, contentDescription = "Catat transaksi") }
        }
        NavigationBarItem(
            selected = tempat == Tempat.Transaksi,
            onClick = { onPilih(Tempat.Transaksi) },
            icon = { Icon(Ikon.Daftar, contentDescription = null) },
            label = { Text("Transaksi") },
        )
    }
}
