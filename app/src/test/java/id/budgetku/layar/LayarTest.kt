package id.budgetku.layar

import id.budgetku.data.ArahHutang
import id.budgetku.data.ArahKategori
import id.budgetku.data.Dompet
import id.budgetku.data.Hutang
import id.budgetku.data.JenisDompet
import id.budgetku.data.JenisTransaksi
import id.budgetku.data.Kategori
import id.budgetku.data.Laporan
import id.budgetku.data.Pembanding
import id.budgetku.data.PeriodeKini
import id.budgetku.data.SifatKategori
import id.budgetku.data.TotalHari
import id.budgetku.data.TotalKategori
import id.budgetku.data.Transaksi
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Periode
import id.budgetku.inti.Tanggungan
import id.budgetku.inti.Temuan
import java.time.LocalDate
import kotlin.random.Random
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

class SorotanTest {
    private val nov = Periode(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
    private val des = Periode(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private fun kategori(id: Long, nama: String, total: Long) = TotalKategori(id, nama, SifatKategori.HARIAN, total, 1)
    private fun laporan(keluar: List<TotalKategori>, harian: List<TotalHari> = emptyList()) =
        Laporan(0, keluar.sumOf { it.total }, 0, 0, 0, 0, emptyList(), keluar, harian, emptyList())

    @Test
    fun `beda kategori memuat yang baru, yang hilang, dan yang berubah`() {
        val kini = listOf(kategori(1, "Makan", 500), kategori(2, "Baju", 300), kategori(3, "Pulsa", 100))
        val lalu = listOf(kategori(1, "Makan", 300), kategori(3, "Pulsa", 100), kategori(4, "Obat", 250))
        assertEquals(
            listOf(BedaKategori(2, "Baju", 300), BedaKategori(4, "Obat", -250), BedaKategori(1, "Makan", 200)), bedaKategori(kini, lalu),
        )
    }

    @Test
    fun `belanja menumpuk termasuk hari yang kosong`() {
        val isi = listOf(TotalHari("2026-12-01", 100), TotalHari("2026-12-03", 50))
        assertEquals(listOf(100L, 100L, 150L, 150L), menumpuk(isi, des.awal, 4))
    }

    @Test
    fun `petak wafel selalu seratus`() {
        assertEquals(listOf(34, 33, 33), bagiPetak(listOf(1, 1, 1)))
        assertEquals(listOf(50, 30, 20), bagiPetak(listOf(2_500_000, 1_500_000, 1_000_000)))
        assertEquals(listOf(0, 0), bagiPetak(listOf(0, 0)))
        val acak = Random(3)
        repeat(500) { assertEquals(100, bagiPetak(List(acak.nextInt(1, 6)) { acak.nextLong(1, 50_000_000) }).sum()) }
    }

    @Test
    fun `satu hari yang sangat boros tidak memucatkan hari lain`() {
        val isi = listOf(20L, 5_000, 30, 20, 40).mapIndexed { i, n -> TotalHari("2026-12-0${i + 1}", n) }
        assertEquals(listOf(1, 3, 2, 1, 3), tingkatBoros(isi, 4).values.toList())
        assertEquals(listOf(3), tingkatBoros(isi.take(1), 4).values.toList())
    }

    @Test
    fun `setoran bulanan memisahkan tiap hutang`() {
        val hutang = listOf(Tanggungan(1, listOf(0 to 100L, 0 to 50L, 2 to 100L)), Tanggungan(2, listOf(1 to 70L)))
        assertEquals(listOf(listOf(150L, 0L), listOf(0L, 70L), listOf(100L, 0L)), setoranBulanan(hutang, 3))
    }

    @Test
    fun `sorotan hanya menulis yang datanya ada`() {
        val harian = listOf(TotalHari("2026-12-04", 90_000), TotalHari("2026-12-05", 350_000))
        val kini = PeriodeKini(
            des, des.awal, LocalDate.of(2026, 12, 10), laporan(listOf(kategori(1, "Makan", 440_000)), harian),
            Pembanding(nov, laporan(listOf(kategori(1, "Makan", 240_000))), nov, emptyList()),
            perkiraan = 1_364_000, budgetHarian = 1_000_000, jatahRata = 100_000,
        )
        val isi = sorotan(kini).associate { it.judul to it.isi }
        assertEquals("Rp200.000 lebih banyak dari November 2026.", isi["Pengeluaran"])
        assertEquals("Makan, bertambah Rp200.000.", isi["Naik paling banyak"])
        assertEquals("Sabtu, 5 Des, Rp350.000.", isi["Hari paling boros"])
        assertEquals("9 dari 10 hari tidak lewat jatah rata-rata Rp100.000.", isi["Jatah harian"])
        assertTrue(isi.getValue("Perkiraan").endsWith("sampai 31 Des, lebih Rp364.000 dari budget."))

        val kosong = PeriodeKini(des, des.awal, des.awal, laporan(emptyList()), null, null, null, null)
        assertEquals(emptyList<Temuan>(), sorotan(kosong))
    }
}
