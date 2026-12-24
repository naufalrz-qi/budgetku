package id.budgetku.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Berjalan di HP atau emulator, memakai SQLite asli. Database-nya hanya di memori. */
@RunWith(AndroidJUnit4::class)
class SaldoDompetTest {
    private val db = Room.inMemoryDatabaseBuilder<BudgetkuDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext
    ).setDriver(BundledSQLiteDriver()).build()

    @After
    fun tutup() = db.close()

    private suspend fun saldo() = db.dompetDao().pantauSaldo().first().associate { it.nama to it.saldo }

    @Test
    fun saldoDataContohSamaDenganPrd() = runBlocking {
        DataAwal.isi(db, denganContoh = true, kini = 0, hariIni = "2027-01-25")
        assertEquals(
            mapOf("Tunai" to 775_000L, "Bank" to 1_899_000L, "Dompet digital" to 150_000L),
            saldo(),
        )
    }

    @Test
    fun dataAwalTidakTerisiDuaKali() = runBlocking {
        repeat(2) { DataAwal.isi(db, denganContoh = true, kini = 0, hariIni = "2027-01-25") }
        assertEquals(DataAwal.kategoriBawaan().size, db.kategoriDao().jumlah())
        assertEquals(3, saldo().size)
    }

    @Test
    fun transaksiYangDihapusTidakDihitung() = runBlocking {
        val tunai = db.dompetDao().tambah(
            Dompet(nama = "Tunai", jenis = JenisDompet.TUNAI, saldoAwal = 500_000, dibuatUtc = 0)
        )
        db.transaksiDao().tambah(
            Transaksi(
                jenis = JenisTransaksi.KELUAR, nominal = 25_000, dompetId = tunai,
                waktuUtc = 0, tanggalLokal = "2027-01-25", dihapusUtc = 1,
            )
        )
        assertEquals(500_000L, saldo()["Tunai"])
    }
}
