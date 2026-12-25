package id.budgetku.layar

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Catatan
import id.budgetku.data.Foto
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.PenyimpanNota
import id.budgetku.data.Transaksi
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Kalkulator
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class IsiCatat(
    /** null berarti transaksi baru. */
    val id: Long? = null,
    val jenis: JenisTransaksi = JenisTransaksi.KELUAR,
    /** Angka dan operator persis seperti yang diketik, misalnya "25000+12500". */
    val ketikan: String = "",
    /** true berarti [ketikan] adalah hasil "=", jadi angka berikutnya memulai hitungan baru. */
    val hasilBaru: Boolean = false,
    /** Hitungan yang sudah ditekan "=" beserta hasilnya, terbaru di akhir. */
    val riwayat: List<Pair<String, Long>> = emptyList(),
    /** Kalkulator lengkap sedang terbuka. */
    val kalkulator: Boolean = false,
    val dompetId: Long,
    /** Hanya untuk pindah uang. */
    val dompetTujuanId: Long? = null,
    val biayaAdmin: Long = 0,
    val kategoriId: Long? = null,
    val tanggal: LocalDate,
    val catatan: String = "",
    val takTerduga: Boolean = false,
    val foto: List<Foto> = emptyList(),
    val pesanFoto: String? = null,
    val memuatFoto: Boolean = false,
    /** Id kategori ke jumlah pemakaian, supaya yang paling sering dipakai ada paling depan. */
    val seringDipakai: Map<Long, Int> = emptyMap(),
) {
    /** null berarti hitungannya belum bisa diselesaikan, misalnya dibagi nol. */
    val nominal: Long?
        get() = try {
            Kalkulator.hitung(ketikan)
        } catch (_: InputDitolak) {
            null
        }
}

/** Logika di belakang layar catat. Semua pemeriksaan isian ada di BukuKas, bukan di sini. */
class CatatViewModel(
    private val db: BudgetkuDatabase,
    private val buku: BukuKas,
    private val nota: PenyimpanNota,
    private val utama: UtamaViewModel,
) : ViewModel() {
    /** null berarti tidak ada yang sedang dicatat. */
    private val _isi = MutableStateFlow<IsiCatat?>(null)
    val isi: StateFlow<IsiCatat?> = _isi.asStateFlow()

    val tombol = TombolSimpan(viewModelScope)

    private var tersimpanPada = -JEDA_TEKAN_GANDA

    /** Naik tiap formulir dibuka, supaya foto yang telat selesai tidak masuk ke formulir berikutnya. */
    private var formulir = 0

    /** @param asal diisi untuk pindah uang dari halaman satu dompet. */
    fun mulaiBaru(asal: Long? = null) {
        // Tombol + muncul tepat di bekas tempat tombol Simpan, jadi tekanan keduanya bisa mendarat di sini.
        if (SystemClock.elapsedRealtime() - tersimpanPada < JEDA_TEKAN_GANDA) return
        viewModelScope.launch {
            val dompet = asal ?: utama.dompetTerakhir() ?: return@launch utama.kabari(Kabar("Tambah dompet dulu."))
            buka(
                IsiCatat(
                    jenis = if (asal == null) JenisTransaksi.KELUAR else JenisTransaksi.MUTASI,
                    dompetId = dompet, tanggal = LocalDate.now(), seringDipakai = db.transaksiDao().seringDipakai(),
                )
            )
        }
    }

    fun mulaiUbah(t: Transaksi) {
        viewModelScope.launch {
            buka(
                IsiCatat(
                    id = t.id, jenis = t.jenis, ketikan = t.nominal.toString(), dompetId = t.dompetId,
                    dompetTujuanId = t.dompetTujuanId, biayaAdmin = db.transaksiDao().biayaAdmin(t.id)?.nominal ?: 0,
                    kategoriId = t.kategoriId, tanggal = LocalDate.parse(t.tanggalLokal), catatan = t.catatan,
                    takTerduga = t.takTerduga, foto = db.notaDao().milik(t.id).map { Foto(it.namaFile, it.ukuran) },
                    seringDipakai = db.transaksiDao().seringDipakai(),
                )
            )
        }
    }

    private fun buka(isi: IsiCatat) {
        tombol.siapkan()
        formulir++
        _isi.value = isi
        utama.tutupLembar()
        utama.buka(Tempat.Catat)
    }

    fun ubahIsi(ubah: (IsiCatat) -> IsiCatat) {
        if (tombol.keadaan.value.terkunci) return
        _isi.value = _isi.value?.let(ubah)
        tombol.isianBerubah()
    }

    fun pilihJenis(jenis: JenisTransaksi) =
        ubahIsi { it.copy(jenis = jenis, kategoriId = null, dompetTujuanId = null, biayaAdmin = 0) }

    /** Setelah "=", operator meneruskan hasilnya, sedangkan angka memulai hitungan baru. */
    fun ketik(tuts: String) = ubahIsi {
        val awal = if (it.hasilBaru && (tuts[0].isDigit() || tuts == ",")) "" else it.ketikan
        it.copy(ketikan = Kalkulator.tekan(awal, tuts), hasilBaru = false)
    }

    fun hapusAngka() = ubahIsi { it.copy(ketikan = it.ketikan.dropLast(1), hasilBaru = false) }

    fun kosongkan() = ubahIsi { it.copy(ketikan = "", hasilBaru = false) }

    /** Tombol "=" di kalkulator lengkap. */
    fun hitung() {
        val ketikan = _isi.value?.ketikan ?: return
        if (!Kalkulator.adaHitungan(ketikan)) return
        try {
            val hasil = Kalkulator.hitung(ketikan)
            ubahIsi {
                it.copy(ketikan = jadiKetikan(hasil), hasilBaru = true, riwayat = (it.riwayat + (ketikan to hasil)).takeLast(MAKS_RIWAYAT))
            }
        } catch (galat: InputDitolak) {
            tombol.tolak(galat.message!!)
        }
    }

    /** Melanjutkan hitungan yang sedang menunggu angka, atau menggantikan yang ada di layar. */
    fun pakaiRiwayat(hasil: Long) = ubahIsi {
        val lanjut = Kalkulator.menungguAngka(it.ketikan)
        it.copy(ketikan = (if (lanjut) it.ketikan else "") + jadiKetikan(hasil), hasilBaru = !lanjut)
    }

    private fun jadiKetikan(hasil: Long) = hasil.toString().replace('-', '\u2212')

    /** Foto yang gagal tidak menghalangi transaksinya. */
    fun tambahFoto(sumber: Uri) {
        val formulirIni = formulir
        ubahIsi { it.copy(pesanFoto = null, memuatFoto = true) }
        viewModelScope.launch {
            val hasil = runCatching { nota.simpan(sumber) }
            val pesan = hasil.exceptionOrNull()?.let { if (it is InputDitolak) it.message else throw it }
            if (formulir != formulirIni) return@launch
            _isi.value = _isi.value?.let {
                val foto = (it.foto + listOfNotNull(hasil.getOrNull())).take(BukuKas.MAKS_FOTO)
                it.copy(foto = foto, pesanFoto = pesan, memuatFoto = false)
            }
        }
    }

    fun buangFoto(foto: Foto) = ubahIsi { it.copy(foto = it.foto - foto) }

    fun batal() {
        _isi.value = null
        utama.tutup(Tempat.Catat)
    }

    fun simpan() {
        val isi = _isi.value ?: return
        val pindah = isi.jenis == JenisTransaksi.MUTASI
        tombol.tekan(
            simpan = {
                if (isi.memuatFoto) throw InputDitolak("Fotonya masih diproses. Coba lagi sebentar.")
                val catatan = Catatan(
                    jenis = isi.jenis, nominal = Kalkulator.hitung(isi.ketikan), dompetId = isi.dompetId, tanggal = isi.tanggal,
                    kategoriId = isi.kategoriId, dompetTujuanId = isi.dompetTujuanId, biayaAdmin = isi.biayaAdmin,
                    catatan = isi.catatan, takTerduga = isi.takTerduga, foto = isi.foto,
                )
                val id = isi.id?.also { buku.ubah(it, catatan) } ?: buku.catat(catatan)
                val teks = when {
                    isi.pesanFoto != null -> "Foto gagal disimpan. Transaksi tetap tercatat."
                    pindah -> "Uang dipindahkan."
                    else -> "Tersimpan."
                }
                utama.denganPeringatan(Kabar(teks, "Lihat") { utama.lihat(id) }, isi.dompetId, isi.dompetTujuanId)
            },
            berhasil = { kabar ->
                tersimpanPada = SystemClock.elapsedRealtime()
                batal()
                utama.kabari(kabar)
            },
        )
    }

    private companion object {
        const val JEDA_TEKAN_GANDA = 500L
        const val MAKS_RIWAYAT = 20
    }
}
