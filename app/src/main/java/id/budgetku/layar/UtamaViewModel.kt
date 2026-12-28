package id.budgetku.layar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.ArahKategori
import id.budgetku.data.BahanRencana
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.HutangRingkas
import id.budgetku.data.JadwalBerikut
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.KelompokKategori
import id.budgetku.data.KunciAtur
import id.budgetku.data.Ringkasan
import id.budgetku.data.SaldoDompet
import id.budgetku.data.SetelanBudget
import id.budgetku.data.SifatKategori
import id.budgetku.data.TingkatAlert
import id.budgetku.data.Transaksi
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Periode
import id.budgetku.inti.Rupiah
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Satu halaman penuh. Yang punya tombol di bar bawah ada di [TAB], sisanya dibuka di atasnya. */
sealed interface Tempat {
    data object Mulai : Tempat
    data object Beranda : Tempat
    data object Transaksi : Tempat
    data object Hutang : Tempat
    data object Laporan : Tempat
    data object Catat : Tempat
    data object Sampah : Tempat
    data object Pengaturan : Tempat
    data object Kategori : Tempat
    data object Budget : Tempat
    data object Rencana : Tempat
    data object Backup : Tempat
    data object Aktivitas : Tempat
    data object GantiPin : Tempat
    data object FormHutang : Tempat
    data class Dompet(val id: Long) : Tempat
    data class RincianHutang(val id: Long) : Tempat

    /** Isi satu baris kategori di Laporan. [dompetId] null berarti semua dompet. */
    data class IsiKategori(val id: Long, val rentang: Periode, val dompetId: Long?) : Tempat
}

val TAB = listOf(Tempat.Beranda, Tempat.Transaksi, Tempat.Hutang, Tempat.Laporan)

/** Lembar yang naik dari bawah, di atas halaman. */
sealed interface Lembar {
    data class Lihat(val transaksi: Transaksi, val biayaAdmin: Long, val foto: List<String>) : Lembar

    /** Catatan, tanda tak terduga, dan foto untuk transaksi yang sedang dicatat. */
    data object Rincian : Lembar

    /** Biaya admin yang tidak ada di pilihan. */
    data object BiayaAdmin : Lembar

    data class Cocokkan(val dompet: SaldoDompet) : Lembar

    /** @param dompetId dompet yang langsung terpilih. */
    data class Bayar(val jadwal: JadwalBerikut, val sisaHutang: Long, val dompetId: Long) : Lembar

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

/** Tabel yang memengaruhi angka di Beranda, Rencana, dan Laporan. */
val TABEL_HITUNGAN = arrayOf("dompet", "transaksi", "kategori", "budget", "hutang", "jadwal_hutang", "pengaturan")

/** Satu baris di daftar hutang. [berikut] null berarti sudah lunas. */
data class BarisHutang(val ringkas: HutangRingkas, val berikut: JadwalBerikut?)

/**
 * Pesan singkat di bagian bawah layar, boleh dengan satu tombol.
 *
 * @param tingkat terisi kalau isinya juga peringatan, supaya warnanya beda dari kabar biasa.
 */
data class Kabar(
    val teks: String,
    val tombol: String? = null,
    val tingkat: TingkatAlert? = null,
    val aksi: () -> Unit = {},
)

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

    /** Setelah restore, halaman yang tadinya terbuka bisa menunjuk ke data yang sudah tidak ada. */
    fun mulaiLagi() {
        _tumpukan.value = listOf(Tempat.Beranda)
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

    /** Tidak dibatasi jumlahnya, supaya totalnya sama dengan yang tertulis di Laporan. */
    fun isiKategori(k: Tempat.IsiKategori): Flow<List<Transaksi>> = db.transaksiDao().pantau(
        dompetId = k.dompetId, batas = Int.MAX_VALUE, kategoriId = k.id, awal = k.rentang.awal.toString(), akhir = k.rentang.akhir.toString(),
    ).map { daftar -> daftar.map { it.transaksi } }

    fun sampah(): Flow<List<Transaksi>> = db.transaksiDao().pantauDihapus()

    fun hutangDihapus(): Flow<List<Hutang>> = db.hutangDao().pantauDihapus()

    val sensor: StateFlow<Boolean?> = db.pengaturanDao().pantau(KunciAtur.SENSOR).map { it == "1" }.simpanTerakhir()

    /** Dihitung ulang setiap kali salah satu tabelnya berubah, dan setiap kali aplikasi ditampilkan lagi. */
    val ringkasan: StateFlow<Ringkasan?> =
        db.invalidationTracker.createFlow(*TABEL_HITUNGAN).conflate().map { buku.ringkasan() }.simpanTerakhir()

    val bahanRencana: StateFlow<BahanRencana?> =
        db.invalidationTracker.createFlow(*TABEL_HITUNGAN).conflate().map { buku.bahanRencana() }.simpanTerakhir()

    val setelanBudget: Flow<SetelanBudget?> =
        db.invalidationTracker.createFlow("budget", "pengaturan").map { buku.setelanBudget() }

    val hutang: StateFlow<List<BarisHutang>?> = db.hutangDao().pantau().map { daftar ->
        val berikut = buku.jadwalBerikut().associateBy { it.hutang.id }
        daftar.map { BarisHutang(it, berikut[it.hutang.id]) }
    }.simpanTerakhir()

    fun jadwalHutang(id: Long) = db.hutangDao().pantauJadwal(id)

    fun riwayatHutang(id: Long) = db.transaksiDao().pantauMilikHutang(id)

    fun aktivitas() = db.logDao().pantau()

    /** Dompet yang terakhir dipakai belanja, supaya mencatat cukup beberapa ketukan. null berarti belum ada dompet. */
    suspend fun dompetTerakhir(): Long? {
        val aktif = db.dompetDao().pantauSemua().first().filter { !it.diarsipkan }.map { it.id }
        val terakhir = db.transaksiDao().pantau(jenis = listOf(JenisTransaksi.KELUAR), batas = 1).first().firstOrNull()
        return terakhir?.transaksi?.dompetId?.takeIf { it in aktif } ?: aktif.firstOrNull()
    }

    private fun <T> Flow<T>.simpanTerakhir() = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---------- Transaksi ----------

    fun lihat(id: Long) {
        viewModelScope.launch {
            val transaksi = db.transaksiDao().ambil(id) ?: return@launch
            bukaLembar(
                Lembar.Lihat(transaksi, db.transaksiDao().biayaAdmin(id)?.nominal ?: 0, db.notaDao().milik(id).map { it.namaFile })
            )
        }
    }

    fun hapusTransaksi() {
        val (t, biayaAdmin) = _lembar.value as? Lembar.Lihat ?: return
        simpanLembar {
            buku.hapus(t.id)
            val teks = if (biayaAdmin > 0) "Dihapus bersama biaya adminnya." else "Transaksi dihapus."
            denganPeringatan(Kabar(teks, "Urungkan") { pulihkan(t.id) }, t.dompetId, t.dompetTujuanId)
        }
    }

    fun pulihkan(id: Long) = langsung {
        val t = db.transaksiDao().ambil(id)
        buku.pulihkan(id)
        denganPeringatan(Kabar("Transaksi dipulihkan."), t?.dompetId, t?.dompetTujuanId)
    }

    /** Aturan PRD: saldo minus diizinkan dengan peringatan, dan alert budget muncul satu kali per tingkat. */
    suspend fun denganPeringatan(kabar: Kabar, vararg dompetId: Long?): Kabar {
        val alert = buku.alertBaru().sortedByDescending { it.tingkat }.take(2)
        val minus = dompetId.filterNotNull().mapNotNull { db.dompetDao().saldo(it) }.find { it.saldo < 0 }
            ?.let { "Saldo ${it.nama} jadi minus, mungkin ada pemasukan yang belum dicatat." }
        return kabar.copy(
            teks = (listOf(kabar.teks) + alert.map { "${it.kalimat}." } + listOfNotNull(minus)).joinToString(" "),
            tingkat = alert.firstOrNull()?.tingkat ?: if (minus != null) TingkatAlert.KUNING else null,
        )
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
            denganPeringatan(Kabar("Dompet tersimpan."), lama?.id)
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

    fun cocokkan(dompetId: Long) {
        saldo.value?.find { it.id == dompetId }?.let { bukaLembar(Lembar.Cocokkan(it)) }
    }

    /** @param saldoAsli null berarti belum diisi, yang berbeda dari Rp0. */
    fun simpanCocokkan(saldoAsli: Long?) {
        val dompet = (_lembar.value as? Lembar.Cocokkan ?: return).dompet
        simpanLembar {
            val selisih = buku.cocokkanSaldo(dompet.id, saldoAsli ?: throw InputDitolak("Isi saldo aslinya dulu."))
            Kabar(if (selisih == 0L) "Saldo sudah cocok." else "Penyesuaian ${Rupiah.tulis(selisih)} dicatat.")
        }
    }

    // ---------- Hutang ----------

    fun bayar(id: Long) {
        viewModelScope.launch {
            val jadwal = buku.jadwalBerikut().find { it.hutang.id == id } ?: return@launch
            val sisa = db.hutangDao().ambil(id)?.sisa ?: return@launch
            bukaLembar(Lembar.Bayar(jadwal, sisa, dompetTerakhir() ?: return@launch kabari(Kabar("Tambah dompet dulu."))))
        }
    }

    fun simpanBayar(nominal: Long, dompetId: Long, bungaDanDenda: Long) {
        val hutang = (_lembar.value as? Lembar.Bayar ?: return).jadwal.hutang
        simpanLembar {
            buku.bayarHutang(hutang.id, nominal, dompetId, bungaDanDenda)
            val sisa = db.hutangDao().ambil(hutang.id)?.sisa ?: 0
            denganPeringatan(Kabar(if (sisa == 0L) "Lunas." else "Tersimpan. Sisanya ${Rupiah.tulis(sisa)}."), dompetId)
        }
    }

    fun hapusHutang(id: Long) = langsung {
        buku.hapusHutang(id)
        tutup(Tempat.RincianHutang(id))
        Kabar("Hutang dihapus.", "Urungkan") { pulihkanHutang(id) }
    }

    fun pulihkanHutang(id: Long) = langsung {
        buku.pulihkanHutang(id)
        Kabar("Hutang dipulihkan.")
    }

    // ---------- Pengaturan ----------

    fun aturSensor(nyala: Boolean) {
        viewModelScope.launch { buku.aturSensor(nyala) }
    }

    // ---------- Kategori ----------

    fun simpanKategori(nama: String, sifat: SifatKategori?, kelompok: KelompokKategori?) {
        val form = _lembar.value as? Lembar.FormKategori ?: return
        simpanLembar {
            if (form.kategori == null) buku.tambahKategori(nama, form.arah, sifat, kelompok)
            else buku.ubahKategori(form.kategori.id, nama, sifat, kelompok)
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
