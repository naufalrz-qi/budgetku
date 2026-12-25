package id.budgetku.layar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.budgetku.inti.GagalMenyimpan
import id.budgetku.inti.HasilCoba
import id.budgetku.inti.KodePemulihan
import id.budgetku.inti.KunciAplikasi
import id.budgetku.inti.PANJANG_PIN
import id.budgetku.inti.Sesi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Langkah { MEMUAT, PIN_BARU, ULANGI_PIN, CATAT_KODE, MASUK_PIN, MASUK_KODE }

data class KeadaanKunci(
    val langkah: Langkah = Langkah.MEMUAT,
    /** PIN atau kode yang sedang diketik. */
    val isi: String = "",
    val pesan: String? = null,
    /** true berarti [pesan] adalah kabar baik, bukan kesalahan. */
    val baik: Boolean = false,
    /** Kode pemulihan yang baru dibuat, hanya terisi di langkah CATAT_KODE. */
    val kodeBaru: String = "",
    val tungguDetik: Long = 0,
    val sibuk: Boolean = false,
)

/**
 * Logika di belakang layar kunci, seperti View di Django. Tampilannya ada di LayarKunci.kt.
 *
 * @param gantiPin terisi berarti dipakai dari Pengaturan: PIN lama tetap diminta, lalu lanjut membuat PIN baru.
 *   Fungsinya dipanggil setelah PIN baru tersimpan.
 */
class KunciViewModel(
    private val kunci: KunciAplikasi,
    private val sesi: Sesi,
    private val catat: (aksi: String) -> Unit,
    private val gantiPin: (() -> Unit)? = null,
) : ViewModel() {
    private val _keadaan = MutableStateFlow(KeadaanKunci())
    val keadaan: StateFlow<KeadaanKunci> = _keadaan.asStateFlow()

    private var pinBaru = ""
    private var hitungMundur: Job? = null

    init {
        // Berjalan saat aplikasi dibuka, dan setiap kali aplikasi terkunci lagi.
        viewModelScope.launch {
            sesi.terbuka.collect { terbuka -> if (!terbuka || gantiPin != null) mulaiDariAwal() }
        }
    }

    fun mulaiDariAwal() {
        pinBaru = ""
        hitungMundur?.cancel()
        _keadaan.value = KeadaanKunci()
        viewModelScope.launch {
            val ada = withContext(Dispatchers.IO) { kunci.sudahDipasang() }
            _keadaan.value = KeadaanKunci(langkah = if (ada) Langkah.MASUK_PIN else Langkah.PIN_BARU)
            if (ada) mulaiHitungMundur()
        }
    }

    fun ketik(angka: Char) {
        val kini = _keadaan.value
        if (kini.sibuk || kini.tungguDetik > 0 || kini.isi.length >= PANJANG_PIN) return
        val isi = kini.isi + angka
        _keadaan.value = kini.copy(isi = isi, pesan = null)
        if (isi.length == PANJANG_PIN) pinLengkap(isi)
    }

    fun hapus() {
        val kini = _keadaan.value
        if (!kini.sibuk) _keadaan.value = kini.copy(isi = kini.isi.dropLast(1))
    }

    private fun pinLengkap(pin: String) {
        when (_keadaan.value.langkah) {
            Langkah.PIN_BARU -> {
                pinBaru = pin
                _keadaan.value = KeadaanKunci(Langkah.ULANGI_PIN)
            }
            Langkah.ULANGI_PIN -> {
                if (pin == pinBaru) {
                    _keadaan.value = KeadaanKunci(Langkah.CATAT_KODE, kodeBaru = KodePemulihan.buat())
                } else {
                    pinBaru = ""
                    _keadaan.value = KeadaanKunci(Langkah.PIN_BARU, pesan = "PIN tidak sama. Buat lagi dari awal.")
                }
            }
            Langkah.MASUK_PIN -> coba({ kunci.cobaPin(pin) }) {
                if (gantiPin == null) sesi.buka() else _keadaan.value = KeadaanKunci(Langkah.PIN_BARU)
            }
            else -> Unit
        }
    }

    /** @param tulis menaruh kodenya di luar aplikasi, misalnya ke file. Kegagalannya cukup diberitahukan. */
    fun salinKode(kabar: String, tulis: () -> Unit) {
        viewModelScope.launch {
            // Kodenya batal dipakai kalau aplikasi terkunci lagi selama pengguna memilih tempat simpan.
            if (_keadaan.value.langkah != Langkah.CATAT_KODE) return@launch
            val berhasil = withContext(Dispatchers.IO) { runCatching(tulis) }.isSuccess
            val kini = _keadaan.value
            if (kini.langkah == Langkah.CATAT_KODE) _keadaan.value = kini.copy(pesan = if (berhasil) kabar else "Gagal. Coba cara lain untuk menyimpan kodenya.", baik = berhasil)
        }
    }

    /**
     * PIN baru disimpan setelah kode pemulihan dicatat. Kalau aplikasi ditutup sebelum itu,
     * tidak ada PIN setengah jadi yang kodenya tidak pernah dilihat pengguna.
     */
    fun kodeTersimpan() {
        val kini = _keadaan.value
        if (kini.sibuk || kini.langkah != Langkah.CATAT_KODE) return
        _keadaan.value = kini.copy(sibuk = true)
        viewModelScope.launch {
            try {
                val aksi = withContext(Dispatchers.Default) {
                    val sudahAda = kunci.sudahDipasang()
                    kunci.pasang(pinBaru, kini.kodeBaru)
                    if (sudahAda) "GANTI_PIN" else "BUAT_PIN"
                }
                pinBaru = ""
                catat(aksi)
                _keadaan.value = KeadaanKunci()
                if (gantiPin == null) sesi.buka() else gantiPin()
            } catch (galat: GagalMenyimpan) {
                _keadaan.value = kini.copy(pesan = galat.message, baik = false)
            }
        }
    }

    fun sidikJariBerhasil() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { kunci.catatBerhasil() }
                hitungMundur?.cancel()
                sesi.buka()
            } catch (galat: GagalMenyimpan) {
                _keadaan.value = _keadaan.value.copy(pesan = galat.message)
            }
        }
    }

    fun lupaPin() {
        val kini = _keadaan.value
        if (!kini.sibuk) _keadaan.value = KeadaanKunci(Langkah.MASUK_KODE, tungguDetik = kini.tungguDetik)
    }

    fun ubahKode(teks: String) {
        val kini = _keadaan.value
        if (!kini.sibuk) _keadaan.value = kini.copy(isi = KodePemulihan.rapikan(teks).take(KodePemulihan.PANJANG), pesan = null)
    }

    fun kirimKode() {
        val kini = _keadaan.value
        if (kini.sibuk || kini.tungguDetik > 0) return
        if (kini.isi.length < KodePemulihan.PANJANG) {
            _keadaan.value = kini.copy(pesan = "Kode pemulihan berisi ${KodePemulihan.PANJANG} karakter.")
            return
        }
        coba({ kunci.cobaKode(kini.isi) }) {
            _keadaan.value = KeadaanKunci(Langkah.PIN_BARU, pesan = "Kode benar. Sekarang buat PIN baru.", baik = true)
        }
    }

    private fun coba(periksa: () -> HasilCoba, kalauBenar: () -> Unit) {
        val awal = _keadaan.value
        val yangSalah = if (awal.langkah == Langkah.MASUK_KODE) "Kode" else "PIN"
        _keadaan.value = awal.copy(sibuk = true)
        viewModelScope.launch {
            // Hash sengaja lambat, jadi dihitung di luar jalur tampilan agar layar tidak macet.
            val hasil = try {
                withContext(Dispatchers.Default) { periksa() }
            } catch (galat: GagalMenyimpan) {
                _keadaan.value = awal.copy(isi = "", pesan = galat.message)
                return@launch
            }
            when (hasil) {
                HasilCoba.Benar -> kalauBenar()
                is HasilCoba.Salah -> _keadaan.value = awal.copy(
                    isi = "",
                    pesan = "$yangSalah salah. Sisa percobaan: ${hasil.sisaPercobaan}.",
                )
                is HasilCoba.Tunggu -> {
                    _keadaan.value = awal.copy(isi = "", pesan = null)
                    mulaiHitungMundur()
                }
            }
        }
    }

    /**
     * Sisa waktu selalu dibaca ulang dari [KunciAplikasi], bukan dikurangi sendiri.
     * Saat HP tertidur, penghitung di layar ikut berhenti sedangkan waktu sebenarnya jalan terus.
     */
    private fun mulaiHitungMundur() {
        hitungMundur?.cancel()
        hitungMundur = viewModelScope.launch {
            do {
                val sisa = kunci.sisaTunggu()
                _keadaan.value = _keadaan.value.copy(tungguDetik = (sisa + 999) / 1000)
                delay(sisa.coerceAtMost(1000))
            } while (sisa > 0)
        }
    }
}
