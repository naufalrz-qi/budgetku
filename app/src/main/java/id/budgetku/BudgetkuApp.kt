package id.budgetku

import android.app.Application
import android.os.SystemClock
import android.util.Log
import id.budgetku.data.BudgetkuDatabase
import id.budgetku.data.BukuKas
import id.budgetku.data.Cadangan
import id.budgetku.data.CatatanError
import id.budgetku.data.DataAwal
import id.budgetku.data.LogAktivitas
import id.budgetku.data.PenyimpanKunciHp
import id.budgetku.data.PenyimpanNota
import id.budgetku.inti.KunciAplikasi
import id.budgetku.inti.Sesi
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Dibuat satu kali saat aplikasi dinyalakan. Semua layar mengambil database dan kunci dari sini. */
class BudgetkuApp : Application() {
    val db: BudgetkuDatabase by lazy { BudgetkuDatabase.buka(this) }
    val buku: BukuKas by lazy { BukuKas(db) }
    val kunci: KunciAplikasi by lazy { KunciAplikasi(PenyimpanKunciHp(this), SystemClock::elapsedRealtime) }
    val sesi = Sesi()
    val nota: PenyimpanNota by lazy { PenyimpanNota(this) }
    val cadangan: Cadangan by lazy { Cadangan(this, db, buku, nota) }
    val error: CatatanError by lazy { CatatanError(File(filesDir, "error.txt")) }

    /** Hutang yang dibuka lewat notifikasi. Halamannya baru tampil setelah PIN atau sidik jari lolos. */
    val hutangDibuka = MutableStateFlow<Long?>(null)

    private val latar = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, galat ->
            Log.e("Budgetku", "Tugas latar belakang gagal", galat)
            runCatching { error.tulis(BuildConfig.VERSION_NAME, galat) }
        }
    )

    override fun onCreate() {
        super.onCreate()
        error.pasang(BuildConfig.VERSION_NAME)
        latar.launch {
            // Sisa foto kamera atau backup yang prosesnya terputus.
            File(cacheDir, "sementara").deleteRecursively()
            DataAwal.isi(
                db = db,
                denganContoh = BuildConfig.DEBUG,
                kini = System.currentTimeMillis(),
                hariIni = LocalDate.now().toString(),
            )
            buku.bersihkanSampah()
            nota.bersihkan(dipakai = db.notaDao().semuaNama().toSet())
            Pengingat.jadwalkan(this@BudgetkuApp)
        }
    }

    /** Mencatat aktivitas penting tanpa membuat layar menunggu. */
    fun catat(aksi: String) {
        latar.launch { db.logDao().tambah(LogAktivitas(waktuUtc = System.currentTimeMillis(), aksi = aksi)) }
    }
}
