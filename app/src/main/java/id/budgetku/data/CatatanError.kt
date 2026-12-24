package id.budgetku.data

import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Error yang membuat aplikasi tertutup, disimpan di file lokal. Hanya jenis error dan letaknya di kode.
 * Pesannya dibuang, karena bisa memuat nominal atau nama.
 */
class CatatanError(private val berkas: File) {
    fun pasang(versi: String) {
        val bawaan = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { jalur, galat ->
            runCatching { tulis(versi, galat) }
            bawaan?.uncaughtException(jalur, galat)
        }
    }

    fun tulis(versi: String, galat: Throwable) {
        val penyebab = generateSequence(galat) { it.cause }.take(5).joinToString("\n") { g ->
            g.javaClass.name + g.stackTrace.take(25).joinToString("") { "\n  $it" }
        }
        val baru = "${LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)} versi $versi\n$penyebab\n\n"
        berkas.writeText((baca() + baru).takeLast(PANJANG_MAKS))
    }

    fun baca(): String = if (berkas.exists()) berkas.readText() else ""

    private companion object {
        const val PANJANG_MAKS = 50_000
    }
}
