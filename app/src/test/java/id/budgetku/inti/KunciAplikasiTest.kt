package id.budgetku.inti

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KunciAplikasiTest {
    private class PenyimpanPalsu : PenyimpanKunci {
        var data: DataKunci? = null
        override fun baca() = data
        override fun simpan(data: DataKunci) { this.data = data }
    }

    private val penyimpan = PenyimpanPalsu()
    private var kini = 1_000_000L
    private val kunci = KunciAplikasi(penyimpan) { kini }
    private val kode = "ABCDEFGHJKMN"

    private fun salahSebanyak(kali: Int) = repeat(kali) { kunci.cobaPin("000000") }

    @Test
    fun `pin benar membuka, pin salah ditolak dengan sisa percobaan`() {
        assertFalse(kunci.sudahDipasang())
        kunci.pasang("246810", kode)
        assertTrue(kunci.sudahDipasang())
        assertEquals(HasilCoba.Salah(4), kunci.cobaPin("000000"))
        assertEquals(HasilCoba.Benar, kunci.cobaPin("246810"))
    }

    @Test
    fun `pin tidak pernah disimpan apa adanya`() {
        kunci.pasang("246810", kode)
        val data = penyimpan.data!!
        assertFalse(data.hashPin.contains("246810"))
        assertFalse(data.hashKode.contains(kode))
    }

    @Test
    fun `salah 5 kali harus menunggu 30 detik, pin benar pun ditolak`() {
        kunci.pasang("246810", kode)
        salahSebanyak(4)
        assertEquals(HasilCoba.Tunggu(30_000), kunci.cobaPin("000000"))
        kini += 29_999
        assertEquals(HasilCoba.Tunggu(1), kunci.cobaPin("246810"))
        kini += 1
        assertEquals(HasilCoba.Benar, kunci.cobaPin("246810"))
    }

    @Test
    fun `waktu tunggu berlipat dua, paling lama satu jam`() {
        kunci.pasang("246810", kode)
        salahSebanyak(5)
        kini += 30_000
        assertEquals(HasilCoba.Tunggu(60_000), kunci.cobaPin("000000"))
        assertEquals(0, KunciAplikasi.lamaTunggu(4))
        assertEquals(120_000, KunciAplikasi.lamaTunggu(7))
        assertEquals(3_600_000, KunciAplikasi.lamaTunggu(12))
        assertEquals(3_600_000, KunciAplikasi.lamaTunggu(Int.MAX_VALUE))
    }

    @Test
    fun `berhasil masuk mengembalikan hitungan gagal ke nol`() {
        kunci.pasang("246810", kode)
        salahSebanyak(4)
        kunci.cobaPin("246810")
        assertEquals(HasilCoba.Salah(4), kunci.cobaPin("000000"))
    }

    @Test
    fun `menyalakan ulang hp tidak menghapus waktu tunggu`() {
        kunci.pasang("246810", kode)
        salahSebanyak(5)
        kini = 5_000 // penghitung mulai lagi dari nol setelah HP menyala
        assertEquals(25_000, kunci.sisaTunggu())
        kini = 30_000
        assertEquals(0, kunci.sisaTunggu())
    }

    @Test
    fun `kode pemulihan diterima walau diketik huruf kecil dengan tanda hubung`() {
        kunci.pasang("246810", kode)
        assertEquals(HasilCoba.Benar, kunci.cobaKode("abcd-efgh jkmn"))
        assertEquals(HasilCoba.Salah(4), kunci.cobaKode("ABCDEFGHJKMP"))
    }

    @Test
    fun `salah pin dan salah kode dihitung bersama`() {
        kunci.pasang("246810", kode)
        salahSebanyak(4)
        assertEquals(HasilCoba.Tunggu(30_000), kunci.cobaKode("ABCDEFGHJKMP"))
    }

    @Test
    fun `pin yang bukan 6 angka ditolak`() {
        for (pin in listOf("", "12345", "1234567", "12a456")) {
            assertThrows(IllegalArgumentException::class.java) { kunci.pasang(pin, kode) }
        }
        assertFalse(kunci.sudahDipasang())
    }
}
