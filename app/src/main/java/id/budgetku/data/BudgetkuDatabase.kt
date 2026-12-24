package id.budgetku.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Setiap kali bentuk tabel berubah: naikkan [Database.version] dan tambahkan Migration.
 * Jangan pernah mengubah tabel tanpa menaikkan versi, karena aplikasi akan gagal dibuka.
 */
@Database(
    version = 2,
    entities = [
        Dompet::class, Kategori::class, Transaksi::class, Nota::class, Budget::class,
        Hutang::class, JadwalHutang::class, AlertTerkirim::class, LogAktivitas::class, Pengaturan::class,
    ],
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // Kolom hutang.dihapus_utc.
    ],
)
abstract class BudgetkuDatabase : RoomDatabase() {
    abstract fun dompetDao(): DompetDao
    abstract fun kategoriDao(): KategoriDao
    abstract fun transaksiDao(): TransaksiDao
    abstract fun hutangDao(): HutangDao
    abstract fun budgetDao(): BudgetDao
    abstract fun alertDao(): AlertDao
    abstract fun logDao(): LogDao
    abstract fun pengaturanDao(): PengaturanDao

    companion object {
        fun buka(context: Context): BudgetkuDatabase =
            Room.databaseBuilder<BudgetkuDatabase>(context, "budgetku.db")
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
