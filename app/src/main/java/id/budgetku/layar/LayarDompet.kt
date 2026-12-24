package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.Dompet
import id.budgetku.data.JenisDompet
import id.budgetku.data.SaldoDompet
import id.budgetku.data.Transaksi
import id.budgetku.inti.Rupiah

/** Pertama kali buka: isi semua dompet beserta saldonya sebelum masuk ke layar utama. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayarMulai(
    dompet: List<SaldoDompet>,
    onTambah: (JenisDompet) -> Unit,
    onUbah: (Long) -> Unit,
    onSelesai: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul("Dompet kamu")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Tambahkan semua tempat kamu menyimpan uang, beserta saldonya sekarang.")
            Spacer(Modifier.height(12.dp))
            dompet.forEach { BarisDompet(it) { onUbah(it.id) } }
            SubJudul("Tambah dompet")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(JenisDompet.TUNAI to "Tunai", JenisDompet.BANK to "Bank", JenisDompet.DIGITAL to "Dompet digital")
                    .forEach { (jenis, teks) ->
                        AssistChip(
                            onClick = { onTambah(jenis) },
                            label = { Text(teks, style = MaterialTheme.typography.bodyLarge) },
                            leadingIcon = { Icon(Ikon.Tambah, contentDescription = null) },
                        )
                    }
            }
            Spacer(Modifier.height(28.dp))
            TombolUtama("Mulai pakai", aktif = dompet.isNotEmpty(), onKlik = onSelesai)
        }
    }
}

/** Halaman satu dompet: saldo dan semua transaksinya. */
@Composable
fun LayarDompet(
    dompet: Dompet,
    saldo: Long,
    transaksi: List<Transaksi>?,
    batas: Int,
    nama: Nama,
    onKembali: () -> Unit,
    onUbah: () -> Unit,
    onLihat: (Long) -> Unit,
    onMuatLagi: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul(dompet.nama, onKembali) { TextButton(onUbah) { Text("Ubah") } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                TeksRedup(dompet.jenis.teks)
                Text(
                    Rupiah.tulis(saldo),
                    style = MaterialTheme.typography.displaySmall,
                    color = if (saldo < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            if (transaksi != null) {
                daftarTransaksi(transaksi, batas, nama, onLihat, onMuatLagi, dilihatDari = dompet.id)
                item { Baris("Saldo awal") { TeksNominal(Rupiah.tulis(dompet.saldoAwal)) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LembarDompet(
    form: Lembar.FormDompet,
    tombol: KeadaanTombol,
    onBerubah: () -> Unit,
    onSimpan: (nama: String, jenis: JenisDompet, saldoAwal: Long) -> Unit,
    onArsipkan: () -> Unit,
    onHapus: () -> Unit,
) {
    var nama by rememberSaveable { mutableStateOf(form.nama) }
    var jenis by rememberSaveable { mutableStateOf(form.jenis) }
    var saldoAwal by rememberSaveable { mutableLongStateOf(form.dompet?.saldoAwal ?: 0) }

    IsianTeks("Nama dompet", nama, PANJANG_NAMA) { nama = it; onBerubah() }
    TeksRedup("Jenis", Modifier.padding(top = 16.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JenisDompet.entries.forEach { Pilihan(it.teks, dipilih = it == jenis) { jenis = it; onBerubah() } }
    }
    Spacer(Modifier.height(8.dp))
    IsianUang(if (form.dompet == null) "Saldo sekarang" else "Saldo awal", saldoAwal) { saldoAwal = it; onBerubah() }
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))

    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val aktif = !tombol.terkunci
        when {
            form.dompet == null -> Unit
            form.dompet.diarsipkan -> TombolKedua("Aktifkan", Modifier.weight(1f), aktif, onKlik = onArsipkan)
            form.adaTransaksi -> TombolKedua("Arsipkan", Modifier.weight(1f), aktif, onKlik = onArsipkan)
            else -> TombolKedua("Hapus", Modifier.weight(1f), aktif, bahaya = true, onKlik = onHapus)
        }
        TombolUtama("Simpan", Modifier.weight(1f), aktif) { onSimpan(nama, jenis, saldoAwal) }
    }
}
