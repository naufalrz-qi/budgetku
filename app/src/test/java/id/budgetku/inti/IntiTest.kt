package id.budgetku.inti

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntiTest {
    @Test
    fun `rupiah memakai titik setiap tiga angka`() {
        assertEquals("Rp0", Rupiah.tulis(0))
        assertEquals("Rp999", Rupiah.tulis(999))
        assertEquals("Rp25.000", Rupiah.tulis(25_000))
        assertEquals("Rp1.899.000", Rupiah.tulis(1_899_000))
        assertEquals("\u2212Rp15.000", Rupiah.tulis(-15_000))
    }

    @Test
    fun `pin yang sama menghasilkan hash berbeda, tetapi tetap cocok`() {
        val satu = HashRahasia.buat("123456")
        val dua = HashRahasia.buat("123456")
        assertNotEquals(satu, dua)
        assertTrue(HashRahasia.cocok("123456", satu))
        assertTrue(HashRahasia.cocok("123456", dua))
        assertFalse(HashRahasia.cocok("123457", satu))
        assertFalse(HashRahasia.cocok("123456", "data rusak"))
    }

    @Test
    fun `kode pemulihan 12 karakter tanpa huruf yang mudah tertukar`() {
        repeat(200) {
            val kode = KodePemulihan.buat()
            assertEquals(12, kode.length)
            assertTrue(kode.none { it in "ILO01" })
            assertEquals(kode, KodePemulihan.rapikan(KodePemulihan.tampil(kode)))
        }
        assertEquals("ABCD-EFGH-JKMN", KodePemulihan.tampil("ABCDEFGHJKMN"))
        assertTrue("ABCD-EFGH-JKMN" in KodePemulihan.berkas("ABCDEFGHJKMN", "1 Jan 2027"))
    }

    @Test
    fun `aplikasi terkunci setelah satu menit di latar belakang`() {
        val sesi = Sesi()
        assertFalse(sesi.terbuka.value)

        sesi.buka()
        sesi.pergi(1_000)
        sesi.kembali(60_999)
        assertTrue(sesi.terbuka.value)

        sesi.pergi(100_000)
        sesi.kembali(160_000)
        assertFalse(sesi.terbuka.value)
    }
}
