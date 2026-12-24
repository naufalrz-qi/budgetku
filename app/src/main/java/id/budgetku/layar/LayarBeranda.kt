package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.SaldoDompet
import id.budgetku.data.Transaksi
import id.budgetku.inti.Rupiah
import java.time.LocalDate

/** Layar utama. Jatah hari ini dan hutang terdekat menyusul di langkah Fase 4 berikutnya. */
@Composable
fun LayarBeranda(
    dompet: List<SaldoDompet>,
    /** null berarti masih memuat. */
    terakhir: List<Transaksi>?,
    nama: Nama,
    onPengaturan: () -> Unit,
    onTambahDompet: () -> Unit,
    onDompet: (Long) -> Unit,
    onSemuaTransaksi: () -> Unit,
    onLihat: (Long) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
        item { KepalaBeranda(dompet.sumOf { it.saldo }, onPengaturan) }
        item { SubJudul("Dompet") { TextButton(onTambahDompet) { Text("Tambah") } } }
        if (dompet.isEmpty()) item { TeksRedup("Belum ada dompet.") }
        items(dompet, key = { "dompet ${it.id}" }) { BarisDompet(it) { onDompet(it.id) } }

        item { SubJudul("Transaksi terakhir") { TextButton(onSemuaTransaksi) { Text("Semua") } } }
        if (terakhir?.isEmpty() == true) item { TeksRedup("Belum ada transaksi. Tekan tombol + untuk mencatat.") }
        items(terakhir.orEmpty(), key = { "transaksi ${it.id}" }) { t ->
            // Daftar ini tidak dikelompokkan per hari, jadi harinya ditulis di keterangan.
            SatuTransaksi(t, nama, "${kapan(LocalDate.parse(t.tanggalLokal))} · ${nama.keterangan(t)}", onLihat = onLihat)
        }
    }
}

@Composable
private fun KepalaBeranda(total: Long, onPengaturan: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Budgetku", style = MaterialTheme.typography.titleMedium)
                TombolIkon(Ikon.Atur, "Pengaturan", onPengaturan)
            }
            Text("Total uang", style = MaterialTheme.typography.bodyMedium)
            Text(Rupiah.tulis(total), style = MaterialTheme.typography.headlineLarge, maxLines = 1)
        }
    }
}
