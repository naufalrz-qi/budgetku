package id.budgetku.layar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.budgetku.BudgetkuApp
import id.budgetku.Pengingat
import id.budgetku.data.TingkatAlert
import kotlinx.coroutines.flow.collectLatest

private class IsiKabar(
    override val message: String,
    override val actionLabel: String?,
    override val duration: SnackbarDuration,
    val tingkat: TingkatAlert?,
) : SnackbarVisuals {
    override val withDismissAction = false
}

/** Kabar biasa gelap. Yang berisi peringatan memakai warna dan ikon yang sama dengan peringatan di Beranda. */
@Composable
private fun KabarBawah(kabar: SnackbarData) {
    val warna = MaterialTheme.colorScheme
    val tingkat = (kabar.visuals as? IsiKabar)?.tingkat
    val (dasar, isi) = when (tingkat) {
        TingkatAlert.MERAH -> warna.errorContainer to warna.onErrorContainer
        TingkatAlert.KUNING -> warna.tertiaryContainer to warna.onTertiaryContainer
        null -> warna.inverseSurface to warna.inverseOnSurface
    }
    Snackbar(
        modifier = Modifier.padding(12.dp),
        action = kabar.visuals.actionLabel?.let { teks ->
            {
                TextButton(kabar::performAction) {
                    Text(teks, color = if (tingkat == null) warna.inversePrimary else isi, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        containerColor = dasar,
        contentColor = isi,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tingkat != null) IkonPeringatan(tingkat == TingkatAlert.MERAH)
            Text(kabar.visuals.message)
        }
    }
}

/** Semua layar setelah aplikasi terbuka: menentukan halaman mana yang tampil dan menyambungkan tombolnya. */
@Composable
fun LayarUtama(aplikasi: BudgetkuApp, pemilih: Pemilih) {
    val (db, buku) = aplikasi.db to aplikasi.buku
    val utama = viewModel { UtamaViewModel(db, buku) }
    val catat = viewModel { CatatViewModel(db, buku, aplikasi.nota, utama) }

    val tumpukan by utama.tumpukan.collectAsStateWithLifecycle()
    val lembar by utama.lembar.collectAsStateWithLifecycle()
    val nama = utama.nama.collectAsStateWithLifecycle().value ?: return
    val sensor = utama.sensor.collectAsStateWithLifecycle().value ?: return
    val tempat = tumpukan.lastOrNull() ?: return

    val snackbar = remember { SnackbarHostState() }
    val sensorKini by rememberUpdatedState(sensor)
    LaunchedEffect(utama) {
        // collectLatest: kabar baru langsung menggantikan yang lama, tidak mengantre.
        utama.kabar.collectLatest { kabar ->
            val singkat = kabar.tombol == null && kabar.teks.length < 40
            val hasil = snackbar.showSnackbar(
                IsiKabar(
                    message = if (sensorKini) tutupNominal(kabar.teks) else kabar.teks,
                    actionLabel = kabar.tombol,
                    duration = if (singkat) SnackbarDuration.Short else SnackbarDuration.Long,
                    tingkat = kabar.tingkat,
                ),
            )
            if (hasil == SnackbarResult.ActionPerformed) kabar.aksi()
        }
    }
    // Di formulir, kabar dari halaman sebelumnya letaknya tepat di atas tombol Simpan.
    LaunchedEffect(tempat) {
        if (tempat == Tempat.Catat || tempat == Tempat.Budget || tempat == Tempat.FormHutang) snackbar.currentSnackbarData?.dismiss()
    }

    // Hutang dari notifikasi dibuka di atas halaman sekarang, jadi catatan yang belum selesai tidak hilang.
    val hutangDibuka by aplikasi.hutangDibuka.collectAsStateWithLifecycle()
    LaunchedEffect(hutangDibuka) {
        hutangDibuka?.let { id ->
            aplikasi.hutangDibuka.value = null
            utama.tutupLembar()
            if (id in nama.hutang) utama.buka(Tempat.RincianHutang(id))
        }
    }

    BackHandler(enabled = tumpukan.size > 1) { if (tempat == Tempat.Catat) catat.batal() else utama.kembali() }

    CompositionLocalProvider(LocalSensor provides sensor) {
        // Menyimpan kata pencarian dan posisi gulir tiap halaman selama pengguna membuka halaman lain.
        val ingatan = rememberSaveableStateHolder()
        Scaffold(
            bottomBar = { if (tempat in TAB) BarBawah(tempat, onPilih = utama::keTab, onCatat = catat::mulaiBaru) },
            snackbarHost = { SnackbarHost(snackbar) { KabarBawah(it) } },
        ) { batas ->
            Box(Modifier.padding(batas).consumeWindowInsets(batas)) {
                ingatan.SaveableStateProvider(tempat.toString()) { Halaman(tempat, aplikasi, pemilih, nama, utama, catat) }
            }
        }
        lembar?.let { LembarBawah(it, nama, aplikasi, pemilih, utama, catat) }
    }
}

@Composable
private fun Halaman(
    tempat: Tempat,
    aplikasi: BudgetkuApp,
    pemilih: Pemilih,
    nama: Nama,
    utama: UtamaViewModel,
    catat: CatatViewModel,
) {
    val (db, buku) = aplikasi.db to aplikasi.buku
    val budget = viewModel { BudgetViewModel(buku, utama) }
    val formHutang = viewModel { HutangViewModel(db, buku, utama) }
    val backup = viewModel { BackupViewModel(aplikasi, aplikasi.cadangan, utama) }
    val saldo = utama.saldo.collectAsStateWithLifecycle().value ?: return

    when (tempat) {
        Tempat.Mulai -> LayarMulai(
            dompet = saldo,
            onTambah = utama::dompetBaru,
            onUbah = utama::ubahDompet,
            onPulihkan = { backup.buka(memulihkan = true) },
            onSelesai = {
                utama.mulaiLagi()
                budget.buka()
            },
        )
        Tempat.Beranda -> {
            val terakhir by remember { utama.transaksi(batas = 5) }.collectAsStateWithLifecycle(null)
            val ringkasan = utama.ringkasan.collectAsStateWithLifecycle().value ?: return
            LayarBeranda(
                dompet = saldo,
                ringkasan = ringkasan,
                terakhir = terakhir,
                nama = nama,
                onSensor = utama::aturSensor,
                onPengaturan = { utama.buka(Tempat.Pengaturan) },
                onBudget = { budget.buka() },
                onRencana = { utama.buka(Tempat.Rencana) },
                onHutang = { utama.buka(Tempat.RincianHutang(it)) },
                onBayar = utama::bayar,
                onBackup = backup::buka,
                onTambahDompet = utama::dompetBaru,
                onDompet = { utama.buka(Tempat.Dompet(it)) },
                onSemuaTransaksi = { utama.keTab(Tempat.Transaksi) },
                onLaporan = { utama.keTab(Tempat.Laporan) },
                onLihat = utama::lihat,
            )
        }
        Tempat.Transaksi -> LayarTransaksi(
            nama = nama,
            ambil = { cari, jenis, jumlah -> utama.transaksi(jumlah, cari, jenis) },
            onLihat = utama::lihat,
            onSampah = { utama.buka(Tempat.Sampah) },
        )
        Tempat.Hutang -> {
            val daftar = utama.hutang.collectAsStateWithLifecycle().value ?: return
            LayarHutang(daftar, onTambah = formHutang::mulaiBaru, onBuka = { utama.buka(Tempat.RincianHutang(it)) })
        }
        is Tempat.RincianHutang -> {
            // null sesaat setelah hutangnya dihapus, sebelum halamannya ikut tertutup.
            val baris = utama.hutang.collectAsStateWithLifecycle().value?.find { it.ringkas.hutang.id == tempat.id } ?: return
            val jadwal by remember { utama.jadwalHutang(tempat.id) }.collectAsStateWithLifecycle(emptyList())
            val riwayat by remember { utama.riwayatHutang(tempat.id) }.collectAsStateWithLifecycle(emptyList())
            LayarRincianHutang(
                baris, jadwal, riwayat, nama,
                onKembali = utama::kembali,
                onUbah = { formHutang.mulaiUbah(tempat.id) },
                onBayar = { utama.bayar(tempat.id) },
                onHapus = { utama.hapusHutang(tempat.id) },
                onLihat = utama::lihat,
            )
        }
        Tempat.FormHutang -> {
            val tombol by formHutang.tombol.keadaan.collectAsStateWithLifecycle()
            LayarFormHutang(
                isi = formHutang.isi ?: return,
                nama = nama,
                tombol = tombol,
                onUbah = formHutang::ubah,
                onSimpan = { formHutang.simpan { if (!Pengingat.diizinkan(aplikasi)) pemilih.mintaNotifikasi() } },
                onKembali = utama::kembali,
            )
        }
        Tempat.Laporan -> {
            val laporan = viewModel { LaporanViewModel(db, buku) }
            val pilihan by laporan.pilihan.collectAsStateWithLifecycle()
            val hasil by laporan.hasil.collectAsStateWithLifecycle()
            val pantauan by laporan.pantauan.collectAsStateWithLifecycle()
            LayarLaporan(
                pilihan, hasil, pantauan, saldo,
                onRentang = laporan::pilihRentang,
                onMundur = { laporan.mundur() },
                onMaju = { laporan.maju() },
                onAwal = laporan::pilihAwal,
                onAkhir = laporan::pilihAkhir,
                onDompet = laporan::pilihDompet,
                onKategori = { id, rentang, dompetId -> utama.buka(Tempat.IsiKategori(id, rentang, dompetId)) },
                onHutang = { utama.buka(Tempat.RincianHutang(it)) },
                onRencana = { utama.buka(Tempat.Rencana) },
            )
        }
        is Tempat.IsiKategori -> {
            val transaksi by remember { utama.isiKategori(tempat) }.collectAsStateWithLifecycle(null)
            LayarIsiKategori(tempat, transaksi, nama, utama::kembali, utama::lihat)
        }
        Tempat.Catat -> {
            val isi by catat.isi.collectAsStateWithLifecycle()
            val tombol by catat.tombol.keadaan.collectAsStateWithLifecycle()
            LayarCatat(
                isi = isi ?: return,
                nama = nama,
                tombol = tombol,
                onUbahIsi = catat::ubahIsi,
                onJenis = catat::pilihJenis,
                onKetik = catat::ketik,
                onHapusAngka = catat::hapusAngka,
                onKosongkan = catat::kosongkan,
                onHitung = catat::hitung,
                onPakaiRiwayat = catat::pakaiRiwayat,
                onRincian = { utama.bukaLembar(Lembar.Rincian) },
                onBiayaLain = { utama.bukaLembar(Lembar.BiayaAdmin) },
                onSimpan = catat::simpan,
                onBatal = catat::batal,
            )
        }
        Tempat.Sampah -> {
            val transaksi by remember { utama.sampah() }.collectAsStateWithLifecycle(null)
            val hutang by remember { utama.hutangDihapus() }.collectAsStateWithLifecycle(null)
            LayarSampah(transaksi, hutang, nama, utama::kembali, utama::pulihkan, utama::pulihkanHutang)
        }
        Tempat.Budget -> {
            val tombol by budget.tombol.keadaan.collectAsStateWithLifecycle()
            LayarBudget(
                isi = budget.isi ?: return,
                rataRata = budget.rataRata,
                setoranHutang = budget.setoranHutang,
                pratinjau = budget.pratinjau,
                peringatan = budget.peringatan,
                nama = nama,
                tombol = tombol,
                onUbah = budget::ubah,
                onIsiOtomatis = budget::isiOtomatis,
                onSimpan = budget::simpan,
                onBatalSimpan = budget::batalSimpan,
                onKembali = utama::kembali,
            )
        }
        Tempat.Rencana -> LayarRencana(
            bahan = utama.bahanRencana.collectAsStateWithLifecycle().value ?: return,
            nama = nama,
            onHutang = { utama.buka(Tempat.RincianHutang(it)) },
            onPakai = budget::buka,
            onKembali = utama::kembali,
        )
        Tempat.Backup -> {
            val tombol by backup.tombol.keadaan.collectAsStateWithLifecycle()
            val ringkasan by utama.ringkasan.collectAsStateWithLifecycle()
            LayarBackup(
                isi = backup.isi,
                terakhir = ringkasan?.backupTerakhir,
                tombol = tombol,
                onUbah = backup::ubah,
                onBuat = { backup.mintaLokasi(pemilih.buatFile) },
                onPilihFile = { backup.pilihSumber(pemilih.bukaFile) },
                onTanya = backup::tanyaYakin,
                onPulihkan = backup::pulihkan,
                onKembali = utama::kembali,
            )
        }
        Tempat.Pengaturan -> {
            val setelan by remember { utama.setelanBudget }.collectAsStateWithLifecycle(null)
            val ringkasan by utama.ringkasan.collectAsStateWithLifecycle()
            LayarPengaturan(
                nama = nama,
                budget = setelan,
                backupTerakhir = ringkasan?.backupTerakhir,
                onKembali = utama::kembali,
                onBudget = { budget.buka() },
                onKategori = { utama.buka(Tempat.Kategori) },
                onSensor = utama::aturSensor,
                onBackup = backup::buka,
                onGantiPin = { utama.buka(Tempat.GantiPin) },
                onAktivitas = { utama.buka(Tempat.Aktivitas) },
                onAktifkanDompet = utama::aktifkanDompet,
                onKunci = {
                    utama.keHalamanAwal()
                    aplikasi.sesi.kunci()
                },
            )
        }
        Tempat.GantiPin -> {
            val kunci = viewModel(key = "ganti PIN") {
                KunciViewModel(aplikasi.kunci, aplikasi.sesi, aplikasi::catat) {
                    utama.tutup(Tempat.GantiPin)
                    utama.kabari(Kabar("PIN sudah diganti."))
                }
            }
            LaunchedEffect(kunci) { kunci.mulaiDariAwal() }
            LayarKunci(kunci, pemilih, bisaSidikJari = false, onSidikJari = {}, onTutup = utama::kembali)
        }
        Tempat.Aktivitas -> {
            val daftar by remember { utama.aktivitas() }.collectAsStateWithLifecycle(null)
            LayarAktivitas(daftar, remember { aplikasi.error.baca() }, onKembali = utama::kembali)
        }
        Tempat.Kategori -> LayarKategori(
            nama = nama,
            onKembali = utama::kembali,
            onBuka = { kategori, arah -> utama.bukaLembar(Lembar.FormKategori(kategori, arah)) },
        )
        is Tempat.Dompet -> {
            var jumlah by rememberSaveable { mutableIntStateOf(SEKALI_MUAT) }
            val transaksi by remember(jumlah) { utama.transaksi(jumlah, dompetId = tempat.id) }.collectAsStateWithLifecycle(null)
            // null sesaat setelah dompetnya dihapus, sebelum halamannya ikut tertutup.
            val dompet = nama.dompet[tempat.id] ?: return
            LayarDompet(
                dompet = dompet,
                saldo = saldo.find { it.id == dompet.id }?.saldo ?: 0,
                transaksi = transaksi,
                batas = jumlah,
                nama = nama,
                onKembali = utama::kembali,
                onUbah = { utama.ubahDompet(dompet.id) },
                onPindah = { catat.mulaiBaru(asal = dompet.id) },
                onCocokkan = { utama.cocokkan(dompet.id) },
                onLihat = utama::lihat,
                onMuatLagi = { jumlah += SEKALI_MUAT },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LembarBawah(
    lembar: Lembar,
    nama: Nama,
    aplikasi: BudgetkuApp,
    pemilih: Pemilih,
    utama: UtamaViewModel,
    catat: CatatViewModel,
) {
    val tombol by utama.tombol.keadaan.collectAsStateWithLifecycle()
    val isi by catat.isi.collectAsStateWithLifecycle()
    val judul = when (lembar) {
        is Lembar.Lihat -> nama.judul(lembar.transaksi)
        Lembar.Rincian -> "Catatan dan foto"
        Lembar.BiayaAdmin -> "Biaya admin"
        is Lembar.Cocokkan -> "Cocokkan ${lembar.dompet.nama}"
        is Lembar.Bayar -> judulPengingat(lembar.jadwal.hutang)
        is Lembar.FormDompet -> if (lembar.dompet == null) "Tambah dompet" else "Ubah dompet"
        is Lembar.FormKategori -> if (lembar.kategori == null) "Tambah kategori" else "Ubah kategori"
    }
    ModalBottomSheet(
        onDismissRequest = utama::tutupLembar,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        dragHandle = null,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    judul,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TombolIkon(Ikon.Silang, "Tutup", utama::tutupLembar)
            }
            val berubah = utama.tombol::isianBerubah
            when (lembar) {
                is Lembar.Lihat -> LembarLihat(
                    lembar, nama, tombol, aplikasi.nota::berkas,
                    onHapus = utama::hapusTransaksi,
                    onUbah = { catat.mulaiUbah(lembar.transaksi) },
                    onHutang = {
                        utama.tutupLembar()
                        utama.buka(Tempat.RincianHutang(it))
                    },
                )
                Lembar.Rincian -> isi?.let {
                    fun buka(kamera: Boolean) {
                        val terbuka = if (kamera) pemilih.potret(catat::tambahFoto) else pemilih.pilihFoto(catat::tambahFoto)
                        if (!terbuka) catat.ubahIsi { lama -> lama.copy(pesanFoto = "Aplikasinya tidak ada di HP ini.") }
                    }
                    LembarRincian(
                        it, aplikasi.nota::berkas, catat::ubahIsi,
                        onPotret = { buka(kamera = true) },
                        onGaleri = { buka(kamera = false) },
                        onBuangFoto = catat::buangFoto,
                        onSelesai = utama::tutupLembar,
                    )
                }
                Lembar.BiayaAdmin -> isi?.let { LembarBiayaAdmin(it, catat::ubahIsi, onSelesai = utama::tutupLembar) }
                is Lembar.Cocokkan -> LembarCocokkan(lembar.dompet, tombol, berubah, utama::simpanCocokkan)
                is Lembar.Bayar -> LembarBayar(lembar, nama.dompet.values.toList(), tombol, berubah, utama::simpanBayar)
                is Lembar.FormDompet -> LembarDompet(
                    lembar, tombol, berubah, utama::simpanDompet, utama::arsipkanDompet, utama::hapusDompet,
                )
                is Lembar.FormKategori -> LembarKategori(lembar, tombol, berubah, utama::simpanKategori, utama::arsipkanKategori)
            }
        }
    }
}

@Composable
private fun BarBawah(tempat: Tempat, onPilih: (Tempat) -> Unit, onCatat: () -> Unit) {
    ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        listOf(
            Triple(Tempat.Beranda, Ikon.Beranda, "Beranda"),
            Triple(Tempat.Transaksi, Ikon.Daftar, "Transaksi"),
            null,
            Triple(Tempat.Hutang, Ikon.Orang, "Hutang"),
            Triple(Tempat.Laporan, Ikon.Grafik, "Laporan"),
        ).forEach { tab ->
            if (tab == null) {
                Box(contentAlignment = Alignment.Center) {
                    SmallFloatingActionButton(
                        onClick = onCatat,
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    ) { Icon(Ikon.Tambah, contentDescription = "Catat transaksi") }
                }
            } else {
                val (tujuan, ikon, teks) = tab
                ShortNavigationBarItem(
                    selected = tempat == tujuan,
                    onClick = { onPilih(tujuan) },
                    icon = { Icon(ikon, contentDescription = null) },
                    // Di huruf besar, teksnya boleh sedikit melewati kotaknya daripada terpotong.
                    label = { Text(teks, softWrap = false, overflow = TextOverflow.Visible) },
                )
            }
        }
    }
}
