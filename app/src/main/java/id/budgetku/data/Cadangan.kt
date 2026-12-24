package id.budgetku.data

import android.content.Context
import androidx.room3.Transactor
import androidx.room3.executeSQL
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteException
import id.budgetku.inti.BerkasTerkunci
import id.budgetku.inti.InputDitolak
import id.budgetku.inti.tolakJika
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backup dan restore. File backup berisi salinan database dan semua foto nota, dikunci dengan password.
 * PIN tidak ikut, karena disimpan terpisah dari database.
 */
class Cadangan(
    private val context: Context,
    private val db: BudgetkuDatabase,
    private val buku: BukuKas,
    private val nota: PenyimpanNota,
) {
    private val sementara get() = File(context.cacheDir, "sementara").apply { mkdirs() }

    /** Dibuat utuh di ruang privat dulu, baru disalin ke [tujuan]. Jadi tidak ada backup setengah jadi yang terlihat benar. */
    suspend fun buat(password: String, tujuan: () -> OutputStream) = withContext(Dispatchers.IO) {
        tolakJika(password.length < BerkasTerkunci.PANJANG_PASSWORD) {
            "Password minimal ${BerkasTerkunci.PANJANG_PASSWORD} karakter."
        }
        val salinan = File(sementara, "salinan.db")
        val terkunci = File(sementara, "backup.tmp")
        try {
            salinan.delete()
            db.useWriterConnection { it.jalankan("VACUUM INTO ?", salinan.path) }
            ZipOutputStream(BerkasTerkunci.tulis(terkunci.outputStream().buffered(), password, VERSI_DATA)).use { zip ->
                zip.masukkan(NAMA_DB, salinan)
                db.notaDao().semuaNama().map(nota::berkas).filter(File::exists).forEach { zip.masukkan("$FOLDER_FOTO/${it.name}", it) }
            }
            tujuan().use { keluar -> terkunci.inputStream().use { it.copyTo(keluar) } }
            buku.catatBackup()
        } catch (_: IOException) {
            throw InputDitolak(GAGAL_TULIS)
        } catch (_: SQLiteException) {
            throw InputDitolak(GAGAL_TULIS)
        } catch (_: SecurityException) {
            throw InputDitolak(GAGAL_TULIS)
        } finally {
            salinan.delete()
            terkunci.delete()
        }
    }

    /** Password, keutuhan file, dan versinya diperiksa dulu. Data di HP baru diganti setelah semuanya lolos. */
    suspend fun pulihkan(password: String, sumber: () -> InputStream) = withContext(Dispatchers.IO) {
        val folder = File(sementara, "pulih")
        try {
            folder.deleteRecursively()
            folder.mkdirs()
            context.deleteDatabase(DB_PULIH)
            val berkasDb = context.getDatabasePath(DB_PULIH).apply { parentFile?.mkdirs() }

            BerkasTerkunci.buka(sumber().buffered(), password, VERSI_DATA).use { masuk -> bongkar(masuk, berkasDb, folder) }
            // Backup dari versi lama dinaikkan dulu ke bentuk tabel sekarang.
            BudgetkuDatabase.buka(context, DB_PULIH).run {
                try {
                    useWriterConnection { it.executeSQL("PRAGMA wal_checkpoint(TRUNCATE)") }
                } finally {
                    close()
                }
            }

            folder.listFiles().orEmpty().forEach { it.copyTo(nota.berkas(it.name), overwrite = true) }
            gantiIsi(berkasDb)
            buku.catatRestore()
        } catch (_: IOException) {
            throw InputDitolak("File tidak bisa dibaca atau penyimpanan HP penuh. Data di HP tidak diubah.")
        } catch (_: SQLiteException) {
            throw InputDitolak("Isi backup tidak bisa dipulihkan. Data di HP tidak diubah.")
        } catch (_: SecurityException) {
            throw InputDitolak("File tidak boleh dibuka. Pilih lagi filenya. Data di HP tidak diubah.")
        } finally {
            folder.deleteRecursively()
            context.deleteDatabase(DB_PULIH)
        }
    }

    private fun bongkar(masuk: InputStream, berkasDb: File, folder: File) {
        val zip = ZipInputStream(masuk)
        while (true) {
            val nama = zip.nextEntry?.name ?: break
            val tujuan = when {
                nama == NAMA_DB -> berkasDb
                // Nama lain ditolak, supaya isi file tidak pernah bisa menulis ke luar folder ini.
                NAMA_FOTO.matches(nama) -> File(folder, nama.substringAfter('/'))
                else -> throw IOException("Isi backup tidak dikenal")
            }
            tujuan.outputStream().use { zip.copyTo(it) }
        }
        if (!berkasDb.exists()) throw IOException("Backup tanpa database")
        // Dibaca sampai habis, supaya potongan terakhir ikut diperiksa keutuhannya.
        val sisa = ByteArray(8192)
        do { val terbaca = masuk.read(sisa) } while (terbaca >= 0)
    }

    /** Satu database transaction: semua tabel terganti, atau tidak satu pun. */
    private suspend fun gantiIsi(berkasDb: File) {
        db.useWriterConnection { sambungan ->
            sambungan.jalankan("ATTACH DATABASE ? AS cadangan", berkasDb.path)
            try {
                sambungan.immediateTransaction {
                    TABEL.asReversed().forEach { executeSQL("DELETE FROM main.$it") }
                    TABEL.forEach { tabel ->
                        val kolom = usePrepared("SELECT name FROM pragma_table_info('$tabel')") { baris ->
                            buildList { while (baris.step()) add("`${baris.getText(0)}`") }
                        }.joinToString()
                        executeSQL("INSERT INTO main.$tabel ($kolom) SELECT $kolom FROM cadangan.$tabel ORDER BY rowid")
                    }
                }
            } finally {
                sambungan.executeSQL("DETACH DATABASE cadangan")
            }
        }
        db.invalidationTracker.refreshAsync()
    }

    private suspend fun Transactor.jalankan(sql: String, isi: String) = usePrepared(sql) {
        it.bindText(1, isi)
        it.step()
    }

    private fun ZipOutputStream.masukkan(nama: String, berkas: File) {
        putNextEntry(ZipEntry(nama))
        berkas.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    private companion object {
        const val DB_PULIH = "pulih.db"
        const val NAMA_DB = "data.db"
        const val GAGAL_TULIS = "Backup gagal ditulis. Periksa sisa penyimpanan, lalu coba lagi."
        const val FOLDER_FOTO = "nota"
        val NAMA_FOTO = Regex("$FOLDER_FOTO/[0-9a-f-]{36}\\.jpg")

        /** Semua tabel, dan yang ditunjuk selalu ditulis sebelum yang menunjuk. */
        val TABEL = listOf(
            "dompet", "kategori", "hutang", "jadwal_hutang", "transaksi", "nota", "budget",
            "alert_terkirim", "log_aktivitas", "pengaturan",
        )
    }
}
