package id.budgetku.layar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.budgetku.BudgetkuApp
import id.budgetku.inti.KodePemulihan
import java.time.LocalDate

/**
 * Pintu masuk semua tampilan. Selama terkunci, layar berisi data sama sekali tidak dibuat,
 * jadi tidak ada data yang bisa terlihat sebelum PIN atau sidik jari lolos.
 */
@Composable
fun AplikasiBudgetku(
    aplikasi: BudgetkuApp,
    bisaSidikJari: Boolean,
    mintaSidikJari: (berhasil: () -> Unit) -> Unit,
) {
    val terbuka by aplikasi.sesi.terbuka.collectAsStateWithLifecycle()
    val pemilih = ingatPemilih()

    if (terbuka) {
        LayarUtama(aplikasi, pemilih)
    } else {
        val kunci = viewModel { KunciViewModel(aplikasi.kunci, aplikasi.sesi, aplikasi::catat) }
        LayarKunci(kunci, pemilih, bisaSidikJari, onSidikJari = { mintaSidikJari(kunci::sidikJariBerhasil) })
    }
}

/** Sambungan LayarKunci ke ViewModel-nya. Dipakai juga untuk ganti PIN. */
@Composable
fun LayarKunci(
    kunci: KunciViewModel, pemilih: Pemilih, bisaSidikJari: Boolean, onSidikJari: () -> Unit, onTutup: (() -> Unit)? = null,
) {
    val keadaan by kunci.keadaan.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val teks = KodePemulihan.berkas(keadaan.kodeBaru, TANGGAL_TAHUN.format(LocalDate.now()))
    LayarKunci(
        keadaan = keadaan,
        bisaSidikJari = bisaSidikJari,
        onKetik = kunci::ketik,
        onHapus = kunci::hapus,
        onSidikJari = onSidikJari,
        onLupaPin = kunci::lupaPin,
        onUbahKode = kunci::ubahKode,
        onKirimKode = kunci::kirimKode,
        onSalinKode = { kunci.salinKode("Kode disalin.") { salinRahasia(context, KodePemulihan.tampil(keadaan.kodeBaru)) } },
        onSimpanKode = {
            val terbuka = pemilih.buatFile("kode-pemulihan-arunika-budget.txt") { tujuan ->
                kunci.salinKode("Kode tersimpan di file.") {
                    checkNotNull(context.contentResolver.openOutputStream(tujuan)).use { it.write(teks.toByteArray()) }
                }
            }
            if (!terbuka) kunci.salinKode("") { error("Aplikasi pengelola file tidak ada") }
        },
        onBagikanKode = {
            val kirim = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, teks)
            context.startActivity(Intent.createChooser(kirim, null))
        },
        onKodeTersimpan = kunci::kodeTersimpan,
        onKembali = kunci::mulaiDariAwal,
        onTutup = onTutup,
    )
}

/** Ditandai rahasia, supaya Android tidak menampilkan isinya di pratinjau papan klip. */
private fun salinRahasia(context: Context, teks: String) {
    val klip = ClipData.newPlainText("Kode pemulihan Budgetku", teks)
    // Nama lengkapnya ditulis sendiri, karena konstantanya baru ada di Android 13.
    klip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(klip)
}
