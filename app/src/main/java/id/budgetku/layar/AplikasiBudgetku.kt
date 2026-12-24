package id.budgetku.layar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.budgetku.BudgetkuApp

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
        LayarKunci(kunci, bisaSidikJari, onSidikJari = { mintaSidikJari(kunci::sidikJariBerhasil) })
    }
}

/** Sambungan LayarKunci ke ViewModel-nya. Dipakai juga untuk ganti PIN. */
@Composable
fun LayarKunci(kunci: KunciViewModel, bisaSidikJari: Boolean, onSidikJari: () -> Unit, onTutup: (() -> Unit)? = null) {
    val keadaan by kunci.keadaan.collectAsStateWithLifecycle()
    LayarKunci(
        keadaan = keadaan,
        bisaSidikJari = bisaSidikJari,
        onKetik = kunci::ketik,
        onHapus = kunci::hapus,
        onSidikJari = onSidikJari,
        onLupaPin = kunci::lupaPin,
        onUbahKode = kunci::ubahKode,
        onKirimKode = kunci::kirimKode,
        onKodeTersimpan = kunci::kodeTersimpan,
        onKembali = kunci::mulaiDariAwal,
        onTutup = onTutup,
    )
}
