package id.budgetku.inti

import java.security.SecureRandom

/** Kode 12 karakter untuk membuat PIN baru saat PIN lama terlupa. */
object KodePemulihan {
    const val PANJANG = 12

    // Tanpa I, L, O, 0, dan 1 karena mudah tertukar saat ditulis tangan.
    private const val HURUF = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun buat(): String {
        val acak = SecureRandom()
        return buildString { repeat(PANJANG) { append(HURUF[acak.nextInt(HURUF.length)]) } }
    }

    /** ABCDEFGHJKMN menjadi ABCD-EFGH-JKMN supaya mudah dicatat. */
    fun tampil(kode: String): String = rapikan(kode).chunked(4).joinToString("-")

    /** Isi file .txt dan pesan yang dibagikan, supaya masih jelas kode apa ini waktu ditemukan setahun lagi. */
    fun berkas(kode: String, dibuat: String): String =
        "Kode pemulihan Arunika Budget\n${tampil(kode)}\n\nUntuk membuat PIN baru kalau lupa PIN.\nDibuat $dibuat. Kode yang lebih lama tidak berlaku lagi.\n"

    /** Huruf kecil, spasi, dan tanda hubung yang diketik pengguna diabaikan. */
    fun rapikan(ketikan: String): String = ketikan.uppercase().filter { it.isLetterOrDigit() }
}
