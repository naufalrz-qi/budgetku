package id.budgetku.inti

import id.budgetku.data.KelompokKategori.KEBUTUHAN
import id.budgetku.data.KelompokKategori.KEINGINAN
import id.budgetku.data.KelompokKategori.TABUNGAN
import id.budgetku.data.TingkatAlert
import id.budgetku.inti.GayaRencana.AGRESIF
import id.budgetku.inti.GayaRencana.KONSERVATIF
import id.budgetku.inti.GayaRencana.MODERAT
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerencanaTest {
    private val sewa = Kebiasaan(1, KEBUTUHAN, tetap = true, rata = 1_500_000)
    private val makan = Kebiasaan(2, KEBUTUHAN, tetap = false, rata = 1_500_000)
    private val hiburan = Kebiasaan(3, KEINGINAN, tetap = false, rata = 1_000_000)
    private val biasa = listOf(sewa, makan, hiburan)

    /** 6 kali Rp200.000, dan Rp600.000 sekali bayar lima bulan lagi. */
    private val cicilan = Tanggungan(10, List(6) { it to 200_000L })
    private val sekali = Tanggungan(11, listOf(5 to 600_000L))

    private fun usul(gaya: GayaRencana, hutang: List<Tanggungan> = listOf(cicilan, sekali), pemasukan: Long = 5_000_000) =
        Perencana.usulkan(gaya, pemasukan, biasa, adaCatatan = true, hutang = hutang, danaAda = 0)

    @Test
    fun `setoran cukup untuk semua jatuh tempo`() {
        assertEquals(200_000L to 6, cicilan.setoran to cicilan.bulan)
        assertEquals("sekali bayar dicicil sampai jatuh tempo", 100_000L to 6, sekali.setoran to sekali.bulan)
        val sudah = Tanggungan(10, List(5) { it + 1 to 200_000L }, sudahSetor = true)
        assertEquals("setoran bulan ini beres, bulan depan tetap sama", 200_000L to 5, sudah.setoran to sudah.bulan)
        assertEquals("yang telat harus dibayar sekarang", 500_000L, Tanggungan(1, listOf(0 to 500_000L, 1 to 100_000L)).setoran)
        assertEquals("dibulatkan ke atas", 333_334L, Tanggungan(1, listOf(2 to 1_000_000L)).setoran)
        assertEquals(500_000L, Tanggungan(1, listOf(0 to 300_000L, 0 to 200_000L, 3 to 1L)).periodeIni)
    }

    @Test
    fun `tiga gaya membagi pemasukan yang sama dengan cara berbeda`() {
        // Kebutuhan 60%, keinginan 20%, dan hutang Rp300.000.
        assertEquals(Rencana(5_000_000, 60, 20, 20), usul(KONSERVATIF).rencana)
        assertEquals(Rencana(5_000_000, 59, 16, 25), usul(MODERAT).rencana)
        assertEquals(Rencana(5_000_000, 57, 12, 31), usul(AGRESIF).rencana)

        fun jatah(g: GayaRencana) = usul(g).run { listOf(hutang, percepat, darurat, bebas) }
        assertEquals(listOf(300_000L, 0L, 700_000L, 0L), jatah(KONSERVATIF))
        assertEquals(listOf(300_000L, 475_000L, 475_000L, 0L), jatah(MODERAT))
        assertEquals(listOf(300_000L, 1_000_000L, 250_000L, 0L), jatah(AGRESIF))

        val moderat = usul(MODERAT).perKategori
        assertEquals("tagihan tetap tidak dikurangi", 1_500_000L, moderat[1])
        assertEquals(listOf(1_450_000L, 800_000L), listOf(moderat[2], moderat[3]))
    }

    @Test
    fun `makin agresif makin cepat lunas dan dimulai dari yang terkecil`() {
        assertEquals(mapOf(10L to 6, 11L to 6), usul(KONSERVATIF).lunas)
        assertEquals(mapOf(10L to 3, 11L to 2), usul(MODERAT).lunas)
        assertEquals(mapOf(10L to 2, 11L to 1), usul(AGRESIF).lunas)
        // Target 6 x 3.000.000: enam bulan masing-masing 700.000, lalu sesudah lunas 1.000.000 per bulan.
        assertEquals(18_000_000L, usul(KONSERVATIF).targetDarurat)
        assertEquals(20, usul(KONSERVATIF).daruratPenuh)
        assertEquals(0, Perencana.usulkan(MODERAT, 5_000_000, biasa, true, emptyList(), danaAda = 50_000_000).daruratPenuh)
    }

    @Test
    fun `pemasukan yang tidak cukup dilaporkan kurangnya`() {
        val berat = Tanggungan(12, List(12) { it to 2_500_000L })
        val hasil = usul(KONSERVATIF, listOf(berat))
        assertEquals(500_000L, hasil.kurang)
        assertEquals("hutang didahulukan", Rencana(5_000_000, 50, 0, 50), hasil.rencana)
        val mustahil = usul(MODERAT, listOf(berat), pemasukan = 1_000_000)
        assertEquals(emptyMap<Long, Int>(), mustahil.lunas.filterValues { it <= 12 })
        mustahil.rencana.periksa()
    }

    @Test
    fun `tanpa catatan memakai pola umum dan tagihan yang sudah diisi`() {
        fun pola(g: GayaRencana, isi: List<Kebiasaan> = emptyList(), hutang: List<Tanggungan> = emptyList()) =
            Perencana.usulkan(g, 5_000_000, isi, adaCatatan = false, hutang = hutang, danaAda = 0).rencana
        assertEquals("contoh di PRD", Rencana(5_000_000, 50, 30, 20), pola(MODERAT))
        assertEquals(listOf(15, 20, 30), GayaRencana.entries.map { pola(it).tabungan })
        assertEquals("sewa lebih besar dari porsinya", 60, pola(MODERAT, listOf(sewa.copy(rata = 3_000_000))).kebutuhan)
        assertEquals("hutang mengambil jatah keinginan", Rencana(5_000_000, 50, 20, 30), pola(MODERAT, hutang = listOf(Tanggungan(1, listOf(0 to 1_500_000L)))))
        assertEquals("Isi pemasukan sebulan dulu.", runCatching { Perencana.usulkan(MODERAT, 0, biasa, true, emptyList(), 0) }.exceptionOrNull()?.message)
    }

    @Test
    fun `aturan pokok berlaku untuk keadaan apa pun`() {
        val acak = Random(7)
        repeat(3_000) { ke ->
            val pemasukan = acak.nextLong(500_000, 30_000_000)
            val isi = List(acak.nextInt(0, 8)) {
                Kebiasaan(it.toLong(), if (acak.nextBoolean()) KEBUTUHAN else KEINGINAN, acak.nextInt(3) == 0, acak.nextLong(1, pemasukan / 4))
            }
            val hutang = List(acak.nextInt(0, 4)) { id ->
                val mulai = acak.nextInt(0, 3)
                Tanggungan(100L + id, List(acak.nextInt(1, 12)) { mulai + it to acak.nextLong(1, pemasukan / 6) }, acak.nextBoolean())
            }
            val catatan = isi.isNotEmpty() && acak.nextInt(5) > 0
            val dana = acak.nextLong(0, pemasukan * 5)
            val hasil = GayaRencana.entries.map { Perencana.usulkan(it, pemasukan, isi.filter { k -> catatan || k.tetap }, catatan, hutang, dana) }
            hasil.forEach { u ->
                u.rencana.periksa()
                assertEquals("kasus $ke", u.rencana.nominal(TABUNGAN), u.hutang + u.percepat + u.darurat + u.bebas)
                assertEquals("kasus $ke", u.hutang + u.percepat, u.setoranPertama.values.sum())
                if (u.kurang > 0) assertEquals("kasus $ke", 0, u.percepat)
                if (u.kurang == 0L) {
                    assertEquals("kasus $ke: setoran wajib selalu terbayar", hutang.sumOf { it.setoran }, u.hutang)
                    assertTrue("kasus $ke: tidak lebih lambat dari jadwal", hutang.all { u.lunas.getValue(it.hutangId) <= it.bulan })
                }
            }
            assertEquals("kasus $ke: tabungan naik bersama gayanya", hasil.map { it.rencana.tabungan }.sorted(), hasil.map { it.rencana.tabungan })
        }
    }

    @Test
    fun `analisis menandai yang perlu diperhatikan`() {
        fun cek(pemasukan: Long, hutang: List<Tanggungan> = emptyList(), dana: Long = 0, bulan: Int = 3, budget: Long? = null) =
            Perencana.analisis(pemasukan, biasa, bulan, 200_000, hutang, dana, budget).associateBy { it.judul }

        val sehat = cek(10_000_000, listOf(cicilan), dana = 9_000_000)
        assertTrue(sehat.values.all { it.tingkat == null })
        assertEquals("Belanja dan hutang Rp4.200.000 sebulan, 42% dari pemasukan.", sehat["Arus uang"]?.isi)
        assertEquals("Uang yang tidak terpakai cukup untuk 3,0 bulan kebutuhan. Umumnya 3 sampai 6 bulan.", sehat["Dana darurat"]?.isi)
        assertEquals("Siapkan Rp200.000 sebulan, rata-rata dari 3 bulan terakhir.", sehat["Dana tak terduga"]?.isi)

        assertEquals("Uangmu pas-pasan sampai gajian. Umumnya punya cadangan 3 sampai 6 bulan kebutuhan.", cek(10_000_000)["Dana darurat"]?.isi)
        assertEquals("Belanja Rp4.000.000 sebulan, lebih Rp1.000.000 dari pemasukan.", cek(3_000_000)["Arus uang"]?.isi)
        assertEquals(TingkatAlert.MERAH, cek(3_000_000)["Arus uang"]?.tingkat)
        assertEquals(TingkatAlert.KUNING, cek(4_400_000)["Arus uang"]?.tingkat)
        assertEquals(TingkatAlert.KUNING, cek(3_000_000)["Keinginan"]?.tingkat)
        fun beban(setoran: Long) = cek(10_000_000, listOf(Tanggungan(1, listOf(0 to setoran))))["Beban hutang"]?.tingkat
        assertEquals(listOf(null, TingkatAlert.KUNING, TingkatAlert.MERAH), listOf(3_000_000L, 3_100_000, 5_100_000).map(::beban))
        assertNull(cek(5_000_000, budget = 5_000_000)["Budget sekarang"])
        assertEquals(TingkatAlert.KUNING, cek(5_000_000, listOf(cicilan), budget = 5_000_000)["Budget sekarang"]?.tingkat)

        val baru = cek(5_000_000, bulan = 0)
        assertEquals(setOf("Dana tak terduga"), baru.keys)
        assertEquals("Data belum cukup. Butuh catatan 3 bulan.", baru.values.single().isi)
        assertTrue(cek(0).isEmpty())
    }

    @Test
    fun `bulan jatuh tempo dihitung dari periode gajian`() {
        val periode = Periode.yangMemuat(LocalDate.of(2026, 12, 25), 25)
        val hari = listOf("2026-11-01", "2027-01-24", "2027-01-25", "2027-02-24", "2027-12-25").map(LocalDate::parse)
        assertEquals(listOf(0, 0, 1, 1, 12), hari.map { periode.bulanKe(it, 25) })
    }
}
