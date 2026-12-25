package id.budgetku.layar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.budgetku.inti.Kalkulator
import id.budgetku.inti.Rupiah

private val JARAK_TUTS = 6.dp

/** Kalkulator selayar penuh. Ketikannya sama dengan nominal di layar catat, jadi hasilnya langsung terpakai. */
@Composable
fun KalkulatorLengkap(
    isi: IsiCatat,
    pesan: String?,
    onKetik: (String) -> Unit,
    onHapus: () -> Unit,
    onKosongkan: () -> Unit,
    onHitung: () -> Unit,
    onPakaiRiwayat: (Long) -> Unit,
    onTutup: () -> Unit,
) {
    BackHandler(onBack = onTutup)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tinggi = ((maxHeight - 290.dp) / 5).coerceIn(46.dp, 64.dp)
        // HP yang dimiringkan: riwayatnya disembunyikan dan seluruh layarnya digulir.
        val pendek = maxHeight < 460.dp
        Column(if (pendek) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()) {
            BarJudul("Kalkulator", onTutup)
            if (!pendek) Riwayat(isi.riwayat, onPakaiRiwayat, Modifier.weight(1f))
            Row(Modifier.padding(end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Nominal(isi, pesan, ukuran = 40, rata = TextAlign.End, Modifier.weight(1f))
                TombolIkon(Ikon.HapusAngka, "Hapus angka", onHapus)
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(JARAK_TUTS)) {
                listOf(
                    listOf("C", "()", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "\u2212"),
                    listOf("1", "2", "3", "+"), listOf("000", "0", ",", "="),
                ).forEach { baris ->
                    Row(horizontalArrangement = Arrangement.spacedBy(JARAK_TUTS)) {
                        baris.forEach { tuts ->
                            SatuTuts(tuts, tinggi, Modifier.weight(1f)) {
                                when (tuts) {
                                    "C" -> onKosongkan()
                                    "=" -> onHitung()
                                    else -> onKetik(tuts)
                                }
                            }
                        }
                    }
                }
            }
            val hasil = isi.nominal ?: 0
            TombolUtama(
                if (hasil > 0) "Pakai ${Rupiah.tulis(hasil)}" else "Selesai",
                Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp), onKlik = onTutup,
            )
        }
    }
}

/** Hitungan yang sudah selesai, terbaru paling bawah. Menekannya memakai hasilnya lagi. */
@Composable
private fun Riwayat(daftar: List<Pair<String, Long>>, onPakai: (Long) -> Unit, modifier: Modifier) {
    LazyColumn(modifier.fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
        if (daftar.isEmpty()) {
            item { TeksRedup("Hitungan yang selesai muncul di sini. Bisa pakai persen, misalnya 200.000 \u2212 10%.") }
        }
        items(daftar.asReversed()) { (ketikan, hasil) ->
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = "Pakai hasilnya") { onPakai(hasil) }.heightIn(min = 48.dp).padding(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                TeksRedup(Kalkulator.tampil(ketikan))
                TeksNominal(Rupiah.tulis(hasil))
            }
        }
    }
}

/** Hasil hitungannya selalu yang paling besar, dan hitungannya sendiri ada di atasnya. */
@Composable
fun Nominal(isi: IsiCatat, pesan: String?, ukuran: Int, rata: TextAlign, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (Kalkulator.adaHitungan(isi.ketikan)) Kalkulator.tampil(isi.ketikan) else "",
            Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = rata,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            // Angka yang sedang diketik tetap terlihat walau sensor aktif, supaya bisa diperiksa.
            isi.nominal?.let(Rupiah::tulis) ?: "Rp\u2013",
            style = MaterialTheme.typography.displayMedium,
            color = if (isi.ketikan.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
            textAlign = rata,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = ukuran.sp),
            modifier = Modifier.fillMaxWidth(),
        )
        PesanGalat(pesan, Modifier.padding(top = 4.dp))
    }
}

/** Keypad ringkas di layar catat. Tambah, kurang, kali, dan bagi langsung bisa dipakai tanpa membuka [KalkulatorLengkap]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ColumnScope.TutsRingkas(tinggi: Dp, onKetik: (String) -> Unit, onHapus: () -> Unit, onKosongkan: () -> Unit) {
    listOf("789÷", "456×", "123\u2212").forEach { baris ->
        Row(Modifier.padding(bottom = JARAK_TUTS), horizontalArrangement = Arrangement.spacedBy(JARAK_TUTS)) {
            baris.forEach { SatuTuts(it.toString(), tinggi, Modifier.weight(1f)) { onKetik(it.toString()) } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(JARAK_TUTS)) {
        SatuTuts("0", tinggi, Modifier.weight(1f)) { onKetik("0") }
        SatuTuts("000", tinggi, Modifier.weight(1f)) { onKetik("000") }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f).height(tinggi).clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer).combinedClickable(
                    role = Role.Button, onLongClickLabel = "Kosongkan nominal", onLongClick = onKosongkan, onClick = onHapus,
                ),
        ) { Icon(Ikon.HapusAngka, contentDescription = "Hapus angka", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        SatuTuts("+", tinggi, Modifier.weight(1f)) { onKetik("+") }
    }
}

private val DIBACA = mapOf(
    "+" to "tambah", "\u2212" to "kurang", "×" to "kali", "÷" to "bagi", "C" to "hapus semua",
    "()" to "kurung", "%" to "persen", "," to "koma", "=" to "sama dengan",
)

@Composable
private fun SatuTuts(teks: String, tinggi: Dp, modifier: Modifier, onKlik: () -> Unit) {
    val tema = MaterialTheme.colorScheme
    val (dasar, isi) = when (teks) {
        "=" -> tema.primary to tema.onPrimary
        "+", "\u2212", "×", "÷" -> tema.secondaryContainer to tema.primary
        "C", "()", "%" -> Color.Transparent to tema.primary
        else -> tema.surfaceContainer to tema.onSurface
    }
    val dibaca = DIBACA[teks]
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.height(tinggi).clip(MaterialTheme.shapes.medium).background(dasar)
            .clickable(role = Role.Button, onClick = onKlik)
            .then(if (dibaca == null) Modifier else Modifier.semantics { contentDescription = dibaca }),
    ) { Text(if (teks == "()") "( )" else teks, style = MaterialTheme.typography.headlineSmall, color = isi, maxLines = 1) }
}
