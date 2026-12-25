package id.budgetku

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.budgetku.data.JadwalBerikut
import id.budgetku.data.KunciAtur
import id.budgetku.inti.Rupiah
import id.budgetku.layar.judulPengingat
import id.budgetku.layar.tutupNominal
import id.budgetku.layar.tempo
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Pengingat hutang tiap hari sekitar pukul 09.00. Kalau HP mati jam itu, WorkManager menjalankannya setelah HP menyala. */
class Pengingat(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val aplikasi = applicationContext as BudgetkuApp
        val sensor = aplikasi.db.pengaturanDao().ambil(KunciAtur.SENSOR) == "1"
        aplikasi.buku.pengingatHariIni().forEach { tampilkan(applicationContext, it, sensor) }
        // Jam berikutnya diatur ulang tiap kali, supaya tidak bergeser sedikit demi sedikit dari pukul 09.00.
        jadwalkan(applicationContext, ExistingPeriodicWorkPolicy.UPDATE)
        return Result.success()
    }

    companion object {
        const val HUTANG = "hutang"
        private const val NAMA = "pengingat_hutang"
        private val JAM = LocalTime.of(9, 0)

        /** KEEP: jadwal yang sudah ada tidak diganti, supaya pengingat yang tertunda karena HP mati tetap muncul. */
        fun jadwalkan(context: Context, kalauSudahAda: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP) {
            val kini = ZonedDateTime.now()
            val hariIni = kini.with(JAM)
            val berikutnya = if (kini < hariIni) hariIni else hariIni.plusDays(1)
            val tugas = PeriodicWorkRequestBuilder<Pengingat>(1, TimeUnit.DAYS)
                .setNextScheduleTimeOverride(berikutnya.toInstant().toEpochMilli())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAMA, kalauSudahAda, tugas)
        }

        fun diizinkan(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Tanpa izin, tidak terjadi apa-apa. Pengingatnya tetap ada di layar utama. */
        @SuppressLint("MissingPermission") // Izinnya diperiksa oleh diizinkan().
        fun tampilkan(context: Context, jadwal: JadwalBerikut, sensor: Boolean) {
            if (!diizinkan(context)) return
            val penampil = NotificationManagerCompat.from(context)
            penampil.createNotificationChannel(
                NotificationChannel(NAMA, "Pengingat hutang", NotificationManager.IMPORTANCE_DEFAULT)
            )
            val id = jadwal.hutang.id
            val buka = Intent(context, MainActivity::class.java).putExtra(HUTANG, id)
            val isi = "${Rupiah.tulis(jadwal.sisa)}, ${tempo(jadwal.tempo, LocalDate.now())}."
            fun dasar(judul: String) = NotificationCompat.Builder(context, NAMA)
                .setSmallIcon(R.drawable.ikon_polos)
                .setContentTitle(judul)
            penampil.notify(
                id.toInt(),
                dasar(judulPengingat(jadwal.hutang))
                    .setContentText(if (sensor) tutupNominal(isi) else isi)
                    .setContentIntent(
                        PendingIntent.getActivity(context, id.toInt(), buka, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    )
                    .setAutoCancel(true)
                    // Di layar kunci, nama dan jumlahnya tidak ditampilkan.
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(dasar("Ada hutang yang perlu dicek").build())
                    .build(),
            )
        }
    }
}
