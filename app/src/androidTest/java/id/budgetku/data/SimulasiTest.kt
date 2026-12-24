package id.budgetku.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.budgetku.data.JenisTransaksi.HUTANG_KELUAR
import id.budgetku.data.JenisTransaksi.HUTANG_MASUK
import id.budgetku.data.JenisTransaksi.KELUAR
import id.budgetku.data.JenisTransaksi.MASUK
import id.budgetku.data.JenisTransaksi.MUTASI
import id.budgetku.data.JenisTransaksi.PENYESUAIAN_KURANG
import id.budgetku.data.JenisTransaksi.PENYESUAIAN_TAMBAH
import id.budgetku.inti.InputDitolak
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fase 5 di PRD: beberapa bulan pemakaian acak, dan setiap harinya semua angka dicocokkan dengan [Buku tulis][Tulis],
 * yaitu catatan kedua yang sengaja dihitung dengan cara paling lugu dan tidak memakai kode aplikasi.
 * Angka acaknya selalu sama untuk benih yang sama, jadi kegagalan bisa diulang.
 */
@RunWith(AndroidJUnit4::class)
class SimulasiTest {
    @Test
    fun empatBulanAcakSelaluCocokDenganHitunganManual() {
        for (benih in BENIH) runBlocking { Simulasi(benih).jalankan(hari = 125) }
    }

    /** Satu baris di buku tulis. Biaya admin ditulis di baris mutasinya, bukan sebagai baris sendiri. */
    private data class Tulis(
        val id: Long, val jenis: JenisTransaksi, val nominal: Long, val dompet: Long, val tanggal: LocalDate,
        val kategori: Long? = null, val tujuan: Long? = null, val admin: Long = 0, val hutang: Long? = null,
        val hidup: Boolean = true,
    )

    private data class TulisHutang(
        val id: Long, val arah: ArahHutang, val pokok: Long, val tempo: List<Pair<LocalDate, Long>>,
        val dompet: Long?, val hidup: Boolean = true,
    )

    private class Simulasi(private val benih: Int) {
        val db = Room.inMemoryDatabaseBuilder<BudgetkuDatabase>(
            InstrumentationRegistry.getInstrumentation().targetContext
        ).setDriver(BundledSQLiteDriver()).build()
        val acak = Random(benih)
        val mulai: LocalDate = LocalDate.of(2026, 11, 1).plusDays(acak.nextLong(60))
        val gajian = listOf(1, 5, 25, 28, 31)[benih % 5]
        var kini: ZonedDateTime = mulai.atTime(8, 0).atZone(ZoneId.of("Asia/Jakarta"))
        val hariIni: LocalDate get() = kini.toLocalDate()
        val buku = BukuKas(db) { kini }

        val saldoAwal = mutableMapOf<Long, Long>()
        val baris = mutableListOf<Tulis>()
        val hutang = mutableListOf<TulisHutang>()
        val budget = mutableListOf<Pair<LocalDate, SetelanBudget>>()
        val alertMuncul = mutableSetOf<Triple<String, String, TingkatAlert>>()
        lateinit var kategori: List<Kategori>
        var admin = 0L
        var bunga = 0L

        suspend fun jalankan(hari: Int) {
            try {
                DataAwal.isi(db, denganContoh = false, kini = 0, hariIni = mulai.toString())
                kategori = db.kategoriDao().semua()
                admin = db.kategoriDao().cariId("Biaya admin", ArahKategori.KELUAR)!!
                bunga = db.kategoriDao().cariId("Bunga dan denda", ArahKategori.KELUAR)!!
                listOf("Tunai" to 500_000L, "Bank" to 4_000_000L, "Digital" to 0L).forEach { (nama, saldo) ->
                    saldoAwal[buku.tambahDompet(nama, JenisDompet.BANK, saldo)] = saldo
                }
                repeat(hari) {
                    repeat(acak.nextInt(1, 7)) {
                        // Tiap aksi di detik berbeda, sama seperti orang memakai HP.
                        kini = kini.plusSeconds(acak.nextLong(1, 3_000))
                        aksi()
                    }
                    cocokkan()
                    kini = kini.plusDays(1).withHour(8)
                }
            } catch (galat: Throwable) {
                throw AssertionError("benih $benih, tanggal $hariIni: ${galat.message}", galat)
            } finally {
                db.close()
            }
        }

        fun nominal() = acak.nextLong(1, 400) * 500 + acak.nextLong(0, 3)
        fun dompet() = saldoAwal.keys.random(acak)
        fun kategori(arah: ArahKategori) = kategori.filter { it.arah == arah }.random(acak).id
        fun tanggal(): LocalDate = hariIni.minusDays(if (acak.nextInt(4) == 0) acak.nextLong(45) else 0)

        fun catatan(): Catatan {
            val jenis = listOf(KELUAR, KELUAR, KELUAR, MASUK, MUTASI).random(acak)
            val asal = dompet()
            return when (jenis) {
                MUTASI -> Catatan(
                    MUTASI, nominal(), asal, tanggal(), dompetTujuanId = (saldoAwal.keys - asal).random(acak),
                    biayaAdmin = if (acak.nextBoolean()) acak.nextLong(1, 7_000) else 0,
                )
                MASUK -> Catatan(MASUK, nominal() * 12, asal, tanggal(), kategori(ArahKategori.MASUK))
                else -> Catatan(KELUAR, nominal(), asal, tanggal(), kategori(ArahKategori.KELUAR))
            }
        }

        fun Catatan.tulis(id: Long) = Tulis(id, jenis, nominal, dompetId, tanggal, kategoriId, dompetTujuanId, biayaAdmin)

        suspend fun aksi() {
            when (acak.nextInt(20)) {
                in 0..8 -> catatan().let { baris += it.tulis(buku.catat(it)) }
                9, 10 -> ubah()
                11, 12 -> hapus()
                13 -> pulihkan()
                14 -> cocokkanSaldo()
                15 -> hutangBaru()
                16, 17 -> bayar()
                18 -> hapusAtauPulihkanHutang()
                19 -> if (acak.nextInt(4) == 0 || budget.isEmpty()) simpanBudget()
            }
        }

        fun ganti(lama: Tulis, baru: Tulis) { baris[baris.indexOf(lama)] = baru }

        suspend fun ubah() {
            val lama = baris.filter { it.hidup && it.jenis in setOf(MASUK, KELUAR, MUTASI) && it.id > 0 }.randomOrNull(acak) ?: return
            val baru = catatan()
            buku.ubah(lama.id, baru)
            ganti(lama, baru.tulis(lama.id))
        }

        suspend fun hapus() {
            val t = baris.filter { it.hidup && it.id > 0 }.randomOrNull(acak) ?: return
            buku.hapus(t.id)
            ganti(t, t.copy(hidup = false))
        }

        suspend fun pulihkan() {
            // Yang hampir 30 hari dilewati, karena memang boleh dibuang permanen.
            val t = baris.filter { !it.hidup && it.id > 0 }.randomOrNull(acak) ?: return
            val h = hutang.find { it.id == t.hutang }
            val boleh = h == null || (h.hidup && t.jenis == jenisBayar(h.arah) && t.nominal <= sisa(h))
            try {
                buku.pulihkan(t.id)
                assertTrue("pembayaran berlebih ikut dipulihkan", boleh)
                ganti(t, t.copy(hidup = true))
            } catch (galat: InputDitolak) {
                assertTrue("pulihkan ditolak: ${galat.message}", !boleh)
            }
        }

        suspend fun cocokkanSaldo() {
            val d = dompet()
            val asli = acak.nextLong(0, 3_000_000)
            val selisih = asli - saldo(d)
            assertEquals("selisih saldo", selisih, buku.cocokkanSaldo(d, asli))
            if (selisih == 0L) return
            val id = db.transaksiDao().pantau(batas = 5_000).first().maxOf { it.transaksi.id }
            baris += Tulis(id, if (selisih > 0) PENYESUAIAN_TAMBAH else PENYESUAIAN_KURANG, kotlin.math.abs(selisih), d, hariIni)
        }

        fun jenisBayar(arah: ArahHutang) = if (arah == ArahHutang.HUTANG) HUTANG_KELUAR else HUTANG_MASUK
        fun jenisAwal(arah: ArahHutang) = if (arah == ArahHutang.HUTANG) HUTANG_MASUK else HUTANG_KELUAR
        fun dibayar(h: TulisHutang) = baris.filter { it.hidup && it.hutang == h.id && it.id > 0 }.sumOf { it.nominal }
        fun sisa(h: TulisHutang) = h.pokok - dibayar(h)

        suspend fun hutangBaru() {
            val arah = ArahHutang.entries.random(acak)
            val kali = acak.nextInt(1, 7)
            val pokok = nominal() * 5 + 10
            val asal = if (acak.nextInt(3) == 0) null else dompet()
            val pertama = hariIni.plusDays(acak.nextLong(0, 40))
            val id = buku.catatHutang(HutangBaru(arah, "Orang ${hutang.size}", pokok, asal, pertama, kali))
            val rata = pokok / kali
            val tempo = List(kali) { pertama.plusMonths(it.toLong()) to if (it == kali - 1) pokok - rata * (kali - 1) else rata }
            hutang += TulisHutang(id, arah, pokok, tempo, asal)
            // Uang awal tidak bisa dihapus sendiri, jadi id-nya dibuat negatif supaya tidak ikut terpilih.
            if (asal != null) baris += Tulis(-id, jenisAwal(arah), pokok, asal, hariIni, hutang = id)
        }

        suspend fun bayar() {
            val h = hutang.filter { it.hidup }.randomOrNull(acak) ?: return
            val sisa = sisa(h)
            val nominal = if (acak.nextInt(3) == 0) sisa else acak.nextLong(1, sisa + 2_000)
            val denda = if (h.arah == ArahHutang.HUTANG && acak.nextInt(3) == 0) acak.nextLong(1, 20_000) else 0
            val asal = dompet()
            val sebelum = db.transaksiDao().pantau(batas = 5_000).first().map { it.transaksi.id }.toSet()
            try {
                buku.bayarHutang(h.id, nominal, asal, denda)
                assertTrue("bayar $nominal dari sisa $sisa diterima", nominal in 1..sisa)
            } catch (galat: InputDitolak) {
                assertTrue("bayar ditolak: ${galat.message}", nominal !in 1..sisa)
                return
            }
            db.transaksiDao().pantau(batas = 5_000).first().map { it.transaksi }.filter { it.id !in sebelum }.forEach {
                baris += if (it.jenis == KELUAR) Tulis(it.id, KELUAR, denda, asal, hariIni, bunga)
                else Tulis(it.id, jenisBayar(h.arah), nominal, asal, hariIni, hutang = h.id)
            }
        }

        suspend fun hapusAtauPulihkanHutang() {
            val h = hutang.randomOrNull(acak) ?: return
            val uangAwal = baris.find { it.id == -h.id }
            if (h.hidup) {
                val adaBayaran = dibayar(h) > 0
                try {
                    buku.hapusHutang(h.id)
                    assertTrue("hutang yang sudah dibayar terhapus", !adaBayaran)
                } catch (galat: InputDitolak) {
                    assertEquals("Sudah ada pembayaran. Hapus dulu pembayarannya.", galat.message)
                    assertTrue("hutang tanpa pembayaran gagal dihapus", adaBayaran)
                    return
                }
            } else {
                buku.pulihkanHutang(h.id)
            }
            hutang[hutang.indexOf(h)] = h.copy(hidup = !h.hidup)
            uangAwal?.let { ganti(it, it.copy(hidup = !h.hidup)) }
        }

        suspend fun simpanBudget() {
            val keluar = kategori.filter { it.arah == ArahKategori.KELUAR }
            val pilihan = keluar.shuffled(acak).take(4).associate { it.id to acak.nextLong(1, 12) * 100_000 }
            val isi = SetelanBudget(
                total = pilihan.values.sum() + acak.nextLong(0, 3_000_000), tanggalGajian = gajian,
                ambangPersen = listOf(50, 80, 95).random(acak),
                jatahTetap = if (acak.nextInt(4) == 0) acak.nextLong(1, 200) * 1_000 else 0, perKategori = pilihan,
            )
            buku.simpanBudget(isi)
            val awal = periode(hariIni, gajian).first
            budget.removeAll { it.first == awal }
            budget += awal to isi
        }

        /** Dicari dengan mundur dan maju sehari demi sehari, bukan dengan rumus. */
        fun periode(hari: LocalDate, patokan: Int = if (budget.isEmpty()) 1 else gajian): Pair<LocalDate, LocalDate> {
            fun mulai(h: LocalDate) = h.dayOfMonth == minOf(patokan, h.lengthOfMonth())
            var awal = hari
            while (!mulai(awal)) awal = awal.minusDays(1)
            var akhir = hari.plusDays(1)
            while (!mulai(akhir)) akhir = akhir.plusDays(1)
            return awal to akhir.minusDays(1)
        }

        /** Biaya admin menjadi baris pengeluaran biasa. */
        fun semua() = baris.filter { it.hidup }.flatMap {
            if (it.admin == 0L) listOf(it)
            else listOf(it, Tulis(0, KELUAR, it.admin, it.dompet, it.tanggal, admin))
        }

        fun saldo(d: Long): Long {
            var saldo = saldoAwal.getValue(d)
            for (t in semua()) {
                if (t.dompet == d) saldo += if (t.jenis in setOf(MASUK, HUTANG_MASUK, PENYESUAIAN_TAMBAH)) t.nominal else -t.nominal
                if (t.tujuan == d) saldo += t.nominal
            }
            return saldo
        }

        suspend fun cocokkan() {
            saldoAwal.keys.forEach { assertEquals("saldo dompet $it", saldo(it), db.dompetDao().saldo(it)!!.saldo) }
            val (awal, akhir) = periode(hariIni)
            cocokkanLaporan(awal, akhir, null)
            cocokkanLaporan(hariIni.minusDays(acak.nextLong(60)), hariIni, dompet())
            cocokkanJatahDanAlert(awal, akhir)
            cocokkanHutang()
            val ringkasan = buku.ringkasan()
            assertEquals("masuk bulan ini", total(MASUK, awal, akhir), ringkasan.arus.masuk)
            assertEquals("keluar bulan ini", total(KELUAR, awal, akhir), ringkasan.arus.keluar)
        }

        fun total(jenis: JenisTransaksi, a: LocalDate, z: LocalDate) =
            semua().filter { it.jenis == jenis && it.tanggal >= a && it.tanggal <= z }.sumOf { it.nominal }

        suspend fun cocokkanLaporan(a: LocalDate, z: LocalDate, d: Long?) {
            val pilih = semua().filter { it.tanggal >= a && it.tanggal <= z && (d == null || it.dompet == d || it.tujuan == d) }
            fun jumlah(vararg jenis: JenisTransaksi) = pilih.filter { it.jenis in jenis }.sumOf { it.nominal }
            val l = buku.laporan(a, z, d)
            assertEquals("masuk", jumlah(MASUK), l.masuk)
            assertEquals("keluar", jumlah(KELUAR), l.keluar)
            assertEquals("selisih", jumlah(MASUK) - jumlah(KELUAR), l.selisih)
            assertEquals("mutasi", jumlah(MUTASI), l.mutasi)
            assertEquals("penyesuaian", jumlah(PENYESUAIAN_TAMBAH) - jumlah(PENYESUAIAN_KURANG), l.penyesuaian)
            assertEquals("hutang masuk", jumlah(HUTANG_MASUK), l.hutangMasuk)
            assertEquals("hutang keluar", jumlah(HUTANG_KELUAR), l.hutangKeluar)
            fun perKategori(jenis: JenisTransaksi) =
                pilih.filter { it.jenis == jenis }.groupBy { it.kategori!! }.mapValues { (_, isi) -> isi.sumOf { it.nominal } }
            assertEquals("per kategori keluar", perKategori(KELUAR), l.keluarPerKategori.associate { it.id to it.total })
            assertEquals("per kategori masuk", perKategori(MASUK), l.masukPerKategori.associate { it.id to it.total })
            val perHari = pilih.filter { harian(it) }.groupBy { it.tanggal.toString() }.mapValues { (_, isi) -> isi.sumOf { it.nominal } }
            assertEquals("per hari", perHari, l.keluarPerHari.associate { it.tanggal to it.total })
        }

        fun tetap(id: Long?) = kategori.first { it.id == id }.sifat == SifatKategori.TETAP
        fun harian(t: Tulis) = t.jenis == KELUAR && !tetap(t.kategori)

        suspend fun cocokkanJatahDanAlert(awal: LocalDate, akhir: LocalDate) {
            val jatah = buku.jatahHariIni()
            val b = budget.filter { it.first <= awal }.maxByOrNull { it.first }?.second
            if (b == null) return assertEquals("jatah tanpa budget", null, jatah)
            fun jarak(x: LocalDate, y: LocalDate) = ChronoUnit.DAYS.between(x, y) + 1

            val sejak = maxOf(awal, mulai)
            fun porsi(n: Long) = n * jarak(sejak, akhir) / jarak(awal, akhir)
            val budgetTetap = b.perKategori.filterKeys { tetap(it) }.values.sum()
            val budgetHarian = porsi(b.total - budgetTetap)
            val harian = semua().filter { harian(it) && it.tanggal >= sejak && it.tanggal <= hariIni }
            val kemarin = harian.filter { it.tanggal < hariIni }.sumOf { it.nominal }
            val sekarang = harian.filter { it.tanggal == hariIni }.sumOf { it.nominal }
            val jatahKini = when {
                b.jatahTetap > 0 -> b.jatahTetap
                kemarin >= budgetHarian -> 0
                else -> (budgetHarian - kemarin) / jarak(hariIni, akhir)
            }
            assertEquals("jatah hari ini", jatahKini, jatah!!.jatahHariIni)
            assertEquals("terpakai hari ini", sekarang, jatah.terpakaiHariIni)
            assertEquals("kelebihan", maxOf(0, kemarin + sekarang - budgetHarian), jatah.kelebihan)

            fun tingkat(pakai: Long, batas: Long, tetap: Boolean = false) = when {
                pakai > batas -> TingkatAlert.MERAH
                tetap || pakai == 0L || pakai * 100 < batas * b.ambangPersen -> null
                else -> TingkatAlert.KUNING
            }
            val sebulan = semua().filter { it.jenis == KELUAR && it.tanggal >= sejak && it.tanggal <= akhir }
            val harapan = buildMap {
                put("jatah_harian", tingkat(sekarang, jatahKini))
                put("budget_total", tingkat(sebulan.sumOf { it.nominal }, budgetTetap + budgetHarian))
                b.perKategori.forEach { (id, n) ->
                    val pakai = sebulan.filter { it.kategori == id }.sumOf { it.nominal }
                    if (pakai > 0) put("budget_kategori:$id", tingkat(pakai, if (tetap(id)) n else porsi(n), tetap(id)))
                }
            }.filterValues { it != null }
            assertEquals("alert", harapan, buku.alertSekarang().associate { it.sumber to it.tingkat })
            buku.alertBaru().forEach {
                assertTrue("alert ${it.sumber} muncul dua kali", alertMuncul.add(Triple(it.sumber, it.periode, it.tingkat)))
            }
            assertEquals("alert baru dipanggil lagi", emptyList<AlertBudget>(), buku.alertBaru())
        }

        suspend fun cocokkanHutang() {
            val harapan = hutang.filter { it.hidup && sisa(it) > 0 }.associate { h ->
                var kantong = dibayar(h)
                val (tempo, sisa) = h.tempo.firstNotNullOf { (tempo, n) ->
                    if (kantong >= n) { kantong -= n; null } else tempo to n - kantong
                }
                h.id to (tempo to sisa)
            }
            val jadwal = buku.jadwalBerikut()
            assertEquals("jadwal hutang", harapan, jadwal.associate { it.hutang.id to (it.tempo to it.sisa) })
            assertEquals("urutan jadwal", jadwal.map { it.tempo }.sorted(), jadwal.map { it.tempo })
            val diingatkan = harapan.filterValues { (tempo, _) ->
                hariIni == tempo.minusDays(3) || hariIni == tempo.minusDays(1) || (hariIni >= tempo && hariIni <= tempo.plusDays(7))
            }.keys
            assertEquals("pengingat", diingatkan, buku.pengingatHariIni().map { it.hutang.id }.toSet())
        }
    }

    private companion object {
        val BENIH = 1..5
    }
}
