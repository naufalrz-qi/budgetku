package id.budgetku.inti

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * File backup yang dikunci password memakai AES-256-GCM. Isinya dikunci per potongan, jadi file besar
 * tidak perlu dimuat utuh ke memori. GCM juga menandai isi yang berubah walau hanya satu bit.
 *
 * Urutan isi file: kepala, lalu berkali-kali (panjang potongan, potongan terkunci). Nomor potongan dan
 * tanda "ini yang terakhir" ikut dikunci, jadi potongan yang hilang, tertukar, atau terpotong ketahuan.
 */
object BerkasTerkunci {
    const val PANJANG_PASSWORD = 8

    private val TANDA = "BUDGETKU".toByteArray()
    private const val FORMAT = 1
    private const val ITERASI = 600_000
    private const val ITERASI_MAKS = 5_000_000
    private const val PANJANG_GARAM = 16
    private const val PANJANG_PEMERIKSA = 16
    private const val PANJANG_AWALAN = 7
    private const val PANJANG_SEGEL = 16
    private const val POTONGAN = 256 * 1024

    private const val RUSAK = "File backup rusak atau bukan dari Arunika Budget. Data di HP tidak diubah."

    /** Yang ditulis ke hasilnya langsung dikunci. Wajib ditutup, karena potongan terakhir ditulis saat itu. */
    fun tulis(keluar: OutputStream, password: String, versiData: Int): OutputStream {
        val garam = acak(PANJANG_GARAM)
        val awalan = acak(PANJANG_AWALAN)
        val (kunci, pemeriksa) = kunciDari(password, garam, ITERASI)
        val kepala = ByteArrayOutputStream().also { isi ->
            DataOutputStream(isi).run {
                write(TANDA)
                writeInt(FORMAT)
                writeInt(versiData)
                writeInt(ITERASI)
                write(garam)
                write(pemeriksa)
                write(awalan)
            }
        }.toByteArray()
        keluar.write(kepala)
        return Penulis(DataOutputStream(keluar), Gembok(kunci, awalan, kepala))
    }

    /** Melempar InputDitolak kalau filenya rusak, terlalu baru, atau password-nya salah. */
    fun buka(masuk: InputStream, password: String, versiMaksimal: Int): InputStream {
        val kepala = ByteArray(TANDA.size + 3 * Int.SIZE_BYTES + PANJANG_GARAM + PANJANG_PEMERIKSA + PANJANG_AWALAN)
        val data = DataInputStream(masuk)
        rusakJikaHabis { data.readFully(kepala) }

        val baca = ByteBuffer.wrap(kepala)
        fun ambil(panjang: Int) = ByteArray(panjang).also(baca::get)
        tolakJika(!ambil(TANDA.size).contentEquals(TANDA)) { RUSAK }
        val format = baca.int
        val versiData = baca.int
        tolakJika(format > FORMAT || versiData > versiMaksimal) {
            "File ini dari versi aplikasi yang lebih baru. Data di HP tidak diubah."
        }
        val iterasi = baca.int
        tolakJika(iterasi !in 1..ITERASI_MAKS) { RUSAK }
        val garam = ambil(PANJANG_GARAM)
        val pemeriksa = ambil(PANJANG_PEMERIKSA)
        val awalan = ambil(PANJANG_AWALAN)

        val (kunci, seharusnya) = kunciDari(password, garam, iterasi)
        tolakJika(!MessageDigest.isEqual(pemeriksa, seharusnya)) { "Password backup salah. Data di HP tidak diubah." }
        return Pembaca(data, Gembok(kunci, awalan, kepala))
    }

    private fun acak(panjang: Int) = ByteArray(panjang).also(SecureRandom()::nextBytes)

    /** Pemeriksa disimpan di kepala file, supaya password salah bisa dibedakan dari file rusak. */
    private fun kunciDari(password: String, garam: ByteArray, iterasi: Int): Pair<SecretKeySpec, ByteArray> {
        val induk = SecretKeySpec(HashRahasia.hitung(password, garam, iterasi), "HmacSHA256")
        fun turunan(nama: String) = Mac.getInstance("HmacSHA256").run {
            init(induk)
            doFinal(nama.toByteArray())
        }
        return SecretKeySpec(turunan("kunci"), "AES") to turunan("pemeriksa").copyOf(PANJANG_PEMERIKSA)
    }

    private fun <T> rusakJikaHabis(baca: () -> T): T = try {
        baca()
    } catch (_: EOFException) {
        throw InputDitolak(RUSAK)
    }

    private class Gembok(private val kunci: SecretKeySpec, private val awalan: ByteArray, private val kepala: ByteArray) {
        private var nomor = 0

        fun kunci(isi: ByteArray, panjang: Int, terakhir: Boolean): ByteArray =
            cipher(Cipher.ENCRYPT_MODE, terakhir).doFinal(isi, 0, panjang)

        fun buka(isi: ByteArray, terakhir: Boolean): ByteArray = cipher(Cipher.DECRYPT_MODE, terakhir).doFinal(isi)

        private fun cipher(arah: Int, terakhir: Boolean): Cipher {
            val sekaliPakai = ByteBuffer.allocate(PANJANG_AWALAN + Int.SIZE_BYTES + 1)
                .put(awalan).putInt(nomor++).put(if (terakhir) 1 else 0).array()
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(arah, kunci, GCMParameterSpec(PANJANG_SEGEL * 8, sekaliPakai))
                updateAAD(kepala)
            }
        }
    }

    private class Penulis(private val keluar: DataOutputStream, private val gembok: Gembok) : OutputStream() {
        private val isi = ByteArray(POTONGAN)
        private var panjang = 0
        private var selesai = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            var dari = off
            while (dari < off + len) {
                if (panjang == POTONGAN) kirim(terakhir = false)
                val muat = minOf(POTONGAN - panjang, off + len - dari)
                b.copyInto(isi, panjang, dari, dari + muat)
                panjang += muat
                dari += muat
            }
        }

        private fun kirim(terakhir: Boolean) {
            val terkunci = gembok.kunci(isi, panjang, terakhir)
            keluar.writeInt(terkunci.size)
            keluar.write(terkunci)
            panjang = 0
        }

        override fun close() {
            if (selesai) return
            selesai = true
            keluar.use { kirim(terakhir = true) }
        }
    }

    private class Pembaca(private val masuk: DataInputStream, private val gembok: Gembok) : InputStream() {
        private var isi = ByteArray(0)
        private var posisi = 0

        /** Panjang potongan berikutnya, atau null kalau filenya sudah habis. */
        private var berikutnya: Int? = bacaPanjang() ?: throw InputDitolak(RUSAK)

        override fun read(): Int {
            val satu = ByteArray(1)
            return if (read(satu, 0, 1) < 0) -1 else satu[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (posisi == isi.size) if (!muatPotongan()) return -1
            val muat = minOf(len, isi.size - posisi)
            isi.copyInto(b, off, posisi, posisi + muat)
            posisi += muat
            return muat
        }

        private fun muatPotongan(): Boolean {
            val terkunci = ByteArray(berikutnya ?: return false)
            rusakJikaHabis { masuk.readFully(terkunci) }
            berikutnya = bacaPanjang()
            isi = try {
                gembok.buka(terkunci, terakhir = berikutnya == null)
            } catch (_: AEADBadTagException) {
                throw InputDitolak(RUSAK)
            }
            posisi = 0
            return true
        }

        private fun bacaPanjang(): Int? {
            val pertama = masuk.read()
            if (pertama < 0) return null
            val panjang = rusakJikaHabis { (pertama shl 24) or (masuk.readUnsignedByte() shl 16) or masuk.readUnsignedShort() }
            tolakJika(panjang !in PANJANG_SEGEL..POTONGAN + PANJANG_SEGEL) { RUSAK }
            return panjang
        }

        override fun close() = masuk.close()
    }
}
