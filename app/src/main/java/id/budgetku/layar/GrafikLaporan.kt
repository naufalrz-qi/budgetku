package id.budgetku.layar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import id.budgetku.data.Arus
import id.budgetku.data.TingkatAlert
import id.budgetku.data.TotalHari
import id.budgetku.inti.Periode
import id.budgetku.inti.Ukuran
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Grafik yang hanya dipakai di Laporan. Batang, donat, dan bidang berskala yang dipakai bersama ada di Grafik.kt.

/** Satu bagian di wafel atau satu hutang di batang bertumpuk. */
data class Seri(val nama: String, val warna: Color, val nilai: Long = 0)

/**
 * Jumlah belanja dari hari ke hari. Yang sekarang berwarna dan yang [lalu] abu-abu, karena hanya pembanding.
 *
 * @param kini berhenti di hari ini, jadi biasanya lebih pendek dari [rentang].
 */
@Composable
fun GrafikMenumpuk(rentang: Periode, kini: List<Long>, lalu: List<Long>, budget: Long?) {
    var dipilih by remember(kini, lalu) { mutableStateOf(kini.lastIndex) }
    val warna = LocalWarna.current.keluar
    val pembanding = MaterialTheme.colorScheme.outline
    val batas = MaterialTheme.colorScheme.onSurfaceVariant
    val latar = MaterialTheme.colorScheme.surface

    // Rentang sebelumnya bisa lebih panjang, misalnya Januari dilihat dari Februari. Hari ke-31 di Februari tidak punya tanggal.
    val tanggal = rentang.awal.plusDays(dipilih.toLong()).takeIf { it <= rentang.akhir }
    TeksRedup("Dari awal sampai hari ke-${dipilih + 1}" + tanggal?.let { ", ${tanggalPendek(it)}" }.orEmpty())
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        KunciWarna(warna, "Sekarang" + (kini.getOrNull(dipilih)?.let { " ${uang(it)}" } ?: ""))
        if (lalu.isNotEmpty()) KunciWarna(pembanding, "Sebelumnya ${uang(lalu.getOrElse(dipilih) { lalu.last() })}")
        if (budget != null) KunciWarna(batas, "Budget ${uang(budget)}", putus = true)
    }
    val petak = maxOf(rentang.sisaHari(rentang.awal), lalu.size)
    Bidang(
        terbesar = maxOf(kini.last(), lalu.lastOrNull() ?: 0, budget ?: 0),
        petak = petak,
        label = if (petak <= 7) (0 until petak).associateWith { namaHari(rentang.awal.plusDays(it.toLong())) }
        else setOf(0, petak / 2, petak - 1).associateWith { "Hari ${it + 1}" },
        keterangan = "Grafik garis belanja yang menumpuk. Sekarang ${uang(kini.last())} di hari ke-${kini.size}" +
            (if (lalu.isEmpty()) "." else ", sebelumnya ${uang(lalu.getOrElse(kini.lastIndex) { lalu.last() })} di hari yang sama."),
        onKetuk = { dipilih = it },
    ) { lebar, y ->
        fun titik(isi: List<Long>) = isi.mapIndexed { i, nilai -> Offset(lebar * (i + 0.5f), y(nilai)) }
        if (budget != null) {
            val putus = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            drawLine(batas, Offset(0f, y(budget)), Offset(lebar * petak, y(budget)), 1.5.dp.toPx(), pathEffect = putus)
        }
        val x = lebar * (dipilih + 0.5f)
        drawLine(batas.copy(alpha = 0.4f), Offset(x, y(0)), Offset(x, 0f), 1.dp.toPx())
        garisData(titik(lalu), pembanding)
        garisData(titik(kini), warna, dasar = y(0))
        lalu.getOrNull(dipilih)?.let { penanda(Offset(x, y(it)), pembanding, latar) }
        kini.getOrNull(dipilih)?.let { penanda(Offset(x, y(it)), warna, latar) }
    }
}

/** Empat tingkat dari pucat ke pekat. Lebih dari itu sudah susah dibedakan mata. */
private val PEKAT = listOf(0.2f, 0.4f, 0.65f, 1f)

/** Seperti kalender dinding: makin pekat makin boros. Kolomnya hari, jadi kebiasaan akhir pekan langsung kelihatan. */
@Composable
fun KalenderBelanja(rentang: Periode, isi: List<TotalHari>, hariIni: LocalDate) {
    val total = remember(isi) { isi.associate { LocalDate.parse(it.tanggal) to it.total } }
    val terboros = total.maxBy { it.value }
    var dipilih by remember(rentang, isi) { mutableStateOf(terboros.key) }
    val warna = LocalWarna.current.keluar
    val skema = MaterialTheme.colorScheme
    val gaya = MaterialTheme.typography.labelMedium
    val pengukur = rememberTextMeasurer(cacheSize = 48)
    val geser = rentang.awal.dayOfWeek.value - 1
    val jumlahHari = rentang.sisaHari(rentang.awal)
    val baris = (geser + jumlahHari + 6) / 7
    val tingkat = remember(isi) { tingkatBoros(isi, PEKAT.size) }

    TeksRedup(kapan(dipilih))
    Text(uang(total[dipilih] ?: 0), style = MaterialTheme.typography.titleLarge)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        val senin = rentang.awal.minusDays(geser.toLong())
        repeat(7) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                TeksPas(namaHari(senin.plusDays(it.toLong())), skema.onSurfaceVariant, gaya = gaya)
            }
        }
    }
    Canvas(
        Modifier.fillMaxWidth().height(36.dp * baris).semantics {
            contentDescription = "Kalender belanja, ${total.size} hari ada belanja. Paling boros: ${kapan(terboros.key)}."
        }.pointerInput(rentang, isi, hariIni) {
            detectTapGestures {
                val kolom = (it.x / size.width * 7).toInt().coerceIn(0, 6)
                val ke = (it.y / size.height * baris).toInt().coerceIn(0, baris - 1) * 7 + kolom - geser
                val hari = rentang.awal.plusDays(ke.toLong())
                if (ke in 0 until jumlahHari && hari <= hariIni) dipilih = hari
            }
        },
    ) {
        val sela = 3.dp.toPx()
        val kotak = Size(size.width / 7 - sela, size.height / baris - sela)
        val sudut = CornerRadius(6.dp.toPx())
        repeat(jumlahHari) { ke ->
            val hari = rentang.awal.plusDays(ke.toLong())
            val letak = Offset((geser + ke) % 7 * (kotak.width + sela) + sela / 2, (geser + ke) / 7 * (kotak.height + sela) + sela / 2)
            val pekat = tingkat[hari]
            if (hari <= hariIni) {
                val dasar = skema.surfaceContainerHighest
                drawRoundRect(if (pekat == null) dasar else lerp(dasar, warna, PEKAT[pekat]), letak, kotak, sudut)
            }
            if (hari == dipilih) drawRoundRect(skema.onSurface, letak, kotak, sudut, Stroke(2.dp.toPx()))
            val teks = pengukur.measure(hari.dayOfMonth.toString(), gaya)
            val tinta = when {
                hari > hariIni -> skema.onSurfaceVariant.copy(alpha = 0.5f)
                pekat == PEKAT.lastIndex -> Color(0xFF111816)
                else -> skema.onSurface
            }
            drawText(teks, tinta, letak + Offset((kotak.width - teks.size.width) / 2, (kotak.height - teks.size.height) / 2))
        }
    }
    FlowRow(
        Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        TeksRedup("Tanpa belanja")
        (listOf(0f) + PEKAT).forEach {
            Box(Modifier.size(14.dp).background(lerp(skema.surfaceContainerHighest, warna, it), RoundedCornerShape(4.dp)))
        }
        TeksRedup("Paling boros")
    }
}

/** Batang ke kanan berarti naik, ke kiri berarti turun. */
@Composable
fun GrafikBeda(daftar: List<BedaKategori>) {
    val terbesar = daftar.maxOf { abs(it.beda) }
    val warna = LocalWarna.current
    FlowRow(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        KunciWarna(warna[Corak.BIRU], "Lebih sedikit")
        KunciWarna(warna[Corak.JINGGA], "Lebih banyak")
    }
    daftar.forEach { b ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TeksRedup(b.nama, Modifier.weight(1f))
                Text((if (b.beda > 0) "+" else "\u2212") + uang(abs(b.beda)), style = MaterialTheme.typography.titleSmall)
            }
            val panjang = abs(b.beda).toFloat() / terbesar
            Row(Modifier.padding(top = 4.dp).height(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
                    if (b.beda < 0) BatangBeda(panjang, warna[Corak.BIRU], RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    if (b.beda > 0) BatangBeda(panjang, warna[Corak.JINGGA], RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun BatangBeda(panjang: Float, warna: Color, bentuk: RoundedCornerShape) {
    Box(Modifier.fillMaxWidth(panjang).widthIn(min = 2.dp).fillMaxHeight().background(warna, bentuk))
}

/** Sisa uang tiap periode. Di atas garis berarti ada sisa, di bawahnya berarti lebih banyak keluar. */
@Composable
fun GrafikSisa(daftar: List<Arus>) {
    var dipilih by remember(daftar) { mutableStateOf(daftar.lastIndex) }
    val warna = LocalWarna.current
    val nol = MaterialTheme.colorScheme.outline
    val a = daftar[dipilih]

    TeksRedup("${namaRentang(a.rentang)}, ${if (a.selisih < 0) "kurang" else "sisa"}")
    Text(uang(abs(a.selisih)), style = MaterialTheme.typography.titleLarge)
    Bidang(
        terbesar = daftar.maxOf { it.selisih }.coerceAtLeast(1),
        terendah = daftar.minOf { it.selisih },
        petak = daftar.size,
        label = daftar.withIndex().associate { (i, it) -> i to labelRentang(it.rentang) },
        keterangan = "Grafik sisa uang. " +
            daftar.map { "${namaRentang(it.rentang)}: ${if (it.selisih < 0) "kurang" else "sisa"} ${uang(abs(it.selisih))}." }.joinToString(" "),
        onKetuk = { dipilih = it },
    ) { lebar, y ->
        val batang = (lebar - 14.dp.toPx()).coerceIn(2f, 28.dp.toPx())
        daftar.forEachIndexed { i, arus ->
            val dasar = if (arus.selisih < 0) warna.keluar else warna.masuk
            batang(lebar * i + (lebar - batang) / 2, batang, arus.selisih, y, if (i == dipilih) dasar else dasar.copy(alpha = 0.45f))
        }
        drawLine(nol, Offset(0f, y(0)), Offset(lebar * daftar.size, y(0)), 1.dp.toPx())
    }
}

/** Seratus kotak, satu kotak satu persen. Lebih gampang dibayangkan daripada angka persen. */
@Composable
fun Wafel(bagian: List<Seri>) {
    // Persennya diambil dari jumlah kotak, supaya yang ditulis sama dengan yang digambar dan jumlahnya pas 100.
    val petak = remember(bagian) { bagiPetak(bagian.map { it.nilai }) }
    val kotak = petak.flatMapIndexed { i, jumlah -> List(jumlah) { bagian[i].warna } }
    val nama = bagian.zip(petak) { b, jumlah -> "${b.nama} ${if (jumlah == 0) "<1" else jumlah}%" }
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.weight(1f).widthIn(max = 160.dp).aspectRatio(1f).semantics { contentDescription = "Seratus kotak. ${nama.joinToString(", ")}." }) {
            val sela = 2.dp.toPx()
            val sisi = (size.width + sela) / 10 - sela
            kotak.forEachIndexed { i, warna ->
                drawRoundRect(warna, Offset(i % 10 * (sisi + sela), i / 10 * (sisi + sela)), Size(sisi, sisi), CornerRadius(3.dp.toPx()))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            bagian.forEachIndexed { i, b ->
                Column {
                    KunciWarna(b.warna, nama[i])
                    TeksPas(uang(b.nilai), MaterialTheme.colorScheme.onSurface, gaya = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Setengah lingkaran yang terisi dari kiri, dengan [isi] di tengahnya. */
@Composable
fun Spidometer(bagian: Float, keterangan: String, isi: @Composable () -> Unit) {
    val warna = MaterialTheme.colorScheme.primary
    val dasar = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.width(232.dp).height(124.dp).semantics { contentDescription = keterangan }) {
            val tebal = 18.dp.toPx()
            val garisTengah = size.width - tebal
            fun busur(warna: Color, sapuan: Float) = drawArc(
                warna, 180f, sapuan, useCenter = false, topLeft = Offset(tebal / 2, tebal / 2), size = Size(garisTengah, garisTengah),
                style = Stroke(tebal, cap = StrokeCap.Round),
            )
            busur(dasar, 180f)
            if (bagian > 0) busur(warna, 180f * bagian.coerceIn(0.01f, 1f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { isi() }
    }
}

/** Yang harus dibayar tiap bulan. Tiap hutang satu warna, ditumpuk dari bawah. [isi] satu baris per bulan. */
@Composable
fun GrafikSetoran(bulan: List<Periode>, isi: List<List<Long>>, seri: List<Seri>) {
    // Setoran bulan ini mungkin sudah beres, jadi awalnya menunjuk ke yang berikutnya.
    var dipilih by remember(isi) { mutableStateOf(isi.indexOfFirst { it.sum() > 0 }.coerceAtLeast(0)) }
    TeksRedup(namaRentang(bulan[dipilih]))
    Text(uang(isi[dipilih].sum()), style = MaterialTheme.typography.titleLarge)
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        seri.forEachIndexed { i, s -> KunciWarna(s.warna, s.nama + if (isi[dipilih][i] > 0) " ${uang(isi[dipilih][i])}" else "") }
    }
    Bidang(
        terbesar = isi.maxOf { it.sum() },
        petak = bulan.size,
        label = bulan.withIndex().associate { (i, b) -> i to labelRentang(b) },
        keterangan = "Grafik setoran tiap bulan. " + bulan.zip(isi) { b, s -> "${namaRentang(b)}: ${uang(s.sum())}." }.joinToString(" "),
        onKetuk = { dipilih = it },
    ) { lebar, y ->
        val batang = (lebar - 8.dp.toPx()).coerceIn(2f, 28.dp.toPx())
        val celah = 2.dp.toPx()
        isi.forEachIndexed { b, bagian ->
            val pudar = if (b == dipilih) 1f else 0.6f
            val teratas = bagian.indexOfLast { it > 0 }
            var jumlah = 0L
            bagian.forEachIndexed { i, nominal ->
                if (nominal > 0) {
                    val bawah = y(jumlah) - if (jumlah > 0) celah else 0f
                    jumlah += nominal
                    val atas = minOf(y(jumlah), bawah - 1.dp.toPx())
                    val bulat = CornerRadius(if (i == teratas) minOf(4.dp.toPx(), batang / 2) else 0f)
                    val kotak = Rect(Offset(lebar * b + (lebar - batang) / 2, atas), Size(batang, bawah - atas))
                    drawPath(Path().apply { addRoundRect(RoundRect(kotak, topLeft = bulat, topRight = bulat)) }, seri[i].warna.copy(alpha = pudar))
                }
            }
        }
    }
}

/** Sisa hutang yang turun sampai nol kalau semua dibayar sesuai jadwal. [sisa] pertama adalah sekarang, lalu akhir tiap [bulan]. */
@Composable
fun GrafikSisaHutang(bulan: List<Periode>, sisa: List<Long>) {
    var dipilih by remember(sisa) { mutableStateOf(0) }
    val warna = LocalWarna.current[Corak.UNGU]
    val garis = MaterialTheme.colorScheme.onSurfaceVariant
    val latar = MaterialTheme.colorScheme.surface
    TeksRedup(if (dipilih == 0) "Sekarang" else "Setelah ${namaRentang(bulan[dipilih - 1])}")
    Text(uang(sisa[dipilih]), style = MaterialTheme.typography.titleLarge)
    val label = { i: Int -> if (i == 0) "Kini" else labelRentang(bulan[i - 1]) }
    Bidang(
        terbesar = sisa.first(),
        petak = sisa.size,
        label = (if (sisa.size <= 7) sisa.indices.toSet() else setOf(0, sisa.size / 2, sisa.lastIndex)).associateWith(label),
        keterangan = "Grafik sisa hutang, dari ${uang(sisa.first())} sampai lunas setelah ${namaRentang(bulan.last())}.",
        onKetuk = { dipilih = it },
    ) { lebar, y ->
        val titik = sisa.mapIndexed { i, nilai -> Offset(lebar * (i + 0.5f), y(nilai)) }
        val x = titik[dipilih].x
        drawLine(garis.copy(alpha = 0.4f), Offset(x, y(0)), Offset(x, 0f), 1.dp.toPx())
        garisData(titik, warna, dasar = y(0))
        penanda(titik[dipilih], warna, latar)
    }
}

/** Batang tipis dengan tanda di batas wajarnya, supaya kelihatan sudah lewat atau masih jauh. */
@Composable
fun MeteranBatas(ukuran: Ukuran, tingkat: TingkatAlert?, modifier: Modifier = Modifier) {
    val warna = when (tingkat) {
        TingkatAlert.MERAH -> LocalWarna.current.bahaya
        TingkatAlert.KUNING -> LocalWarna.current.awas
        null -> LocalWarna.current.masuk
    }
    val tanda = MaterialTheme.colorScheme.onSurface
    val latar = MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.CenterStart) {
        Meteran(ukuran.nilai.toFloat() / ukuran.puncak, warna = warna)
        // Batas di ujung tidak perlu ditandai, karena ujung batangnya sendiri sudah berarti batas.
        if (ukuran.batas < ukuran.puncak) {
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val x = size.width * ukuran.batas / ukuran.puncak
                drawLine(latar, Offset(x, 0f), Offset(x, size.height), 6.dp.toPx())
                drawLine(tanda, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/** @param dasar kalau diisi, bidang di bawah garisnya diberi warna tipis sampai ke sana. */
private fun DrawScope.garisData(titik: List<Offset>, warna: Color, dasar: Float? = null) {
    if (titik.size < 2) return
    val garis = Path().apply {
        moveTo(titik.first().x, titik.first().y)
        titik.drop(1).forEach { lineTo(it.x, it.y) }
    }
    if (dasar != null) {
        val bidang = Path().apply {
            addPath(garis)
            lineTo(titik.last().x, dasar)
            lineTo(titik.first().x, dasar)
            close()
        }
        drawPath(bidang, warna.copy(alpha = 0.14f))
    }
    drawPath(garis, warna, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Bulatan di titik yang dipilih, dengan cincin [latar] supaya terpisah dari garis di bawahnya. */
private fun DrawScope.penanda(titik: Offset, warna: Color, latar: Color) {
    drawCircle(latar, 6.dp.toPx(), titik)
    drawCircle(warna, 4.dp.toPx(), titik)
}
