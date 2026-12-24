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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.Dompet
import id.budgetku.data.JenisDompet
import id.budgetku.data.SaldoDompet
import id.budgetku.data.Transaksi

/** Pertama kali buka: isi semua dompet beserta saldonya, lalu lanjut ke budget. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayarMulai(
    dompet: List<SaldoDompet>,
    onTambah: (JenisDompet) -> Unit,
    onUbah: (Long) -> Unit,
    onPulihkan: () -> Unit,
    onSelesai: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul("Uangmu ada di mana saja?")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            TeksRedup("Tambahkan semua dompet beserta saldonya sekarang.", Modifier.padding(bottom = 8.dp))
            dompet.forEach { BarisDompet(it) { onUbah(it.id) } }
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(JenisDompet.TUNAI to "Tunai", JenisDompet.BANK to "Bank", JenisDompet.DIGITAL to "Dompet digital")
                    .forEach { (jenis, teks) -> Pilihan(teks, dipilih = false, Ikon.Tambah) { onTambah(jenis) } }
            }
            Spacer(Modifier.height(28.dp))
            TombolUtama("Lanjut", aktif = dompet.isNotEmpty(), onKlik = onSelesai)
            TextButton(onPulihkan, Modifier.padding(top = 8.dp)) { Text("Pulihkan dari backup") }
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
    onPindah: () -> Unit,
    onCocokkan: () -> Unit,
    onLihat: (Long) -> Unit,
    onMuatLagi: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarJudul(dompet.nama, onKembali) { TextButton(onUbah) { Text("Ubah") } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                AngkaBesar(dompet.jenis.teks, saldo)
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TombolKedua("Pindah uang", Modifier.weight(1f), onKlik = onPindah)
                    TombolKedua("Cocokkan", Modifier.weight(1f), onKlik = onCocokkan)
                }
            }
            if (transaksi != null) {
                daftarTransaksi(transaksi, batas, nama, onLihat, onMuatLagi, dilihatDari = dompet.id)
                item { Baris("Saldo awal") { TeksNominal(uang(dompet.saldoAwal)) } }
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
    var saldoAwal by rememberSaveable { mutableStateOf(form.dompet?.saldoAwal) }

    IsianTeks("Nama dompet", nama, PANJANG_NAMA) { nama = it; onBerubah() }
    FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JenisDompet.entries.forEach { Pilihan(it.teks, dipilih = it == jenis) { jenis = it; onBerubah() } }
    }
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
        TombolUtama("Simpan", Modifier.weight(1f), aktif) { onSimpan(nama, jenis, saldoAwal ?: 0) }
    }
}

/** Selisih saldo asli dan saldo di aplikasi dicatat sebagai penyesuaian, bukan pengeluaran. */
@Composable
fun LembarCocokkan(dompet: SaldoDompet, tombol: KeadaanTombol, onBerubah: () -> Unit, onSimpan: (saldoAsli: Long?) -> Unit) {
    var asli by rememberSaveable { mutableStateOf<Long?>(null) }
    Rincian("Saldo di aplikasi", uang(dompet.saldo))
    IsianUang("Saldo asli sekarang", asli, Modifier.padding(top = 8.dp)) { asli = it; onBerubah() }
    val selisih = asli?.let { it - dompet.saldo }
    TeksRedup(
        when (selisih) {
            null -> "Lihat saldo di aplikasi bank, atau hitung uang tunaimu."
            0L -> "Saldo sudah cocok."
            else -> "Akan dicatat penyesuaian ${uang(selisih)}."
        },
        Modifier.padding(top = 12.dp),
    )
    PesanGalat(tombol.pesan, Modifier.padding(top = 12.dp))
    TombolUtama("Simpan", Modifier.padding(top = 20.dp), !tombol.terkunci) { onSimpan(asli) }
}
