package id.budgetku.inti

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Menyimpan apakah aplikasi sedang terbuka atau terkunci. Hanya ada di memori,
 * jadi aplikasi yang ditutup paksa selalu mulai dalam keadaan terkunci.
 */
class Sesi(private val batasMilidetik: Long = 60_000) {
    private val _terbuka = MutableStateFlow(false)
    val terbuka: StateFlow<Boolean> = _terbuka.asStateFlow()

    private var pergiPada: Long? = null

    fun buka() {
        _terbuka.value = true
    }

    fun kunci() {
        _terbuka.value = false
    }

    /** Aplikasi pindah ke latar belakang. */
    fun pergi(kini: Long) {
        pergiPada = kini
    }

    /** Aplikasi tampil lagi. Terkunci kalau perginya 1 menit atau lebih. */
    fun kembali(kini: Long) {
        val sejak = pergiPada ?: return
        pergiPada = null
        if (kini - sejak >= batasMilidetik) kunci()
    }
}
