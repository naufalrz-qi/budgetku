package id.budgetku.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.budgetku.data.SaldoDompet
import id.budgetku.inti.Rupiah
import java.time.LocalDate

// Potongan tampilan yang dipakai lebih dari satu layar.

const val PANJANG_NAMA = 30
private const val SEHARI = 86_400_000L

/** true berarti semua nominal disembunyikan. Diisi sekali di LayarUtama. */
val LocalSensor = staticCompositionLocalOf { false }

/** Semua nominal di layar ditulis lewat sini, supaya sensor berlaku di mana-mana. */
@Composable
fun uang(nominal: Long): String = if (LocalSensor.current) NOMINAL_TERTUTUP else Rupiah.tulis(nominal)

// ---------- Judul dan daftar ----------

/** Baris judul di atas layar. Tanpa [onKembali], tombol panahnya tidak muncul. */
@Composable
fun BarJudul(judul: String, onKembali: (() -> Unit)? = null, kanan: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (onKembali == null) 20.dp else 8.dp, end = 8.dp),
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
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 40.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(teks, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        kanan()
    }
}

/** Satu baris daftar: ikon, judul dan keterangan di kiri, lalu [kanan] di ujung. */
@Composable
fun Baris(
    judul: String,
    keterangan: String? = null,
    onKlik: (() -> Unit)? = null,
    ikon: ImageVector? = null,
    genting: Boolean = false,
    /** Ikon berwarna, menggantikan [ikon]. */
    gaya: Gaya? = null,
    kanan: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (onKlik == null) Modifier else Modifier.clickable(onClick = onKlik))
            .heightIn(min = if (ikon == null && gaya == null) 48.dp else 54.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (gaya != null) IkonBulat(gaya.ikon, gaya.warna) else if (ikon != null) IkonBulat(ikon)
        Column(Modifier.weight(1f)) {
            Text(judul, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!keterangan.isNullOrEmpty()) TeksRedup(keterangan, genting = genting)
        }
        kanan()
    }
}

@Composable
fun IkonBulat(ikon: ImageVector, warna: Color = Color.Unspecified, ukuran: Dp = 38.dp) {
    val tema = MaterialTheme.colorScheme
    Box(
        Modifier.size(ukuran).background(if (warna.isSpecified) warna.copy(alpha = 0.16f) else tema.surfaceContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Dicampur sedikit dengan warna teks, supaya kuning dan warna muda lain tetap terbaca di atas dasarnya.
        val garis = if (warna.isSpecified) lerp(warna, tema.onSurface, 0.25f) else LocalContentColor.current
        Icon(ikon, contentDescription = null, tint = garis, modifier = Modifier.size(ukuran * 0.5f))
    }
}

@Composable
fun BarisSakelar(judul: String, keterangan: String, nyala: Boolean, onUbah: (Boolean) -> Unit, ikon: ImageVector? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(nyala, role = Role.Switch, onValueChange = onUbah)
            .heightIn(min = 54.dp)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ikon != null) IkonBulat(ikon)
        Column(Modifier.weight(1f)) {
            Text(judul, style = MaterialTheme.typography.titleMedium)
            TeksRedup(keterangan)
        }
        Switch(checked = nyala, onCheckedChange = null)
    }
}

@Composable
fun BarisDompet(dompet: SaldoDompet, onKlik: () -> Unit) {
    Baris(dompet.nama, dompet.jenis.teks, onKlik, gaya = dompet.jenis.gaya) {
        TeksNominal(uang(dompet.saldo), if (dompet.saldo < 0) MaterialTheme.colorScheme.error else Color.Unspecified)
    }
}

@Composable
fun TeksNominal(teks: String, warna: Color = Color.Unspecified) {
    Text(teks, style = MaterialTheme.typography.titleMedium, color = warna, maxLines = 1)
}

@Composable
fun TeksRedup(teks: String, modifier: Modifier = Modifier, genting: Boolean = false) {
    Text(
        teks, modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = if (genting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Satu baris yang mengecil sendiri di kolom sempit, supaya nominal tidak pernah patah atau terpotong. */
@Composable
fun TeksPas(teks: String, warna: Color, modifier: Modifier = Modifier, gaya: TextStyle = MaterialTheme.typography.bodyMedium) {
    Text(teks, modifier, warna, TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = gaya.fontSize), style = gaya, maxLines = 1)
}

/** Angka utama satu halaman, dengan nama kecil di atasnya. */
@Composable
fun AngkaBesar(nama: String, nominal: Long, genting: Boolean = nominal < 0) {
    TeksRedup(nama)
    Text(
        uang(nominal),
        style = MaterialTheme.typography.displaySmall,
        color = if (genting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
}

@Composable
fun IkonLanjut() {
    Icon(Ikon.Lanjut, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
}

@Composable
fun Kartu(
    modifier: Modifier = Modifier,
    warna: Color = MaterialTheme.colorScheme.surfaceContainer,
    warnaIsi: Color = MaterialTheme.colorScheme.onSurface,
    isi: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = warna, contentColor = warnaIsi) {
        Column(Modifier.padding(16.dp), content = isi)
    }
}

/** Satu baris peringatan yang bisa ditekan. Kuning, atau merah kalau [genting]. */
@Composable
fun Peringatan(teks: String, genting: Boolean = false, onKlik: (() -> Unit)? = null) {
    val warna = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (genting) warna.errorContainer else warna.tertiaryContainer)
            .then(if (onKlik == null) Modifier else Modifier.clickable(onClick = onKlik))
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val isi = if (genting) warna.onErrorContainer else warna.onTertiaryContainer
        IkonPeringatan(genting)
        Text(teks, Modifier.weight(1f), color = isi, style = MaterialTheme.typography.bodyMedium)
        if (onKlik != null) Icon(Ikon.Lanjut, contentDescription = null, tint = isi, modifier = Modifier.size(18.dp))
    }
}

/** Batang tipis. [bagian] 0 sampai 1, dan yang lebih dianggap penuh. */
@Composable
fun IkonPeringatan(genting: Boolean, ukuran: Dp = 30.dp) {
    val warna = LocalWarna.current
    Box(
        Modifier.size(ukuran).background(if (genting) warna.bahaya else warna.awas, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (genting) Ikon.Bahaya else Ikon.Awas, contentDescription = null,
            tint = if (genting) Color.White else Color(0xFF111816), modifier = Modifier.size(ukuran * 0.6f),
        )
    }
}

/** Status pendek di samping teks lain, misalnya "Telat 2 hari". [genting] merah, selain itu kuning. */
@Composable
fun Lencana(teks: String, genting: Boolean, modifier: Modifier = Modifier) {
    val warna = MaterialTheme.colorScheme
    Row(
        modifier
            .background(if (genting) warna.errorContainer else warna.tertiaryContainer, CircleShape)
            .padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IkonPeringatan(genting, 18.dp)
        Text(
            teks, color = if (genting) warna.onErrorContainer else warna.onTertiaryContainer,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Yang telat merah, tiga hari terakhir sebelum jatuh tempo kuning, dan sisanya teks biasa. */
@Composable
fun TeksTempo(tanggal: LocalDate, teks: String = tempo(tanggal).replaceFirstChar(Char::uppercase)) {
    val hariIni = LocalDate.now()
    if (tanggal > hariIni.plusDays(3)) TeksRedup(teks) else Lencana(teks, tanggal < hariIni, Modifier.padding(top = 4.dp))
}

@Composable
fun Meteran(
    bagian: Float,
    modifier: Modifier = Modifier,
    warna: Color = MaterialTheme.colorScheme.primary,
    dasar: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    Box(modifier.fillMaxWidth().height(6.dp).background(dasar, CircleShape)) {
        Box(Modifier.fillMaxWidth(bagian.coerceIn(0f, 1f)).fillMaxHeight().background(warna, CircleShape))
    }
}

/** Alasan isian ditolak. Langsung dibacakan oleh pembaca layar saat muncul. */
@Composable
fun PesanGalat(pesan: String?, modifier: Modifier = Modifier) {
    if (pesan != null) {
        Text(
            if (LocalSensor.current) tutupNominal(pesan) else pesan,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

// ---------- Pilihan ----------

/** Satu pilihan dari beberapa, misalnya kategori atau dompet. */
@Composable
fun Pilihan(teks: String, dipilih: Boolean, ikon: ImageVector? = null, gaya: Gaya? = null, onPilih: () -> Unit) {
    FilterChip(
        selected = dipilih,
        onClick = onPilih,
        label = { Text(teks, style = MaterialTheme.typography.titleSmall, maxLines = 1) },
        leadingIcon = (gaya?.ikon ?: ikon)?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        shape = CircleShape,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = gaya?.let { lerp(it.warna, MaterialTheme.colorScheme.onSurface, 0.25f) } ?: MaterialTheme.colorScheme.onSurface,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.heightIn(min = 38.dp),
    )
}

@Composable
fun <T> Segmen(pilihan: List<Pair<T, String>>, dipilih: T, onPilih: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, CircleShape).padding(3.dp).selectableGroup(),
    ) {
        pilihan.forEach { (nilai, teks) ->
            val aktif = nilai == dipilih
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (aktif) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(aktif, role = Role.RadioButton) { onPilih(nilai) }
                    .heightIn(min = 40.dp),
            ) {
                TeksPas(
                    teks,
                    if (aktif) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    Modifier.padding(horizontal = 6.dp),
                    MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

/** Satu baris pilihan yang bisa digeser ke samping sampai ke tepi layar. */
@Composable
fun BarisGeser(modifier: Modifier = Modifier, isi: @Composable () -> Unit) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { isi() }
}

// ---------- Tombol ----------

private val TINGGI_TOMBOL = 48.dp
private val JARAK_TOMBOL = PaddingValues(horizontal = 16.dp)

@Composable
fun TombolUtama(teks: String, modifier: Modifier = Modifier, aktif: Boolean = true, onKlik: () -> Unit) {
    Button(onKlik, modifier.fillMaxWidth().heightIn(min = TINGGI_TOMBOL), aktif, contentPadding = JARAK_TOMBOL) {
        Text(teks, style = MaterialTheme.typography.titleMedium, maxLines = 1)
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
        contentPadding = JARAK_TOMBOL,
        modifier = modifier.fillMaxWidth().heightIn(min = TINGGI_TOMBOL),
    ) { Text(teks, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
}

// ---------- Isian ----------

@Composable
private fun warnaIsian() = TextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)

@Composable
fun IsianTeks(label: String, isi: String, panjangMaksimal: Int, onUbah: (String) -> Unit) {
    TextField(
        value = isi,
        onValueChange = { onUbah(it.take(panjangMaksimal)) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = warnaIsian(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun IsianSandi(label: String, isi: String, onUbah: (String) -> Unit) {
    TextField(
        value = isi,
        onValueChange = onUbah,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = warnaIsian(),
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun IsianCari(petunjuk: String, isi: String, onUbah: (String) -> Unit, modifier: Modifier = Modifier) {
    TextField(
        value = isi,
        onValueChange = onUbah,
        placeholder = { Text(petunjuk, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Ikon.Cari, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (isi.isEmpty()) null else ({ TombolIkon(Ikon.Silang, "Kosongkan pencarian") { onUbah("") } }),
        singleLine = true,
        shape = CircleShape,
        colors = warnaIsian(),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Titik ribuan muncul sambil mengetik. Kursor selalu di ujung, karena letak titiknya berpindah-pindah.
 * Saat sensor aktif, isinya baru terlihat ketika kolomnya sedang diisi.
 *
 * @param nominal null berarti kosong, yang berbeda dari Rp0.
 */
@Composable
fun IsianUang(label: String, nominal: Long?, modifier: Modifier = Modifier, onUbah: (Long?) -> Unit) {
    val sumber = remember { MutableInteractionSource() }
    val sedangDiisi by sumber.collectIsFocusedAsState()
    val teks = when {
        nominal == null -> ""
        LocalSensor.current && !sedangDiisi -> NOMINAL_TERTUTUP
        else -> Rupiah.tulis(nominal)
    }
    TextField(
        value = TextFieldValue(teks, TextRange(teks.length)),
        onValueChange = { onUbah(it.text.filter(Char::isDigit).take(12).toLongOrNull()) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text("Rp0") },
        singleLine = true,
        interactionSource = sumber,
        shape = MaterialTheme.shapes.medium,
        colors = warnaIsian(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun IsianAngka(
    label: String, isi: Int?, panjang: Int, akhiran: String? = null, modifier: Modifier = Modifier, onUbah: (Int?) -> Unit,
) {
    val teks = isi?.toString().orEmpty()
    TextField(
        value = TextFieldValue(teks, TextRange(teks.length)),
        onValueChange = { onUbah(it.text.filter(Char::isDigit).take(panjang).toIntOrNull()) },
        // Kolomnya sering sempit. Label lebih baik lewat sedikit di atas akhirannya daripada terpotong.
        label = { Text(label, softWrap = false, overflow = TextOverflow.Visible) },
        suffix = akhiran?.let { { Text(it) } },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = warnaIsian(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Kolom yang membuka pilihan lain saat ditekan, misalnya kalender. */
@Composable
fun IsianTekan(label: String, isi: String, ikon: ImageVector, onKlik: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onKlik)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(isi, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(ikon, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/** @param paling batas tanggal terakhir yang boleh dipilih, atau null kalau boleh kapan saja. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogTanggal(tanggal: LocalDate, paling: LocalDate?, onTutup: () -> Unit, onPilih: (LocalDate) -> Unit) {
    val tahunIni = LocalDate.now().year
    val keadaan = remember {
        DatePickerState(
            locale = INDONESIA,
            // Kalender Material memakai UTC, jadi tanggalnya dihitung dari jumlah hari tanpa zona waktu.
            initialSelectedDateMillis = tanggal.toEpochDay() * SEHARI,
            yearRange = minOf(2000, tanggal.year)..(paling?.year ?: maxOf(tahunIni + 30, tanggal.year)),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = paling == null || utcTimeMillis <= paling.toEpochDay() * SEHARI
            },
        )
    }
    val terpilih = keadaan.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onTutup,
        confirmButton = {
            TextButton(
                enabled = terpilih != null,
                onClick = {
                    if (terpilih != null) onPilih(LocalDate.ofEpochDay(terpilih / SEHARI))
                    onTutup()
                },
            ) { Text("Pilih") }
        },
        dismissButton = { TextButton(onTutup) { Text("Batal") } },
    ) {
        DatePicker(
            keadaan,
            title = { Text("Pilih tanggal", Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
            headline = {
                Text(
                    if (terpilih == null) "" else tanggalPendek(LocalDate.ofEpochDay(terpilih / SEHARI)),
                    Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
                )
            },
            showModeToggle = false,
        )
    }
}
