package id.budgetku.layar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.ArahKategori
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Dompet
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.SaldoDompet
import id.budgetku.data.SifatKategori
import id.budgetku.data.Transaksi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Satu halaman penuh. Beranda dan Transaksi punya tombol di bar bawah, sisanya dibuka di atasnya. */
sealed interface Tempat {
    data object Mulai : Tempat
    data object Beranda : Tempat
    data object Transaksi : Tempat
    data object Catat : Tempat
    data object Sampah : Tempat
    data object Pengaturan : Tempat
    data object Kategori : Tempat
    data class Dompet(val id: Long) : Tempat
}

/** Lembar yang naik dari bawah, di atas halaman. */
sealed interface Lembar {
    data class Lihat(val transaksi: Transaksi, val biayaAdmin: Long) : Lembar

    /** Tanggal dan catatan untuk transaksi yang sedang dicatat. */
    data object Rincian : Lembar

    /** [dompet] null berarti dompet baru, dengan [nama] dan [jenis] sebagai isian awal. */
    data class FormDompet(
        val dompet: Dompet?,
        val nama: String,
        val jenis: JenisDompet,
        val adaTransaksi: Boolean = false,
    ) : Lembar

    /** [kategori] null berarti kategori baru. */
    data class FormKategori(val kategori: Kategori?, val arah: ArahKategori) : Lembar
}

/** Pesan singkat di bagian bawah layar, boleh dengan satu tombol. */
class Kabar(val teks: String, val tombol: String? = null, val aksi: () -> Unit = {})

/** Navigasi dan semua aksi di luar layar catat. Layar catat punya CatatViewModel sendiri. */
class UtamaViewModel(private val db: BudgetkuDatabase, private val buku: BukuKas) : ViewModel() {

    // ---------- Navigasi ----------

    /** Halaman paling akhir yang tampil. Kosong berarti masih memuat. */
    private val _tumpukan = MutableStateFlow(emptyList<Tempat>())
    val tumpukan: StateFlow<List<Tempat>> = _tumpukan.asStateFlow()

    private val _lembar = MutableStateFlow<Lembar?>(null)
    val lembar: StateFlow<Lembar?> = _lembar.asStateFlow()

    private val _kabar = Channel<Kabar>(Channel.BUFFERED)
    val kabar: Flow<Kabar> = _kabar.receiveAsFlow()

    /** Dipakai semua lembar, karena yang terbuka selalu hanya satu. */
    val tombol = TombolSimpan(viewModelScope)

    init {
        viewModelScope.launch {
            val belumAda = db.dompetDao().pantauSemua().first().isEmpty()
            _tumpukan.value = listOf(if (belumAda) Tempat.Mulai else Tempat.Beranda)
        }
    }

    /** Beranda selalu paling bawah, jadi tombol kembali dari Transaksi menuju ke sana. */
    fun keTab(tab: Tempat) {
        _tumpukan.value = listOf(Tempat.Beranda, tab).distinct()
    }

    /** Ketukan ganda tidak membuka halaman yang sama dua kali. */
    fun buka(tempat: Tempat) {
        if (_tumpukan.value.lastOrNull() != tempat) _tumpukan.value += tempat
    }

    fun kembali() {
        if (_tumpukan.value.size > 1) _tumpukan.value = _tumpukan.value.dropLast(1)
    }

    /** Hanya kembali kalau [tempat] masih tampil, karena pengguna bisa sudah lebih dulu menutupnya. */
    fun tutup(tempat: Tempat) {
        if (_tumpukan.value.lastOrNull() == tempat) kembali()
    }

    fun keHalamanAwal() {
        _tumpukan.value = _tumpukan.value.take(1)
        _lembar.value = null
    }

    fun bukaLembar(lembar: Lembar) {
        tombol.siapkan()
        _lembar.value = lembar
    }

    fun tutupLembar() {
        _lembar.value = null
    }

    fun kabari(kabar: Kabar) {
        _kabar.trySend(kabar)
    }

    // ---------- Data ----------

    /** null berarti masih memuat. */
    val saldo: StateFlow<List<SaldoDompet>?> = db.dompetDao().pantauSaldo().simpanTerakhir()

    val nama: StateFlow<Nama?> = combine(
        db.dompetDao().pantauSemua(), db.kategoriDao().pantauSemua(), db.hutangDao().pantau(),
    ) { dompet, kategori, hutang ->
        Nama(dompet.associateBy { it.id }, kategori.associateBy { it.id }, hutang.associate { it.hutang.id to it.hutang })
    }.simpanTerakhir()

    fun transaksi(
        batas: Int,
        cari: String = "",
        jenis: List<JenisTransaksi> = JenisTransaksi.entries,
        dompetId: Long? = null,
    ): Flow<List<Transaksi>> =
        db.transaksiDao().pantau(cari.trim(), jenis, dompetId, batas).map { daftar -> daftar.map { it.transaksi } }

    fun sampah(): Flow<List<Transaksi>> = db.transaksiDao().pantauDihapus()

    private fun <T> Flow<T>.simpanTerakhir() = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---------- Transaksi ----------

    fun lihat(id: Long) {
        viewModelScope.launch {
            val transaksi = db.transaksiDao().ambil(id) ?: return@launch
            bukaLembar(Lembar.Lihat(transaksi, db.transaksiDao().biayaAdmin(id)?.nominal ?: 0))
        }
    }

    fun hapusTransaksi() {
        val (t, biayaAdmin) = _lembar.value as? Lembar.Lihat ?: return
        simpanLembar {
            buku.hapus(t.id)
            val teks = if (biayaAdmin > 0) "Dihapus bersama biaya adminnya." else "Transaksi dihapus."
            Kabar(denganPeringatan(teks, t.dompetId, t.dompetTujuanId), "Urungkan") { pulihkan(t) }
        }
    }

    fun pulihkan(t: Transaksi) = langsung {
        buku.pulihkan(t.id)
        Kabar(denganPeringatan("Transaksi dipulihkan.", t.dompetId, t.dompetTujuanId))
    }

    /** Aturan PRD: saldo minus diizinkan, tetapi diberi peringatan. */
    suspend fun denganPeringatan(teks: String, vararg dompetId: Long?): String {
        val minus = dompetId.filterNotNull().mapNotNull { db.dompetDao().saldo(it) }.find { it.saldo < 0 } ?: return teks
        return "$teks Saldo ${minus.nama} jadi minus, mungkin ada pemasukan yang belum dicatat."
    }

    // ---------- Dompet ----------

    /** [jenis] null berarti pengguna belum memilih, jadi namanya dibiarkan kosong. */
    fun dompetBaru(jenis: JenisDompet? = null) {
        val usul = when (jenis) {
            JenisDompet.TUNAI -> "Tunai"
            JenisDompet.DIGITAL -> "Dompet digital"
            else -> ""
        }
        val sudahAda = nama.value?.dompet.orEmpty().values.any { it.nama.equals(usul, ignoreCase = true) }
        bukaLembar(Lembar.FormDompet(null, if (sudahAda) "" else usul, jenis ?: JenisDompet.BANK))
    }

    fun ubahDompet(id: Long) {
        viewModelScope.launch {
            val d = db.dompetDao().ambil(id) ?: return@launch
            bukaLembar(Lembar.FormDompet(d, d.nama, d.jenis, adaTransaksi = db.dompetDao().jumlahTransaksi(id) > 0))
        }
    }

    fun simpanDompet(nama: String, jenis: JenisDompet, saldoAwal: Long) {
        val lama = (_lembar.value as? Lembar.FormDompet ?: return).dompet
        simpanLembar {
            if (lama == null) buku.tambahDompet(nama, jenis, saldoAwal) else buku.ubahDompet(lama.id, nama, jenis, saldoAwal)
            Kabar(denganPeringatan("Dompet tersimpan.", lama?.id))
        }
    }

    fun arsipkanDompet() {
        val d = (_lembar.value as? Lembar.FormDompet)?.dompet ?: return
        simpanLembar {
            buku.arsipkanDompet(d.id, !d.diarsipkan)
            if (!d.diarsipkan) tutup(Tempat.Dompet(d.id))
            Kabar(if (d.diarsipkan) "Dompet diaktifkan." else "Dompet diarsipkan. Aktifkan lagi lewat Pengaturan.")
        }
    }

    fun aktifkanDompet(id: Long) = langsung {
        buku.arsipkanDompet(id, false)
        Kabar("Dompet diaktifkan.")
    }

    fun hapusDompet() {
        val d = (_lembar.value as? Lembar.FormDompet)?.dompet ?: return
        simpanLembar {
            buku.hapusDompet(d.id)
            tutup(Tempat.Dompet(d.id))
            Kabar("Dompet dihapus.")
        }
    }

    // ---------- Kategori ----------

    fun simpanKategori(nama: String, sifat: SifatKategori?) {
        val form = _lembar.value as? Lembar.FormKategori ?: return
        simpanLembar {
            if (form.kategori == null) buku.tambahKategori(nama, form.arah, sifat)
            else buku.ubahKategori(form.kategori.id, nama, sifat)
            Kabar("Kategori tersimpan.")
        }
    }

    fun arsipkanKategori() {
        val k = (_lembar.value as? Lembar.FormKategori)?.kategori ?: return
        simpanLembar {
            buku.arsipkanKategori(k.id, !k.diarsipkan)
            Kabar(if (k.diarsipkan) "Kategori diaktifkan." else "Kategori diarsipkan.")
        }
    }

    // ---------- Pembantu ----------

    /** Untuk tombol di dalam lembar. Kalau ditolak, lembarnya tetap terbuka dan menampilkan alasannya. */
    private fun simpanLembar(simpan: suspend () -> Kabar) = tombol.tekan(simpan) { kabar ->
        tutupLembar()
        kabari(kabar)
    }

    /** Untuk tombol di luar lembar. Kalau ditolak, alasannya muncul di bagian bawah layar. */
    private fun langsung(simpan: suspend () -> Kabar) {
        viewModelScope.launch {
            kabari(
                try {
                    simpan()
                } catch (galat: Exception) {
                    Kabar(pesanGagal(galat).orEmpty())
                }
            )
        }
    }
}
