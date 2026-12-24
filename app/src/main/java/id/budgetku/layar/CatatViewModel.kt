package id.budgetku.layar

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Catatan
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Transaksi
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class IsiCatat(
    /** null berarti transaksi baru. */
    val id: Long? = null,
    val jenis: JenisTransaksi = JenisTransaksi.KELUAR,
    val nominal: Long = 0,
    val dompetId: Long,
    val kategoriId: Long? = null,
    val tanggal: LocalDate,
    val catatan: String = "",
    val takTerduga: Boolean = false,
    /** Id kategori ke jumlah pemakaian, supaya yang paling sering dipakai ada paling depan. */
    val seringDipakai: Map<Long, Int> = emptyMap(),
)

/** Logika di belakang layar catat. Semua pemeriksaan isian ada di BukuKas, bukan di sini. */
class CatatViewModel(
    private val db: BudgetkuDatabase,
    private val buku: BukuKas,
    private val utama: UtamaViewModel,
) : ViewModel() {
    /** null berarti tidak ada yang sedang dicatat. */
    private val _isi = MutableStateFlow<IsiCatat?>(null)
    val isi: StateFlow<IsiCatat?> = _isi.asStateFlow()

    val tombol = TombolSimpan(viewModelScope)

    private var tersimpanPada = -JEDA_TEKAN_GANDA

    fun mulaiBaru() {
        // Tombol + muncul tepat di bekas tempat tombol Simpan, jadi tekanan keduanya bisa mendarat di sini.
        if (SystemClock.elapsedRealtime() - tersimpanPada < JEDA_TEKAN_GANDA) return
        viewModelScope.launch {
            val dompet = db.dompetDao().pantauSemua().first().filter { !it.diarsipkan }
            if (dompet.isEmpty()) return@launch utama.kabari(Kabar("Tambah dompet dulu."))
            // Dompet yang terakhir dipakai belanja langsung terpilih, supaya mencatat cukup beberapa ketukan.
            val terakhir = db.transaksiDao().pantau(jenis = listOf(JenisTransaksi.KELUAR), batas = 1).first().firstOrNull()
            val terpilih = dompet.find { it.id == terakhir?.transaksi?.dompetId } ?: dompet.first()
            buka(IsiCatat(dompetId = terpilih.id, tanggal = LocalDate.now(), seringDipakai = seringDipakai()))
        }
    }

    fun mulaiUbah(t: Transaksi) {
        viewModelScope.launch {
            buka(
                IsiCatat(
                    id = t.id, jenis = t.jenis, nominal = t.nominal, dompetId = t.dompetId, kategoriId = t.kategoriId,
                    tanggal = LocalDate.parse(t.tanggalLokal), catatan = t.catatan, takTerduga = t.takTerduga,
                    seringDipakai = seringDipakai(),
                )
            )
        }
    }

    private fun buka(isi: IsiCatat) {
        tombol.siapkan()
        _isi.value = isi
        utama.tutupLembar()
        utama.buka(Tempat.Catat)
    }

    private suspend fun seringDipakai(): Map<Long, Int> =
        listOf(JenisTransaksi.KELUAR, JenisTransaksi.MASUK)
            .flatMap { db.transaksiDao().totalPerKategori(it, awal = "0000-01-01", akhir = "9999-12-31") }
            .associate { it.id to it.kali }

    fun ubahIsi(ubah: (IsiCatat) -> IsiCatat) {
        if (tombol.keadaan.value.terkunci) return
        _isi.value = _isi.value?.let(ubah)
        tombol.isianBerubah()
    }

    /** @param tombol satu tuts, "0" sampai "9" atau "000". */
    fun ketik(tombol: String) = ubahIsi { isi ->
        val baru = "${isi.nominal}$tombol".toLong()
        if (baru > NOMINAL_MAKSIMAL) isi else isi.copy(nominal = baru)
    }

    fun hapusAngka() = ubahIsi { it.copy(nominal = it.nominal / 10) }

    fun batal() {
        _isi.value = null
        utama.tutup(Tempat.Catat)
    }

    fun simpan() {
        val isi = _isi.value ?: return
        val catatan = Catatan(
            jenis = isi.jenis, nominal = isi.nominal, dompetId = isi.dompetId, tanggal = isi.tanggal,
            kategoriId = isi.kategoriId, catatan = isi.catatan, takTerduga = isi.takTerduga,
        )
        tombol.tekan(
            simpan = {
                if (isi.id == null) {
                    val id = buku.catat(catatan)
                    Kabar(utama.denganPeringatan("Tersimpan.", isi.dompetId), "Lihat") { utama.lihat(id) }
                } else {
                    buku.ubah(isi.id, catatan)
                    Kabar(utama.denganPeringatan("Tersimpan.", isi.dompetId))
                }
            },
            berhasil = { kabar ->
                tersimpanPada = SystemClock.elapsedRealtime()
                batal()
                utama.kabari(kabar)
            },
        )
    }

    private companion object {
        /** 12 angka, sama dengan batas Kalkulator. */
        const val NOMINAL_MAKSIMAL = 999_999_999_999
        const val JEDA_TEKAN_GANDA = 500L
    }
}
