package id.budgetku.data

import androidx.sqlite.SQLiteException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import id.budgetku.data.JenisTransaksi.KELUAR
import id.budgetku.inti.InputDitolak
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Backup lalu restore dengan berkas database asli. Jumlahnya dari syarat di PRD: 1.000 transaksi dan 50 foto. */
@RunWith(AndroidJUnit4::class)
class CadanganTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = BudgetkuDatabase.buka(context, NAMA)
    private val buku = BukuKas(db)
    private val nota = PenyimpanNota(context)
    private val cadangan = Cadangan(context, db, buku, nota)
    private val hariIni = LocalDate.now()
    private val foto = List(50) { "${UUID.randomUUID()}.jpg" }

    @Before
    fun isi() = runBlocking {
        DataAwal.isi(db, denganContoh = true, kini = 0, hariIni = hariIni.toString())
        repeat(1_000) { ke ->
            val nama = foto.getOrNull(ke)
            if (nama != null) nota.berkas(nama).writeBytes(ByteArray(20_000) { (it * ke).toByte() })
            buku.catat(
                Catatan(KELUAR, 1_000L + ke, 1, hariIni, 1, foto = listOfNotNull(nama?.let { Foto(it, 20_000) }))
            )
        }
    }

    @After
    fun tutup() {
        db.close()
        context.deleteDatabase(NAMA)
        foto.forEach { nota.berkas(it).delete() }
    }

    private suspend fun saldo() = db.dompetDao().pantauSaldo().first()
    private suspend fun buat() = ByteArrayOutputStream().also { cadangan.buat("rahasia123") { it } }.toByteArray()
    private suspend fun ditolak(password: String, isi: ByteArray): String? = try {
        cadangan.pulihkan(password) { ByteArrayInputStream(isi) }
        null
    } catch (galat: InputDitolak) {
        galat.message
    }

    @Test
    fun seribuTransaksiDanLimaPuluhFotoKembaliUtuh() = runBlocking {
        val berkas = buat()
        val saldoLama = saldo()
        val transaksiLama = db.transaksiDao().pantau(batas = 5_000).first()
        val fotoPertama = nota.berkas(foto[1]).readBytes()

        // Seperti HP baru: fotonya tidak ada, datanya lain.
        foto.forEach { nota.berkas(it).delete() }
        buku.catat(Catatan(KELUAR, 77_000, 2, hariIni, 1))
        buku.tambahDompet("Dompet baru", JenisDompet.TUNAI, 9_000)

        cadangan.pulihkan("rahasia123") { ByteArrayInputStream(berkas) }
        assertEquals(saldoLama, saldo())
        assertEquals(transaksiLama, db.transaksiDao().pantau(batas = 5_000).first())
        assertEquals(foto.toSet(), db.notaDao().semuaNama().toSet())
        assertArrayEquals(fotoPertama, nota.berkas(foto[1]).readBytes())
        assertTrue(foto.all { nota.berkas(it).length() == 20_000L })
        assertFalse(context.getDatabasePath("pulih.db").exists())
        // Nomor transaksi berikutnya tidak bertabrakan dengan yang baru dipulihkan.
        buku.catat(Catatan(KELUAR, 5_000, 2, hariIni, 1))
        assertEquals(transaksiLama.size + 1, db.transaksiDao().pantau(batas = 5_000).first().size)
    }

    @Test
    fun yangDitolakTidakMengubahData() = runBlocking {
        val berkas = buat()
        buku.catat(Catatan(KELUAR, 77_000, 2, hariIni, 1))
        val sekarang = saldo()

        assertEquals("Password backup salah. Data di HP tidak diubah.", ditolak("rahasia124", berkas))
        val rusak = "File backup rusak atau bukan dari Arunika Budget. Data di HP tidak diubah."
        assertEquals(rusak, ditolak("rahasia123", berkas.copyOf(berkas.size / 2)))
        assertEquals(rusak, ditolak("rahasia123", berkas.copyOf().also { it[it.size - 5] = (it[it.size - 5] + 1).toByte() }))
        assertEquals(sekarang, saldo())
    }

    @Test
    fun backupGagalDitulisDitolakDenganPesan() = runBlocking {
        val pesan = "Backup gagal ditulis. Periksa sisa penyimpanan, lalu coba lagi."
        for (galat in listOf(IOException("penuh"), SQLiteException("penuh"), SecurityException("izin dicabut"))) {
            try {
                cadangan.buat("rahasia123") { throw galat }
                fail("$galat tidak ditolak")
            } catch (ditolak: InputDitolak) {
                assertEquals(pesan, ditolak.message)
            }
        }
        assertEquals("tidak tercatat sebagai backup", null, db.pengaturanDao().ambil(KunciAtur.BACKUP_TERAKHIR))
    }

    private companion object {
        const val NAMA = "uji-cadangan.db"
    }
}
