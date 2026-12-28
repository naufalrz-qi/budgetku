package id.budgetku.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.budgetku.data.JenisTransaksi.KELUAR
import id.budgetku.data.JenisTransaksi.MASUK
import id.budgetku.data.JenisTransaksi.MUTASI
import id.budgetku.inti.GayaRencana
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.Kebiasaan
import id.budgetku.inti.Kesiapan
import id.budgetku.inti.Periode
import id.budgetku.inti.Rencana
import id.budgetku.inti.Tanggungan
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Alur lengkap dengan SQLite asli. Angkanya dari contoh di PRD, "hari ini" adalah 5 Desember 2026. */
@RunWith(AndroidJUnit4::class)
class BukuKasTest {
    private val db = Room.inMemoryDatabaseBuilder<BudgetkuDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext
    ).setDriver(BundledSQLiteDriver()).build()

    private var kini = ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, ZoneId.of("Asia/Jakarta"))
    private val hariIni get() = kini.toLocalDate()
    private val buku = BukuKas(db) { kini }

    private var tunai = 0L
    private var bank = 0L
    private var digital = 0L
    private var makan = 0L
    private var sewa = 0L
    private var gaji = 0L

    @Before
    fun siapkan() = runBlocking {
        // Aplikasi sudah dipakai sejak bulan lalu, jadi periode Desember dihitung penuh.
        DataAwal.isi(db, denganContoh = false, kini = 0, hariIni = "2026-11-01")
        tunai = buku.tambahDompet("Tunai", JenisDompet.TUNAI, 500_000)
        bank = buku.tambahDompet("Bank", JenisDompet.BANK, 2_000_000)
        digital = buku.tambahDompet("Dompet digital", JenisDompet.DIGITAL, 50_000)
        makan = db.kategoriDao().cariId("Makan dan minum", ArahKategori.KELUAR)!!
        sewa = db.kategoriDao().cariId("Sewa rumah", ArahKategori.KELUAR)!!
        gaji = db.kategoriDao().cariId("Gaji", ArahKategori.MASUK)!!
    }

    @After
    fun tutup() = db.close()

    private suspend fun saldo(id: Long) = db.dompetDao().saldo(id)!!.saldo
    private suspend fun totalUang() = db.dompetDao().pantauSaldo().first().sumOf { it.saldo }
    private suspend fun daftar(cari: String = "") = db.transaksiDao().pantau(cari = cari).first()

    private suspend fun keluar(nominal: Long, kategori: Long = makan, tanggal: LocalDate = hariIni) =
        buku.catat(Catatan(KELUAR, nominal, bank, tanggal, kategoriId = kategori))

    private suspend fun ditolak(aksi: suspend () -> Unit): String? =
        try {
            aksi()
            null
        } catch (e: InputDitolak) {
            e.message
        }

    @Test
    fun inputSalahDitolakDanTidakTersimpan() = runBlocking {
        assertEquals("Nominal harus lebih dari Rp0.", ditolak { keluar(0) })
        assertEquals("Pilih kategori dulu.", ditolak { buku.catat(Catatan(KELUAR, 1_000, tunai, hariIni)) })
        assertEquals("Tanggal tidak boleh lebih dari hari ini.", ditolak { keluar(1_000, tanggal = hariIni.plusDays(1)) })
        assertEquals(
            "Pilih dompet tujuan yang berbeda.",
            ditolak { buku.catat(Catatan(MUTASI, 1_000, tunai, hariIni, dompetTujuanId = tunai)) },
        )
        assertEquals("Kategori makan DAN minum sudah ada.", ditolak {
            buku.tambahKategori(" makan DAN minum ", ArahKategori.KELUAR, SifatKategori.HARIAN)
        })
        assertEquals("Dompet tunai sudah ada.", ditolak { buku.tambahDompet("tunai", JenisDompet.TUNAI, 0) })
        assertEquals(0, daftar().size)
        assertEquals(2_550_000, totalUang())
    }

    @Test
    fun gagalDiTengahJalanTidakMeninggalkanSisa() = runBlocking {
        // Baris mutasinya sah, tetapi biaya adminnya gagal karena kategorinya tidak dikenal.
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.KATEGORI_BIAYA_ADMIN, "9999"))
        val hasil = runCatching {
            buku.catat(Catatan(MUTASI, 100_000, bank, hariIni, dompetTujuanId = digital, biayaAdmin = 1_000))
        }
        assertTrue(hasil.isFailure)
        assertEquals(0, daftar().size)
        assertEquals(2_000_000, saldo(bank))
    }

    @Test
    fun mutasiDanBiayaAdminSelaluBersama() = runBlocking {
        val mutasi = Catatan(MUTASI, 100_000, bank, hariIni, dompetTujuanId = digital, biayaAdmin = 1_000)
        val id = buku.catat(mutasi)
        assertEquals(1_899_000, saldo(bank))
        assertEquals(150_000, saldo(digital))
        assertEquals(2_549_000, totalUang())

        val admin = db.transaksiDao().biayaAdmin(id)!!.id
        assertEquals("Biaya admin ikut dengan pindah uangnya. Hapus dari sana.", ditolak { buku.hapus(admin) })

        buku.hapus(id)
        assertEquals(2_550_000, totalUang())
        buku.pulihkan(id)
        assertEquals(2_549_000, totalUang())

        // Biaya admin yang dibuang lewat ubah tidak boleh hidup lagi saat mutasinya dipulihkan.
        buku.ubah(id, mutasi.copy(biayaAdmin = 0))
        kini = kini.plusMinutes(1)
        buku.hapus(id)
        buku.pulihkan(id)
        assertEquals(2_550_000, totalUang())
        assertEquals(1, daftar().size)
    }

    @Test
    fun jatahHarianDanAlertSamaDenganPrd() = runBlocking {
        assertNull(buku.jatahHariIni())
        buku.simpanBudget(SetelanBudget(5_000_000, tanggalGajian = 25, perKategori = mapOf(sewa to 2_000_000)))
        keluar(1_200_000, tanggal = LocalDate.of(2026, 11, 25))
        keluar(2_000_000, kategori = sewa, tanggal = LocalDate.of(2026, 11, 26))
        keluar(700_000, tanggal = LocalDate.of(2026, 11, 24)) // Periode sebelumnya, tidak ikut dihitung.

        assertEquals(90_000L, buku.jatahHariIni()!!.jatahHariIni)
        assertEquals("sewa pas 100% bukan alert", emptyList<AlertBudget>(), buku.alertSekarang())

        keluar(75_000)
        assertEquals(listOf("jatah_harian" to TingkatAlert.KUNING), buku.alertBaru().map { it.sumber to it.tingkat })
        assertEquals("tidak muncul dua kali", 0, buku.alertBaru().size)

        keluar(20_000)
        assertEquals(-5_000L, buku.jatahHariIni()!!.sisaHariIni)
        assertEquals(listOf("jatah_harian" to TingkatAlert.MERAH), buku.alertBaru().map { it.sumber to it.tingkat })
        assertEquals("tetap tampil di layar", 1, buku.alertSekarang().size)

        kini = kini.plusDays(1)
        assertEquals(89_736L, buku.jatahHariIni()!!.jatahHariIni)
        assertEquals(0, buku.alertSekarang().size)
    }

    @Test
    fun rencanaPersentaseTersimpanDanTerpantau() = runBlocking {
        val rencana = Rencana(5_000_000, 50, 30, 20)
        val isi = SetelanBudget(4_000_000, 1, perKategori = mapOf(sewa to 1_500_000), rencana = rencana)
        assertEquals("Totalnya baru 90%. Harus pas 100%.", ditolak { buku.simpanBudget(isi.copy(rencana = rencana.copy(kebutuhan = 40))) })
        assertNull("yang ditolak tidak tersimpan", buku.setelanBudget())
        assertEquals(emptyList<PorsiRencana>(), buku.ringkasan().rencana)

        buku.simpanBudget(isi)
        assertEquals(isi, buku.setelanBudget())
        val kopi = buku.tambahKategori("Kopi", ArahKategori.KELUAR, SifatKategori.HARIAN, KelompokKategori.KEINGINAN)
        val bebas = buku.tambahKategori("Arisan", ArahKategori.KELUAR, SifatKategori.TETAP)
        keluar(1_500_000, sewa); keluar(50_000); keluar(20_000, kopi); keluar(100_000, bebas)
        keluar(700_000, tanggal = LocalDate.of(2026, 11, 30)) // Periode sebelumnya.
        assertEquals(
            listOf(
                PorsiRencana(KelompokKategori.KEBUTUHAN, 2_500_000, 1_650_000),
                PorsiRencana(KelompokKategori.KEINGINAN, 1_500_000, 20_000),
                PorsiRencana(KelompokKategori.TABUNGAN, 1_000_000, 0),
            ),
            buku.ringkasan().rencana,
        )
        buku.ubahKategori(kopi, "Kopi", SifatKategori.HARIAN, KelompokKategori.KEBUTUHAN)
        buku.ubahKategori(kopi, "Ngopi", SifatKategori.HARIAN)
        assertEquals("nama diganti, kelompoknya tetap", KelompokKategori.KEBUTUHAN, db.kategoriDao().ambil(kopi)!!.kelompok)

        val sendiri = SetelanBudget(3_000_000, 1)
        buku.simpanBudget(sendiri)
        assertEquals(sendiri, buku.setelanBudget())
        assertEquals(emptyList<PorsiRencana>(), buku.ringkasan().rencana)
    }

    @Test
    fun rataRataHanyaDariPeriodePenuh() = runBlocking {
        val gajian = LocalDate.of(2026, 11, 1)
        buku.catat(Catatan(MASUK, 5_000_000, bank, gajian, kategoriId = gaji))
        keluar(900_000, tanggal = gajian.plusDays(9))
        keluar(1_500_000, sewa, gajian.plusDays(2))
        keluar(77_000) // Desember masih berjalan.
        val november = RataRata(
            1, 5_000_000,
            listOf(
                Kebiasaan(sewa, KelompokKategori.KEBUTUHAN, tetap = true, rata = 1_500_000),
                Kebiasaan(makan, KelompokKategori.KEBUTUHAN, tetap = false, rata = 900_000),
            ),
        )
        assertEquals(november, buku.rataRata())

        kini = kini.plusMonths(2) // Februari: rata-rata November sampai Januari.
        assertEquals(3, buku.rataRata().bulan)
        assertEquals(500_000L, buku.rataRata().kategori.first { it.kategoriId == sewa }.rata)
        kini = kini.plusMonths(1) // Maret: November tidak ikut lagi.
        assertEquals(listOf(Kebiasaan(makan, KelompokKategori.KEBUTUHAN, false, 77_000 / 3)), buku.rataRata().kategori)

        db.pengaturanDao().simpan(Pengaturan(KunciAtur.MULAI_PAKAI, "2027-02-02"))
        assertEquals("bulan pertama belum penuh", RataRata(0, 0, emptyList()), buku.rataRata())
    }

    @Test
    fun kesiapanMenghitungHutangTagihanDanBelanja() = runBlocking {
        val akhir = LocalDate.of(2026, 12, 31)
        assertEquals(Kesiapan(akhir, 0, 0, 0, uang = 2_550_000), buku.bahanRencana().kesiapan)
        assertEquals("sebulan tanpa catatan bukan kebiasaan", 0, buku.bahanRencana().bulan)

        buku.simpanBudget(
            SetelanBudget(4_000_000, 1, perKategori = mapOf(sewa to 1_500_000), rencana = Rencana(5_000_000), gaya = GayaRencana.AGRESIF)
        )
        val raka = buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Raka", 600_000, null, LocalDate.of(2026, 12, 20), kali = 3))
        buku.catatHutang(HutangBaru(ArahHutang.PIUTANG, "Sinta", 900_000, null, LocalDate.of(2026, 12, 20)))
        keluar(400_000)
        val bahan = buku.bahanRencana()
        assertEquals(Kesiapan(akhir, hutang = 200_000, tagihan = 1_500_000, belanja = 2_100_000, uang = 2_150_000), bahan.kesiapan)
        assertEquals(-1_650_000L, bahan.kesiapan.sisa)
        assertEquals(0L, bahan.danaAda)
        assertEquals(listOf(Tanggungan(raka, listOf(0 to 200_000L, 1 to 200_000L, 2 to 200_000L))), bahan.hutang)
        assertEquals("sewa di budget ikut walau belum tercatat", listOf(Kebiasaan(sewa, KelompokKategori.KEBUTUHAN, true, 1_500_000)), bahan.biasa)
        assertEquals(5_000_000L to GayaRencana.AGRESIF, bahan.pemasukan to bahan.setelan?.gaya)

        keluar(1_500_000, sewa)
        buku.bayarHutang(raka, 200_000, bank)
        val lunasBulanIni = buku.bahanRencana()
        assertEquals(Kesiapan(akhir, hutang = 0, tagihan = 0, belanja = 2_100_000, uang = 450_000), lunasBulanIni.kesiapan)
        assertEquals(lunasBulanIni.kesiapan, buku.ringkasan().kesiapan)
        assertEquals(listOf(Tanggungan(raka, listOf(1 to 200_000L, 2 to 200_000L), sudahSetor = true)), lunasBulanIni.hutang)
        assertEquals(200_000L, lunasBulanIni.hutang.single().setoran)

        buku.simpanBudget(SetelanBudget(3_000_000, 1))
        assertNull("budget yang diisi sendiri tidak punya gaya", buku.setelanBudget()?.gaya)
    }

    @Test
    fun takTerdugaDirataRata() = runBlocking {
        suspend fun catat(nominal: Long, bulan: Int, mendadak: Boolean) = buku.catat(
            Catatan(KELUAR, nominal, bank, LocalDate.of(2026, bulan, 3), kategoriId = makan, takTerduga = mendadak)
        )
        kini = kini.plusMonths(2) // Februari: November, Desember, lalu Januari yang tanpa kejadian.
        catat(150_000, 11, true)
        catat(999_000, 11, false)
        catat(450_000, 12, true)
        assertEquals(3, buku.rataRata().bulan)
        assertEquals("contoh di PRD", 200_000L, buku.rataRata().takTerduga)
    }

    @Test
    fun budgetBaruTidakMengubahPeriodeLama() = runBlocking {
        assertEquals("Budget kategori Rp2.000.000 melebihi budget bulanan Rp1.000.000.", ditolak {
            buku.simpanBudget(SetelanBudget(1_000_000, 25, perKategori = mapOf(sewa to 2_000_000)))
        })
        buku.simpanBudget(SetelanBudget(5_000_000, 25, perKategori = mapOf(sewa to 2_000_000)))
        val desember = hariIni
        kini = kini.plusMonths(1)
        val baru = SetelanBudget(4_000_000, 25, ambangPersen = 90, jatahTetap = 100_000, perKategori = mapOf(makan to 900_000))
        buku.simpanBudget(baru)
        buku.simpanBudget(baru)
        assertEquals("budget sewa yang dikosongkan tidak kembali", baru, buku.setelanBudget())
        assertEquals(100_000L, buku.jatahHariIni()!!.jatahHariIni)

        val lama = db.budgetDao().berlaku(desember.toString())
        assertEquals(5_000_000L, lama.single { it.kategoriId == null && it.periode == PeriodeBudget.BULANAN }.nominal)
        assertEquals(2_000_000L, lama.single { it.kategoriId == sewa }.nominal)
    }

    @Test
    fun hutangTidakDihitungSebagaiPemasukan() = runBlocking {
        val tempo = LocalDate.of(2026, 12, 8)
        val id = buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Andi", 500_000, tunai, tempo, kali = 2))
        assertEquals(1_000_000, saldo(tunai))
        assertEquals("Pembayaran Rp600.000 melebihi sisa hutang Rp500.000.", ditolak { buku.bayarHutang(id, 600_000, tunai) })

        assertEquals(listOf(250_000L to tempo), buku.pengingatHariIni().map { it.sisa to it.tempo })
        buku.bayarHutang(id, 300_000, tunai, bungaDanDenda = 10_000)
        assertEquals(690_000, saldo(tunai))
        assertEquals(listOf(200_000L to tempo.plusMonths(1)), buku.jadwalBerikut().map { it.sisa to it.tempo })
        assertEquals(0, buku.pengingatHariIni().size)

        val laporan = buku.laporan(hariIni, hariIni)
        assertEquals(0, laporan.masuk)
        assertEquals("hanya bunganya", 10_000, laporan.keluar)

        // Pembayaran dihapus, hutangnya dilunasi lagi, jadi pembayaran lama tidak boleh dipulihkan.
        val (uangAwal, bayar) = daftar("Andi").map { it.transaksi }.filter { it.hutangId == id }.sortedBy { it.id }.map { it.id }
        assertEquals("Uang awal ikut dengan hutangnya. Hapus dari sana.", ditolak { buku.hapus(uangAwal) })
        buku.hapus(bayar)
        buku.bayarHutang(id, 500_000, tunai)
        assertEquals("Pembayaran Rp300.000 melebihi sisa hutang Rp0.", ditolak { buku.pulihkan(bayar) })
        assertEquals(0, buku.jadwalBerikut().size)
    }

    @Test
    fun periodePertamaDihitungSesuaiSisaHari() = runBlocking {
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.MULAI_PAKAI, hariIni.toString()))
        buku.simpanBudget(SetelanBudget(5_000_000, 25, perKategori = mapOf(sewa to 2_000_000, makan to 900_000)))
        keluar(1_200_000, tanggal = LocalDate.of(2026, 11, 25)) // Sebelum mulai memakai aplikasi, tidak dihitung.
        assertEquals(100_000L, buku.jatahHariIni()!!.jatahHariIni)
        assertEquals(0, buku.alertSekarang().size)

        keluar(2_000_000, kategori = sewa)
        keluar(500_000)
        // Makan dipotong jadi Rp600.000. Sewa tetap Rp2.000.000 penuh, jadi totalnya Rp4.000.000.
        assertEquals(
            listOf("jatah_harian" to 100_000L, "budget_kategori:$makan" to 600_000L),
            buku.alertSekarang().map { it.sumber to it.batas },
        )
        keluar(800_000)
        assertEquals(4_000_000L, buku.alertSekarang().single { it.sumber == "budget_total" }.batas)

        kini = kini.plusDays(20) // 25 Desember, periode kedua sudah penuh.
        assertEquals(3_000_000L, buku.jatahHariIni()!!.budgetHarian)
        assertEquals(96_774L, buku.jatahHariIni()!!.jatahHariIni)
    }

    @Test
    fun gantiGajianMemberiPeringatan() = runBlocking {
        assertNull("belum pernah diisi", buku.peringatanGajian(25))
        buku.simpanBudget(SetelanBudget(3_000_000, 25))
        keluar(100_000, tanggal = LocalDate.of(2026, 11, 28))
        assertNull(buku.peringatanGajian(25))
        assertEquals("Batas periode di laporan lama ikut bergeser. Transaksinya tidak berubah.", buku.peringatanGajian(1))

        val sebelum = daftar()
        buku.simpanBudget(SetelanBudget(3_000_000, 1))
        val jatah = buku.jatahHariIni()!!
        assertEquals(LocalDate.of(2026, 12, 1), jatah.periode.awal)
        assertEquals("belanja 28 November pindah ke periode lama", 111_111L, jatah.jatahHariIni)
        assertEquals(sebelum, daftar())
    }

    @Test
    fun hutangBisaDiubahSelamaBelumDibayar() = runBlocking {
        val salah = HutangBaru(ArahHutang.HUTANG, "Andi", 500_000, tunai, hariIni.plusDays(3), kali = 3)
        val id = buku.catatHutang(salah)
        val tanggalAwal = hariIni.toString()
        kini = kini.plusDays(1)

        buku.ubahHutang(id, salah.copy(pokok = 50_000, dompetId = bank, kali = 1))
        assertEquals(500_000, saldo(tunai))
        assertEquals(2_050_000, saldo(bank))
        assertEquals(listOf(50_000L), db.hutangDao().jadwal(id).map { it.nominal })
        assertEquals("tanggal uang awal tetap", tanggalAwal, daftar().single().transaksi.tanggalLokal)

        buku.ubahHutang(id, salah.copy(dompetId = null))
        assertEquals("jadi hutang lama", 2_550_000, totalUang())
        buku.ubahHutang(id, salah.copy(arah = ArahHutang.PIUTANG))
        assertEquals("ternyata piutang", 0, saldo(tunai))
        buku.ubahHutang(id, salah)
        assertEquals(1_000_000, saldo(tunai))

        buku.bayarHutang(id, 100_000, tunai)
        val pesan = "Sudah ada pembayaran. Hapus dulu pembayarannya."
        assertEquals(pesan, ditolak { buku.ubahHutang(id, salah) })
        assertEquals(pesan, ditolak { buku.hapusHutang(id) })

        // Pembayaran dibuang, lalu arahnya diganti. Pembayaran lama tidak boleh menyamar jadi uang awal.
        val bayar = daftar().first { it.transaksi.jenis == JenisTransaksi.HUTANG_KELUAR }.transaksi.id
        buku.hapus(bayar)
        buku.ubahHutang(id, salah.copy(arah = ArahHutang.PIUTANG))
        assertEquals("Hutangnya sudah diubah, jadi pembayaran ini tidak bisa dipulihkan.", ditolak { buku.pulihkan(bayar) })
    }

    @Test
    fun hutangDihapusDipulihkanLaluDibuang() = runBlocking {
        val id = buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Andi", 500_000, tunai, hariIni))
        buku.bayarHutang(id, 100_000, tunai)
        val bayar = daftar().first { it.transaksi.jenis == JenisTransaksi.HUTANG_KELUAR }.transaksi.id
        buku.hapus(bayar)
        kini = kini.plusMinutes(1)

        buku.hapusHutang(id)
        assertEquals(500_000, saldo(tunai))
        assertEquals(0, buku.jadwalBerikut().size)
        assertEquals(0, db.hutangDao().pantau().first().size)
        assertEquals("dipulihkan lewat hutangnya", 0, db.transaksiDao().pantauDihapus().first().size)
        assertEquals("Hutangnya sudah dihapus. Pulihkan hutangnya dulu.", ditolak { buku.pulihkan(bayar) })

        buku.pulihkanHutang(db.hutangDao().pantauDihapus().first().single().id)
        assertEquals("hanya uang awal yang kembali", 1_000_000, saldo(tunai))
        assertEquals(listOf(500_000L), buku.jadwalBerikut().map { it.sisa })
        buku.pulihkan(bayar)
        assertEquals(900_000, saldo(tunai))

        buku.hapus(bayar)
        buku.hapusHutang(id)
        kini = kini.plusDays(31)
        assertEquals(2, buku.bersihkanSampah())
        assertNull(db.hutangDao().ambilDihapus(id))
        assertEquals(0, db.hutangDao().jadwal(id).size)
    }

    @Test
    fun hutangLamaDanPiutang() = runBlocking {
        buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Koperasi", 900_000, null, hariIni))
        assertEquals("hutang lama tidak mengubah saldo", 2_550_000, totalUang())

        val piutang = buku.catatHutang(HutangBaru(ArahHutang.PIUTANG, "Budi", 200_000, tunai, hariIni.plusDays(3)))
        assertEquals(300_000, saldo(tunai))
        buku.bayarHutang(piutang, 200_000, bank)
        assertEquals(2_200_000, saldo(bank))
        assertEquals(listOf("Koperasi"), buku.jadwalBerikut().map { it.hutang.pihak })
    }

    @Test
    fun arsipDanCocokkanSaldo() = runBlocking {
        assertEquals(
            "Saldonya masih Rp50.000. Pindahkan dulu ke dompet lain.",
            ditolak { buku.arsipkanDompet(digital, true) },
        )
        val pindah = buku.catat(Catatan(MUTASI, 50_000, digital, hariIni, dompetTujuanId = bank))
        buku.arsipkanDompet(digital, true)
        assertEquals(2, db.dompetDao().pantauSaldo().first().size)
        assertEquals("Dompet yang sudah punya transaksi hanya bisa diarsipkan.", ditolak { buku.hapusDompet(digital) })

        // Kalau pindahannya dihapus, uangnya kembali ke dompet arsip. Total uang harus tetap utuh.
        buku.hapus(pindah)
        assertEquals(2_550_000, totalUang())

        assertEquals(-15_000L, buku.cocokkanSaldo(tunai, 485_000))
        assertEquals(0L, buku.cocokkanSaldo(tunai, 485_000))
        assertEquals(485_000, saldo(tunai))
        val laporan = buku.laporan(hariIni, hariIni)
        assertEquals(-15_000, laporan.penyesuaian)
        assertEquals(0, laporan.keluar)
    }

    @Test
    fun laporanDanPencarian() = runBlocking {
        buku.catat(Catatan(MASUK, 5_000_000, bank, hariIni.minusDays(4), kategoriId = gaji))
        keluar(2_000_000, kategori = sewa, tanggal = hariIni.minusDays(3))
        keluar(1_200_000, tanggal = hariIni.minusDays(2))
        keluar(9_000, tanggal = hariIni.minusDays(9)) // Di luar tanggal laporan.

        val laporan = buku.laporan(hariIni.minusDays(4), hariIni)
        assertEquals(listOf(5_000_000L, 3_200_000L, 1_800_000L), listOf(laporan.masuk, laporan.keluar, laporan.selisih))
        assertEquals(listOf("Sewa rumah", "Makan dan minum"), laporan.keluarPerKategori.map { it.nama })
        assertEquals("hanya kategori harian", listOf(1_200_000L), laporan.keluarPerHari.map { it.total })
        assertEquals(0L, buku.laporan(hariIni.minusDays(4), hariIni, dompetId = tunai).keluar)
        assertEquals("Tanggal akhir harus setelah tanggal awal.", ditolak { buku.laporan(hariIni, hariIni.minusDays(1)) })

        assertEquals(1, daftar("SEWA").size)
        assertEquals(1, daftar("1.200.000").size)
        assertEquals(4, daftar("").size)
        assertEquals("tanda persen bukan wildcard", 0, daftar("%").size)
    }

    @Test
    fun isiKategoriSamaDenganAngkaDiLaporan() = runBlocking {
        val awal = hariIni.minusDays(4)
        keluar(10_000, tanggal = awal)
        keluar(20_000)
        buku.hapus(keluar(5_000))
        keluar(7_000, tanggal = awal.minusDays(1)) // Di luar rentang.
        keluar(1_500_000, kategori = sewa)
        buku.catat(Catatan(KELUAR, 3_000, tunai, hariIni, kategoriId = makan))

        listOf(null, bank, tunai, digital).forEach { dompet ->
            val diLaporan = buku.laporan(awal, hariIni, dompet).keluarPerKategori.find { it.id == makan }
            val isi = db.transaksiDao()
                .pantau(dompetId = dompet, kategoriId = makan, awal = awal.toString(), akhir = hariIni.toString()).first()
            assertEquals(diLaporan?.total ?: 0, isi.sumOf { it.transaksi.nominal })
            assertEquals(diLaporan?.kali ?: 0, isi.size)
        }
        assertEquals("tanpa saringan tetap semuanya", 5, daftar().size)
    }

    @Test
    fun arusTiapRentangSamaDenganLaporannya() = runBlocking {
        val lalu = hariIni.minusMonths(1)
        buku.catat(Catatan(MASUK, 4_000_000, bank, lalu, kategoriId = gaji))
        keluar(1_500_000, kategori = sewa, tanggal = lalu)
        buku.catat(Catatan(MASUK, 5_000_000, bank, hariIni, kategoriId = gaji))
        keluar(25_000)
        // Pindah uang dan hutang bukan pemasukan atau pengeluaran.
        buku.catat(Catatan(MUTASI, 50_000, bank, hariIni, dompetTujuanId = tunai))
        buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Budi", 300_000, tunai, hariIni.plusDays(3)))

        val rentang = listOf(lalu.minusMonths(1), lalu, hariIni).map { buku.periode(it) }
        val arus = buku.arus(rentang)
        assertEquals(listOf(0L, 4_000_000L, 5_000_000L), arus.map { it.masuk })
        assertEquals(listOf(0L, 1_500_000L, 25_000L), arus.map { it.keluar })
        rentang.zip(arus).forEach { (r, a) -> assertEquals(buku.laporan(r.awal, r.akhir).selisih, a.selisih) }
        assertEquals(listOf(0L, 0L, 0L), buku.arus(rentang, dompetId = digital).map { it.masuk })
        assertEquals(arus.last(), buku.ringkasan().arus)

        val laporan = buku.laporan(hariIni, hariIni)
        assertEquals(listOf(300_000L, 0L), listOf(laporan.hutangMasuk, laporan.hutangKeluar))
    }

    @Test
    fun jatahRataMembagiBudgetHarianSebulanPenuh() = runBlocking {
        assertNull(buku.jatahRata(hariIni))
        buku.simpanBudget(SetelanBudget(5_000_000, 1, perKategori = mapOf(sewa to 2_000_000)))
        assertEquals(3_000_000L / hariIni.lengthOfMonth(), buku.jatahRata(hariIni))
        buku.simpanBudget(SetelanBudget(5_000_000, 1, jatahTetap = 75_000))
        assertEquals(75_000L, buku.jatahRata(hariIni))
    }

    @Test
    fun sampahDibuangSetelah30Hari() = runBlocking {
        val id = keluar(25_000)
        buku.hapus(id)
        kini = kini.plusDays(30)
        assertEquals(0, buku.bersihkanSampah())
        kini = kini.plusMinutes(1)
        assertEquals(1, buku.bersihkanSampah())
        assertNull(db.transaksiDao().ambil(id))
    }

    @Test
    fun kategoriOtomatisTidakBisaDiarsipkan() = runBlocking {
        val admin = db.kategoriDao().cariId(DataAwal.BIAYA_ADMIN, ArahKategori.KELUAR)!!
        assertEquals("Kategori ini dipakai otomatis, jadi tidak bisa diarsipkan.", ditolak { buku.arsipkanKategori(admin, true) })
        // Namanya boleh diganti, dan biaya admin tetap masuk ke kategori yang sama.
        buku.ubahKategori(admin, "Ongkos bank", SifatKategori.HARIAN)
        DataAwal.isi(db, denganContoh = false, kini = 0, hariIni = hariIni.toString())
        val id = buku.catat(Catatan(MUTASI, 10_000, bank, hariIni, dompetTujuanId = tunai, biayaAdmin = 2_500))
        assertEquals(admin, db.transaksiDao().biayaAdmin(id)!!.kategoriId)
    }

    @Test
    fun pembandingHanyaSampaiHariYangSama() = runBlocking {
        val lalu = hariIni.minusMonths(1) // 5 November
        keluar(100_000, tanggal = lalu)
        keluar(40_000, tanggal = lalu.plusDays(1))
        keluar(30_000)
        val (nov, des) = buku.periode(lalu) to buku.periode(hariIni)
        val p = buku.pembanding(des, nov)!!
        assertEquals(Periode(nov.awal, lalu), p.rentang)
        assertEquals(100_000L, p.laporan.keluar)
        assertEquals("garisnya tetap sebulan penuh", 140_000L, p.keluarPerHari.sumOf { it.total })
        assertNull("dompet ini tidak dipakai", buku.pembanding(des, nov, tunai))

        kini = kini.plusMonths(1)
        assertEquals("Desember sudah selesai", nov, buku.pembanding(des, nov)!!.rentang)
        db.pengaturanDao().simpan(Pengaturan(KunciAtur.MULAI_PAKAI, "2026-11-02"))
        assertNull("November belum tercatat penuh", buku.pembanding(des, nov))
    }

    @Test
    fun pantauanMemuatHutangDanPerkiraan() = runBlocking {
        val kosong = buku.pantauan()
        assertEquals(listOf(kosong.kini.periode), kosong.mendatang)
        assertNull(kosong.kini.perkiraan)

        buku.simpanBudget(SetelanBudget(3_100_000, 1))
        val raka = buku.catatHutang(HutangBaru(ArahHutang.HUTANG, "Raka", 600_000, null, LocalDate.of(2026, 12, 20), kali = 3))
        val sinta = buku.catatHutang(HutangBaru(ArahHutang.PIUTANG, "Sinta", 900_000, null, LocalDate.of(2027, 4, 20)))
        buku.bayarHutang(sinta, 100_000, bank)
        kini = kini.plusDays(5) // 10 Desember
        keluar(1_000_000)
        val p = buku.pantauan()
        assertEquals(listOf(raka), p.hutang.getValue(ArahHutang.HUTANG).map { it.ringkas.hutang.id })
        val piutang = p.hutang.getValue(ArahHutang.PIUTANG).single()
        assertEquals(800_000L, piutang.ringkas.sisa)
        assertEquals(Tanggungan(sinta, listOf(4 to 800_000L), sudahSetor = true), piutang.jadwal)
        assertEquals(listOf("2026-12-01", "2027-04-01"), listOf(p.mendatang.first(), p.mendatang.last()).map { it.awal.toString() })
        assertEquals(5, p.mendatang.size)
        assertEquals(listOf<Long?>(3_100_000, 3_100_000, 100_000), p.kini.run { listOf(perkiraan, budgetHarian, jatahRata) })
        assertEquals(6, p.arus.size)
        assertEquals(p.kini.laporan.selisih, p.arus.last().selisih)
        assertEquals("piutang tidak ikut rencana", listOf(raka), p.bahan.hutang.map { it.hutangId })
    }
}
