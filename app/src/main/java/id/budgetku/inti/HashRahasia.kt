package id.budgetku.inti

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Mengubah PIN atau kode pemulihan menjadi hash (hasil acak satu arah).
 *
 * - Garam (salt) acak membuat dua PIN yang sama menghasilkan hash yang berbeda.
 * - PBKDF2 sengaja dibuat lambat agar menebak satu per satu memakan waktu lama.
 *
 * Format simpan: algoritma$jumlahIterasi$garam$hash. Jumlah iterasi ikut disimpan
 * supaya bisa dinaikkan nanti tanpa merusak PIN lama.
 */
object HashRahasia {
    private const val NAMA = "pbkdf2-sha256"
    private const val ITERASI = 150_000
    private const val PANJANG_BIT = 256

    fun buat(rahasia: String): String {
        val garam = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hitung(rahasia, garam, ITERASI)
        val kode = Base64.getEncoder()
        return listOf(NAMA, ITERASI, kode.encodeToString(garam), kode.encodeToString(hash)).joinToString("$")
    }

    fun cocok(rahasia: String, tersimpan: String): Boolean {
        val bagian = tersimpan.split("$")
        if (bagian.size != 4 || bagian[0] != NAMA) return false
        val iterasi = bagian[1].toIntOrNull() ?: return false
        val garam = Base64.getDecoder().decode(bagian[2])
        val hash = Base64.getDecoder().decode(bagian[3])
        // isEqual memakai waktu yang sama untuk benar atau salah, jadi tidak membocorkan petunjuk.
        return MessageDigest.isEqual(hash, hitung(rahasia, garam, iterasi))
    }

    /** Dipakai juga untuk membuat kunci file backup dari password. */
    internal fun hitung(rahasia: String, garam: ByteArray, iterasi: Int): ByteArray {
        val spek = PBEKeySpec(rahasia.toCharArray(), garam, iterasi, PANJANG_BIT)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spek).encoded
        } finally {
            spek.clearPassword()
        }
    }
}
