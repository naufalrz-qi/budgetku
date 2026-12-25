package id.budgetku.inti

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BerkasTerkunciTest {
    private val rusak = "File backup rusak atau bukan dari Arunika Budget. Data di HP tidak diubah."

    private fun kunci(isi: ByteArray, versi: Int = 2) = ByteArrayOutputStream().also { keluar ->
        BerkasTerkunci.tulis(keluar, "rahasia123", versi).use { it.write(isi) }
    }.toByteArray()

    private fun buka(berkas: ByteArray, password: String = "rahasia123") =
        BerkasTerkunci.buka(ByteArrayInputStream(berkas), password, versiMaksimal = 2).use { it.readBytes() }

    private fun pesan(berkas: ByteArray, password: String = "rahasia123") =
        assertThrows(InputDitolak::class.java) { buka(berkas, password) }.message

    /** Letak tiap potongan: mulai dan akhirnya, termasuk 4 byte panjangnya. */
    private fun potongan(berkas: ByteArray, panjangKepala: Int): List<IntRange> = buildList {
        var mulai = panjangKepala
        while (mulai < berkas.size) {
            val akhir = mulai + 4 + ByteBuffer.wrap(berkas, mulai, 4).int
            add(mulai until akhir)
            mulai = akhir
        }
    }

    @Test
    fun `isi kembali utuh di semua ukuran`() {
        // 262.144 = satu potongan penuh. Batas seperti ini yang paling gampang salah.
        listOf(0, 1, 262_143, 262_144, 262_145, 700_000).forEach { ukuran ->
            val isi = Random(ukuran).nextBytes(ukuran)
            assertArrayEquals("ukuran $ukuran", isi, buka(kunci(isi)))
        }
    }

    @Test
    fun `password salah dan isi rahasia tidak terbaca`() {
        val berkas = kunci("Gaji Rp5.000.000".toByteArray())
        assertEquals("Password backup salah. Data di HP tidak diubah.", pesan(berkas, "rahasia124"))
        assertFalse(String(berkas, Charsets.ISO_8859_1).contains("Gaji"))
    }

    @Test
    fun `file yang diubah, terpotong, atau tertukar ketahuan`() {
        val isi = Random(1).nextBytes(700_000)
        val berkas = kunci(isi)
        val kepala = kunci(ByteArray(0)).size - 4 - 16
        val letak = potongan(berkas, kepala)
        assertEquals(3, letak.size)
        fun ambil(ke: Int) = berkas.sliceArray(letak[ke])
        val awal = berkas.copyOf(kepala)

        assertEquals("satu bit berubah", rusak, pesan(berkas.copyOf().also { it[it.size - 1] = (it.last() + 1).toByte() }))
        assertEquals("ujung hilang", rusak, pesan(berkas.copyOf(berkas.size - 10)))
        assertEquals("potongan terakhir hilang", rusak, pesan(awal + ambil(0) + ambil(1)))
        assertEquals("potongan tertukar", rusak, pesan(awal + ambil(1) + ambil(0) + ambil(2)))
        assertEquals("tanpa isi", rusak, pesan(awal))
        assertEquals("file kosong", rusak, pesan(ByteArray(0)))
        assertEquals("file lain", rusak, pesan(Random(2).nextBytes(5_000)))
    }

    @Test
    fun `file dari versi lebih baru ditolak`() {
        assertEquals("File ini dari versi aplikasi yang lebih baru. Data di HP tidak diubah.", pesan(kunci(ByteArray(3), versi = 3)))
    }
}
