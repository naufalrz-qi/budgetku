package id.budgetku.layar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.budgetku.data.ArahHutang
import id.budgetku.data.JadwalBerikut
import id.budgetku.data.KelompokKategori
import id.budgetku.data.PorsiRencana
import id.budgetku.data.Ringkasan
import id.budgetku.data.SaldoDompet
import id.budgetku.data.TingkatAlert
import id.budgetku.data.Transaksi
import id.budgetku.inti.Jatah
import id.budgetku.inti.Kesiapan
import java.time.LocalDate

/** Tiga hal yang harus terbaca dalam 5 detik ada paling atas: total uang, jatah hari ini, dan hutang terdekat. */
@Composable
fun LayarBeranda(
    dompet: List<SaldoDompet>,
    ringkasan: Ringkasan,
    /** null berarti masih memuat. */
    terakhir: List<Transaksi>?,
    nama: Nama,
    onSensor: (Boolean) -> Unit,
    onPengaturan: () -> Unit,
    onBudget: () -> Unit,
    onRencana: () -> Unit,
    onHutang: (Long) -> Unit,
    onBayar: (Long) -> Unit,
    onBackup: () -> Unit,
    onTambahDompet: () -> Unit,
    onDompet: (Long) -> Unit,
    onSemuaTransaksi: () -> Unit,
    onLaporan: () -> Unit,
    onLihat: (Long) -> Unit,
) {
    val tepi = Modifier.padding(horizontal = 20.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp)) {
                Column(Modifier.weight(1f).padding(top = 8.dp)) { AngkaBesar("Total uang", dompet.sumOf { it.saldo }) }
                val sensor = LocalSensor.current
                TombolIkon(
                    if (sensor) Ikon.MataTutup else Ikon.Mata,
                    if (sensor) "Tampilkan nominal" else "Sembunyikan nominal",
                ) { onSensor(!sensor) }
                TombolIkon(Ikon.Atur, "Pengaturan", onPengaturan)
            }
        }
        item {
            Column(tepi.padding(top = 10.dp)) {
                if (ringkasan.jatah == null) AjakanBudget(onBudget) else KartuJatah(ringkasan.jatah, ringkasan.tingkatJatah, onBudget)
                ringkasan.hutangTerdekat?.let { KartuHutang(it, onBuka = { onHutang(it.hutang.id) }, onBayar = { onBayar(it.hutang.id) }) }
                ringkasan.pengingatLain.forEach { j ->
                    Peringatan("${judulPengingat(j.hutang)} ${uang(j.sisa)}, ${tempo(j.tempo)}.", j.tempo < LocalDate.now()) {
                        onHutang(j.hutang.id)
                    }
                }
                ringkasan.alert.forEach { a ->
                    val teks = if (LocalSensor.current) tutupNominal(a.kalimat) else a.kalimat
                    Peringatan("$teks.", a.tingkat == TingkatAlert.MERAH, onBudget)
                }
                BarisRencana(ringkasan.kesiapan, onRencana)
                if (ringkasan.perluBackup) {
                    val kapan = ringkasan.backupTerakhir?.let { "Backup terakhir ${tanggalPendek(it)}." } ?: "Belum ada backup."
                    Peringatan("$kapan Kalau HP hilang, datanya ikut hilang.", onKlik = onBackup)
                }
            }
        }

        if (ringkasan.rencana.isNotEmpty()) {
            item {
                Column(tepi) {
                    SubJudul("Sisa rencana bulan ini") { TextButton(onBudget) { Text("Atur") } }
                    KartuRencana(ringkasan.rencana)
                }
            }
        }

        if (ringkasan.arus.masuk > 0 || ringkasan.arus.keluar > 0) {
            item {
                Column(tepi) {
                    SubJudul("Uang bulan ini") { TextButton(onLaporan) { Text("Laporan") } }
                    KartuArus(ringkasan.arus.masuk, ringkasan.arus.keluar, denganSisa = true)
                }
            }
        }

        item { Column(tepi) { SubJudul("Dompet") { TextButton(onTambahDompet) { Text("Tambah") } } } }
        item {
            if (dompet.isEmpty()) TeksRedup("Belum ada dompet.", tepi)
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(dompet, key = { it.id }) { KartuDompet(it) { onDompet(it.id) } }
            }
        }

        item { Column(tepi) { SubJudul("Transaksi terakhir") { TextButton(onSemuaTransaksi) { Text("Semua") } } } }
        if (terakhir?.isEmpty() == true) item { TeksRedup("Belum ada. Tekan tombol + untuk mencatat.", tepi) }
        items(terakhir.orEmpty(), key = { it.id }) { t ->
            // Daftar ini tidak dikelompokkan per hari, jadi harinya ditulis di keterangan.
            Column(tepi) { SatuTransaksi(t, nama, "${kapan(LocalDate.parse(t.tanggalLokal))} · ${nama.keterangan(t)}", onLihat = onLihat) }
        }
    }
}

@Composable
private fun AjakanBudget(onBudget: () -> Unit) {
    Kartu {
        Text("Berapa jatah belanjamu hari ini?", style = MaterialTheme.typography.titleMedium)
        TeksRedup("Isi budget sebulan, nanti jatah per harinya dihitung otomatis.", Modifier.padding(top = 2.dp, bottom = 12.dp))
        TombolUtama("Isi budget", onKlik = onBudget)
    }
}

/** Hijau berarti aman, kuning hampir habis, dan merah sudah lewat. Artinya juga selalu ditulis, tidak hanya lewat warna. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KartuJatah(jatah: Jatah, tingkat: TingkatAlert?, onBudget: () -> Unit) {
    val warna = MaterialTheme.colorScheme
    val lewat = jatah.sisaHariIni < 0
    val habis = jatah.jatahHariIni == 0L || jatah.kelebihan > 0
    val (dasar, isi) = when {
        lewat || habis -> warna.errorContainer to warna.onErrorContainer
        tingkat != null -> warna.tertiaryContainer to warna.onTertiaryContainer
        else -> warna.primaryContainer to warna.onPrimaryContainer
    }
    Kartu(Modifier.clip(MaterialTheme.shapes.large).clickable(onClickLabel = "Ubah budget", onClick = onBudget), dasar, isi) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dasar != warna.primaryContainer) IkonPeringatan(genting = lewat || habis, ukuran = 22.dp)
            Text(if (lewat) "Jatah hari ini lewat" else "Sisa jatah hari ini", style = MaterialTheme.typography.bodyMedium)
        }
        Text(uang(kotlin.math.abs(jatah.sisaHariIni)), style = MaterialTheme.typography.headlineLarge, maxLines = 1)
        Meteran(
            if (jatah.jatahHariIni == 0L) 1f else jatah.terpakaiHariIni.toFloat() / jatah.jatahHariIni,
            Modifier.padding(vertical = 10.dp), warna = isi, dasar = isi.copy(alpha = 0.22f),
        )
        val besok = jatah.jatahBesok?.let { "Besok ${uang(it)}" }
        val keterangan = if (jatah.kelebihan > 0) "Budget bulan ini habis, lebih ${uang(jatah.kelebihan)}" else besok
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Terpakai ${uang(jatah.terpakaiHariIni)} dari ${uang(jatah.jatahHariIni)}", style = MaterialTheme.typography.bodyMedium)
            if (keterangan != null) Text(keterangan, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Pintu ke layar rencana, sekaligus jawaban paling singkatnya: cukup atau tidak uangnya sampai gajian. */
@Composable
private fun BarisRencana(kesiapan: Kesiapan, onRencana: () -> Unit) {
    val sampai = "sampai ${tanggalPendek(kesiapan.sampai)}"
    val teks = when {
        kesiapan.total == 0L -> "Analisis, pelunasan hutang, dan usulan budget"
        kesiapan.sisa < 0 -> "Kurang ${uang(-kesiapan.sisa)} $sampai"
        else -> "Siapkan ${uang(kesiapan.total)} $sampai"
    }
    Baris("Rencana keuangan", teks, onRencana, Ikon.Sasaran, genting = kesiapan.sisa < 0 && kesiapan.total > 0) { IkonLanjut() }
}

/** Tabungan tidak punya batang, karena yang ditulis adalah uang yang harus disisihkan, bukan yang boleh dipakai. */
@Composable
private fun KartuRencana(daftar: List<PorsiRencana>) {
    Kartu {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            daftar.forEach { p ->
                Column(Modifier.weight(1f)) {
                    KunciWarna(p.kelompok.warna, p.kelompok.teks)
                    val sisa = p.batas - p.terpakai
                    val warna = if (sisa < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    TeksPas(uang(sisa), warna, Modifier.padding(vertical = 6.dp), MaterialTheme.typography.titleSmall)
                    if (p.kelompok != KelompokKategori.TABUNGAN) Meteran(p.terpakai.toFloat() / maxOf(1, p.batas), warna = p.kelompok.warna)
                }
            }
        }
    }
}

@Composable
private fun KartuHutang(jadwal: JadwalBerikut, onBuka: () -> Unit, onBayar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onBuka)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            TeksRedup(judulPengingat(jadwal.hutang))
            Text(uang(jadwal.sisa), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            TeksTempo(jadwal.tempo)
        }
        TombolKedua(if (jadwal.hutang.arah == ArahHutang.HUTANG) "Bayar" else "Terima", Modifier.widthIn(max = 110.dp), onKlik = onBayar)
    }
}

@Composable
private fun KartuDompet(dompet: SaldoDompet, onKlik: () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(min = 132.dp, max = 220.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onKlik)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IkonBulat(dompet.jenis.gaya.ikon, dompet.jenis.gaya.warna, 26.dp)
            Text(
                dompet.nama, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        TeksNominal(uang(dompet.saldo), if (dompet.saldo < 0) MaterialTheme.colorScheme.error else Color.Unspecified)
    }
}
