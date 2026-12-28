package id.budgetku.inti

import id.budgetku.data.KelompokKategori
import id.budgetku.data.KelompokKategori.KEBUTUHAN
import id.budgetku.data.KelompokKategori.KEINGINAN
import id.budgetku.data.KelompokKategori.TABUNGAN
import id.budgetku.data.TingkatAlert
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Semua angka di sini diambil dari contoh di PRD. */
class AturanTest {
    private fun tgl(teks: String) = LocalDate.parse(teks)
    private fun pesan(aksi: () -> Unit) = assertThrows(InputDitolak::class.java) { aksi() }.message

    @Test
    fun `kalkulator mendahulukan kali dan bagi`() {
        assertEquals(50_000, Kalkulator.hitung("25.000 + 12.500 × 2"))
        assertEquals(50_000, Kalkulator.hitung("25000+12500×2+"))
        assertEquals(1_000, Kalkulator.hitung("1000÷3×3"))
        assertEquals(-500, Kalkulator.hitung("1000\u22121500"))
        assertEquals(0, Kalkulator.hitung(""))
    }

    @Test
    fun `kalkulator menolak bagi nol, angka terlalu besar, dan hitungan rusak`() {
        assertEquals("Tidak bisa dibagi nol.", pesan { Kalkulator.hitung("5000÷0") })
        assertEquals("Nominal terlalu besar.", pesan { Kalkulator.hitung("999999999999×999999999999") })
        assertEquals("Hitungannya belum lengkap.", pesan { Kalkulator.hitung("+5000") })
    }

    @Test
    fun `tuts kalkulator yang tidak masuk akal diabaikan`() {
        fun ketik(vararg tuts: String) = tuts.fold("", Kalkulator::tekan)
        assertEquals("", ketik("+", "000"))
        assertEquals("5", ketik("0", "5"))
        assertEquals("25000", ketik("2", "5", "000"))
        assertEquals("5\u22122", ketik("5", "+", "×", "\u2212", "2"))
        assertEquals("5+", ketik("5", "+", "000"))
        assertEquals("999999999999", ketik(*Array(15) { "9" }))
        assertEquals("25.000 + 12.500 × 2", Kalkulator.tampil("25000+12500×2"))
        assertEquals(50_000, Kalkulator.hitung("25000+12500×2"))
        assertEquals(5, Kalkulator.hitung("5+"))
    }

    @Test
    fun `kalkulator lengkap menghitung kurung, persen, dan koma`() {
        assertEquals(75_000, Kalkulator.hitung("(25000+12500)×2"))
        assertEquals("kurung tutup boleh tidak ditulis", 75_000, Kalkulator.hitung("2×(25000+12500"))
        assertEquals(25_000, Kalkulator.hitung("25000×("))
        assertEquals(30_000, Kalkulator.hitung("1,5×20000"))
        assertEquals("diskon", 90_000, Kalkulator.hitung("100000\u221210%"))
        assertEquals("pajak dari jumlah di kirinya", 77_000, Kalkulator.hitung("50000+20000+10%"))
        assertEquals(10_000, Kalkulator.hitung("100000×10%"))
        assertEquals("10% × 50 bukan persen dari 100", 105, Kalkulator.hitung("100+10%×50"))
        assertEquals(110, Kalkulator.hitung("100+(5+5)%"))
        assertEquals(102, Kalkulator.hitung("100+(2+0%)"))
        assertEquals("meneruskan hasil minus", -1_000, Kalkulator.hitung("\u2212500×2"))
        assertEquals("Tidak bisa dibagi nol.", pesan { Kalkulator.hitung("5÷(3\u22123)") })
        assertEquals("Nominal terlalu besar.", pesan { Kalkulator.hitung("1\u2212999999999999×999999999999") })
    }

    @Test
    fun `tuts kurung, persen, dan koma memilih sendiri yang masuk akal`() {
        fun ketik(vararg tuts: String) = tuts.fold("", Kalkulator::tekan)
        assertEquals("(5+3)×2", ketik("()", "5", "+", "3", "()", "2"))
        assertEquals("5×(3", ketik("5", "()", "+", "3"))
        assertEquals("5%×3", ketik("%", "5", "%", "%", "3"))
        assertEquals("0,5", ketik(",", "5", ","))
        assertEquals("1+2", ketik("1", ",", "+", "2"))
        assertEquals("(25.000 + 1,5) × 10%", Kalkulator.tampil("(25000+1,5)×10%"))
    }

    @Test
    fun `tuts acak tidak pernah merusak kalkulator`() {
        val tuts = listOf("0", "000", "1", "7", "9", ",", "()", "%", "+", "\u2212", "×", "÷")
        val acak = Random(1)
        repeat(20_000) {
            val teks = List(acak.nextInt(1, 25)) { tuts.random(acak) }.fold("", Kalkulator::tekan)
            // Selain InputDitolak, semuanya kesalahan program dan menggagalkan tes ini.
            fun hasil(x: String) = try { Kalkulator.hitung(x).toString() } catch (galat: InputDitolak) { galat.message }
            assertEquals(teks, hasil(teks), hasil(Kalkulator.tampil(teks)))
            assertNotEquals(teks, "Hitungannya belum lengkap.", hasil(teks))
        }
    }

    @Test
    fun `rencana membagi pemasukan menurut persennya`() {
        val r = Rencana(5_000_000)
        assertEquals(listOf(2_500_000L, 1_500_000L, 1_000_000L), KelompokKategori.entries.map(r::nominal))
        assertEquals(4_000_000, r.belanja)
        assertEquals(1_050_000, r.ganti(TABUNGAN, 21).nominal(TABUNGAN))
        assertEquals("tidak meluap", 999_999_999_999, Rencana(999_999_999_999, 100, 0, 0).belanja)
        r.periksa()
        assertEquals("Isi pemasukan sebulan dulu.", pesan { Rencana(0).periksa() })
        assertEquals("Totalnya baru 90%. Harus pas 100%.", pesan { r.copy(kebutuhan = 40).periksa() })
        assertEquals("Totalnya 110%. Harus pas 100%.", pesan { r.copy(kebutuhan = 60).periksa() })
        assertEquals("Sisakan sebagian untuk belanja.", pesan { Rencana(5_000_000, 0, 0, 100).periksa() })
    }

    @Test
    fun `usulan mengikuti kebiasaan dan hanya mengecilkan kategori harian`() {
        val sewa = Kebiasaan(1, KEBUTUHAN, tetap = true, rata = 1_500_000)
        val makan = Kebiasaan(2, KEBUTUHAN, tetap = false, rata = 1_500_000)
        val bensin = Kebiasaan(3, KEBUTUHAN, tetap = false, rata = 500_000)
        val hiburan = Kebiasaan(4, KEINGINAN, tetap = false, rata = 300_500)
        // Kebutuhan biasanya 3.500.000 tapi porsinya 2.500.000: sisa setelah sewa 1.000.000 dibagi 3 banding 1.
        assertEquals(
            mapOf(1L to 1_500_000L, 2L to 750_000L, 3L to 250_000L, 4L to 300_000L),
            Rencana(5_000_000).usulan(listOf(sewa, makan, bensin, hiburan)),
        )
        assertEquals("sewa melebihi porsinya", mapOf(1L to 1_500_000L, 2L to 0L), Rencana(1_000_000).usulan(listOf(sewa, makan)))
        assertEquals(emptyMap<Long, Long>(), Rencana(5_000_000).usulan(emptyList()))
    }

    @Test
    fun `periode dimulai di tanggal gajian`() {
        val januari = Periode(tgl("2027-01-25"), tgl("2027-02-24"))
        assertEquals(januari, Periode.yangMemuat(tgl("2027-01-25"), 25))
        assertEquals(januari, Periode.yangMemuat(tgl("2027-02-24"), 25))
        assertEquals(31, januari.sisaHari(tgl("2027-01-25")))
        assertEquals(1, januari.sisaHari(tgl("2027-02-24")))
    }

    @Test
    fun `gajian tanggal 31 memakai hari terakhir di bulan pendek`() {
        assertEquals(Periode(tgl("2027-02-28"), tgl("2027-03-30")), Periode.yangMemuat(tgl("2027-03-01"), 31))
        assertEquals(Periode(tgl("2027-01-31"), tgl("2027-02-27")), Periode.yangMemuat(tgl("2027-02-27"), 31))
    }

    /** Hari ke-11 dari periode 30 hari (25 November sampai 24 Desember 2026). */
    private fun jatah(hari: String, sebelumnya: Long, hariIni: Long, tetap: Long = 0) = Jatah.hitung(
        tgl(hari), Periode.yangMemuat(tgl(hari), 25), budgetTotal = 5_000_000, budgetTetap = 2_000_000,
        terpakaiSebelumnya = sebelumnya, terpakaiHariIni = hariIni, jatahTetap = tetap,
    )

    @Test
    fun `lima baris tabel budget harian`() {
        val pagi = jatah("2026-12-05", 1_200_000, 0)
        assertEquals(3_000_000, pagi.budgetHarian)
        assertEquals(90_000, pagi.jatahHariIni)
        assertEquals(TingkatAlert.KUNING, tingkatAlert(75_000, pagi.jatahHariIni, 80))
        val lewat = jatah("2026-12-05", 1_200_000, 95_000)
        assertEquals(-5_000, lewat.sisaHariIni)
        assertEquals(TingkatAlert.MERAH, tingkatAlert(95_000, lewat.jatahHariIni, 80))
        assertEquals(89_736L, lewat.jatahBesok)
        assertEquals(89_736, jatah("2026-12-06", 1_295_000, 0).jatahHariIni)
    }

    @Test
    fun `budget habis menampilkan nol dan kelebihannya`() {
        val habis = jatah("2026-12-05", 3_000_000, 100_000)
        assertEquals(0, habis.jatahHariIni)
        assertEquals(100_000, habis.kelebihan)
        assertEquals(0, jatah("2026-12-05", 1_200_000, 95_000).kelebihan)
    }

    @Test
    fun `jatah tetap tidak dibagi rata`() {
        assertEquals(100_000, jatah("2026-12-05", 1_200_000, 0, tetap = 100_000).jatahHariIni)
    }

    @Test
    fun `periode pertama dihitung sesuai sisa hari`() {
        val periode = Periode.yangMemuat(tgl("2026-12-05"), 25)
        val sejak = periode.sejak(tgl("2026-12-05"))
        val jatah = Jatah.hitung(tgl("2026-12-05"), periode, 5_000_000, 2_000_000, 0, 0, sejak = sejak)
        assertEquals(2_000_000, jatah.budgetHarian)
        assertEquals(100_000, jatah.jatahHariIni)

        assertEquals("sudah lama dipakai", periode.awal, periode.sejak(tgl("2026-11-01")))
        assertEquals("tanggal mulai tidak dikenal", periode.awal, periode.sejak(null))
        assertEquals("periode penuh tidak dipotong", 3_000_000, periode.porsi(3_000_000, periode.awal))
    }

    @Test
    fun `batas alert kuning dan merah`() {
        assertEquals(null, tingkatAlert(79_999, 100_000, 80))
        assertEquals(TingkatAlert.KUNING, tingkatAlert(80_000, 100_000, 80))
        assertEquals(TingkatAlert.KUNING, tingkatAlert(100_000, 100_000, 80))
        assertEquals(TingkatAlert.MERAH, tingkatAlert(100_001, 100_000, 80))
        assertEquals(null, tingkatAlert(100_000, 100_000, 80, kategoriTetap = true))
        assertEquals(TingkatAlert.MERAH, tingkatAlert(100_001, 100_000, 80, kategoriTetap = true))
        assertEquals("jatah nol tanpa belanja", null, tingkatAlert(0, 0, 80))
        assertEquals("jatah nol lalu belanja", TingkatAlert.MERAH, tingkatAlert(1, 0, 80))
    }

    @Test
    fun `cicilan ditutup di pembayaran terakhir`() {
        assertEquals(listOf(333_333L, 333_333L, 333_334L), Cicilan.bagi(1_000_000, 3))
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31"),
            Cicilan.tempo(tgl("2027-01-31"), 3).map { it.toString() },
        )
        assertEquals(listOf(0L, 100_000L, 300_000L), Cicilan.sisaTiapJadwal(listOf(300_000, 300_000, 300_000), 500_000))
    }

    @Test
    fun `pengingat muncul di hari yang benar`() {
        val tempo = tgl("2026-12-08")
        val muncul = (-10L..10L).filter { Cicilan.perluDiingatkan(tempo.plusDays(it), tempo) }
        assertEquals(listOf(-3L, -1L, 0L, 1L, 2L, 3L, 4L, 5L, 6L, 7L), muncul)
    }

    @Test
    fun `perkiraan mengikuti rata-rata per hari`() {
        val des = Periode.yangMemuat(tgl("2026-12-01"), 1)
        assertEquals(3_100_000L, des.perkiraan(1_000_000, des.awal, tgl("2026-12-10")))
        assertEquals("baru dipakai tanggal 11", 2_100_000L, des.perkiraan(1_000_000, tgl("2026-12-11"), tgl("2026-12-20")))
        assertEquals(listOf(null, 700_000L * 31 / 7), listOf(6, 7).map { des.perkiraan(700_000, des.awal, tgl("2026-12-0$it")) })
        assertEquals("hari terakhir sudah pasti", null, des.perkiraan(1_000_000, des.awal, des.akhir))
    }
}
