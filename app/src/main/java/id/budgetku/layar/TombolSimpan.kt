package id.budgetku.layar

import androidx.sqlite.SQLiteException
import id.budgetku.inti.InputDitolak
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class KeadaanTombol(
    val terkunci: Boolean = false,
    /** Alasan ditolak, siap ditampilkan di atas tombol. */
    val pesan: String? = null,
)

/**
 * Tombol simpan yang terkunci sejak tekanan pertama, supaya data tidak tersimpan dua kali.
 * Terbuka lagi kalau ditolak. Kalau berhasil tetap terkunci sampai [siapkan] dipanggil oleh
 * formulir berikutnya, karena tekanan kedua bisa datang sebelum formulirnya hilang dari layar.
 */
class TombolSimpan(private val lingkup: CoroutineScope) {
    private val _keadaan = MutableStateFlow(KeadaanTombol())
    val keadaan: StateFlow<KeadaanTombol> = _keadaan.asStateFlow()

    fun siapkan() {
        _keadaan.value = KeadaanTombol()
    }

    /** Pesan lama dibuang begitu pengguna memperbaiki isiannya. */
    fun isianBerubah() {
        if (!_keadaan.value.terkunci) siapkan()
    }

    /** Untuk isian yang sudah ketahuan salah sebelum ada yang disimpan. */
    fun tolak(pesan: String) {
        if (!_keadaan.value.terkunci) _keadaan.value = KeadaanTombol(pesan = pesan)
    }

    fun <T> tekan(simpan: suspend () -> T, berhasil: (T) -> Unit) {
        if (_keadaan.value.terkunci) return
        _keadaan.value = KeadaanTombol(terkunci = true)
        lingkup.launch {
            val hasil = try {
                simpan()
            } catch (galat: Exception) {
                _keadaan.value = KeadaanTombol(pesan = pesanGagal(galat))
                return@launch
            }
            berhasil(hasil)
        }
    }
}

/** Kalimat untuk pengguna. Galat lain dilempar lagi, karena itu kesalahan program. */
fun pesanGagal(galat: Exception): String? = when (galat) {
    is InputDitolak -> galat.message
    is SQLiteException -> "Gagal disimpan. Periksa sisa penyimpanan HP, lalu coba lagi."
    else -> throw galat
}
