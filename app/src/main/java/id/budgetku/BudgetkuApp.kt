package id.budgetku

import android.app.Application
import android.os.SystemClock
import android.util.Log
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.DataAwal
import id.budgetku.data.LogAktivitas
import id.budgetku.data.PenyimpanKunciHp
import id.budgetku.inti.KunciAplikasi
import id.budgetku.inti.Sesi
import java.time.LocalDate
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Dibuat satu kali saat aplikasi dinyalakan. Semua layar mengambil database dan kunci dari sini. */
class BudgetkuApp : Application() {
    val db: BudgetkuDatabase by lazy { BudgetkuDatabase.buka(this) }
    val buku: BukuKas by lazy { BukuKas(db) }
    val kunci: KunciAplikasi by lazy { KunciAplikasi(PenyimpanKunciHp(this), SystemClock::elapsedRealtime) }
    val sesi = Sesi()

    private val latar = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, galat ->
            Log.e("Budgetku", "Tugas latar belakang gagal", galat)
        }
    )

    override fun onCreate() {
        super.onCreate()
        latar.launch {
            DataAwal.isi(
                db = db,
                denganContoh = BuildConfig.DEBUG,
                kini = System.currentTimeMillis(),
                hariIni = LocalDate.now().toString(),
            )
            buku.bersihkanSampah()
        }
    }

    /** Mencatat aktivitas penting tanpa membuat layar menunggu. */
    fun catat(aksi: String) {
        latar.launch { db.logDao().tambah(LogAktivitas(waktuUtc = System.currentTimeMillis(), aksi = aksi)) }
    }
}
