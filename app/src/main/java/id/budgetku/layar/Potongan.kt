package id.budgetku.layar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.budgetku.data.SaldoDompet
import id.budgetku.inti.Rupiah

// Potongan tampilan yang dipakai lebih dari satu layar.

const val PANJANG_NAMA = 30

/** Baris judul di atas layar. Tanpa [onKembali], tombol panahnya tidak muncul. */
@Composable
fun BarJudul(judul: String, onKembali: (() -> Unit)? = null, kanan: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = if (onKembali == null) 20.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onKembali != null) TombolIkon(Ikon.Balik, "Kembali", onKembali)
        Text(
            judul,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (onKembali == null) 0.dp else 4.dp).semantics { heading() },
        )
        kanan()
    }
}

@Composable
fun TombolIkon(ikon: ImageVector, keterangan: String, onKlik: () -> Unit) {
    IconButton(onClick = onKlik) { Icon(ikon, contentDescription = keterangan) }
}

@Composable
fun SubJudul(teks: String, kanan: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(teks, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        kanan()
    }
}

/** Satu baris daftar: judul dan keterangan di kiri, [kanan] di ujung. */
@Composable
fun Baris(
    judul: String,
    keterangan: String? = null,
    onKlik: (() -> Unit)? = null,
    kanan: @Composable () -> Unit = {},
) {
    Column(if (onKlik == null) Modifier else Modifier.clickable(onClick = onKlik)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(judul, style = MaterialTheme.typography.titleMedium)
                if (!keterangan.isNullOrEmpty()) TeksRedup(keterangan)
            }
            kanan()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun BarisDompet(dompet: SaldoDompet, onKlik: () -> Unit) {
    Baris(dompet.nama, dompet.jenis.teks, onKlik) {
        TeksNominal(Rupiah.tulis(dompet.saldo), if (dompet.saldo < 0) MaterialTheme.colorScheme.error else Color.Unspecified)
    }
}

@Composable
fun TeksNominal(teks: String, warna: Color = Color.Unspecified) {
    Text(teks, style = MaterialTheme.typography.titleMedium, color = warna, maxLines = 1)
}

@Composable
fun TeksRedup(teks: String, modifier: Modifier = Modifier) {
    Text(teks, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun IkonLanjut() {
    Icon(Ikon.Lanjut, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Alasan isian ditolak. Langsung dibacakan oleh pembaca layar saat muncul. */
@Composable
fun PesanGalat(pesan: String?, modifier: Modifier = Modifier) {
    if (pesan != null) {
        Text(
            pesan,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

/** Satu pilihan dari beberapa, misalnya kategori atau dompet. */
@Composable
fun Pilihan(teks: String, dipilih: Boolean, onPilih: () -> Unit) {
    FilterChip(
        selected = dipilih,
        onClick = onPilih,
        label = { Text(teks, style = MaterialTheme.typography.bodyLarge, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.heightIn(min = 44.dp),
    )
}

@Composable
fun <T> Segmen(pilihan: List<Pair<T, String>>, dipilih: T, onPilih: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        pilihan.forEachIndexed { ke, (nilai, teks) ->
            SegmentedButton(
                selected = nilai == dipilih,
                onClick = { onPilih(nilai) },
                shape = SegmentedButtonDefaults.itemShape(ke, pilihan.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                icon = {},
                label = { Text(teks, maxLines = 1) },
            )
        }
    }
}

@Composable
fun TombolUtama(teks: String, modifier: Modifier = Modifier, aktif: Boolean = true, onKlik: () -> Unit) {
    Button(onClick = onKlik, enabled = aktif, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(teks, style = MaterialTheme.typography.titleMedium)
    }
}

/** Tombol pendamping. [bahaya] dipakai untuk menghapus. */
@Composable
fun TombolKedua(
    teks: String,
    modifier: Modifier = Modifier,
    aktif: Boolean = true,
    bahaya: Boolean = false,
    onKlik: () -> Unit,
) {
    val warna = MaterialTheme.colorScheme
    Button(
        onClick = onKlik,
        enabled = aktif,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (bahaya) warna.errorContainer else warna.secondaryContainer,
            contentColor = if (bahaya) warna.onErrorContainer else warna.onSecondaryContainer,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text(teks, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun IsianTeks(label: String, isi: String, panjangMaksimal: Int, onUbah: (String) -> Unit) {
    OutlinedTextField(
        value = isi,
        onValueChange = { onUbah(it.take(panjangMaksimal)) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Titik ribuan muncul sambil mengetik. Kursor selalu di ujung, karena letak titiknya berpindah-pindah. */
@Composable
fun IsianUang(label: String, nominal: Long, onUbah: (Long) -> Unit) {
    val teks = if (nominal == 0L) "" else Rupiah.tulis(nominal)
    OutlinedTextField(
        value = TextFieldValue(teks, TextRange(teks.length)),
        onValueChange = { onUbah(it.text.filter(Char::isDigit).take(12).toLongOrNull() ?: 0) },
        label = { Text(label) },
        placeholder = { Text("Rp0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}
