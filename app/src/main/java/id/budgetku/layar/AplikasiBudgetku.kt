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

    if (terbuka) {
        LayarUtama(db = aplikasi.db, buku = aplikasi.buku, onKunci = aplikasi.sesi::kunci)
    } else {
        val kunci = viewModel { KunciViewModel(aplikasi.kunci, aplikasi.sesi, aplikasi::catat) }
        val keadaan by kunci.keadaan.collectAsStateWithLifecycle()
        LayarKunci(
            keadaan = keadaan,
            bisaSidikJari = bisaSidikJari,
            onKetik = kunci::ketik,
            onHapus = kunci::hapus,
            onSidikJari = { mintaSidikJari(kunci::sidikJariBerhasil) },
            onLupaPin = kunci::lupaPin,
            onUbahKode = kunci::ubahKode,
            onKirimKode = kunci::kirimKode,
            onKodeTersimpan = kunci::kodeTersimpan,
            onKembali = kunci::mulaiDariAwal,
        )
    }
}
