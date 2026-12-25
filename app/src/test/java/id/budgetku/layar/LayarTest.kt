package id.budgetku.layar

import id.budgetku.data.ArahHutang
import id.budgetku.data.ArahKategori
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.TotalKategori
import id.budgetku.data.Transaksi
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Periode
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

    @Test
    fun `kalimat di layar rencana`() {
        assertEquals("Bulan pertama Rp200.000, lunas dalam 3 bulan, 2 bulan lebih cepat", rincianLunas(200_000, jadwal = 5, lunas = 3))
        assertEquals("Bulan pertama Rp200.000, lunas dalam 1 tahun 2 bulan", rincianLunas(200_000, jadwal = 14, lunas = 14))
        assertEquals("Bulan pertama Rp0, belum bisa lunas dengan rencana ini", rincianLunas(0, jadwal = 5, lunas = null))
        assertEquals(listOf("1 bulan", "1 tahun", "2 tahun 1 bulan"), listOf(1, 12, 25).map(::lamaBulan))
        assertFalse("hutang" in GayaRencana.entries.joinToString { it.keterangan(adaHutang = false) }.lowercase())
    }
}

class GrafikTest {
    @Test
    fun `ketukan di donat menunjuk irisan yang benar`() {
        val nilai = listOf(50L, 30, 20)
        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(0f, 0.49f, 0.51f, 0.79f, 0.81f, 1f).map { irisanDi(it, nilai) })
    }

    @Test
    fun `kategori kecil digabung tanpa mengubah total`() {
        val daftar = (1L..9).map { TotalKategori(it, "K$it", null, 1_000 - it * 100 + 1, kali = 1) }
        assertEquals(daftar.take(6), irisanDonat(daftar.take(6)))
        val irisan = irisanDonat(daftar)
        assertEquals(IRISAN_MAKS, irisan.size)
        assertEquals("4 kategori lain", irisan.last().nama)
        assertEquals(daftar.sumOf { it.total }, irisan.sumOf { it.total })
        assertEquals(9, irisan.sumOf { it.kali })
    }

    @Test
    fun `angka skala pendek tapi tidak salah`() {
        assertEquals(
            listOf("0", "500", "2,5 rb", "250 rb", "1 jt", "1,5 jt", "12 jt", "2,5 M"),
            listOf(0L, 500, 2_500, 250_000, 1_000_000, 1_500_000, 12_000_000, 2_500_000_000).map(::rupiahRingkas),
        )
    }

    @Test
    fun `puncak skala selalu cukup dan tidak jauh di atas batang tertinggi`() {
        assertEquals(listOf(1L, 10L, 100_000L, 200_000L, 6_000_000L), listOf(0L, 9, 100_000, 100_001, 5_000_001).map(::puncakSkala))
        listOf(1L, 7, 99, 12_345, 987_654_321, 999_999_999_999).forEach { assertTrue(puncakSkala(it) in it..it * 2) }
    }

    @Test
    fun `kategori bawaan punya warna sendiri dan kategori baru tidak berubah warna`() {
        assertEquals(Gaya(Ikon.Makan, Corak.JINGGA), gayaKategori("Makan dan minum", 1))
        assertEquals(Ikon.Listrik, gayaKategori("Listrik dan air", 1).ikon)
        assertEquals(Corak.NETRAL, gayaKategori("Biaya admin", 1).corak)
        assertEquals("awalan kata saja", Ikon.Label, gayaKategori("Pembantu", 1).ikon)
        assertEquals(gayaKategori("Kucing", 20), gayaKategori("Anabul", 20))
        assertTrue((0L..30).none { gayaKategori("Kucing", it).corak == Corak.NETRAL })
    }

    @Test
    fun `label rentang sebulan penuh memakai nama bulan`() {
        val des = LocalDate.of(2025, 12, 1)
        assertEquals("Des", labelRentang(Periode(des, des.plusDays(30))))
        assertEquals("Desember 2025", namaRentang(Periode(des, des.plusDays(30))))
        assertEquals("25 Nov", labelRentang(Periode(LocalDate.of(2025, 11, 25), LocalDate.of(2025, 12, 24))))
        assertEquals("Sen", labelRentang(Periode(des, des)))
    }
}
