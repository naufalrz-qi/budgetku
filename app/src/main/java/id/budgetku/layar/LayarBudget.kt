package id.budgetku.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.budgetku.data.ArahKategori
import id.budgetku.data.Kategori
import id.budgetku.data.KelompokKategori
import id.budgetku.data.RataRata
import id.budgetku.data.SifatKategori
import id.budgetku.inti.Jatah
import id.budgetku.inti.Rencana

/** Kebutuhan, keinginan, tabungan. */
private val POLA = listOf(Triple(50, 30, 20), Triple(60, 20, 20), Triple(70, 20, 10))

/**
 * Cukup dua isian: pemasukan (atau budget) sebulan dan tanggal gajian. Sisanya opsional, dan yang jarang diubah
 * disembunyikan di balik "Atur lebih lanjut".
 */
@Composable
fun LayarBudget(
    isi: IsiBudget,
    rataRata: RataRata?,
    setoranHutang: Long,
    pratinjau: Jatah?,
    peringatan: String?,
    nama: Nama,
    tombol: KeadaanTombol,
    onUbah: ((IsiBudget) -> IsiBudget) -> Unit,
    onIsiOtomatis: () -> Unit,
    onSimpan: (disetujui: Boolean) -> Unit,
    onBatalSimpan: () -> Unit,
    onKembali: () -> Unit,
) {
    val kategori = nama.kategori.values.filter { it.arah == ArahKategori.KELUAR && (!it.diarsipkan || it.id in isi.perKategori) }
    val harian = kategori.filter { it.sifat == SifatKategori.HARIAN }
    var lanjut by rememberSaveable {
        mutableStateOf(isi.pakaiJatahTetap || isi.ambangPersen != 80 || harian.any { it.id in isi.perKategori })
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BarJudul("Budget", onKembali) { if (isi.pertama) TextButton(onKembali) { Text("Isi nanti") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Segmen(listOf(true to "Otomatis", false to "Isi sendiri"), isi.otomatis, { baru -> onUbah { it.copy(otomatis = baru) } })
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isi.otomatis) {
                    IsianUang("Pemasukan sebulan", isi.rencana.pemasukan.takeIf { it > 0 }, Modifier.weight(1.8f)) { baru ->
                        onUbah { it.copy(rencana = it.rencana.copy(pemasukan = baru ?: 0)) }
                    }
                } else {
                    IsianUang("Budget sebulan", isi.total, Modifier.weight(1.8f)) { baru -> onUbah { it.copy(total = baru) } }
                }
                IsianAngka("Tgl gajian", isi.tanggalGajian, 2, modifier = Modifier.weight(1f)) { baru -> onUbah { it.copy(tanggalGajian = baru) } }
            }
            if (isi.otomatis) Pembagian(isi.rencana, rataRata, setoranHutang) { baru -> onUbah { it.copy(rencana = baru) } }

            val bisaOtomatis = isi.otomatis && rataRata != null && rataRata.kategori.isNotEmpty()
            SubJudul("Tagihan tetap") {
                if (bisaOtomatis) TextButton({ onIsiOtomatis(); lanjut = true }) { Text("Isi otomatis") }
            }
            TeksRedup(
                if (bisaOtomatis) "Isi otomatis memakai " + if (rataRata.bulan == 1) "catatan bulan lalu." else "rata-rata ${rataRata.bulan} bulan terakhir."
                else "Disisihkan duluan, jadi tidak memotong jatah harian.",
                Modifier.padding(bottom = 8.dp),
            )
            BudgetKategori(kategori.filter { it.sifat == SifatKategori.TETAP }, isi, onUbah)

            TextButton({ lanjut = !lanjut }, Modifier.padding(top = 4.dp)) {
                Text(if (lanjut) "Sembunyikan pilihan lain" else "Atur lebih lanjut")
            }
            if (lanjut) {
                SubJudul("Batas per kategori")
                TeksRedup("Kosongkan kalau tidak perlu dibatasi.", Modifier.padding(bottom = 8.dp))
                BudgetKategori(harian, isi, onUbah)
                SubJudul("Jatah per hari")
                Segmen(listOf(false to "Dibagi rata", true to "Tetap"), isi.pakaiJatahTetap, { baru -> onUbah { it.copy(pakaiJatahTetap = baru) } })
                if (isi.pakaiJatahTetap) {
                    IsianUang("Jatah per hari", isi.jatahTetap, Modifier.padding(top = 8.dp)) { baru -> onUbah { it.copy(jatahTetap = baru) } }
                } else {
                    TeksRedup("Hemat hari ini menaikkan jatah besok.", Modifier.padding(top = 8.dp))
                }
                SubJudul("Peringatan kuning")
                IsianAngka("Muncul saat terpakai", isi.ambangPersen, 3, "persen") { baru -> onUbah { it.copy(ambangPersen = baru) } }
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
            if (pratinjau != null) {
                if (isi.otomatis) RincianUang("Boleh dibelanjakan", isi.rencana.belanja)
                RincianUang("Jatah hari ini jadi", pratinjau.jatahHariIni)
            }
            PesanGalat(tombol.pesan, Modifier.padding(bottom = 8.dp))
            // Rencana otomatis hanya usulan sampai tombol ini ditekan.
            val teks = if (isi.otomatis) "Terapkan" else "Simpan"
            TombolUtama(if (tombol.terkunci) "Menyimpan..." else teks, aktif = !tombol.terkunci) { onSimpan(false) }
        }
    }

    if (peringatan != null) {
        AlertDialog(
            onDismissRequest = onBatalSimpan,
            title = { Text("Ganti tanggal gajian?", style = MaterialTheme.typography.titleLarge) },
            text = { Text(peringatan) },
            confirmButton = { TextButton({ onSimpan(true) }) { Text("Ganti") } },
            dismissButton = { TextButton(onBatalSimpan) { Text("Batal") } },
        )
    }
}

/** Persentase kebutuhan, keinginan, dan tabungan, dengan rupiahnya langsung di bawah tiap kolom. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pembagian(rencana: Rencana, rataRata: RataRata?, setoranHutang: Long, onUbah: (Rencana) -> Unit) {
    SubJudul("Dibagi ke mana") {
        val persen = rencana.persen
        if (persen == 100) TeksRedup("Total 100%")
        else Lencana(if (persen < 100) "Kurang ${100 - persen}%" else "Kelebihan ${persen - 100}%", genting = false)
    }
    val sisa = (100 - rencana.persen).toFloat() to MaterialTheme.colorScheme.surfaceContainerHighest
    BatangBagian(KelompokKategori.entries.map { rencana.bagian(it).toFloat() to it.warna } + sisa, Modifier.padding(bottom = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KelompokKategori.entries.forEach { k ->
            Column(Modifier.weight(1f)) {
                IsianAngka(k.teks, rencana.bagian(k), 3, "%") { baru -> onUbah(rencana.ganti(k, baru ?: 0)) }
                Spacer(Modifier.padding(top = 6.dp))
                KunciWarna(k.warna, uang(rencana.nominal(k)))
            }
        }
    }
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        POLA.forEach { (a, b, c) ->
            Pilihan("$a/$b/$c", dipilih = Triple(rencana.kebutuhan, rencana.keinginan, rencana.tabungan) == Triple(a, b, c)) {
                onUbah(rencana.copy(kebutuhan = a, keinginan = b, tabungan = c))
            }
        }
    }
    if (rencana.pemasukan > 0 && setoranHutang > rencana.nominal(KelompokKategori.TABUNGAN)) {
        Peringatan("Hutang butuh ${uang(setoranHutang)} sebulan, lebih dari jatah tabungannya.")
    }
    if (rataRata != null && rencana.pemasukan > 0) {
        listOf(KelompokKategori.KEBUTUHAN, KelompokKategori.KEINGINAN).forEach { k ->
            val biasa = rataRata.kategori.filter { it.kelompok == k }.sumOf { it.rata }
            if (biasa > rencana.nominal(k)) Peringatan("${k.teks}mu biasanya ${uang(biasa)} sebulan, lebih dari ${rencana.bagian(k)}%.")
        }
    }
}

/** Dua kolom, supaya semua kategori muat tanpa banyak menggulir. */
@Composable
private fun BudgetKategori(daftar: List<Kategori>, isi: IsiBudget, onUbah: ((IsiBudget) -> IsiBudget) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        daftar.chunked(2).forEach { baris ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                baris.forEach { k ->
                    IsianUang(k.nama, isi.perKategori[k.id]?.takeIf { it > 0 }, Modifier.weight(1f)) { baru ->
                        onUbah { it.copy(perKategori = it.perKategori + (k.id to (baru ?: 0))) }
                    }
                }
                if (baris.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
