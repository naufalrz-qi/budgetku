package id.budgetku.layar

import id.budgetku.data.ArahHutang
import id.budgetku.data.ArahKategori
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.Transaksi
import id.budgetku.inti.InputDitolak
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TombolSimpanTest {
    private val tombol = TombolSimpan(CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun `ditekan berkali-kali hanya menyimpan satu kali`() {
        val selesai = CompletableDeferred<Unit>()
        var tersimpan = 0
        var berhasil = 0
        fun tekan() = tombol.tekan({ tersimpan++; selesai.await() }) { berhasil++ }

        tekan()
        tekan()
        assertTrue(tombol.keadaan.value.terkunci)
        selesai.complete(Unit)
        // Formulirnya mungkin belum hilang dari layar, jadi tekanan setelah berhasil juga diabaikan.
        tekan()
        assertEquals(1, tersimpan)
        assertEquals(1, berhasil)

        tombol.siapkan()
        tekan()
        assertEquals(2, tersimpan)
    }

    @Test
    fun `kalau ditolak pesannya muncul dan tombolnya bisa ditekan lagi`() {
        tombol.tekan<Unit>({ throw InputDitolak("Pilih kategori dulu.") }) { error("tidak boleh berhasil") }
        assertEquals(KeadaanTombol(terkunci = false, pesan = "Pilih kategori dulu."), tombol.keadaan.value)

        tombol.isianBerubah()
        assertNull(tombol.keadaan.value.pesan)
    }
}

class TeksTest {
    private val nama = Nama(
        dompet = listOf("Tunai", "Bank").mapIndexed { ke, nama ->
            Dompet(id = ke + 1L, nama = nama, jenis = JenisDompet.BANK, saldoAwal = 0, dibuatUtc = 0)
        }.associateBy { it.id },
        kategori = mapOf(5L to Kategori(id = 5, nama = "Gaji", arah = ArahKategori.MASUK)),
        hutang = mapOf(
            7L to Hutang(id = 7, arah = ArahHutang.HUTANG, pihak = "Raka", pokok = 1, dibuatUtc = 0),
            8L to Hutang(id = 8, arah = ArahHutang.PIUTANG, pihak = "Sinta", pokok = 1, dibuatUtc = 0),
        ),
    )

    private fun transaksi(jenis: JenisTransaksi, hutang: Long? = null, kategori: Long? = null, tujuan: Long? = null) = Transaksi(
        jenis = jenis, nominal = 1, dompetId = 1, dompetTujuanId = tujuan, kategoriId = kategori, hutangId = hutang,
        waktuUtc = 0, tanggalLokal = "2026-12-05",
    )

    @Test
    fun `judul transaksi mengikuti jenisnya`() {
        assertEquals("Gaji", nama.judul(transaksi(JenisTransaksi.MASUK, kategori = 5)))
        assertEquals("Tunai → Bank", nama.judul(transaksi(JenisTransaksi.MUTASI, tujuan = 2)))
        assertEquals("Pinjam dari Raka", nama.judul(transaksi(JenisTransaksi.HUTANG_MASUK, hutang = 7)))
        assertEquals("Bayar hutang ke Raka", nama.judul(transaksi(JenisTransaksi.HUTANG_KELUAR, hutang = 7)))
        assertEquals("Dipinjam Sinta", nama.judul(transaksi(JenisTransaksi.HUTANG_KELUAR, hutang = 8)))
        assertEquals("Sinta membayar", nama.judul(transaksi(JenisTransaksi.HUTANG_MASUK, hutang = 8)))
    }

    @Test
    fun `uang awal hutang dibedakan dari pembayarannya`() {
        assertTrue(nama.uangAwalHutang(transaksi(JenisTransaksi.HUTANG_MASUK, hutang = 7)))
        assertFalse(nama.uangAwalHutang(transaksi(JenisTransaksi.HUTANG_KELUAR, hutang = 7)))
        assertTrue(nama.uangAwalHutang(transaksi(JenisTransaksi.HUTANG_KELUAR, hutang = 8)))
        assertFalse(nama.uangAwalHutang(transaksi(JenisTransaksi.KELUAR, kategori = 5)))
    }

    @Test
    fun `pindah uang hanya punya arah di halaman satu dompet`() {
        val pindah = transaksi(JenisTransaksi.MUTASI, tujuan = 2)
        assertEquals(listOf(0, -1, 1), listOf(null, 1L, 2L).map { arahUang(pindah, it) })
        assertEquals(1, arahUang(transaksi(JenisTransaksi.PENYESUAIAN_TAMBAH)))
        assertEquals(-1, arahUang(transaksi(JenisTransaksi.PENYESUAIAN_KURANG)))
    }

    @Test
    fun `tanggal ditulis seperti di prototipe`() {
        val hariIni = LocalDate.of(2026, 12, 5)
        assertEquals("Hari ini", kapan(hariIni, hariIni))
        assertEquals("Kemarin", kapan(hariIni.minusDays(1), hariIni))
        assertEquals("Rabu, 2 Des", kapan(LocalDate.of(2026, 12, 2), hariIni))
        assertEquals("Rabu, 31 Des 2025", kapan(LocalDate.of(2025, 12, 31), hariIni))
    }

    @Test
    fun `sensor menutup semua nominal di dalam kalimat`() {
        assertEquals(
            "Tersimpan. Bank jadi minus Rp\u2022\u2022\u2022\u2022\u2022\u2022. Sudah 83% terpakai.",
            tutupNominal("Tersimpan. Bank jadi minus \u2212Rp1.250.000. Sudah 83% terpakai."),
        )
        assertEquals("Pembayaran $NOMINAL_TERTUTUP melebihi sisa hutang $NOMINAL_TERTUTUP.", tutupNominal("Pembayaran Rp5 melebihi sisa hutang Rp0."))
    }

    @Test
    fun `ringkasan jadwal cicilan`() {
        val isi = IsiHutang(dompetId = 1, tempoPertama = LocalDate.of(2099, 1, 31), dicicil = true)
        assertNull(isi.pratinjau)
        assertNull(isi.copy(pokok = 1_000_000, kali = 1).pratinjau)
        assertEquals("3 kali Rp333.333, terakhir Rp333.334. Selesai 31 Mar 2099.", isi.copy(pokok = 1_000_000, kali = 3).pratinjau)
        assertEquals("2 kali Rp500.000. Selesai 28 Feb 2099.", isi.copy(pokok = 1_000_000, kali = 2).pratinjau)
        assertEquals(listOf("jatuh tempo hari ini", "jatuh tempo besok", "3 hari lagi", "telat 2 hari"), listOf(0L, 1L, 3L, -2L).map {
            tempo(LocalDate.of(2026, 12, 5).plusDays(it), LocalDate.of(2026, 12, 5))
        })
    }
}
