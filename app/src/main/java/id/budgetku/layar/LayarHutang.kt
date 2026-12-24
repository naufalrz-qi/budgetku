package id.budgetku.layar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.budgetku.data.ArahHutang
import id.budgetku.data.Dompet
import id.budgetku.data.JadwalHutang
import id.budgetku.data.Transaksi
import id.budgetku.inti.Cicilan
import java.time.LocalDate

private val ARAH = listOf(ArahHutang.HUTANG to "Aku berhutang", ArahHutang.PIUTANG to "Dipinjam orang")

@Composable
fun LayarHutang(daftar: List<BarisHutang>, onTambah: (ArahHutang) -> Unit, onBuka: (Long) -> Unit) {
    var arah by rememberSaveable { mutableStateOf(ArahHutang.HUTANG) }
    val searah = daftar.filter { it.ringkas.hutang.arah == arah }
    val (belum, lunas) = searah.partition { it.berikut != null }
    Column(Modifier.fillMaxSize()) {
        BarJudul("Hutang") { TextButton({ onTambah(arah) }) { Text("Tambah") } }
        Segmen(ARAH, arah, { arah = it }, Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp)) {
            if (searah.isEmpty()) {
                item {
                    Text(
                        if (arah == ArahHutang.HUTANG) "Tidak ada hutang" else "Tidak ada yang meminjam",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TeksRedup("Catat di sini supaya diingatkan sebelum jatuh tempo.", Modifier.padding(top = 4.dp, bottom = 20.dp))
                    TombolKedua(if (arah == ArahHutang.HUTANG) "Catat hutang" else "Catat pinjaman") { onTambah(arah) }
                }
            } else {
                item {
                    AngkaBesar(
                        if (arah == ArahHutang.HUTANG) "Yang harus dibayar" else "Yang akan diterima",
                        searah.sumOf { it.ringkas.sisa },
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
            items(belum.sortedBy { it.berikut?.tempo }, key = { it.ringkas.hutang.id }) { SatuHutang(it, onBuka) }
            if (lunas.isNotEmpty()) item { SubJudul("Lunas") }
            items(lunas, key = { it.ringkas.hutang.id }) { h ->
                Baris(h.ringkas.hutang.pihak, uang(h.ringkas.hutang.pokok), { onBuka(h.ringkas.hutang.id) }) { IkonLanjut() }
            }
        }
    }
}

@Composable
private fun SatuHutang(baris: BarisHutang, onBuka: (Long) -> Unit) {
    val (hutang, dibayar) = baris.ringkas
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onBuka(hutang.id) }.padding(vertical = 12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hutang.pihak, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                baris.berikut?.let {
                    TeksTempo(it.tempo, "${uang(it.sisa)} ${tempo(it.tempo)}")
                }
            }
            TeksNominal(uang(baris.ringkas.sisa))
        }
        if (dibayar > 0) Meteran(dibayar.toFloat() / hutang.pokok, Modifier.padding(top = 10.dp))
    }
}

@Composable
fun LayarRincianHutang(
    baris: BarisHutang,
    jadwal: List<JadwalHutang>,
    riwayat: List<Transaksi>,
    nama: Nama,
    onKembali: () -> Unit,
    onUbah: () -> Unit,
    onBayar: () -> Unit,
    onHapus: () -> Unit,
    onLihat: (Long) -> Unit,
) {
    val (hutang, dibayar) = baris.ringkas
    val akuBerhutang = hutang.arah == ArahHutang.HUTANG
    val sisaJadwal = Cicilan.sisaTiapJadwal(jadwal.map { it.nominal }, dibayar)
    Column(Modifier.fillMaxSize()) {
        BarJudul(judulHutang(hutang), onKembali) { TextButton(onUbah) { Text("Ubah") } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                AngkaBesar(if (baris.berikut == null) "Lunas" else "Sisanya", baris.ringkas.sisa)
                Meteran(dibayar.toFloat() / hutang.pokok, Modifier.padding(top = 14.dp, bottom = 10.dp))
                TeksRedup("Sudah dibayar ${uang(dibayar)} dari ${uang(hutang.pokok)}")
                if (hutang.catatan.isNotEmpty()) TeksRedup(hutang.catatan, Modifier.padding(top = 4.dp))
                if (baris.berikut != null) {
                    TombolUtama(if (akuBerhutang) "Bayar" else "Terima pembayaran", Modifier.padding(top = 20.dp), onKlik = onBayar)
                }
            }
            item { SubJudul(if (jadwal.size > 1) "Cicilan" else "Jatuh tempo") }
            items(jadwal, key = { "jadwal ${it.id}" }) { j ->
                val sisa = sisaJadwal[j.urutan - 1]
                val tanggal = LocalDate.parse(j.jatuhTempo)
                val keterangan = when (sisa) {
                    0L -> "Lunas"
                    j.nominal -> tempo(tanggal).replaceFirstChar(Char::uppercase)
                    else -> "Kurang ${uang(sisa)}, ${tempo(tanggal)}"
                }
                Baris(tanggalPendek(tanggal), keterangan, genting = sisa > 0 && tanggal < LocalDate.now()) { TeksNominal(uang(j.nominal)) }
            }
            if (riwayat.isNotEmpty()) item { SubJudul("Riwayat") }
            items(riwayat, key = { "transaksi ${it.id}" }) { t ->
                SatuTransaksi(t, nama, "${kapan(LocalDate.parse(t.tanggalLokal))} · ${nama.keterangan(t)}", onLihat = onLihat)
            }
            item { TombolKedua("Hapus", Modifier.padding(top = 24.dp), bahaya = true, onKlik = onHapus) }
        }
    }
}

@Composable
fun LayarFormHutang(
    isi: IsiHutang,
    nama: Nama,
    tombol: KeadaanTombol,
    onUbah: ((IsiHutang) -> IsiHutang) -> Unit,
    onSimpan: () -> Unit,
    onKembali: () -> Unit,
) {
    var pilihTanggal by rememberSaveable { mutableStateOf(false) }
    val akuBerhutang = isi.arah == ArahHutang.HUTANG
    Column(Modifier.fillMaxSize().imePadding()) {
        BarJudul(if (isi.id == null) "Catat hutang" else "Ubah hutang", onKembali)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmen(ARAH, isi.arah, { baru -> onUbah { it.copy(arah = baru) } })
                IsianTeks(if (akuBerhutang) "Hutang ke siapa" else "Siapa yang meminjam", isi.pihak, PANJANG_NAMA) { teks ->
                    onUbah { it.copy(pihak = teks) }
                }
                IsianUang("Jumlah", isi.pokok) { baru -> onUbah { it.copy(pokok = baru) } }
                Segmen(listOf(false to "Sekali bayar", true to "Dicicil"), isi.dicicil, { baru -> onUbah { it.copy(dicicil = baru) } })
                if (isi.dicicil) IsianAngka("Berapa kali", isi.kali, 2, "bulan") { baru -> onUbah { it.copy(kali = baru) } }
                IsianTekan(if (isi.dicicil) "Cicilan pertama" else "Jatuh tempo", tanggalPendek(isi.tempoPertama), Ikon.Kalender) {
                    pilihTanggal = true
                }
                isi.pratinjau?.let { TeksRedup(if (LocalSensor.current) tutupNominal(it) else it) }
            }
            TeksRedup(if (akuBerhutang) "Uangnya masuk ke" else "Uangnya dari", Modifier.padding(start = 20.dp, top = 16.dp))
            BarisGeser {
                nama.dompet.values.filter { !it.diarsipkan || it.id == isi.dompetId }.forEach { d ->
                    Pilihan(d.nama, dipilih = d.id == isi.dompetId, gaya = d.jenis.gaya) { onUbah { it.copy(dompetId = d.id) } }
                }
                Pilihan("Hutang lama", dipilih = isi.dompetId == null) { onUbah { it.copy(dompetId = null) } }
            }
            if (isi.dompetId == null) {
                TeksRedup("Terjadi sebelum kamu pakai aplikasi ini, jadi saldo tidak berubah.", Modifier.padding(horizontal = 20.dp))
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                IsianTeks("Catatan (boleh kosong)", isi.catatan, PANJANG_CATATAN) { teks -> onUbah { it.copy(catatan = teks) } }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
            PesanGalat(tombol.pesan, Modifier.padding(bottom = 8.dp))
            TombolUtama(if (tombol.terkunci) "Menyimpan..." else "Simpan", aktif = !tombol.terkunci, onKlik = onSimpan)
        }
    }
    if (pilihTanggal) {
        DialogTanggal(isi.tempoPertama, paling = null, onTutup = { pilihTanggal = false }) { tanggal ->
            onUbah { it.copy(tempoPertama = tanggal) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LembarBayar(
    lembar: Lembar.Bayar,
    dompet: List<Dompet>,
    tombol: KeadaanTombol,
    onBerubah: () -> Unit,
    onSimpan: (nominal: Long, dompetId: Long, bungaDanDenda: Long) -> Unit,
) {
    var nominal by rememberSaveable { mutableStateOf<Long?>(lembar.jadwal.sisa) }
    var dompetId by rememberSaveable { mutableLongStateOf(lembar.dompetId) }
    var denda by rememberSaveable { mutableStateOf<Long?>(null) }
    val akuBerhutang = lembar.jadwal.hutang.arah == ArahHutang.HUTANG

    IsianUang("Jumlah", nominal) { nominal = it; onBerubah() }
    if (lembar.sisaHutang > lembar.jadwal.sisa) {
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pilihan("Cicilan ini", dipilih = nominal == lembar.jadwal.sisa) { nominal = lembar.jadwal.sisa; onBerubah() }
            Pilihan("Lunasi semua", dipilih = nominal == lembar.sisaHutang) { nominal = lembar.sisaHutang; onBerubah() }
        }
    }
    TeksRedup(if (akuBerhutang) "Bayar dari" else "Masuk ke", Modifier.padding(top = 12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        dompet.filter { !it.diarsipkan }.forEach { d -> Pilihan(d.nama, dipilih = d.id == dompetId, gaya = d.jenis.gaya) { dompetId = d.id; onBerubah() } }
    }
    if (akuBerhutang) {
        IsianUang("Bunga atau denda (boleh kosong)", denda, Modifier.padding(top = 8.dp)) { denda = it; onBerubah() }
        TeksRedup("Dicatat terpisah sebagai pengeluaran.", Modifier.padding(top = 6.dp))
    }
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))
    TombolUtama(if (akuBerhutang) "Bayar" else "Terima", Modifier.padding(top = 20.dp), !tombol.terkunci) {
        onSimpan(nominal ?: 0, dompetId, denda ?: 0)
    }
}
