package id.budgetku.layar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import id.budgetku.data.Arus
import id.budgetku.data.TotalHari
import id.budgetku.data.TotalKategori
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Uang masuk dan keluar dengan panjang batang yang bisa dibandingkan.
 *
 * @param denganSisa menulis selisihnya. Tidak perlu di Laporan, karena di sana selisih sudah paling besar.
 */
@Composable
fun KartuArus(masuk: Long, keluar: Long, modifier: Modifier = Modifier, denganSisa: Boolean = false) {
    val terbesar = maxOf(masuk, keluar, 1)
    val warna = LocalWarna.current
    Kartu(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BarisArus("Masuk", masuk, terbesar, Ikon.UangMasuk, warna.masuk)
            BarisArus("Keluar", keluar, terbesar, Ikon.UangKeluar, warna.keluar)
            if (denganSisa) {
                when {
                    // Mungkin gajian belum tiba atau belum dicatat, jadi belum pantas diperingatkan.
                    masuk == 0L -> TeksRedup("Belum ada pemasukan yang dicatat.")
                    keluar > masuk -> Lencana("Lebih banyak keluar ${uang(keluar - masuk)}", genting = false)
                    else -> TeksRedup("Sisa ${uang(masuk - keluar)}")
                }
            }
        }
    }
}

@Composable
private fun BarisArus(nama: String, nominal: Long, terbesar: Long, ikon: ImageVector, warna: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IkonBulat(ikon, warna, 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TeksRedup(nama, Modifier.weight(1f))
                TeksNominal(uang(nominal))
            }
            Meteran(nominal.toFloat() / terbesar, warna = warna)
        }
    }
}

/** Sepasang batang masuk dan keluar untuk tiap rentang, yang terbaru di kanan. */
@Composable
fun GrafikArus(daftar: List<Arus>) {
    var dipilih by remember(daftar) { mutableStateOf<Int?>(null) }
    val warna = LocalWarna.current
    val arus = dipilih?.let(daftar::get)

    TeksRedup(
        if (arus == null) "Ketuk batangnya untuk lihat angkanya."
        else "${namaRentang(arus.rentang)}, ${if (arus.selisih < 0) "kurang" else "sisa"} ${uang(kotlin.math.abs(arus.selisih))}",
    )
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        KunciWarna(warna.masuk, "Masuk" + if (arus == null) "" else " ${uang(arus.masuk)}")
        KunciWarna(warna.keluar, "Keluar" + if (arus == null) "" else " ${uang(arus.keluar)}")
    }
    Bidang(
        terbesar = daftar.maxOf { maxOf(it.masuk, it.keluar) },
        petak = daftar.size,
        label = daftar.withIndex().associate { (i, a) -> i to labelRentang(a.rentang) },
        keterangan = "Grafik uang masuk dan keluar. " + daftar.filter { it.masuk > 0 || it.keluar > 0 }
            .map { "${namaRentang(it.rentang)}: masuk ${uang(it.masuk)}, keluar ${uang(it.keluar)}." }.joinToString(" "),
        onKetuk = { dipilih = if (dipilih == it) null else it },
    ) { lebar, y ->
        val batang = ((lebar - 14.dp.toPx()) / 2).coerceIn(2f, 18.dp.toPx())
        val celah = 2.dp.toPx()
        daftar.forEachIndexed { i, a ->
            val tengah = lebar * (i + 0.5f)
            val pudar = if (dipilih == null || dipilih == i) 1f else 0.35f
            batang(tengah - celah / 2 - batang, batang, a.masuk, y, warna.masuk.copy(alpha = pudar))
            batang(tengah + celah / 2, batang, a.keluar, y, warna.keluar.copy(alpha = pudar))
        }
    }
}

/**
 * Satu batang per hari, awalnya menunjuk ke hari yang paling boros.
 *
 * @param jatah digambar sebagai garis putus-putus, supaya hari yang kelewat langsung kelihatan.
 */
@Composable
fun GrafikHarian(awal: LocalDate, jumlahHari: Int, isi: List<TotalHari>, jatah: Long?) {
    val total = remember(isi) { isi.associate { ChronoUnit.DAYS.between(awal, LocalDate.parse(it.tanggal)).toInt() to it.total } }
    val terboros = total.maxBy { it.value }
    var dipilih by remember(isi) { mutableStateOf(terboros.key) }
    val warna = LocalWarna.current.keluar
    val garis = MaterialTheme.colorScheme.onSurfaceVariant

    TeksRedup(kapan(awal.plusDays(dipilih.toLong())) + if (dipilih == terboros.key) ", paling boros" else "")
    Text(uang(total[dipilih] ?: 0), style = MaterialTheme.typography.titleLarge)
    if (jatah != null) {
        KunciWarna(garis, "Jatah rata-rata ${uang(jatah)} sehari, lewat ${total.count { it.value > jatah }} hari", putus = true)
    }
    Bidang(
        terbesar = maxOf(terboros.value, jatah ?: 0),
        petak = jumlahHari,
        label = when {
            jumlahHari <= 7 -> (0 until jumlahHari).associateWith { namaHari(awal.plusDays(it.toLong())) }
            else -> setOf(0, jumlahHari / 2, jumlahHari - 1).associateWith { tanggalPendek(awal.plusDays(it.toLong())) }
        },
        keterangan = "Grafik belanja harian, ${isi.size} hari ada belanja. Paling boros: " +
            "${kapan(awal.plusDays(terboros.key.toLong()))} sebesar ${uang(terboros.value)}.",
        onKetuk = { dipilih = it },
    ) { lebar, y ->
        val batang = (lebar - 2.dp.toPx()).coerceIn(1f, 24.dp.toPx())
        total.forEach { (hari, nominal) ->
            batang(hari * lebar + (lebar - batang) / 2, batang, nominal, y, if (hari == dipilih) warna else warna.copy(alpha = 0.45f))
        }
        if (jatah != null) {
            val putus = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            drawLine(garis, Offset(0f, y(jatah)), Offset(lebar * jumlahHari, y(jatah)), 1.5.dp.toPx(), pathEffect = putus)
        }
    }
}

/** Lebih dari ini irisannya terlalu tipis untuk dibedakan dan diketuk. */
const val IRISAN_MAKS = 6

/** Kategori kecil dijadikan satu irisan supaya donatnya tetap terbaca. Rinciannya tetap ada di daftar di bawahnya. */
fun irisanDonat(daftar: List<TotalKategori>): List<TotalKategori> {
    if (daftar.size <= IRISAN_MAKS) return daftar
    val sisa = daftar.drop(IRISAN_MAKS - 1)
    return daftar.take(IRISAN_MAKS - 1) + TotalKategori(0, "${sisa.size} kategori lain", sifat = null, sisa.sumOf { it.total }, sisa.sumOf { it.kali })
}

/** Irisan yang memuat [posisi], dari 0 di arah jam 12 sampai 1 searah jarum jam. */
fun irisanDi(posisi: Float, nilai: List<Long>): Int {
    val batas = posisi.toDouble() * nilai.sum()
    var jumlah = 0L
    return nilai.indexOfFirst { jumlah += it; batas < jumlah }.let { if (it < 0) nilai.lastIndex else it }
}

/** Porsi tiap kategori dari [total], awalnya menunjuk ke yang paling besar. [daftar] urut dari yang terbesar. */
@Composable
fun DonatPorsi(judul: String, daftar: List<TotalKategori>, total: Long) {
    val irisan = remember(daftar) { irisanDonat(daftar) }
    var dipilih by remember(daftar) { mutableStateOf(0) }
    val warna = irisan.map { gayaKategori(it.nama, it.id).warna }
    val keterangan = "Diagram lingkaran ${judul.lowercase()}. " + irisan.joinToString(", ") { "${it.nama} ${persen(it.total, total)}" } + "."

    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(192.dp).semantics { contentDescription = keterangan }.pointerInput(irisan) {
                detectTapGestures {
                    val x = it.x - size.width / 2f
                    val y = it.y - size.height / 2f
                    // Lubang di tengah berisi tulisan, jadi ketukan di sana tidak menunjuk irisan mana pun.
                    if (hypot(x, y) > size.width * 0.3f) {
                        val putaran = atan2(x, -y) / (2 * PI.toFloat())
                        dipilih = irisanDi(if (putaran < 0) putaran + 1 else putaran, irisan.map(TotalKategori::total))
                    }
                }
            },
        ) {
            val tebal = 20.dp.toPx()
            val menonjol = 28.dp.toPx()
            val garisTengah = size.width - menonjol
            val celah = Math.toDegrees(2.dp.toPx() / (garisTengah / 2.0)).toFloat()
            var mulai = -90f
            irisan.forEachIndexed { i, k ->
                val sapuan = 360f * k.total / total
                drawArc(
                    warna[i], mulai + celah / 2, (sapuan - celah).coerceAtLeast(0.8f), useCenter = false,
                    topLeft = Offset(menonjol / 2, menonjol / 2), size = Size(garisTengah, garisTengah),
                    style = Stroke(if (i == dipilih) menonjol else tebal),
                )
                mulai += sapuan
            }
        }
        Column(Modifier.width(118.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val k = irisan[dipilih]
            TeksPas(k.nama, MaterialTheme.colorScheme.onSurfaceVariant)
            Text(persen(k.total, total), style = MaterialTheme.typography.headlineSmall)
            TeksPas(uang(k.total), MaterialTheme.colorScheme.onSurface, gaya = MaterialTheme.typography.titleSmall)
        }
    }
}

fun persen(bagian: Long, total: Long): String = when (val p = bagian * 100 / total) {
    0L -> "<1%"
    else -> "$p%"
}

/** Satu batang yang dibagi menurut besarnya tiap bagian. Yang nilainya 0 dilewati. */
@Composable
fun BatangBagian(bagian: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(12.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        bagian.forEach { (nilai, warna) -> if (nilai > 0) Box(Modifier.weight(nilai).fillMaxHeight().background(warna)) }
    }
}

@Composable
fun KunciWarna(warna: Color, teks: String, putus: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (putus) {
            repeat(2) { Box(Modifier.size(width = 6.dp, height = 2.dp).background(warna)) }
        } else {
            Box(Modifier.size(8.dp).background(warna, CircleShape))
        }
        TeksPas(teks, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Bagian yang sama di semua grafik berskala: garis bantu dengan angkanya di kanan, label di bawah, dan ketukan. Garis nolnya di tengah kalau [terendah] kurang dari 0. */
@Composable
fun Bidang(
    terbesar: Long,
    petak: Int,
    label: Map<Int, String>,
    keterangan: String,
    onKetuk: (Int) -> Unit,
    terendah: Long = 0,
    gambar: DrawScope.(lebarPetak: Float, y: (Long) -> Float) -> Unit,
) {
    val garis = MaterialTheme.colorScheme.outlineVariant
    val warnaTeks = MaterialTheme.colorScheme.onSurfaceVariant
    val gaya = MaterialTheme.typography.labelMedium
    val pengukur = rememberTextMeasurer(cacheSize = 16)
    val tertutup = LocalSensor.current
    val puncak = puncakSkala(maxOf(terbesar, -terendah))
    val bawahnya = if (terendah < 0) -puncak else 0
    val skala = listOf(bawahnya, (bawahnya + puncak) / 2, puncak).map { it to pengukur.measure(if (tertutup) "" else rupiahRingkas(it), gaya) }
    val bawah = label.mapValues { pengukur.measure(it.value, gaya, maxLines = 1) }
    val sela = if (tertutup) 0.dp else with(LocalDensity.current) { skala.maxOf { it.second.size.width }.toDp() } + 8.dp
    val ketuk by rememberUpdatedState(onKetuk)

    Canvas(
        Modifier.fillMaxWidth().padding(top = 12.dp).height(172.dp).semantics { contentDescription = keterangan }
            .pointerInput(petak, sela) {
                detectTapGestures {
                    val lebar = size.width - sela.toPx()
                    ketuk((it.x / lebar * petak).toInt().coerceIn(0, petak - 1))
                }
            },
    ) {
        val kanan = size.width - sela.toPx()
        val tinggiTeks = skala.first().second.size.height
        val dasar = size.height - tinggiTeks - 8.dp.toPx()
        val y = { nominal: Long -> dasar - (dasar - tinggiTeks / 2f) * (nominal - bawahnya) / (puncak - bawahnya) }
        skala.forEach { (nominal, teks) ->
            drawLine(garis, Offset(0f, y(nominal)), Offset(kanan, y(nominal)), 1.dp.toPx())
            drawText(teks, warnaTeks, Offset(size.width - teks.size.width, y(nominal) - tinggiTeks / 2f))
        }
        gambar(kanan / petak, y)
        // Kalau tiap petak punya label tapi tidak muat (huruf besar), labelnya selang-seling. Yang terbaru selalu ada.
        val selang = if (bawah.size == petak && bawah.values.maxOf { it.size.width } + 4.dp.toPx() > kanan / petak) 2 else 1
        bawah.filterKeys { (petak - 1 - it) % selang == 0 }.forEach { (i, teks) ->
            val x = (kanan / petak * (i + 0.5f) - teks.size.width / 2f).coerceIn(0f, maxOf(0f, kanan - teks.size.width))
            drawText(teks, warnaTeks, Offset(x, size.height - tinggiTeks))
        }
    }
}

/** Ujungnya bulat, dan sisi yang menempel di garis nol rata. Nominal kecil tetap kelihatan sebagai garis tipis. */
fun DrawScope.batang(x: Float, lebar: Float, nominal: Long, y: (Long) -> Float, warna: Color) {
    if (nominal == 0L) return
    val nol = y(0)
    val tinggi = maxOf(kotlin.math.abs(y(nominal) - nol), 2.dp.toPx())
    val bulat = CornerRadius(minOf(4.dp.toPx(), lebar / 2))
    val kotak = Rect(Offset(x, if (nominal > 0) nol - tinggi else nol), Size(lebar, tinggi))
    val bentuk = if (nominal > 0) RoundRect(kotak, topLeft = bulat, topRight = bulat) else RoundRect(kotak, bottomLeft = bulat, bottomRight = bulat)
    drawPath(Path().apply { addRoundRect(bentuk) }, warna)
}
